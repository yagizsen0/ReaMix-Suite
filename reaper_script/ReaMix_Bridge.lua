-- ReaMix_Bridge.lua (v2.11)
-- Companion background ReaScript for ReaMix Remote (Android)
-- Communicates over REAPER's existing built-in Web Control Interface (WebRC)
-- using native EXTSTATE commands — zero extra network ports or servers required.
--
-- Features (v2.11):
--   - One-Tap "Save & New Take" (STOP_REC_NEW_TAKE) + Safe 120ms Deferred Restart Queue for reliable WAV close
--   - Booth / Deck Live State Telemetry in state EXTSTATE ("met", "pre", "rm", "tk" take counter)
--   - Universal REAPER Action Runner (RUN_ACTION supporting numeric Action IDs & _SWS_/_RS named commands)
--   - Bulletproof User-Index & GUID FX Resolution (RTA never shifts indices or breaks FX bypass)
--   - Accurate 4096-pt Complex FFT 64-band Log RTA (auto-upgraded ReaMix_RTA.jsfx v2.10 + gmem)
--   - Viewport-Aware High-Resolution Bipolar Mono/Stereo Timeline Waveforms (GET_TIMELINE_PEAKS)
--   - Core Dynamics Plugin Detection & Calibration (Compressor, Gate, Limiter + native GainReduction_dB)
--   - Complete Marker & Region CRUD (GET_MARKERS, ADD_MARKER, ADD_REGION, EDIT_MARKER, DELETE_MARKER)
--   - Track Rename, OS-Independent Exact RGB Track Color Sync ("tc") & Bulletproof COLOR/RANDOM/DEFAULT
--   - FX Chain List / Add / Bypass / Remove with Sanitized Installed Plugin Scanner (zero file paths)
--   - Track Automation Modes (Trim/Read, Read, Touch, Write, Latch, Latch Preview) + Global Override
--   - Track Recording Input Discovery & Assignment (Audio Mono, Audio Stereo, MIDI Device & Channel, None)
--   - Live Project Tempo (BPM) & Time Signature Telemetry + Direct BPM Control
--   - Arrangement Timeline Data (Tracks, Media Item Clips, High-Res Waveforms, MIDI Notes, Loop Range) & Loop Control
--   - Live FX Parameter Inspection, Real-Time Editing, Preset Navigation
--   - Calibrated ReaEQ v7 Engine (preserved intact) + Universal Third-Party Parametric EQ Engine
--   - Explicit cmd_result JSON reporting (zero silent failures) & version telemetry ("v":"2.11")
--
-- Installation / Upgrade:
--   1. Save this file to your REAPER Scripts folder (replacing any older ReaMix_Bridge.lua).
--   2. In REAPER, open Actions > Show action list... > New action... > Load ReaScript...
--   3. Run "Script: ReaMix_Bridge.lua" (if updating, stop and restart the running instance).

local BRIDGE_VERSION = "2.11"
local SECTION = "ReaMix"
local CMD_KEY = "cmd"
local STATE_KEY = "state"
local FX_LIST_KEY = "fx_list"
local TIMELINE_KEY = "timeline_data"
local TIMELINE_PEAKS_KEY = "timeline_peaks"
local FX_INFO_KEY = "fx_info"
local FX_PARAM_ACK_KEY = "fx_param_ack"
local CMD_RESULT_KEY = "cmd_result"
local INPUTS_KEY = "inputs_data"
local INSTALLED_FX_KEY = "installed_fx"
local RTA_KEY = "rta_data"
local MARKERS_KEY = "markers_data"
local INSTANCE_KEY = "instance_token"

-- Single-instance guard: terminates any older defer loop cleanly (even across __startup.lua + SWS)
if reaper.set_action_options then
  reaper.set_action_options(1)
end
math.randomseed(math.floor(reaper.time_precise() * 1000000) % 2147483647)
local INSTANCE_TOKEN = string.format("%.6f_%d", reaper.time_precise(), math.random(100000, 999999))
reaper.SetExtState(SECTION, INSTANCE_KEY, INSTANCE_TOKEN, false)

if reaper.gmem_attach then
  pcall(reaper.gmem_attach, "ReaMixRTA")
end

local last_seq = ""
local last_state_publish = 0.0
local STATE_INTERVAL_SEC = 0.25
local RTA_INTERVAL_SEC = 0.025
local RTA_WATCHDOG_TIMEOUT_SEC = 4.0
local MAX_TIMELINE_ITEMS = 250
local MAX_TIMELINE_PEAKS_CACHE = 120

-- Recording start cursor memory, take stacking counter & safe 120ms deferred restart queue
local was_recording = false
local last_rec_start_pos = 0.0
local session_take_num = 1
local pending_restart_action = nil -- { execute_at = sec, target_pos = sec, kind = "new_take"|"retake" }

-- Temporary RTA audio tap lifecycle state (max 1 instance across entire project)
local rta_state = {
  active = false,
  track_idx = nil,
  track_guid = nil,
  fx_guid = nil,
  target_fx_guid = nil,
  user_requested_fx_idx = nil,
  position = "post",
  last_ping = 0.0,
  last_publish = 0.0,
  last_gmem_hb = -1
}

-- Cached timeline clip MIDI notes & high-res bipolar waveform slices (LRU bounded)
local timeline_media_cache = {}
local timeline_media_cache_count = 0
local timeline_peaks_cache = {}
local timeline_peaks_lru = {}

-- Lazily built in-memory installed plugin catalog (rebuilt only on first query or forceRefresh)
local installed_fx_cache = nil
local installed_fx_formats = {}
local installed_fx_by_id = {}

-- Cached shape option discovery per plugin+shapeParam signature to avoid repeated probing
local shape_options_cache = {}

local function now_ms()
  return math.floor(reaper.time_precise() * 1000)
end

local function get_track(track_idx)
  if track_idx == nil then return nil end
  if track_idx == 0 then
    return reaper.GetMasterTrack(0)
  end
  if track_idx > 0 then
    return reaper.GetTrack(0, track_idx - 1)
  end
  return nil
end

-- Strict single-line JSON string escaping (zero raw tabs or newlines for WebRC EXTSTATE safety)
local function json_escape(str)
  if str == nil then return "" end
  local s = tostring(str)
  s = s:gsub("\\", "\\\\")
  s = s:gsub("\"", "\\\"")
  s = s:gsub("\r", "\\r")
  s = s:gsub("\n", "\\n")
  s = s:gsub("\t", "\\t")
  s = s:gsub("[%z\1-\31]", " ")
  return s
end

local function json_str(str)
  return "\"" .. json_escape(str) .. "\""
end

local function publish_cmd_result(seq, ok, err_msg, extra_json)
  local extra = (extra_json and extra_json ~= "") and ("," .. extra_json) or ""
  local payload = string.format(
    "{\"seq\":%s,\"ok\":%s,\"err\":%s%s,\"ts\":%d}",
    json_str(seq or ""),
    ok and "true" or "false",
    json_str(err_msg or ""),
    extra,
    now_ms()
  )
  reaper.SetExtState(SECTION, CMD_RESULT_KEY, payload, false)
end

local function native_color_to_hex(native_color)
  if not native_color or native_color == 0 then return "" end
  local r, g, b = reaper.ColorFromNative(native_color)
  return string.format("#%02X%02X%02X", r & 0xFF, g & 0xFF, b & 0xFF)
end

local function get_track_hex_color(track)
  if not track then return "" end
  local native_col = reaper.GetTrackColor(track)
  if native_col and native_col ~= 0 then
    local r, g, b = reaper.ColorFromNative(native_col)
    return string.format("#%02X%02X%02X", r & 0xFF, g & 0xFF, b & 0xFF)
  end
  return ""
end

local function hsv_to_rgb(h_deg, s, v)
  local h = (h_deg % 360.0) / 60.0
  local c = v * s
  local x = c * (1.0 - math.abs((h % 2.0) - 1.0))
  local m = v - c
  local r1, g1, b1 = 0.0, 0.0, 0.0
  if h < 1.0 then
    r1, g1, b1 = c, x, 0.0
  elseif h < 2.0 then
    r1, g1, b1 = x, c, 0.0
  elseif h < 3.0 then
    r1, g1, b1 = 0.0, c, x
  elseif h < 4.0 then
    r1, g1, b1 = 0.0, x, c
  elseif h < 5.0 then
    r1, g1, b1 = x, 0.0, c
  else
    r1, g1, b1 = c, 0.0, x
  end
  local r = math.max(0, math.min(255, math.floor((r1 + m) * 255.0 + 0.5)))
  local g = math.max(0, math.min(255, math.floor((g1 + m) * 255.0 + 0.5)))
  local b = math.max(0, math.min(255, math.floor((b1 + m) * 255.0 + 0.5)))
  return r, g, b
end

local function pick_random_studio_rgb(track)
  local cur_r, cur_g, cur_b = nil, nil, nil
  if track then
    local nc = reaper.GetTrackColor(track)
    if nc and nc ~= 0 then
      cur_r, cur_g, cur_b = reaper.ColorFromNative(nc)
    end
  end
  local best_r, best_g, best_b = 41, 182, 246
  for attempt = 1, 3 do
    local hue = math.random() * 360.0
    local sat = 0.65 + math.random() * 0.25
    local val = 0.75 + math.random() * 0.20
    local r, g, b = hsv_to_rgb(hue, sat, val)
    best_r, best_g, best_b = r, g, b
    if cur_r == nil then break end
    local dist = math.abs(r - cur_r) + math.abs(g - cur_g) + math.abs(b - cur_b)
    if dist >= 120 then break end
  end
  return best_r, best_g, best_b
end

local function sanitize_legacy_field(str)
  if not str then return "" end
  local cleaned = tostring(str):gsub("[\r\n\t]", " ")
  cleaned = cleaned:gsub("[|~;]", " ")
  return cleaned
end

-- Pure Lua Base64 encode/decode for safe ReaEQ binary chunk Add/Delete Band
local B64_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
local B64_DECODE = {}
for i = 1, #B64_CHARS do
  B64_DECODE[B64_CHARS:sub(i, i)] = i - 1
end

local function base64_decode(data)
  if not data then return "" end
  local clean = data:gsub("[^A-Za-z0-9+/=]", "")
  local out = {}
  local len = #clean
  local i = 1
  while i <= len do
    local c1 = B64_DECODE[clean:sub(i, i)]
    local c2 = B64_DECODE[clean:sub(i + 1, i + 1)]
    local c3_ch = clean:sub(i + 2, i + 2)
    local c4_ch = clean:sub(i + 3, i + 3)
    local c3 = B64_DECODE[c3_ch]
    local c4 = B64_DECODE[c4_ch]
    if c1 and c2 then
      local n = (c1 << 18) | (c2 << 12) | ((c3 or 0) << 6) | (c4 or 0)
      out[#out + 1] = string.char((n >> 16) & 0xFF)
      if c3_ch ~= "=" and c3 ~= nil then
        out[#out + 1] = string.char((n >> 8) & 0xFF)
      end
      if c4_ch ~= "=" and c4 ~= nil then
        out[#out + 1] = string.char(n & 0xFF)
      end
    end
    i = i + 4
  end
  return table.concat(out)
end

local function base64_encode(bytes)
  local out = {}
  local len = #bytes
  local i = 1
  while i <= len do
    local b1 = bytes:byte(i) or 0
    local b2 = bytes:byte(i + 1)
    local b3 = bytes:byte(i + 2)
    local n = (b1 << 16) | ((b2 or 0) << 8) | (b3 or 0)
    local c1 = ((n >> 18) & 0x3F) + 1
    local c2 = ((n >> 12) & 0x3F) + 1
    local c3 = ((n >> 6) & 0x3F) + 1
    local c4 = (n & 0x3F) + 1
    out[#out + 1] = B64_CHARS:sub(c1, c1)
    out[#out + 1] = B64_CHARS:sub(c2, c2)
    out[#out + 1] = b2 and B64_CHARS:sub(c3, c3) or "="
    out[#out + 1] = b3 and B64_CHARS:sub(c4, c4) or "="
    i = i + 3
  end
  return table.concat(out)
end

-- Parse first numeric value cleanly from a REAPER formatted parameter string (e.g. "0.80 oct", "1.41", "+3.50 dB")
local function parse_formatted_number(fmt)
  if not fmt then return nil end
  local lower = tostring(fmt):lower():gsub(",", ".")
  return tonumber(lower:match("([-+]?%d+%.?%d*)"))
end

-- Parse numeric dB cleanly from formatted string (handling "-inf" / "-∞")
local function parse_formatted_gain_db(fmt)
  if not fmt then return nil end
  local lower = tostring(fmt):lower():gsub(",", ".")
  if lower:find("inf", 1, true) or lower:find("\226\136\158", 1, true) then
    return -90.0
  end
  return tonumber(lower:match("([-+]?%d+%.?%d*)"))
end

-- Parse numeric Hz cleanly from REAPER formatted frequency string (e.g. "61.5 Hz", "1.25 kHz", "100.0")
local function parse_formatted_freq_hz(fmt)
  if not fmt then return nil end
  local lower = tostring(fmt):lower():gsub(",", ".")
  local num = tonumber(lower:match("([-+]?%d+%.?%d*)"))
  if not num then return nil end
  if lower:find("khz", 1, true) then
    return num * 1000.0
  end
  return num
end

-- Determine canonical filter typeName from TrackFX_GetParamName FIRST, then REAPER v7 BANDTYPE enum
local function resolve_reaeq_type_name(param_name, band_type_int)
  if param_name and param_name ~= "" then
    local lower = tostring(param_name):lower()
    if lower:find("parallel band pass", 1, true) then return "parallel_band_pass" end
    if lower:find("band pass", 1, true) then return "band_pass" end
    if lower:find("low shelf", 1, true) then return "low_shelf" end
    if lower:find("high shelf", 1, true) then return "high_shelf" end
    if lower:find("low pass", 1, true) then return "low_pass" end
    if lower:find("high pass", 1, true) then return "high_pass" end
    if lower:find("all pass", 1, true) then return "all_pass" end
    if lower:find("notch", 1, true) then return "notch" end
    if lower:find("band", 1, true) then return "band" end
  end

  -- Fallback: REAPER v5/v6/v7 BANDTYPE enum (8 = standard Band!)
  local map = {
    [0] = "low_shelf",
    [1] = "high_shelf",
    [2] = "band",
    [3] = "low_pass",
    [4] = "high_pass",
    [5] = "all_pass",
    [6] = "notch",
    [7] = "band_pass",
    [8] = "band",
    [9] = "low_shelf",
    [10] = "high_shelf",
    [11] = "parallel_band_pass"
  }
  return map[band_type_int] or "band"
end

-- Canonicalize any third-party EQ shape string (Pro-Q 4/3, Kirchhoff-EQ, TDR Nova, Waves F6, etc.)
local function canonicalize_eq_shape(label)
  if not label or label == "" then return "band" end
  local lower = tostring(label):lower():gsub("[%-%_]", " ")
  if lower:find("parallel", 1, true) and lower:find("band", 1, true) then return "parallel_band_pass" end
  if lower:find("band pass", 1, true) or lower:find("bandpass", 1, true) or lower == "bp" then return "band_pass" end
  if lower:find("all pass", 1, true) or lower:find("allpass", 1, true) or lower == "ap" then return "all_pass" end
  if lower:find("tilt", 1, true) then return "tilt_shelf" end
  if lower:find("low shelf", 1, true) or lower:find("lowshelf", 1, true) or lower == "ls" then return "low_shelf" end
  if lower:find("high shelf", 1, true) or lower:find("highshelf", 1, true) or lower == "hs" then return "high_shelf" end
  if lower:find("low cut", 1, true) or lower:find("lowcut", 1, true) or lower:find("high pass", 1, true)
      or lower:find("highpass", 1, true) or lower:find("hpf", 1, true) or lower == "hp" or lower == "lc" then
    return "high_pass"
  end
  if lower:find("high cut", 1, true) or lower:find("highcut", 1, true) or lower:find("low pass", 1, true)
      or lower:find("lowpass", 1, true) or lower:find("lpf", 1, true) or lower == "lp" or lower == "hc" then
    return "low_pass"
  end
  if lower:find("notch", 1, true) then return "notch" end
  if lower:find("bell", 1, true) or lower:find("peak", 1, true) or lower:find("band", 1, true) or lower:find("param", 1, true) then
    return "band"
  end
  return "band"
end

local function canonical_type_to_reaeq_int(type_name)
  local lower = tostring(type_name or "band"):lower()
  if lower == "low_shelf" then return 0 end
  if lower == "high_shelf" then return 1 end
  if lower == "low_pass" then return 3 end
  if lower == "high_pass" then return 4 end
  if lower == "all_pass" then return 5 end
  if lower == "notch" then return 6 end
  if lower == "band_pass" then return 7 end
  if lower == "parallel_band_pass" then return 11 end
  return 8 -- REAPER v7 default standard Band/Peak
end

-- ============================================================================
-- Calibrated ReaEQ v7 Engine (Preserved Byte-For-Byte Behavior)
-- ============================================================================

-- Auto-scaled ReaEQ Gain reading via TrackFX_GetParam (works identically whether maxG = 1.0 or maxG = 4.0):
-- unityRaw = maxG / 4.0 (0.25 when maxG = 1.0; 1.0 when maxG = 4.0)
-- linearAmp = rawG / unityRaw (1.0 = 0.0 dB, 4.0 = +12.04 dB, 0.5 = -6.02 dB)
local function reaeq_read_gain_db(track, fx_idx, gain_p)
  local raw_g, min_g, max_g = reaper.TrackFX_GetParam(track, fx_idx, gain_p)
  min_g = min_g or 0.0
  if max_g == nil or max_g <= 0.0 then max_g = 1.0 end
  local unity_raw = max_g / 4.0
  local linear_amp = (raw_g ~= nil) and (raw_g / unity_raw) or 1.0
  local gain_db = (linear_amp <= 1e-6) and -90.0 or (20.0 * math.log(linear_amp, 10))
  local gain_max_db = 20.0 * math.log(4.0, 10)
  return gain_db, linear_amp, 0.0, 4.0, -90.0, gain_max_db
end

-- Auto-scaled ReaEQ Bandwidth reading via TrackFX_GetParam (works identically whether maxB = 1.0 or maxB = 4.0):
-- bwOct = rawB * (4.0 / maxB) (0.25 when maxB = 1.0 -> 1.00 oct; 1.00 when maxB = 4.0 -> 1.00 oct)
local function reaeq_read_bw_oct(track, fx_idx, bw_p)
  local raw_b, _, max_b = reaper.TrackFX_GetParam(track, fx_idx, bw_p)
  if max_b == nil or max_b <= 0.0 then max_b = 1.0 end
  local bw_oct = (raw_b ~= nil) and (raw_b * (4.0 / max_b)) or 1.0
  if bw_oct < 0.01 then bw_oct = 0.01 end
  if bw_oct > 4.0 then bw_oct = 4.0 end
  local bw_norm = reaper.TrackFX_GetParamNormalized(track, fx_idx, bw_p) or 0.25
  return bw_oct, bw_norm
end

local function publish_reaeq_band_ack(track, track_idx, fx_idx, band_idx, freq_p, gain_p, bw_p, seq, reported_user_idx)
  local _, f_fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, freq_p, "")
  local act_hz = parse_formatted_freq_hz(f_fmt) or 1000.0
  local act_db, act_linear_amp = reaeq_read_gain_db(track, fx_idx, gain_p)
  local act_bw = reaeq_read_bw_oct(track, fx_idx, bw_p)

  local ack = string.format(
    "{\"ts\":%d,\"seq\":%s,\"ti\":%d,\"fi\":%d,\"bi\":%d,\"slot\":%d,\"freqHz\":%.3f,\"gainDb\":%.3f,\"gainRaw\":%.6f,\"bwOct\":%.3f,\"qOrBw\":%.3f,\"ff\":%s,\"gf\":%s,\"bf\":%s}",
    now_ms(),
    json_str(seq or ""),
    track_idx,
    reported_user_idx or fx_idx,
    band_idx,
    band_idx + 1,
    act_hz,
    act_db,
    act_linear_amp,
    act_bw,
    act_bw,
    json_str(f_fmt or ""),
    json_str(act_db <= -60.0 and "-inf dB" or string.format("%.1f dB", act_db)),
    json_str(string.format("%.2f oct", act_bw))
  )
  reaper.SetExtState(SECTION, FX_PARAM_ACK_KEY, ack, false)
end

-- Inspect active ReaEQ bands using auto-scaled Gain (maxG / 4.0) & BW (4.0 / maxB) + param-name filter type
local function inspect_reaeq_bands(track, fx_idx)
  local num_params = reaper.TrackFX_GetNumParams(track, fx_idx) or 0
  local bands = {}
  local b = 0
  while b < 24 do
    local ok_t, b_type_str = reaper.TrackFX_GetNamedConfigParm(track, fx_idx, "BANDTYPE" .. tostring(b))
    if not ok_t or b_type_str == nil or b_type_str == "" then
      break
    end
    local base_p = b * 3
    if base_p + 2 >= num_params then
      break
    end

    local freq_p = base_p
    local gain_p = base_p + 1
    local bw_p = base_p + 2

    local _, freq_param_name = reaper.TrackFX_GetParamName(track, fx_idx, freq_p, "")
    local b_type_int = tonumber(b_type_str) or 8
    local canonical_type = resolve_reaeq_type_name(freq_param_name, b_type_int)

    local ok_e, b_en_str = reaper.TrackFX_GetNamedConfigParm(track, fx_idx, "BANDENABLED" .. tostring(b))
    local enabled = true
    if ok_e and b_en_str ~= nil then
      enabled = (tostring(b_en_str) ~= "0")
    end

    -- Exact physical values: Freq from formatted value; Gain & BW auto-scaled via maxval / 4.0
    local _, freq_fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, freq_p, "")
    local freq_hz = parse_formatted_freq_hz(freq_fmt) or 1000.0

    local gain_db, linear_gain, min_g, max_g, gain_min_db, gain_max_db = reaeq_read_gain_db(track, fx_idx, gain_p)
    local bw_oct, bw_norm = reaeq_read_bw_oct(track, fx_idx, bw_p)

    local freq_norm = reaper.TrackFX_GetParamNormalized(track, fx_idx, freq_p) or 0.5
    local gain_norm = reaper.TrackFX_GetParamNormalized(track, fx_idx, gain_p) or 0.25

    bands[#bands + 1] = {
      idx = b,
      slot = b + 1,
      type = b_type_int,
      typeName = canonical_type,
      enabled = enabled,
      freqParam = freq_p,
      gainParam = gain_p,
      bwParam = bw_p,
      freqHz = freq_hz,
      gainDb = gain_db,
      gainRaw = linear_gain,
      gainMinDb = gain_min_db,
      gainMaxDb = gain_max_db,
      bwOct = bw_oct,
      freqNorm = freq_norm,
      gainNorm = gain_norm,
      bwNorm = bw_norm,
      gainMinRaw = min_g,
      gainMaxRaw = max_g,
      freqFmt = freq_fmt or "",
      gainFmt = gain_db <= -60.0 and "-inf dB" or string.format("%.1f dB", gain_db),
      bwFmt = string.format("%.2f oct", bw_oct)
    }
    b = b + 1
  end
  return bands
end

local function detect_reaeq_log_scale(track, fx_idx, bands)
  local ok_ls, val_ls = reaper.TrackFX_GetNamedConfigParm(track, fx_idx, "LOGSCALE")
  if ok_ls and val_ls ~= nil and val_ls ~= "" then
    return tostring(val_ls) ~= "0"
  end
  if bands and #bands > 0 then
    local b0 = bands[1]
    if b0.freqNorm > 0.05 and b0.freqNorm < 0.95 and b0.freqHz > 25.0 and b0.freqHz < 22000.0 then
      local log_pred = 20.0 * ((24000.0 / 20.0) ^ b0.freqNorm)
      local lin_pred = 20.0 + 23980.0 * ((math.exp(b0.freqNorm * math.log(401.0)) - 1.0) / 400.0)
      return math.abs(log_pred - b0.freqHz) < math.abs(lin_pred - b0.freqHz)
    end
  end
  return false
end

local function set_reaeq_freq_hz(track, fx_idx, freq_param, target_hz, is_log_scale)
  local clamped_hz = math.max(20.0, math.min(24000.0, target_hz))

  local guess
  if is_log_scale then
    guess = math.log(clamped_hz / 20.0) / math.log(24000.0 / 20.0)
  else
    guess = math.log(1.0 + ((clamped_hz - 20.0) / 23980.0) * 400.0) / math.log(401.0)
  end
  guess = math.max(0.0, math.min(1.0, guess))

  reaper.TrackFX_SetParamNormalized(track, fx_idx, freq_param, guess)
  local _, fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, freq_param, "")
  local actual_hz = parse_formatted_freq_hz(fmt)
  if not actual_hz then return end

  if math.abs(actual_hz - clamped_hz) / math.max(1.0, clamped_hz) <= 0.004 then
    return
  end

  local lo, hi = 0.0, 1.0
  if actual_hz < clamped_hz then
    lo = guess
  else
    hi = guess
  end

  for _ = 1, 14 do
    local mid = (lo + hi) * 0.5
    reaper.TrackFX_SetParamNormalized(track, fx_idx, freq_param, mid)
    local _, mid_fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, freq_param, "")
    local mid_hz = parse_formatted_freq_hz(mid_fmt)
    if not mid_hz then break end
    if math.abs(mid_hz - clamped_hz) / math.max(1.0, clamped_hz) <= 0.003 then
      break
    end
    if mid_hz < clamped_hz then
      lo = mid
    else
      hi = mid
    end
  end
end

-- Native REAPER v6.37+/v7 vst_chunk binary manipulation for ADD_REAEQ_BAND & DELETE_REAEQ_BAND.
local function modify_reaeq_bands_via_vst_chunk(track, fx_idx, mode, arg_type_or_idx, arg_freq_hz)
  if not string.pack or not string.unpack then
    return false, "Lua string.pack/unpack unavailable in this REAPER build."
  end

  local live_bands = inspect_reaeq_bands(track, fx_idx)
  local expected_count = #live_bands
  if expected_count < 1 then
    return false, "Unable to inspect active ReaEQ bands."
  end
  if mode == "DELETE" and expected_count <= 1 then
    return false, "Cannot delete the last remaining EQ band."
  end
  if mode == "DELETE" and (arg_type_or_idx < 0 or arg_type_or_idx >= expected_count) then
    return false, "Invalid band index: " .. tostring(arg_type_or_idx)
  end

  local ok_chunk, raw_b64 = reaper.TrackFX_GetNamedConfigParm(track, fx_idx, "vst_chunk")
  if not ok_chunk or not raw_b64 or raw_b64 == "" then
    return false, "TrackFX_GetNamedConfigParm('vst_chunk') failed (requires REAPER v6.37+)."
  end

  local bin = base64_decode(raw_b64)
  if #bin < 8 + 33 then
    return false, string.format("Decoded ReaEQ vst_chunk is too small (%d bytes).", #bin)
  end

  local count_offset = nil
  local bands_start = nil
  local band_count = nil
  local log_scale = 1

  local _, primary_count = string.unpack("<i4i4", bin, 1)
  if primary_count == expected_count and (8 + primary_count * 33) <= #bin then
    count_offset = 5
    bands_start = 9
    band_count = primary_count
    log_scale = bin:byte(9 + 32) or 1
  else
    local b0 = live_bands[1]
    local freq_tol = math.max(1.0, b0.freqHz * 0.02)
    for pos = 5, #bin - expected_count * 33 + 1 do
      local cnt = string.unpack("<i4", bin, pos - 4)
      if cnt == expected_count then
        local _, en0, f0, g0, bw0, log0 = string.unpack("<i4i4dddB", bin, pos)
        if (en0 == 0 or en0 == 1) and
           math.abs(f0 - b0.freqHz) <= freq_tol and
           math.abs(g0 - b0.gainRaw) <= 0.03 and
           math.abs(bw0 - b0.bwOct) <= 0.03 then
          count_offset = pos - 4
          bands_start = pos
          band_count = cnt
          log_scale = log0
          break
        end
      end
    end
  end

  if not count_offset or not bands_start or not band_count then
    return false, string.format(
      "Could not locate ReaEQ band table in vst_chunk (len=%d, expected=%d, hdrCount=%d).",
      #bin, expected_count, primary_count or -1
    )
  end

  local bands_end = bands_start + band_count * 33 - 1
  if bands_end > #bin then
    return false, "ReaEQ vst_chunk band array exceeds decoded buffer size."
  end

  local header_prefix = bin:sub(1, count_offset - 1)
  local footer_suffix = bin:sub(bands_end + 1)

  local new_bin
  if mode == "ADD" then
    local type_int = canonical_type_to_reaeq_int(arg_type_or_idx)
    local clamped_freq = math.max(20.0, math.min(24000.0, tonumber(arg_freq_hz) or 1000.0))
    local new_band = string.pack("<i4i4dddB", type_int, 1, clamped_freq, 1.0, 1.0, log_scale)
    if #new_band ~= 33 then
      return false, "Internal 33-byte ReaEQ band packing error."
    end
    local existing_bands = bin:sub(bands_start, bands_end)
    new_bin = header_prefix .. string.pack("<i4", band_count + 1) .. existing_bands .. new_band .. footer_suffix
  elseif mode == "DELETE" then
    local del_start = bands_start + arg_type_or_idx * 33
    local del_end = del_start + 32
    local before_del = (arg_type_or_idx > 0) and bin:sub(bands_start, del_start - 1) or ""
    local after_del = (arg_type_or_idx < band_count - 1) and bin:sub(del_end + 1, bands_end) or ""
    new_bin = header_prefix .. string.pack("<i4", band_count - 1) .. before_del .. after_del .. footer_suffix
  else
    return false, "Unknown ReaEQ band mutation mode."
  end

  local new_b64 = base64_encode(new_bin)
  reaper.Undo_BeginBlock()
  local set_ok = reaper.TrackFX_SetNamedConfigParm(track, fx_idx, "vst_chunk", new_b64)
  reaper.Undo_EndBlock(mode == "ADD" and "ReaMix: Add ReaEQ Band" or "ReaMix: Delete ReaEQ Band", -1)

  if not set_ok then
    return false, "TrackFX_SetNamedConfigParm('vst_chunk') rejected updated ReaEQ state."
  end

  return true, ""
end

-- ============================================================================
-- Universal Third-Party Parametric EQ Engine (Pro-Q 4/3, Kirchhoff, Nova, F6...)
-- ============================================================================

local function parse_unit_value(fmt, unit_kind)
  if unit_kind == "freq" then
    return parse_formatted_freq_hz(fmt)
  elseif unit_kind == "gain" then
    return parse_formatted_gain_db(fmt)
  else
    return parse_formatted_number(fmt)
  end
end

local function format_param_normalized_safe(track, fx_idx, param_idx, norm_val)
  if not reaper.TrackFX_FormatParamValueNormalized then
    return nil
  end
  local ok, formatted = reaper.TrackFX_FormatParamValueNormalized(track, fx_idx, param_idx, norm_val, "")
  if ok and formatted and formatted ~= "" then
    return formatted
  end
  return nil
end

-- Probe exact min/max physical range of a parameter without mutating live audio
local function probe_param_range(track, fx_idx, param_idx, unit_kind, default_min, default_max)
  if param_idx == nil then return default_min, default_max, false end
  local f0 = format_param_normalized_safe(track, fx_idx, param_idx, 0.0)
  local f1 = format_param_normalized_safe(track, fx_idx, param_idx, 1.0)
  local v0 = parse_unit_value(f0, unit_kind)
  local v1 = parse_unit_value(f1, unit_kind)
  if v0 ~= nil and v1 ~= nil and math.abs(v1 - v0) > 1e-4 then
    local lo = math.min(v0, v1)
    local hi = math.max(v0, v1)
    -- Guard against "-inf" distorting minGainDb display range; clamp display floor cleanly
    if unit_kind == "gain" and lo < -48.0 then lo = -36.0 end
    return lo, hi, true
  end
  return default_min, default_max, false
end

-- Glitch-free 14-iteration binary search solver using TrackFX_FormatParamValueNormalized.
-- Never calls TrackFX_SetParam during search, so live audio never pops or glides through intermediate values.
local function find_norm_for_target_value(track, fx_idx, param_idx, target_num, unit_kind, fallback_min, fallback_max)
  local f0 = format_param_normalized_safe(track, fx_idx, param_idx, 0.0)
  local f1 = format_param_normalized_safe(track, fx_idx, param_idx, 1.0)
  local v0 = parse_unit_value(f0, unit_kind)
  local v1 = parse_unit_value(f1, unit_kind)

  if v0 ~= nil and v1 ~= nil and math.abs(v1 - v0) > 1e-6 then
    local ascending = (v1 > v0)
    local lo_val = ascending and v0 or v1
    local hi_val = ascending and v1 or v0
    local clamped = math.max(lo_val, math.min(hi_val, target_num))

    if math.abs(clamped - v0) <= 1e-5 then return 0.0 end
    if math.abs(clamped - v1) <= 1e-5 then return 1.0 end

    local lo_n, hi_n = 0.0, 1.0
    local best_n = 0.5
    local best_err = math.huge
    local tol = (unit_kind == "freq") and math.max(0.05, math.abs(clamped) * 0.0008)
        or ((unit_kind == "gain") and 0.02 or math.max(0.002, math.abs(clamped) * 0.001))

    for _ = 1, 14 do
      local mid_n = (lo_n + hi_n) * 0.5
      local fm = format_param_normalized_safe(track, fx_idx, param_idx, mid_n)
      local vm = parse_unit_value(fm, unit_kind)
      if vm == nil then break end

      local err = math.abs(vm - clamped)
      if err < best_err then
        best_err = err
        best_n = mid_n
      end
      if err <= tol then
        return mid_n
      end

      if ascending then
        if vm < clamped then lo_n = mid_n else hi_n = mid_n end
      else
        if vm > clamped then lo_n = mid_n else hi_n = mid_n end
      end
    end
    return math.max(0.0, math.min(1.0, best_n))
  end

  -- Fallback if plugin does not implement TrackFX_FormatParamValueNormalized
  if unit_kind == "freq" then
    local mn = math.max(1.0, fallback_min or 20.0)
    local mx = math.max(mn + 1.0, fallback_max or 20000.0)
    local c = math.max(mn, math.min(mx, target_num))
    return math.max(0.0, math.min(1.0, math.log(c / mn) / math.log(mx / mn)))
  elseif unit_kind == "gain" then
    local mn = fallback_min or -24.0
    local mx = fallback_max or 24.0
    local c = math.max(mn, math.min(mx, target_num))
    return math.max(0.0, math.min(1.0, (c - mn) / math.max(1e-6, mx - mn)))
  else
    local mn = math.max(0.025, fallback_min or 0.1)
    local mx = math.max(mn + 0.1, fallback_max or 18.0)
    local c = math.max(mn, math.min(mx, target_num))
    return math.max(0.0, math.min(1.0, math.log(c / mn) / math.log(mx / mn)))
  end
end

-- Sample discrete shape/type values for a band's Shape param via TrackFX_FormatParamValueNormalized
local function discover_shape_options(track, fx_idx, fx_name, shape_param)
  if shape_param == nil then return {} end
  local _, p_name = reaper.TrackFX_GetParamName(track, fx_idx, shape_param, "")
  local norm_p_key = (p_name or ""):gsub("%d+", "#")
  local cache_key = (fx_name or "") .. "|" .. norm_p_key
  if shape_options_cache[cache_key] then
    return shape_options_cache[cache_key]
  end

  local samples = {}
  local steps = 32
  for k = 0, steps do
    local n = k / steps
    local lbl = format_param_normalized_safe(track, fx_idx, shape_param, n)
    if lbl and lbl ~= "" then
      lbl = lbl:gsub("^%s+", ""):gsub("%s+$", "")
      if lbl ~= "" then
        samples[#samples + 1] = { norm = n, label = lbl }
      end
    end
  end

  if #samples == 0 then
    return {}
  end

  -- Collapse contiguous plateaus of identical labels and pick the midpoint norm of each plateau
  local options = {}
  local seen_labels = {}
  local i = 1
  while i <= #samples do
    local cur_label = samples[i].label
    local j = i
    while j + 1 <= #samples and samples[j + 1].label == cur_label do
      j = j + 1
    end
    local mid_norm = (samples[i].norm + samples[j].norm) * 0.5
    local lower_lbl = cur_label:lower()
    if not seen_labels[lower_lbl] then
      seen_labels[lower_lbl] = true
      options[#options + 1] = {
        label = cur_label,
        typeName = canonicalize_eq_shape(cur_label),
        norm = mid_norm
      }
    end
    i = j + 1
  end

  -- Guard against continuous numeric parameters accidentally treated as shapes
  if #options > 16 or #options < 2 then
    return {}
  end

  shape_options_cache[cache_key] = options
  return options
end

local function is_ignored_eq_subparam(rem_lower)
  local ignored = {
    "dynamic", "dyn ", "dyn_", "thresh", "ratio", "attack", "release", "knee",
    "spectral", "solo", "stereo", "placement", "speaker", "sidechain", "external",
    "trigger", "pan", "phase", "invert", "output", "master", "global", "makeup",
    "character", "auto", "listen", "midi", "learn", "range", "channel", "mid/side",
    "m/s", "wet", "dry", "mix", "delay", "drive", "sat", "harm"
  }
  for _, kw in ipairs(ignored) do
    if rem_lower:find(kw, 1, true) then
      return true
    end
  end
  return false
end

local function extract_band_slot_and_remainder(param_name)
  if not param_name or param_name == "" then return nil, nil, nil end
  local trimmed = param_name:gsub("^%s+", ""):gsub("%s+$", "")
  local lower = trimmed:lower()

  -- Pattern 1: "Band 1 Frequency", "Band 01 Gain", "Filter 2 Q", "Eq 3 Freq", "Section 1 Freq"
  local num, rem = lower:match("^[%a]*%s*band%s*(%d+)%s*[%-%:_/]*%s*(.+)$")
  if num and rem then return tonumber(num), rem, nil end

  num, rem = lower:match("^filter%s*(%d+)%s*[%-%:_/]*%s*(.+)$")
  if num and rem then return tonumber(num), rem, nil end

  num, rem = lower:match("^eq%s*(%d+)%s*[%-%:_/]*%s*(.+)$")
  if num and rem then return tonumber(num), rem, nil end

  -- Pattern 2: "B1 Freq", "F1 Gain", "P1 Freq", "Band1 Freq"
  num, rem = lower:match("^[bfp](%d+)%s*[%-%:_/]+%s*(.+)$")
  if num and rem then return tonumber(num), rem, nil end
  num, rem = lower:match("^[bfp](%d+)%s+(.+)$")
  if num and rem then return tonumber(num), rem, nil end

  -- Pattern 3: "1-Freq", "1: Freq", "01 Freq"
  num, rem = lower:match("^(%d+)%s*[%-%:_/]+%s*(.+)$")
  if num and rem then return tonumber(num), rem, nil end

  -- Pattern 4: "Freq 1", "Gain 1", "Q 1", "Shape 1"
  local head, tail_num = lower:match("^([%a%s]+?)%s+(%d+)$")
  if head and tail_num then
    local n_val = tonumber(tail_num)
    if n_val and n_val >= 1 and n_val <= 32 then
      return n_val, head, nil
    end
  end

  -- Pattern 5: Named fixed bands without digits (e.g., "Low Cut Freq", "Low Shelf Gain", "Low Mid Freq", "High Shelf Freq")
  local named_slots = {
    { "high pass", 101, "high_pass" },
    { "high-pass", 101, "high_pass" },
    { "low cut",   101, "high_pass" },
    { "hpf",       101, "high_pass" },
    { "low shelf", 102, "low_shelf" },
    { "low-shelf", 102, "low_shelf" },
    { "low mid",   103, "band" },
    { "low-mid",   103, "band" },
    { "lmf",       103, "band" },
    { "mid",       104, "band" },
    { "high mid",  105, "band" },
    { "high-mid",  105, "band" },
    { "hmf",       105, "band" },
    { "high shelf",106, "high_shelf" },
    { "high-shelf",106, "high_shelf" },
    { "low pass",  107, "low_pass" },
    { "low-pass",  107, "low_pass" },
    { "high cut",  107, "low_pass" },
    { "lpf",       107, "low_pass" },
    { "low ",      102, "low_shelf" },
    { "high ",     106, "high_shelf" }
  }
  for _, entry in ipairs(named_slots) do
    local prefix = entry[1]
    local idx = lower:find(prefix, 1, true)
    if idx == 1 then
      local after = lower:sub(#prefix + 1):gsub("^[%s%-%:_/]+", "")
      if after ~= "" then
        return entry[2], after, entry[3]
      end
    end
  end

  return nil, nil, nil
end

local function is_known_eq_plugin_name(fx_name)
  local lower = tostring(fx_name or ""):lower()
  local kws = {
    "pro-q", "pro q", "kirchhoff", "nova", "waves f6", "f6", "equilibrium",
    "crave", "q10", "q8", "q6", "q4", "q3", "q2", "ssl", "api 550", "api 560",
    "neve", "pultec", "eq", "equalizer", "equaliser", "filter"
  }
  for _, kw in ipairs(kws) do
    if lower:find(kw, 1, true) then
      return true
    end
  end
  return false
end

-- Scan ALL parameters of a non-ReaEQ FX to build its structured band map.
-- Returns nil if the plugin is not a parametric EQ.
local function scan_generic_eq_structure(track, fx_idx, fx_name)
  local num_params = reaper.TrackFX_GetNumParams(track, fx_idx) or 0
  if num_params < 3 then return nil end

  local slots_map = {}
  local slot_order = {}

  for p = 0, num_params - 1 do
    local _, p_name = reaper.TrackFX_GetParamName(track, fx_idx, p, "")
    if p_name and p_name ~= "" then
      local slot_num, rem, implied_type = extract_band_slot_and_remainder(p_name)
      if slot_num and rem and rem ~= "" and slot_num >= 0 and slot_num <= 120 then
        local rem_clean = rem:gsub("^%s+", ""):gsub("%s+$", "")
        if not is_ignored_eq_subparam(rem_clean) then
          local entry = slots_map[slot_num]
          if not entry then
            entry = {
              rawSlot = slot_num,
              impliedType = implied_type,
              enableInvert = false,
              qPriority = 0
            }
            slots_map[slot_num] = entry
            slot_order[#slot_order + 1] = slot_num
          elseif implied_type and not entry.impliedType then
            entry.impliedType = implied_type
          end

          -- Classify parameter role cleanly with priority ordering
          if rem_clean == "used" or rem_clean == "in use" or rem_clean == "band used" then
            if entry.usedParam == nil then entry.usedParam = p end
          elseif rem_clean == "active" or rem_clean == "band active" then
            if entry.activeParam == nil then entry.activeParam = p end
          elseif rem_clean == "enabled" or rem_clean == "enable" or rem_clean == "on" or rem_clean == "on/off"
              or rem_clean == "band on" or rem_clean == "power" or rem_clean == "band enabled" then
            if entry.enableParam == nil then
              entry.enableParam = p
              entry.enableInvert = false
            end
          elseif rem_clean == "bypass" or rem_clean == "bypassed" or rem_clean == "band bypass" then
            if entry.enableParam == nil then
              entry.enableParam = p
              entry.enableInvert = true
            end
          elseif rem_clean == "frequency" or rem_clean == "freq" or rem_clean == "hz"
              or rem_clean == "center freq" or rem_clean == "cutoff" or rem_clean == "fc"
              or rem_clean:find("freq", 1, true) then
            if entry.freqParam == nil or rem_clean == "frequency" or rem_clean == "freq" then
              entry.freqParam = p
            end
          elseif rem_clean == "gain" or rem_clean == "level" or rem_clean == "db"
              or rem_clean == "band gain" or rem_clean == "boost" then
            if entry.gainParam == nil or rem_clean == "gain" then
              entry.gainParam = p
            end
          elseif rem_clean == "q" or rem_clean == "q factor" or rem_clean == "q-factor"
              or rem_clean == "bw" or rem_clean == "bandwidth" or rem_clean == "width"
              or rem_clean == "resonance" then
            if entry.qPriority < 2 then
              entry.qParam = p
              entry.qPriority = 2
            end
          elseif rem_clean == "slope" then
            if entry.qPriority < 1 then
              entry.qParam = p
              entry.qPriority = 1
            end
          elseif rem_clean == "shape" or rem_clean == "type" or rem_clean == "filter type"
              or rem_clean == "filter shape" or rem_clean == "filter" or rem_clean == "curve"
              or rem_clean == "mode" then
            if entry.shapeParam == nil or rem_clean == "shape" or rem_clean == "type" then
              entry.shapeParam = p
            end
          end
        end
      end
    end
  end

  table.sort(slot_order)

  local all_slots = {}
  local has_used_param = false
  for _, raw_s in ipairs(slot_order) do
    local s = slots_map[raw_s]
    if s.freqParam ~= nil then
      if s.activeParam ~= nil then
        if s.enableParam == nil then
          s.enableParam = s.activeParam
          s.enableInvert = false
        elseif s.usedParam == nil then
          s.usedParam = s.activeParam
        end
      end
      if s.usedParam ~= nil then has_used_param = true end
      all_slots[#all_slots + 1] = s
    end
  end

  -- Normalize slot numbers: keep true 1-based band numbers for numbered bands; normalize 100+ named bands to 1..N
  for idx, s in ipairs(all_slots) do
    if s.rawSlot >= 100 or s.rawSlot == 0 then
      s.slot = idx
    else
      s.slot = s.rawSlot
    end
  end

  local known_eq = is_known_eq_plugin_name(fx_name)
  if #all_slots < 2 and not (known_eq and #all_slots >= 1) then
    return nil
  end

  local is_pro_q = tostring(fx_name or ""):lower():find("pro%-q") ~= nil
      or tostring(fx_name or ""):lower():find("pro q", 1, true) ~= nil
  local def_min_f = is_pro_q and 10.0 or 20.0
  local def_max_f = is_pro_q and 30000.0 or 20000.0
  local def_min_g = is_pro_q and -30.0 or -24.0
  local def_max_g = is_pro_q and 30.0 or 24.0

  local first_slot = all_slots[1]
  local min_freq, max_freq = probe_param_range(track, fx_idx, first_slot.freqParam, "freq", def_min_f, def_max_f)
  local first_gain_slot = nil
  local first_q_slot = nil
  for _, s in ipairs(all_slots) do
    if not first_gain_slot and s.gainParam ~= nil then first_gain_slot = s end
    if not first_q_slot and s.qParam ~= nil then first_q_slot = s end
  end
  local min_gain, max_gain = probe_param_range(
    track, fx_idx, first_gain_slot and first_gain_slot.gainParam or nil, "gain", def_min_g, def_max_g
  )

  -- Detect qMode ("oct" vs "q") from formatted Q/BW value
  local q_mode = "q"
  if first_q_slot and first_q_slot.qParam ~= nil then
    local _, q_fmt_cur = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, first_q_slot.qParam, "")
    local q_fmt_mid = format_param_normalized_safe(track, fx_idx, first_q_slot.qParam, 0.5) or ""
    local combined_q = (tostring(q_fmt_cur or "") .. " " .. tostring(q_fmt_mid)):lower()
    if combined_q:find("oct", 1, true) then
      q_mode = "oct"
    end
  end

  return {
    slots = all_slots,
    hasUsedParam = has_used_param,
    qMode = q_mode,
    minFreqHz = min_freq,
    maxFreqHz = max_freq,
    minGainDb = min_gain,
    maxGainDb = max_gain,
    maxBands = #all_slots
  }
end

local function inspect_generic_eq(track, fx_idx, fx_name)
  local struct = scan_generic_eq_structure(track, fx_idx, fx_name)
  if not struct then return nil end

  local active_bands = {}
  local has_any_enable = false
  local disabled_count = 0

  for _, s in ipairs(struct.slots) do
    local is_used = true
    if s.usedParam ~= nil then
      local u_val = reaper.TrackFX_GetParamNormalized(track, fx_idx, s.usedParam) or 0.0
      is_used = (u_val >= 0.5)
    end

    local is_enabled = true
    if s.enableParam ~= nil then
      has_any_enable = true
      local e_val = reaper.TrackFX_GetParamNormalized(track, fx_idx, s.enableParam) or 1.0
      if s.enableInvert then
        is_enabled = (e_val < 0.5)
      else
        is_enabled = (e_val >= 0.5)
      end
      if not is_enabled then disabled_count = disabled_count + 1 end
    end

    if is_used then
      local _, freq_fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, s.freqParam, "")
      local freq_norm = reaper.TrackFX_GetParamNormalized(track, fx_idx, s.freqParam) or 0.5
      local freq_hz = parse_formatted_freq_hz(freq_fmt)
      if not freq_hz then
        freq_hz = struct.minFreqHz * ((struct.maxFreqHz / math.max(1.0, struct.minFreqHz)) ^ freq_norm)
      end

      local gain_db = 0.0
      local gain_norm = 0.5
      local gain_fmt = "0.0 dB"
      if s.gainParam ~= nil then
        local _, gf = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, s.gainParam, "")
        gain_fmt = gf or ""
        gain_norm = reaper.TrackFX_GetParamNormalized(track, fx_idx, s.gainParam) or 0.5
        gain_db = parse_formatted_gain_db(gain_fmt)
            or (struct.minGainDb + gain_norm * (struct.maxGainDb - struct.minGainDb))
      end

      local q_val = 1.0
      local q_norm = 0.5
      local q_fmt = struct.qMode == "oct" and "1.00 oct" or "1.00"
      if s.qParam ~= nil then
        local _, qf = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, s.qParam, "")
        q_fmt = qf or ""
        q_norm = reaper.TrackFX_GetParamNormalized(track, fx_idx, s.qParam) or 0.5
        q_val = parse_formatted_number(q_fmt) or (0.1 * (180.0 ^ q_norm))
        if q_val < 0.025 then q_val = 0.025 end
      end

      local raw_type_label = ""
      local type_name = s.impliedType or "band"
      local shape_opts = {}
      if s.shapeParam ~= nil then
        local _, sf = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, s.shapeParam, "")
        raw_type_label = (sf or ""):gsub("^%s+", ""):gsub("%s+$", "")
        if raw_type_label ~= "" then
          type_name = canonicalize_eq_shape(raw_type_label)
        end
        shape_opts = discover_shape_options(track, fx_idx, fx_name, s.shapeParam)
      end

      local b_idx = #active_bands
      active_bands[b_idx + 1] = {
        idx = b_idx,
        slot = s.slot,
        enabled = is_enabled,
        typeName = type_name,
        rawTypeLabel = raw_type_label,
        shapeOptions = shape_opts,
        freqHz = freq_hz,
        gainDb = gain_db,
        qOrBw = q_val,
        freqNorm = freq_norm,
        gainNorm = gain_norm,
        qNorm = q_norm,
        freqParam = s.freqParam,
        gainParam = s.gainParam,
        qParam = s.qParam,
        enableParam = s.enableParam,
        enableInvert = s.enableInvert,
        usedParam = s.usedParam,
        shapeParam = s.shapeParam,
        freqFmt = freq_fmt or "",
        gainFmt = gain_fmt or "",
        qFmt = q_fmt or ""
      }
    end
  end

  local can_add = false
  local can_delete = false
  if struct.hasUsedParam then
    can_add = (#active_bands < struct.maxBands)
    can_delete = (#active_bands > 0)
  elseif has_any_enable then
    can_add = (disabled_count > 0)
    can_delete = false
  end

  return {
    engine = "generic_eq",
    qMode = struct.qMode,
    minFreqHz = struct.minFreqHz,
    maxFreqHz = struct.maxFreqHz,
    minGainDb = struct.minGainDb,
    maxGainDb = struct.maxGainDb,
    canAddBand = can_add,
    canDeleteBand = can_delete,
    maxBands = struct.maxBands,
    bands = active_bands,
    struct = struct
  }
end

local function find_generic_slot(struct, slot_idx)
  if not struct or not struct.slots then return nil end
  for _, s in ipairs(struct.slots) do
    if s.slot == slot_idx then return s end
  end
  return nil
end

local function publish_generic_eq_band_ack(track, track_idx, fx_idx, s, struct, seq, reported_user_idx)
  local _, f_fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, s.freqParam, "")
  local act_hz = parse_formatted_freq_hz(f_fmt) or 1000.0

  local act_db = 0.0
  local g_fmt = "0.0 dB"
  if s.gainParam ~= nil then
    local _, gf = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, s.gainParam, "")
    g_fmt = gf or ""
    act_db = parse_formatted_gain_db(g_fmt) or 0.0
  end

  local act_q = 1.0
  local q_fmt = struct.qMode == "oct" and "1.00 oct" or "1.00"
  if s.qParam ~= nil then
    local _, qf = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, s.qParam, "")
    q_fmt = qf or ""
    act_q = parse_formatted_number(q_fmt) or 1.0
  end

  local raw_lbl = ""
  local t_name = s.impliedType or "band"
  if s.shapeParam ~= nil then
    local _, sf = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, s.shapeParam, "")
    raw_lbl = (sf or ""):gsub("^%s+", ""):gsub("%s+$", "")
    if raw_lbl ~= "" then
      t_name = canonicalize_eq_shape(raw_lbl)
    end
  end

  local is_en = true
  if s.enableParam ~= nil then
    local ev = reaper.TrackFX_GetParamNormalized(track, fx_idx, s.enableParam) or 1.0
    is_en = s.enableInvert and (ev < 0.5) or (ev >= 0.5)
  end

  local ack = string.format(
    "{\"ts\":%d,\"seq\":%s,\"ti\":%d,\"fi\":%d,\"bi\":%d,\"slot\":%d,\"freqHz\":%.3f,\"gainDb\":%.3f,\"bwOct\":%.3f,\"qOrBw\":%.3f,\"typeName\":%s,\"rawTypeLabel\":%s,\"enabled\":%s,\"ff\":%s,\"gf\":%s,\"bf\":%s,\"qf\":%s}",
    now_ms(),
    json_str(seq or ""),
    track_idx,
    reported_user_idx or fx_idx,
    s.slot - 1,
    s.slot,
    act_hz,
    act_db,
    act_q,
    act_q,
    json_str(t_name),
    json_str(raw_lbl),
    is_en and "true" or "false",
    json_str(f_fmt or ""),
    json_str(g_fmt or ""),
    json_str(q_fmt or ""),
    json_str(q_fmt or "")
  )
  reaper.SetExtState(SECTION, FX_PARAM_ACK_KEY, ack, false)
end

local function serialize_shape_options(opts)
  if not opts or #opts == 0 then return "[]" end
  local arr = {}
  for _, o in ipairs(opts) do
    arr[#arr + 1] = string.format(
      "{\"label\":%s,\"typeName\":%s,\"norm\":%.6f}",
      json_str(o.label),
      json_str(o.typeName),
      o.norm
    )
  end
  return "[" .. table.concat(arr, ",") .. "]"
end

local function serialize_eq_info_json(eq_obj)
  if not eq_obj then return "null" end
  local b_arr = {}
  for _, b in ipairs(eq_obj.bands) do
    b_arr[#b_arr + 1] = string.format(
      "{\"idx\":%d,\"slot\":%d,\"enabled\":%s,\"typeName\":%s,\"rawTypeLabel\":%s,\"shapeOptions\":%s,\"freqHz\":%.3f,\"gainDb\":%.3f,\"qOrBw\":%.3f,\"freqParam\":%d,\"gainParam\":%s,\"qParam\":%s,\"enableParam\":%s,\"usedParam\":%s,\"shapeParam\":%s,\"freqNorm\":%.6f,\"gainNorm\":%.6f,\"qNorm\":%.6f,\"freqFmt\":%s,\"gainFmt\":%s,\"qFmt\":%s}",
      b.idx,
      b.slot,
      b.enabled and "true" or "false",
      json_str(b.typeName),
      json_str(b.rawTypeLabel or ""),
      serialize_shape_options(b.shapeOptions),
      b.freqHz,
      b.gainDb,
      b.qOrBw,
      b.freqParam,
      b.gainParam ~= nil and tostring(b.gainParam) or "null",
      b.qParam ~= nil and tostring(b.qParam) or "null",
      b.enableParam ~= nil and tostring(b.enableParam) or "null",
      b.usedParam ~= nil and tostring(b.usedParam) or "null",
      b.shapeParam ~= nil and tostring(b.shapeParam) or "null",
      b.freqNorm or 0.5,
      b.gainNorm or 0.5,
      b.qNorm or 0.5,
      json_str(b.freqFmt or ""),
      json_str(b.gainFmt or ""),
      json_str(b.qFmt or "")
    )
  end
  return string.format(
    "{\"engine\":%s,\"qMode\":%s,\"minFreqHz\":%.2f,\"maxFreqHz\":%.2f,\"minGainDb\":%.2f,\"maxGainDb\":%.2f,\"canAddBand\":%s,\"canDeleteBand\":%s,\"maxBands\":%d,\"bands\":[%s]}",
    json_str(eq_obj.engine),
    json_str(eq_obj.qMode),
    eq_obj.minFreqHz,
    eq_obj.maxFreqHz,
    eq_obj.minGainDb,
    eq_obj.maxGainDb,
    eq_obj.canAddBand and "true" or "false",
    eq_obj.canDeleteBand and "true" or "false",
    eq_obj.maxBands,
    table.concat(b_arr, ",")
  )
end

-- ============================================================================
-- Automatic Installed Plugin Scanner (REAPER v7 EnumInstalledFX + v6 .ini)
-- ============================================================================

local PLUGIN_FILE_EXTENSIONS = {
  ".jsfx-inc", ".component", ".vst3", ".clap", ".jsfx", ".dll", ".lv2", ".vst", ".so", ".au"
}

local function looks_like_disk_path(s)
  if not s or s == "" then return false end
  if s:find("\\", 1, true) then return true end
  if s:match("^[A-Za-z]:") then return true end
  if s:sub(1, 1) == "/" then return true end
  local sl = s:lower()
  for _, ext in ipairs(PLUGIN_FILE_EXTENSIONS) do
    if sl:sub(-#ext) == ext then return true end
  end
  return false
end

local function is_non_vendor_tag(tag_lower)
  if tag_lower == "x86" or tag_lower == "x64" or tag_lower == "64-bit" or tag_lower == "32-bit"
      or tag_lower == "64bit" or tag_lower == "32bit" or tag_lower == "mono" or tag_lower == "stereo"
      or tag_lower == "sc" or tag_lower == "sidechain" then
    return true
  end
  if tag_lower:match("^%d+%s*out$") then return true end
  if tag_lower:match("^%d+%s*in,%s*%d+%s*out$") then return true end
  if tag_lower:match("^%d+%s*ch$") or tag_lower:match("^%d+%-%>%d+") then return true end
  return false
end

local function strip_plugin_extension(str)
  local s = str
  local changed = true
  while changed do
    changed = false
    local sl = s:lower()
    for _, ext in ipairs(PLUGIN_FILE_EXTENSIONS) do
      if #sl > #ext and sl:sub(-#ext) == ext then
        s = s:sub(1, #s - #ext)
        changed = true
        break
      end
    end
  end
  return s:gsub("^%s+", ""):gsub("%s+$", "")
end

local function strip_directory_paths(str)
  local s = str
  -- 1. Strip Windows backslash paths (take final segment after last '\')
  local last_bs = s:match("^.*()\\")
  if last_bs then
    s = s:sub(last_bs + 1)
  end
  -- 2. Strip POSIX / JSFX folder paths (any '/' NOT surrounded by spaces; preserves "EQ / Filter")
  local last_dir_slash = nil
  local len = #s
  for i = 1, len do
    if s:sub(i, i) == "/" then
      local prev_ch = (i > 1) and s:sub(i - 1, i - 1) or ""
      local next_ch = (i < len) and s:sub(i + 1, i + 1) or ""
      if not (prev_ch == " " and next_ch == " ") then
        last_dir_slash = i
      end
    end
  end
  if last_dir_slash then
    local after = s:sub(last_dir_slash + 1)
    if after ~= "" then
      s = after
    end
  end
  return s:gsub("^%s+", ""):gsub("%s+$", "")
end

local function detect_format_from_string(s)
  local sl = tostring(s or ""):lower()
  if sl:find("^vst3i?:") or sl:find("%.vst3") then return "VST3" end
  if sl:find("^clapi?:") or sl:find("%.clap") then return "CLAP" end
  if sl:find("^js:") or sl:find("%.jsfx") then return "JS" end
  if sl:find("^aui?:") or sl:find("%.component") or sl:find("%.au$") then return "AU" end
  if sl:find("^lv2i?:") or sl:find("%.lv2") then return "LV2" end
  if sl:find("^dxi?:") then return "DX" end
  if sl:find("^vsti?:") or sl:find("%.dll") or sl:find("%.vst$") then return "VST" end
  return nil
end

local function clean_plugin_display_name(raw_name, fallback_ident)
  local source = tostring(raw_name or ""):gsub("^%s+", ""):gsub("%s+$", "")
  if source == "" then
    source = tostring(fallback_ident or ""):gsub("^%s+", ""):gsub("%s+$", "")
  end
  if source == "" then return nil, "", "VST" end

  -- 1. Detect & strip leading format prefix into fmt_tag
  local fmt_tag = nil
  local rest = source
  local prefix, after = source:match("^([%w]+):%s*(.+)$")
  if prefix and after then
    local pu = prefix:upper()
    if pu == "VST3" or pu == "VST3I" then
      fmt_tag = "VST3"
      rest = after
    elseif pu == "VST" or pu == "VSTI" then
      fmt_tag = "VST"
      rest = after
    elseif pu == "CLAP" or pu == "CLAPI" then
      fmt_tag = "CLAP"
      rest = after
    elseif pu == "JS" then
      fmt_tag = "JS"
      rest = after
    elseif pu == "AU" or pu == "AUI" then
      fmt_tag = "AU"
      rest = after
    elseif pu == "LV2" or pu == "LV2I" then
      fmt_tag = "LV2"
      rest = after
    elseif pu == "DX" or pu == "DXI" then
      fmt_tag = "DX"
      rest = after
    end
  end
  if not fmt_tag then
    fmt_tag = detect_format_from_string(source) or detect_format_from_string(fallback_ident) or "VST"
  end

  -- 2. Strip Windows & POSIX directory paths (preserving spaced " / ")
  rest = strip_directory_paths(rest)

  -- 3. Strip trailing file extensions
  rest = strip_plugin_extension(rest)

  -- 4. Extract vendor in trailing parentheses, ignoring non-vendor tags
  local display_name = rest
  local vendor = ""
  local working = rest
  while true do
    local base_part, paren_part = working:match("^(.-)%s*%(([^%(%)]+)%)%s*$")
    if base_part and base_part ~= "" and paren_part and paren_part ~= "" then
      local pl = paren_part:gsub("^%s+", ""):gsub("%s+$", ""):lower()
      if is_non_vendor_tag(pl) then
        working = base_part:gsub("%s+$", "")
      else
        if vendor == "" then
          vendor = paren_part:gsub("^%s+", ""):gsub("%s+$", "")
          working = base_part:gsub("%s+$", "")
        end
        break
      end
    else
      break
    end
  end

  -- Re-strip any extension uncovered after removing trailing tags/vendor
  display_name = strip_plugin_extension(working)
  if display_name == "" then
    display_name = strip_plugin_extension(strip_directory_paths(rest))
  end
  if display_name == "" then return nil, "", fmt_tag end
  if vendor == "" and fmt_tag == "JS" then vendor = "JSFX" end

  return display_name, vendor, fmt_tag
end

local function parse_installed_fx_meta(disp_name, raw_ident)
  local dn = tostring(disp_name or ""):gsub("^%s+", ""):gsub("%s+$", "")
  local id_raw = tostring(raw_ident or ""):gsub("^%s+", ""):gsub("%s+$", "")
  if dn == "" and id_raw == "" then return nil end

  -- Auto-heal if caller/REAPER returned path in first slot and display name in second slot
  if looks_like_disk_path(dn) and id_raw ~= "" and not looks_like_disk_path(id_raw) then
    dn, id_raw = id_raw, dn
  end

  local clean_name, vendor, fmt_tag = clean_plugin_display_name(dn, id_raw)
  if not clean_name or clean_name == "" then return nil end

  -- Store exact REAPER-loadable identifier in id (prefer ident) and keep full dispName as alt fallback
  local load_id = (id_raw ~= "") and id_raw or dn
  local alt_id = (dn ~= "" and dn ~= load_id) and dn or nil
  if fmt_tag == "JS" and not load_id:lower():find("^js:") then
    if id_raw ~= "" then
      load_id = "JS:" .. id_raw
    elseif dn ~= "" then
      load_id = "JS:" .. dn
    end
  end

  return {
    id = load_id,
    alt = alt_id,
    n = clean_name,
    v = vendor,
    t = fmt_tag,
    nl = clean_name:lower(),
    vl = vendor:lower()
  }
end

local function scan_ini_fallback_catalog()
  local res_path = reaper.GetResourcePath() or ""
  local sep = package.config:sub(1, 1)
  local entries = {}

  local function read_lines(path)
    local f = io.open(path, "r")
    if not f then return nil end
    local lines = {}
    for line in f:lines() do
      lines[#lines + 1] = line
    end
    f:close()
    return lines
  end

  -- VST / VST3 ini files
  for _, fname in ipairs({ "reaper-vstplugins64.ini", "reaper-vstplugins.ini", "reaper-vstplugins_arm64.ini" }) do
    local lines = read_lines(res_path .. sep .. fname)
    if lines then
      for _, line in ipairs(lines) do
        local key, val = line:match("^([^=%[%]]+)=(.+)$")
        if key and val then
          local c1, c2 = val:find(",", 1, true)
          if c2 then
            local _, c3 = val:find(",", c2 + 1, true)
            if c3 then
              local raw_plug = val:sub(c3 + 1):gsub("!!!.*$", ""):gsub("^%s+", ""):gsub("%s+$", "")
              if raw_plug ~= "" then
                local is_vst3 = key:lower():find("%.vst3") ~= nil
                local prefix = is_vst3 and "VST3: " or "VST: "
                local meta = parse_installed_fx_meta(prefix .. raw_plug, prefix .. raw_plug)
                if meta then entries[#entries + 1] = meta end
              end
            end
          end
        end
      end
    end
  end

  -- CLAP ini files
  for _, fname in ipairs({ "reaper-clap-win64.ini", "reaper-clap-arm64.ini", "reaper-clap-linux64.ini" }) do
    local lines = read_lines(res_path .. sep .. fname)
    if lines then
      for _, line in ipairs(lines) do
        local plug_name = line:match("^[^=]+=[^,]*,[^,]*,(.+)$")
        if plug_name and plug_name ~= "" then
          local meta = parse_installed_fx_meta("CLAP: " .. plug_name, "CLAP: " .. plug_name)
          if meta then entries[#entries + 1] = meta end
        end
      end
    end
  end

  -- JSFX ini
  local js_lines = read_lines(res_path .. sep .. "reaper-jsfx.ini")
  if js_lines then
    for _, line in ipairs(js_lines) do
      local ident, name = line:match("^NAME%s+\"([^\"]+)\"%s+\"([^\"]+)\"")
      if ident and name then
        local pref = name:lower():find("^js:") and name or ("JS: " .. name)
        local meta = parse_installed_fx_meta(pref, ident)
        if meta then entries[#entries + 1] = meta end
      end
    end
  end

  return entries
end

local function build_installed_fx_catalog(force_refresh)
  if installed_fx_cache ~= nil and not force_refresh then
    return installed_fx_cache, installed_fx_formats
  end

  local raw_items = {}
  if reaper.EnumInstalledFX then
    local idx = 0
    while idx < 25000 do
      -- REAPER API: boolean retval, string name, string ident = reaper.EnumInstalledFX(integer index)
      local ok, disp_name, ident = reaper.EnumInstalledFX(idx)
      if not ok then break end
      local meta = parse_installed_fx_meta(disp_name, ident)
      if meta then
        raw_items[#raw_items + 1] = meta
      end
      idx = idx + 1
    end
  else
    raw_items = scan_ini_fallback_catalog()
  end

  -- Deduplicate and collect available format tags
  local dedup = {}
  local by_id = {}
  local seen = {}
  local fmt_set = {}
  for _, item in ipairs(raw_items) do
    local key = item.t .. "|" .. item.nl .. "|" .. item.vl
    if not seen[key] then
      seen[key] = true
      dedup[#dedup + 1] = item
      by_id[item.id] = item
      fmt_set[item.t] = true
    end
  end

  table.sort(dedup, function(a, b)
    if a.nl == b.nl then
      return a.t < b.t
    end
    return a.nl < b.nl
  end)

  local preferred_order = { "VST3", "VST", "CLAP", "JS", "AU", "LV2", "DX" }
  local fmts = {}
  for _, f in ipairs(preferred_order) do
    if fmt_set[f] then fmts[#fmts + 1] = f end
  end

  installed_fx_cache = dedup
  installed_fx_formats = fmts
  installed_fx_by_id = by_id
  return installed_fx_cache, installed_fx_formats
end

local function publish_installed_fx(query, fmt_filter, page, page_size, force_refresh, seq)
  local catalog, formats = build_installed_fx_catalog(force_refresh)
  local q_lower = tostring(query or ""):gsub("^%s+", ""):gsub("%s+$", ""):lower()
  local fmt_upper = tostring(fmt_filter or "ALL"):gsub("^%s+", ""):gsub("%s+$", ""):upper()
  if fmt_upper == "" then fmt_upper = "ALL" end

  page = math.max(0, math.floor(page or 0))
  page_size = math.max(1, math.min(100, math.floor(page_size or 40)))

  local filtered = {}
  for _, item in ipairs(catalog) do
    local fmt_ok = (fmt_upper == "ALL") or (item.t == fmt_upper)
    if fmt_ok then
      -- Filter strictly against clean display name and vendor (never hidden file paths)
      if q_lower == "" or item.nl:find(q_lower, 1, true) or item.vl:find(q_lower, 1, true) then
        filtered[#filtered + 1] = item
      end
    end
  end

  local total = #filtered
  local start_i = page * page_size + 1
  local end_i = math.min(total, start_i + page_size - 1)
  local has_more = (end_i < total)

  local items_json = {}
  if start_i <= total then
    for i = start_i, end_i do
      local it = filtered[i]
      items_json[#items_json + 1] = string.format(
        "{\"id\":%s,\"n\":%s,\"v\":%s,\"t\":%s}",
        json_str(it.id),
        json_str(it.n),
        json_str(it.v),
        json_str(it.t)
      )
    end
  end

  local fmts_json = {}
  for _, f in ipairs(formats) do
    fmts_json[#fmts_json + 1] = json_str(f)
  end

  local payload = string.format(
    "{\"seq\":%s,\"ts\":%d,\"total\":%d,\"catalogTotal\":%d,\"page\":%d,\"hasMore\":%s,\"formats\":[%s],\"items\":[%s]}",
    json_str(seq or ""),
    now_ms(),
    total,
    #catalog,
    page,
    has_more and "true" or "false",
    table.concat(fmts_json, ","),
    table.concat(items_json, ",")
  )
  reaper.SetExtState(SECTION, INSTALLED_FX_KEY, payload, false)
end

-- ============================================================================
-- Zero-Setup Universal RTA Audio Tap (ReaMix_RTA.jsfx + gmem) & Dynamics Engine
-- ============================================================================

local RTA_JSFX_VERSION_MARKER = "// ReaMix_RTA v2.10"
local EMBEDDED_RTA_JSFX = [=[desc:ReaMix RTA (Zero-Latency Tap)
// ReaMix_RTA v2.10 — Transparent pass-through 4096-pt complex FFT 64-band log RTA + envelope tap via gmem
// Auto-deployed & auto-upgraded by ReaMix_Bridge.lua v2.10 into Effects/ReaMix/ReaMix_RTA.jsfx

options:gmem=ReaMixRTA
options:no_meter

@init
FFT_SIZE = 4096;
HALF_FFT = 2048;
FFT_MASK = 4095;
BINS = 64;
HOP = 1024;

buf_ring   = 0;
buf_win    = 4096;
buf_fft    = 8192;
buf_mag    = 16384;
buf_smooth = 18432;
buf_fc     = 18560;
buf_flo    = 18624;
buf_fhi    = 18688;

rpos = 0;
hop_cnt = 0;
hb = 0;
pk_lin = 0.0;
rms_acc = 0.0;
rms_cnt = 0;

fft_scale = 1.0 / 1024.0;

i = 0;
loop(FFT_SIZE,
  buf_ring[i] = 0.0;
  buf_win[i] = 0.5 * (1.0 - cos(2.0 * $pi * i / (FFT_SIZE - 1)));
  i += 1;
);

f_min = 20.0;
f_max = 20000.0;
f_ratio = f_max / f_min;

b = 0;
loop(BINS,
  buf_fc[b]  = f_min * pow(f_ratio, b / 63.0);
  buf_flo[b] = f_min * pow(f_ratio, max(0.0, (b - 0.5) / 63.0));
  buf_fhi[b] = f_min * pow(f_ratio, min(1.0, (b + 0.5) / 63.0));
  buf_smooth[b] = -96.0;
  gmem[10 + b] = -96.0;
  b += 1;
);

gmem[0] = 210;
gmem[1] = -96.0;
gmem[2] = -96.0;
gmem[4] = max(srate, 8000);

@sample
mono = (spl0 + spl1) * 0.5;
ap = max(abs(spl0), abs(spl1));
ap > pk_lin ? pk_lin = ap;
rms_acc += mono * mono;
rms_cnt += 1;

buf_ring[rpos] = mono;
rpos = (rpos + 1) & FFT_MASK;
hop_cnt += 1;

hop_cnt >= HOP ? (
  hop_cnt = 0;

  idx = rpos;
  i = 0;
  loop(FFT_SIZE,
    buf_fft[i + i] = buf_ring[idx] * buf_win[i];
    buf_fft[i + i + 1] = 0.0;
    idx = (idx + 1) & FFT_MASK;
    i += 1;
  );

  fft(buf_fft, FFT_SIZE);
  fft_permute(buf_fft, FFT_SIZE);

  buf_mag[0] = 0.0;
  k = 1;
  loop(HALF_FFT - 1,
    re = buf_fft[k + k];
    im = buf_fft[k + k + 1];
    buf_mag[k] = sqrt(re * re + im * im) * fft_scale;
    k += 1;
  );

  sr_safe = max(srate, 8000);
  hz_to_bin = FFT_SIZE / sr_safe;

  b = 0;
  loop(BINS,
    k_lo_f = buf_flo[b] * hz_to_bin;
    k_hi_f = buf_fhi[b] * hz_to_bin;
    k_lo_i = max(1, floor(k_lo_f));
    k_hi_i = min(HALF_FFT - 1, ceil(k_hi_f));

    floor(k_hi_f) > ceil(k_lo_f) ? (
      band_mag = 0.0;
      k = k_lo_i;
      loop(k_hi_i - k_lo_i + 1,
        m = buf_mag[k];
        m > band_mag ? band_mag = m;
        k += 1;
      );
    ) : (
      k_c_f = max(1.0, min(HALF_FFT - 1.0001, buf_fc[b] * hz_to_bin));
      k0 = floor(k_c_f);
      k1 = min(HALF_FFT - 1, k0 + 1);
      frac = k_c_f - k0;
      band_mag = buf_mag[k0] * (1.0 - frac) + buf_mag[k1] * frac;
    );

    db = band_mag > 0.00001 ? (20.0 * log10(band_mag)) : -100.0;
    db = max(-96.0, min(6.0, db));

    prev = buf_smooth[b];
    db > prev ? (
      prev = prev + (db - prev) * 0.75;
    ) : (
      prev = prev + (db - prev) * 0.18;
    );
    buf_smooth[b] = prev;
    gmem[10 + b] = prev;
    b += 1;
  );

  pk_db = pk_lin > 0.00001 ? (20.0 * log10(pk_lin)) : -100.0;
  rms_lin = rms_cnt > 0 ? sqrt(rms_acc / rms_cnt) : 0.0;
  rms_db = rms_lin > 0.00001 ? (20.0 * log10(rms_lin)) : -100.0;

  gmem[0] = 210;
  gmem[1] = max(-96.0, min(6.0, pk_db));
  gmem[2] = max(-96.0, min(6.0, rms_db));
  hb += 1;
  gmem[3] = hb;
  gmem[4] = sr_safe;

  pk_lin *= 0.45;
  rms_acc = 0.0;
  rms_cnt = 0;
);
]=]

local function is_rta_fx_name(fx_name)
  if not fx_name or fx_name == "" then return false end
  local low = tostring(fx_name):lower()
  return low:find("reamix_rta", 1, true) ~= nil or low:find("reamix rta", 1, true) ~= nil
end

local function ensure_rta_jsfx_installed()
  local res_path = reaper.GetResourcePath() or ""
  if res_path == "" then return false, "REAPER resource path unavailable", false end
  local sep = package.config:sub(1, 1)
  local dir_path = res_path .. sep .. "Effects" .. sep .. "ReaMix"
  local file_path = dir_path .. sep .. "ReaMix_RTA.jsfx"

  local rf = io.open(file_path, "r")
  if rf then
    local existing = rf:read("*a") or ""
    rf:close()
    if existing:find(RTA_JSFX_VERSION_MARKER, 1, true) then
      return true, file_path, false
    end
  end

  if reaper.RecursiveCreateDirectory then
    reaper.RecursiveCreateDirectory(dir_path, 0)
  end
  local wf, err = io.open(file_path, "w")
  if not wf then
    return false, "Failed to write ReaMix_RTA.jsfx: " .. tostring(err), false
  end
  wf:write(EMBEDDED_RTA_JSFX)
  wf:close()
  return true, file_path, true
end

local function find_track_by_guid(target_guid)
  if not target_guid or target_guid == "" then return nil, nil end
  local master = reaper.GetMasterTrack(0)
  if master and reaper.GetTrackGUID and reaper.GetTrackGUID(master) == target_guid then
    return master, 0
  end
  local count = reaper.CountTracks(0) or 0
  for i = 0, count - 1 do
    local tr = reaper.GetTrack(0, i)
    if tr and reaper.GetTrackGUID and reaper.GetTrackGUID(tr) == target_guid then
      return tr, i + 1
    end
  end
  return nil, nil
end

local function find_fx_index_by_guid(track, fx_guid)
  if not track or not fx_guid or fx_guid == "" or not reaper.TrackFX_GetFXGUID then return nil end
  local count = reaper.TrackFX_GetCount(track) or 0
  for i = 0, count - 1 do
    if reaper.TrackFX_GetFXGUID(track, i) == fx_guid then
      return i
    end
  end
  return nil
end

local function is_rta_fx(track, phys_idx)
  if not track or phys_idx == nil or phys_idx < 0 then return false end
  local count = reaper.TrackFX_GetCount(track) or 0
  if phys_idx >= count then return false end
  if rta_state.fx_guid and rta_state.fx_guid ~= "" and reaper.TrackFX_GetFXGUID then
    if reaper.TrackFX_GetFXGUID(track, phys_idx) == rta_state.fx_guid then
      return true
    end
  end
  local _, fx_name = reaper.TrackFX_GetFXName(track, phys_idx, "")
  return is_rta_fx_name(fx_name)
end

local function find_rta_fx_index(track)
  if not track then return nil end
  if rta_state.fx_guid then
    local by_guid = find_fx_index_by_guid(track, rta_state.fx_guid)
    if by_guid ~= nil then return by_guid end
  end
  local count = reaper.TrackFX_GetCount(track) or 0
  for i = 0, count - 1 do
    if is_rta_fx(track, i) then
      return i
    end
  end
  return nil
end

local function get_user_fx_index_for_physical(track, phys_idx)
  if not track or phys_idx == nil or phys_idx < 0 then return nil end
  local count = reaper.TrackFX_GetCount(track) or 0
  if phys_idx >= count then return nil end
  local visible = 0
  for i = 0, count - 1 do
    if not is_rta_fx(track, i) then
      if i == phys_idx then
        return visible
      end
      visible = visible + 1
    end
  end
  return nil
end

local function resolve_physical_fx_index(track, user_fx_idx, optional_guid)
  if not track then return nil end
  local count = reaper.TrackFX_GetCount(track) or 0
  if count <= 0 then return nil end

  if optional_guid and optional_guid ~= "" and optional_guid ~= "-" and reaper.TrackFX_GetFXGUID then
    for i = 0, count - 1 do
      if reaper.TrackFX_GetFXGUID(track, i) == optional_guid then
        if not is_rta_fx(track, i) then
          return i
        end
        return nil
      end
    end
  end

  if user_fx_idx == nil or user_fx_idx < 0 then return nil end
  local visible = 0
  for i = 0, count - 1 do
    if not is_rta_fx(track, i) then
      if visible == user_fx_idx then
        return i
      end
      visible = visible + 1
    end
  end
  return nil
end

local function detach_rta()
  reaper.PreventUIRefresh(1)
  local removed = false
  if rta_state.track_guid then
    local tr = find_track_by_guid(rta_state.track_guid)
    if tr then
      local idx = find_rta_fx_index(tr)
      while idx ~= nil do
        reaper.TrackFX_Delete(tr, idx)
        removed = true
        idx = find_rta_fx_index(tr)
      end
    end
  end
  if not removed then
    -- Defensive sweep across master + project tracks for any stray ReaMix_RTA instance
    local master = reaper.GetMasterTrack(0)
    if master then
      local idx = find_rta_fx_index(master)
      while idx ~= nil do
        reaper.TrackFX_Delete(master, idx)
        idx = find_rta_fx_index(master)
      end
    end
    local count = reaper.CountTracks(0) or 0
    for t = 0, count - 1 do
      local tr = reaper.GetTrack(0, t)
      if tr then
        local idx = find_rta_fx_index(tr)
        while idx ~= nil do
          reaper.TrackFX_Delete(tr, idx)
          idx = find_rta_fx_index(tr)
        end
      end
    end
  end
  reaper.PreventUIRefresh(-1)

  rta_state.active = false
  rta_state.track_idx = nil
  rta_state.track_guid = nil
  rta_state.fx_guid = nil
  rta_state.target_fx_guid = nil
  rta_state.user_requested_fx_idx = nil
  rta_state.last_gmem_hb = -1
end

local function attach_rta(track_idx, target_user_fx_idx, position, optional_target_guid)
  local track = get_track(track_idx)
  if not track then return false, "Track not found" end

  local pos = (tostring(position or "post"):lower() == "pre") and "pre" or "post"

  -- Resolve target user plugin physical index & GUID BEFORE inserting or moving ReaMix_RTA.jsfx
  local live_target = resolve_physical_fx_index(track, target_user_fx_idx, optional_target_guid)
  if live_target == nil then
    local count = reaper.TrackFX_GetCount(track) or 0
    for i = count - 1, 0, -1 do
      if not is_rta_fx(track, i) then
        live_target = i
        break
      end
    end
  end

  local track_guid = reaper.GetTrackGUID and reaper.GetTrackGUID(track) or tostring(track_idx)
  local target_guid = (live_target ~= nil and reaper.TrackFX_GetFXGUID)
    and reaper.TrackFX_GetFXGUID(track, live_target)
    or optional_target_guid

  local ok_js, js_err, js_upgraded = ensure_rta_jsfx_installed()
  if not ok_js then return false, js_err end

  -- Fast path: already attached at exact same track/target/position and JSFX is up-to-date
  if not js_upgraded and rta_state.active and rta_state.track_guid == track_guid
    and rta_state.target_fx_guid == target_guid and rta_state.position == pos
  then
    local existing_rta = find_rta_fx_index(track)
    if existing_rta ~= nil then
      reaper.TrackFX_SetEnabled(track, existing_rta, true)
      rta_state.last_ping = reaper.time_precise()
      rta_state.user_requested_fx_idx = target_user_fx_idx
      return true, ""
    end
  end

  detach_rta()

  -- Re-resolve target index by GUID after detaching any prior RTA on this track
  if target_guid and target_guid ~= "" then
    local resolved_after = find_fx_index_by_guid(track, target_guid)
    if resolved_after ~= nil and not is_rta_fx(track, resolved_after) then
      live_target = resolved_after
    end
  end
  if live_target == nil then
    live_target = math.max(0, (reaper.TrackFX_GetCount(track) or 1) - 1)
  end

  reaper.PreventUIRefresh(1)
  local added_idx = reaper.TrackFX_AddByName(track, "ReaMix/ReaMix_RTA.jsfx", false, -1)
  if added_idx == nil or added_idx < 0 then
    added_idx = reaper.TrackFX_AddByName(track, "JS:ReaMix/ReaMix_RTA.jsfx", false, -1)
  end
  if added_idx == nil or added_idx < 0 then
    added_idx = reaper.TrackFX_AddByName(track, "ReaMix RTA", false, -1)
  end

  if added_idx == nil or added_idx < 0 then
    reaper.PreventUIRefresh(-1)
    return false, "Could not insert ReaMix_RTA.jsfx (check REAPER Effects/ReaMix folder)"
  end

  local new_count = reaper.TrackFX_GetCount(track) or 1
  local dest_idx
  if pos == "pre" then
    dest_idx = math.max(0, math.min(new_count - 1, live_target))
  else
    dest_idx = math.max(0, math.min(new_count - 1, live_target + 1))
  end

  if added_idx ~= dest_idx and reaper.TrackFX_CopyToTrack then
    reaper.TrackFX_CopyToTrack(track, added_idx, track, dest_idx, true)
    added_idx = dest_idx
  end
  reaper.TrackFX_SetEnabled(track, added_idx, true)
  local rta_fx_guid = reaper.TrackFX_GetFXGUID and reaper.TrackFX_GetFXGUID(track, added_idx) or nil
  reaper.PreventUIRefresh(-1)

  if reaper.gmem_attach then
    pcall(reaper.gmem_attach, "ReaMixRTA")
  end

  rta_state.active = true
  rta_state.track_idx = track_idx
  rta_state.track_guid = track_guid
  rta_state.fx_guid = rta_fx_guid
  rta_state.target_fx_guid = target_guid
  rta_state.user_requested_fx_idx = target_user_fx_idx
  rta_state.position = pos
  rta_state.last_ping = reaper.time_precise()
  rta_state.last_publish = 0.0
  rta_state.last_gmem_hb = -1

  return true, ""
end

local function read_fx_gain_reduction_db(track, fx_idx)
  if not track or fx_idx == nil or fx_idx < 0 then return nil end
  local ok, raw = reaper.TrackFX_GetNamedConfigParm(track, fx_idx, "GainReduction_dB")
  if ok and raw and raw ~= "" then
    local val = tonumber(raw)
    if val ~= nil then
      if val > 0.0 then val = -val end
      return math.max(-60.0, math.min(0.0, val))
    end
  end
  return nil
end

local function publish_rta_data()
  if not rta_state.active then return end
  local track, live_track_idx = find_track_by_guid(rta_state.track_guid)
  if not track then
    detach_rta()
    return
  end

  -- Always query GainReduction_dB by dynamically re-resolving target_fx_guid
  local gr_db = 0.0
  if rta_state.target_fx_guid and rta_state.target_fx_guid ~= "" then
    local target_idx = find_fx_index_by_guid(track, rta_state.target_fx_guid)
    if target_idx ~= nil and not is_rta_fx(track, target_idx) then
      local gr_val = read_fx_gain_reduction_db(track, target_idx)
      if gr_val ~= nil then gr_db = gr_val end
    end
  end

  local bins = {}
  local pk_db = -96.0
  local rms_db = -96.0
  local gmem_hb = 0
  local sample_rate = 48000

  if reaper.gmem_read then
    gmem_hb = math.floor(reaper.gmem_read(3) or 0)
    pk_db = tonumber(reaper.gmem_read(1)) or -96.0
    rms_db = tonumber(reaper.gmem_read(2)) or -96.0
    local sr_raw = tonumber(reaper.gmem_read(4)) or 48000
    if sr_raw >= 8000 and sr_raw <= 384000 then
      sample_rate = math.floor(sr_raw + 0.5)
    end
    for i = 0, 63 do
      local v = tonumber(reaper.gmem_read(10 + i)) or -96.0
      if v < -96.0 then v = -96.0 end
      if v > 6.0 then v = 6.0 end
      bins[i + 1] = string.format("%.1f", v)
    end
  else
    for i = 1, 64 do bins[i] = "-96.0" end
  end

  -- Fallback envelope from Track_GetPeakInfo if gmem heartbeat hasn't advanced (stopped/idle)
  if gmem_hb == rta_state.last_gmem_hb and reaper.Track_GetPeakInfo then
    local p0 = reaper.Track_GetPeakInfo(track, 0) or 0.0
    local p1 = reaper.Track_GetPeakInfo(track, 1) or 0.0
    local lin = math.max(p0, p1)
    pk_db = (lin > 0.00001) and math.max(-96.0, math.min(6.0, 20.0 * math.log(lin, 10))) or -96.0
    rms_db = math.max(-96.0, pk_db - 4.0)
  else
    rta_state.last_gmem_hb = gmem_hb
  end

  local payload = string.format(
    "{\"ts\":%d,\"t\":%d,\"pos\":%s,\"fMin\":20,\"fMax\":20000,\"sr\":%d,\"bins\":[%s],\"pk\":%.2f,\"rms\":%.2f,\"gr\":%.2f,\"hb\":%d}",
    now_ms(),
    live_track_idx or rta_state.track_idx or 0,
    json_str(rta_state.position),
    sample_rate,
    table.concat(bins, ","),
    pk_db,
    rms_db,
    gr_db,
    gmem_hb
  )
  reaper.SetExtState(SECTION, RTA_KEY, payload, false)
end

-- ============================================================================
-- Core Dynamics Plugin Detection & Calibrated Parameter Mapping
-- ============================================================================

local function parse_dynamics_unit_value(fmt, unit_kind)
  if not fmt or fmt == "" then return nil end
  local low = tostring(fmt):lower()
  if unit_kind == "db" then
    return parse_formatted_gain_db(fmt)
  elseif unit_kind == "hz" then
    return parse_formatted_freq_hz(fmt)
  elseif unit_kind == "ms" then
    local num = parse_formatted_number(fmt)
    if num == nil then return nil end
    if low:find("ms", 1, true) then
      return num
    elseif low:match("%d%s*s%s*$") or low:find("sec", 1, true) then
      return num * 1000.0
    end
    return num
  elseif unit_kind == "ratio" then
    if low:find("inf", 1, true) or low:find("∞", 1, true) then
      return 20.0
    end
    local left, right = low:match("([%d%.]+)%s*:%s*([%d%.]+)")
    if left and right then
      local l = tonumber(left)
      local r = tonumber(right)
      if l and r and r > 0 then return l / r end
    end
    return parse_formatted_number(fmt)
  elseif unit_kind == "pct" then
    return parse_formatted_number(fmt)
  end
  return parse_formatted_number(fmt)
end

local function probe_dynamics_range(track, fx_idx, param_idx, unit_kind, default_min, default_max)
  local f0 = format_param_normalized_safe(track, fx_idx, param_idx, 0.0)
  local f1 = format_param_normalized_safe(track, fx_idx, param_idx, 1.0)
  local v0 = parse_dynamics_unit_value(f0, unit_kind)
  local v1 = parse_dynamics_unit_value(f1, unit_kind)
  if v0 and v1 and math.abs(v1 - v0) > 1e-4 then
    local lo = math.min(v0, v1)
    local hi = math.max(v0, v1)
    if unit_kind == "db" and lo < -60.0 then lo = -60.0 end
    if unit_kind == "ratio" and hi > 40.0 then hi = 40.0 end
    return lo, hi
  end
  return default_min, default_max
end

local function find_norm_for_dynamics_value(track, fx_idx, param_idx, target_num, unit_kind, fallback_min, fallback_max)
  if unit_kind == "norm" then
    return math.max(0.0, math.min(1.0, target_num))
  end
  local f0 = format_param_normalized_safe(track, fx_idx, param_idx, 0.0)
  local f1 = format_param_normalized_safe(track, fx_idx, param_idx, 1.0)
  local v0 = parse_dynamics_unit_value(f0, unit_kind)
  local v1 = parse_dynamics_unit_value(f1, unit_kind)

  if v0 ~= nil and v1 ~= nil and math.abs(v1 - v0) > 1e-6 then
    local ascending = (v1 > v0)
    if ascending then
      if target_num <= v0 then return 0.0 end
      if target_num >= v1 then return 1.0 end
    else
      if target_num >= v0 then return 0.0 end
      if target_num <= v1 then return 1.0 end
    end

    local lo = 0.0
    local hi = 1.0
    local best_n = 0.5
    local best_err = math.huge
    for _ = 1, 14 do
      local mid = 0.5 * (lo + hi)
      local fm = format_param_normalized_safe(track, fx_idx, param_idx, mid)
      local vm = parse_dynamics_unit_value(fm, unit_kind)
      if vm == nil then break end
      local err = math.abs(vm - target_num)
      if err < best_err then
        best_err = err
        best_n = mid
      end
      if err <= 1e-4 then return mid end
      if ascending then
        if vm < target_num then lo = mid else hi = mid end
      else
        if vm > target_num then lo = mid else hi = mid end
      end
    end
    return best_n
  end

  local span = fallback_max - fallback_min
  if math.abs(span) < 1e-6 then return 0.5 end
  return math.max(0.0, math.min(1.0, (target_num - fallback_min) / span))
end

local function inspect_dynamics_plugin(track, fx_idx, fx_name)
  local num_params = reaper.TrackFX_GetNumParams(track, fx_idx) or 0
  if num_params <= 0 then return nil end

  local nl = tostring(fx_name or ""):lower()
  local is_limiter_name = (
    nl:find("realimit", 1, true) ~= nil
    or nl:find("pro-l", 1, true) ~= nil
    or nl:find("pro l", 1, true) ~= nil
    or nl:find("limiter", 1, true) ~= nil
    or nl:find("maximizer", 1, true) ~= nil
    or nl:find("l1 ", 1, true) ~= nil
    or nl:find("l2 ", 1, true) ~= nil
    or nl:find("l3 ", 1, true) ~= nil
    or nl:match("%bl[123]%b") ~= nil
  )
  local is_gate_name = (
    nl:find("reagate", 1, true) ~= nil
    or nl:find("pro-g", 1, true) ~= nil
    or nl:find("pro g", 1, true) ~= nil
    or nl:find("noisegate", 1, true) ~= nil
    or nl:find("noise gate", 1, true) ~= nil
    or nl:find("expander", 1, true) ~= nil
    or nl:match("%bgate%b") ~= nil
    or nl:find("gate", 1, true) ~= nil
  )
  local is_comp_name = (
    nl:find("reacomp", 1, true) ~= nil
    or nl:find("pro-c", 1, true) ~= nil
    or nl:find("pro c", 1, true) ~= nil
    or nl:find("kotelnikov", 1, true) ~= nil
    or nl:find("cla-2a", 1, true) ~= nil
    or nl:find("cla2a", 1, true) ~= nil
    or nl:find("cla-76", 1, true) ~= nil
    or nl:find("cla76", 1, true) ~= nil
    or nl:find("ssl", 1, true) ~= nil and nl:find("comp", 1, true) ~= nil
    or nl:find("rcomp", 1, true) ~= nil
    or nl:find("c1 comp", 1, true) ~= nil
    or nl:find("api-2500", 1, true) ~= nil
    or nl:find("api 2500", 1, true) ~= nil
    or nl:find("1176", 1, true) ~= nil
    or nl:find("la-2a", 1, true) ~= nil
    or nl:find("la2a", 1, true) ~= nil
    or nl:find("glue", 1, true) ~= nil
    or nl:find("compressor", 1, true) ~= nil
    or nl:find("comp", 1, true) ~= nil
  )

  local slots = {}
  local function set_slot(key, p_idx, p_name, unit_kind, def_min, def_max)
    if slots[key] ~= nil then return end
    local norm = reaper.TrackFX_GetParamNormalized(track, fx_idx, p_idx) or 0.0
    local _, fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, p_idx, "")
    local val = parse_dynamics_unit_value(fmt, unit_kind)
    local pmin, pmax = probe_dynamics_range(track, fx_idx, p_idx, unit_kind, def_min, def_max)
    if val == nil then
      val = pmin + norm * (pmax - pmin)
    end
    slots[key] = {
      i = p_idx,
      n = p_name,
      v = norm,
      f = fmt or "",
      val = val,
      min = pmin,
      max = pmax,
      u = unit_kind
    }
  end

  local scan_limit = math.min(num_params - 1, 256)
  for p = 0, scan_limit do
    local _, raw_pn = reaper.TrackFX_GetParamName(track, fx_idx, p, "")
    local pn = tostring(raw_pn or "")
    local pl = pn:lower():gsub("^%s+", ""):gsub("%s+$", "")

    if pl ~= "" and not pl:find("sidechain", 1, true) and not pl:find("midi", 1, true) and not pl:find("bypass", 1, true) then
      if pl == "thresh" or pl == "threshold" or pl:find("thresh", 1, true) then
        set_slot("threshold", p, pn, "db", -60.0, 0.0)
      elseif pl:find("peak reduction", 1, true) or pl == "peak red" then
        set_slot("peakReduction", p, pn, "pct", 0.0, 100.0)
      elseif pl == "ceiling" or pl == "brickwall ceiling" or pl == "out ceiling" or pl:find("ceiling", 1, true) then
        set_slot("ceiling", p, pn, "db", -24.0, 0.0)
      elseif pl == "ratio" or pl:find("ratio", 1, true) then
        set_slot("ratio", p, pn, "ratio", 1.0, 20.0)
      elseif pl == "attack" or pl == "att" or (pl:find("attack", 1, true) and not pl:find("pre", 1, true)) then
        set_slot("attack", p, pn, "ms", 0.0, 500.0)
      elseif pl == "release" or pl == "rel" or (pl:find("release", 1, true) and not pl:find("auto", 1, true)) then
        set_slot("release", p, pn, "ms", 1.0, 2500.0)
      elseif pl == "knee" or pl:find("knee", 1, true) then
        set_slot("knee", p, pn, "db", 0.0, 24.0)
      elseif pl == "hysteresis" or pl:find("hyst", 1, true) then
        set_slot("hysteresis", p, pn, "db", -24.0, 0.0)
      elseif pl == "hold" or pl:find("hold", 1, true) then
        set_slot("hold", p, pn, "ms", 0.0, 1000.0)
      elseif pl:find("lookahead", 1, true) or pl:find("pre-comp", 1, true) then
        set_slot("lookahead", p, pn, "ms", 0.0, 20.0)
      elseif pl == "rms size" or pl == "rms" or pl:find("rms size", 1, true) then
        set_slot("rms", p, pn, "ms", 0.0, 500.0)
      elseif pl == "highpass" or pl == "high pass" or pl == "hp" or pl:find("highpass", 1, true) or pl:find("low cut", 1, true) then
        set_slot("highPass", p, pn, "hz", 20.0, 20000.0)
      elseif pl == "lowpass" or pl == "low pass" or pl == "lp" or pl:find("lowpass", 1, true) or pl:find("high cut", 1, true) then
        set_slot("lowPass", p, pn, "hz", 20.0, 20000.0)
      elseif pl:find("auto make", 1, true) or pl:find("auto-make", 1, true) or pl == "automakeup" then
        set_slot("autoMakeup", p, pn, "norm", 0.0, 1.0)
      elseif pl:find("limit output", 1, true) then
        set_slot("limitOutput", p, pn, "norm", 0.0, 1.0)
      elseif pl == "makeup" or pl == "make-up" or pl == "make up" or pl == "output gain" or pl == "output" or pl == "gain" or pl == "wet" or pl:find("makeup", 1, true) then
        if pl == "wet" then
          set_slot("wet", p, pn, "db", -60.0, 12.0)
        else
          set_slot("makeup", p, pn, "db", -12.0, 24.0)
        end
      end
    end
  end

  local kind = nil
  if is_limiter_name or (slots.ceiling ~= nil and slots.threshold ~= nil and slots.ratio == nil) then
    kind = "limiter"
  elseif is_gate_name or (slots.threshold ~= nil and (slots.hysteresis ~= nil or slots.hold ~= nil) and slots.ratio == nil) then
    kind = "gate"
  elseif is_comp_name or (slots.threshold ~= nil and (slots.ratio ~= nil or (slots.attack ~= nil and slots.release ~= nil))) or slots.peakReduction ~= nil then
    kind = "compressor"
  end

  if not kind then return nil end

  -- Need at least 2 meaningful dynamics controls to show graphical UI
  local slot_count = 0
  for _ in pairs(slots) do slot_count = slot_count + 1 end
  if slot_count < 2 then return nil end

  local native_gr = read_fx_gain_reduction_db(track, fx_idx)
  return {
    kind = kind,
    hasNativeGr = (native_gr ~= nil),
    grDb = native_gr or 0.0,
    params = slots
  }
end

local function serialize_dynamics_json(dyn)
  if not dyn then return "null" end
  local order = {
    "threshold", "ratio", "attack", "release", "knee", "makeup", "wet",
    "rms", "peakReduction", "autoMakeup", "limitOutput",
    "hysteresis", "hold", "highPass", "lowPass",
    "ceiling", "lookahead"
  }
  local entries = {}
  for _, k in ipairs(order) do
    local p = dyn.params[k]
    if p then
      entries[#entries + 1] = string.format(
        "%s:{\"i\":%d,\"n\":%s,\"v\":%.6f,\"f\":%s,\"val\":%.3f,\"min\":%.3f,\"max\":%.3f,\"u\":%s}",
        json_str(k),
        p.i,
        json_str(p.n),
        p.v,
        json_str(p.f),
        p.val,
        p.min,
        p.max,
        json_str(p.u)
      )
    end
  end
  return string.format(
    "{\"kind\":%s,\"hasNativeGr\":%s,\"grDb\":%.2f,\"params\":{%s}}",
    json_str(dyn.kind),
    dyn.hasNativeGr and "true" or "false",
    dyn.grDb or 0.0,
    table.concat(entries, ",")
  )
end

-- ============================================================================
-- Standard Bridge Telemetry Publishers
-- ============================================================================

local function publish_fx_list(track_idx)
  local track = get_track(track_idx)
  if not track then
    reaper.SetExtState(SECTION, FX_LIST_KEY, string.format("{\"t\":%d,\"count\":0,\"items\":[]}", track_idx or -1), false)
    return
  end

  local count = reaper.TrackFX_GetCount(track) or 0
  local items = {}
  local visible_idx = 0
  for i = 0, count - 1 do
    if not is_rta_fx(track, i) then
      local _, fx_name = reaper.TrackFX_GetFXName(track, i, "")
      local enabled = reaper.TrackFX_GetEnabled(track, i) and "true" or "false"
      local fx_guid = (reaper.TrackFX_GetFXGUID and reaper.TrackFX_GetFXGUID(track, i)) or ""
      items[#items + 1] = string.format(
        "{\"i\":%d,\"en\":%s,\"n\":%s,\"guid\":%s}",
        visible_idx,
        enabled,
        json_str(fx_name or ("FX #" .. tostring(visible_idx + 1))),
        json_str(fx_guid)
      )
      visible_idx = visible_idx + 1
    end
  end

  local payload = string.format(
    "{\"t\":%d,\"count\":%d,\"items\":[%s]}",
    track_idx,
    visible_idx,
    table.concat(items, ",")
  )
  reaper.SetExtState(SECTION, FX_LIST_KEY, payload, false)
end

local function publish_markers(seq_tag)
  local items = {}
  if reaper.EnumProjectMarkers3 then
    local i = 0
    while true do
      local rv, isrgn, pos, rgnend, name, markrgnindexnumber, color = reaper.EnumProjectMarkers3(0, i)
      if rv == 0 then break end
      local hex_col = (color and color ~= 0) and native_color_to_hex(math.floor(color)) or ""
      items[#items + 1] = string.format(
        "{\"ei\":%d,\"id\":%d,\"r\":%s,\"s\":%.4f,\"e\":%.4f,\"n\":%s,\"c\":%s}",
        i,
        markrgnindexnumber or 0,
        isrgn and "true" or "false",
        pos or 0.0,
        rgnend or pos or 0.0,
        json_str(name or ""),
        json_str(hex_col)
      )
      i = i + 1
    end
  end

  local payload = string.format(
    "{\"ts\":%d,\"seq\":%s,\"items\":[%s]}",
    now_ms(),
    json_str(seq_tag or ""),
    table.concat(items, ",")
  )
  reaper.SetExtState(SECTION, MARKERS_KEY, payload, false)
end

local function detect_record_mode()
  if not reaper.GetToggleCommandState then return 0 end
  if reaper.GetToggleCommandState(40076) == 1 then return 1 end -- Time-Selection Auto-Punch
  if reaper.GetToggleCommandState(40253) == 1 then return 2 end -- Auto-Punch Selected Items
  return 0 -- Normal (40252)
end

local function publish_state()
  local bpm = reaper.Master_GetTempo()
  local cursor_pos = reaper.GetCursorPosition()
  local _, _, _, ts_num, ts_den = reaper.TimeMap_GetTimeSigAtTime(0, cursor_pos)
  if not ts_num or ts_num <= 0 then ts_num = 4 end
  if not ts_den or ts_den <= 0 then ts_den = 4 end

  -- Collect live automation modes and OS-independent exact hex colors for Master (index 0) and project tracks 1..N
  local auto_modes = {}
  local track_colors = {}
  local master_tr = reaper.GetMasterTrack(0)
  auto_modes[1] = tostring(master_tr and math.floor(reaper.GetTrackAutomationMode(master_tr) or 0) or 0)
  track_colors[1] = json_str(get_track_hex_color(master_tr))
  local tr_count = reaper.CountTracks(0) or 0
  for t = 1, tr_count do
    local tr = reaper.GetTrack(0, t - 1)
    auto_modes[t + 1] = tostring(tr and math.floor(reaper.GetTrackAutomationMode(tr) or 0) or 0)
    track_colors[t + 1] = json_str(get_track_hex_color(tr))
  end
  local gao = reaper.GetGlobalAutomationOverride and math.floor(reaper.GetGlobalAutomationOverride() or -1) or -1

  -- Live Recording Booth / Deck state telemetry
  local met_on = (reaper.GetToggleCommandState and reaper.GetToggleCommandState(40364) == 1) and true or false
  local pre_on = (reaper.GetToggleCommandState and reaper.GetToggleCommandState(41819) == 1) and true or false
  local rec_mode = detect_record_mode()
  local take_num = math.max(1, math.floor(session_take_num or 1))

  local hb = now_ms()
  local payload = string.format(
    "{\"status\":\"online\",\"v\":%s,\"bpm\":%.2f,\"ts_num\":%d,\"ts_den\":%d,\"gao\":%d,\"met\":%s,\"pre\":%s,\"rm\":%d,\"tk\":%d,\"am\":[%s],\"tc\":[%s],\"hb\":%d}",
    json_str(BRIDGE_VERSION),
    bpm,
    math.floor(ts_num),
    math.floor(ts_den),
    gao,
    met_on and "true" or "false",
    pre_on and "true" or "false",
    rec_mode,
    take_num,
    table.concat(auto_modes, ","),
    table.concat(track_colors, ","),
    hb
  )
  reaper.SetExtState(SECTION, STATE_KEY, payload, false)
end

local function publish_inputs(seq_tag)
  local num_audio = reaper.GetNumAudioInputs() or 0
  local audio_json = {}
  for i = 0, num_audio - 1 do
    local ch_name = reaper.GetInputChannelName(i)
    if not ch_name or ch_name == "" then
      ch_name = "Input " .. tostring(i + 1)
    end
    audio_json[#audio_json + 1] = string.format("{\"i\":%d,\"n\":%s}", i, json_str(ch_name))
  end

  local max_midi = reaper.GetMaxMidiInputs() or 0
  local midi_json = {}
  for dev = 0, max_midi - 1 do
    local ok, dev_name = reaper.GetMIDIInputName(dev, "")
    if ok and dev_name and dev_name ~= "" then
      midi_json[#midi_json + 1] = string.format("{\"id\":%d,\"n\":%s}", dev, json_str(dev_name))
    end
  end

  local track_count = reaper.CountTracks(0) or 0
  local tracks_json = {}
  for t = 1, track_count do
    local track = reaper.GetTrack(0, t - 1)
    if track then
      local rec_in = math.floor(reaper.GetMediaTrackInfo_Value(track, "I_RECINPUT") or 0)
      tracks_json[#tracks_json + 1] = string.format("\"%d\":%d", t, rec_in)
    end
  end

  local payload = string.format(
    "{\"ts\":%d,\"seq\":%s,\"audio\":[%s],\"midi\":[%s],\"tracks\":{%s}}",
    now_ms(),
    json_str(seq_tag or ""),
    table.concat(audio_json, ","),
    table.concat(midi_json, ","),
    table.concat(tracks_json, ",")
  )
  reaper.SetExtState(SECTION, INPUTS_KEY, payload, false)
end

local B64_WAVE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

local function quantize_bipolar_char(v)
  if v == nil or v ~= v then v = 0.0 end
  if v < -1.0 then v = -1.0 elseif v > 1.0 then v = 1.0 end
  local q = math.floor((v + 1.0) * 31.5 + 0.5)
  if q < 0 then q = 0 elseif q > 63 then q = 63 end
  return B64_WAVE_CHARS:sub(q + 1, q + 1)
end

local function get_item_stable_id(item, track_idx, item_idx)
  if item and reaper.GetSetMediaItemInfo_String then
    local ok, guid = reaper.GetSetMediaItemInfo_String(item, "GUID", "", false)
    if ok and guid and guid ~= "" then return guid end
  end
  if item and reaper.BR_GetMediaItemGUID then
    local guid = reaper.BR_GetMediaItemGUID(item)
    if guid and guid ~= "" then return guid end
  end
  return tostring(track_idx) .. "_" .. tostring(item_idx)
end

local function get_take_stable_id(take)
  if take and reaper.GetSetMediaItemTakeInfo_String then
    local ok, guid = reaper.GetSetMediaItemTakeInfo_String(take, "GUID", "", false)
    if ok and guid and guid ~= "" then return guid end
  end
  if take and reaper.BR_GetMediaItemTakeGUID then
    local guid = reaper.BR_GetMediaItemTakeGUID(take)
    if guid and guid ~= "" then return guid end
  end
  return tostring(take)
end

local function lru_peaks_get(key)
  local val = timeline_peaks_cache[key]
  if val ~= nil then
    for i = #timeline_peaks_lru, 1, -1 do
      if timeline_peaks_lru[i] == key then
        table.remove(timeline_peaks_lru, i)
        break
      end
    end
    timeline_peaks_lru[#timeline_peaks_lru + 1] = key
  end
  return val
end

local function lru_peaks_put(key, val)
  if timeline_peaks_cache[key] == nil then
    if #timeline_peaks_lru >= MAX_TIMELINE_PEAKS_CACHE then
      local oldest = table.remove(timeline_peaks_lru, 1)
      if oldest ~= nil then
        timeline_peaks_cache[oldest] = nil
      end
    end
    timeline_peaks_lru[#timeline_peaks_lru + 1] = key
  end
  timeline_peaks_cache[key] = val
end

local function extract_bipolar_waveform_slice(item, take, item_pos, item_len, vis_start, vis_end, clip_cols, item_id)
  if not item or not take or not item_len or item_len <= 0.001 then return nil end
  local slice_start = math.max(item_pos, vis_start or item_pos)
  local slice_end = math.min(item_pos + item_len, vis_end or (item_pos + item_len))
  if slice_end <= slice_start + 0.0005 then return nil end

  clip_cols = math.max(16, math.min(480, math.floor(clip_cols or 96)))
  local src = reaper.GetMediaItemTake_Source(take)
  if not src then return nil end

  local item_vol = reaper.GetMediaItemInfo_Value(item, "D_VOL") or 1.0
  local take_vol = reaper.GetMediaItemTakeInfo_Value(take, "D_VOL") or 1.0
  local combined_gain = math.abs(item_vol * take_vol)
  local gain_db = (combined_gain > 1e-6) and (20.0 * math.log(combined_gain, 10)) or -90.0

  local src_ch = (reaper.GetMediaSourceNumChannels and reaper.GetMediaSourceNumChannels(src)) or 1
  if src_ch < 1 then src_ch = 1 end
  local chan_mode = math.floor(reaper.GetMediaItemTakeInfo_Value(take, "I_CHANMODE") or 0)
  -- I_CHANMODE: 0=Normal, 1=Reverse Stereo, 2=Mono Downmix, 3=Mono Left, 4=Mono Right
  local out_ch = (chan_mode == 2 or chan_mode == 3 or chan_mode == 4 or src_ch < 2) and 1 or 2
  local req_ch = (src_ch >= 2 and (out_ch == 2 or chan_mode == 3 or chan_mode == 4)) and 2 or 1

  local start_offs = reaper.GetMediaItemTakeInfo_Value(take, "D_STARTOFFS") or 0.0
  local playrate = reaper.GetMediaItemTakeInfo_Value(take, "D_PLAYRATE") or 1.0
  if playrate <= 0.001 then playrate = 1.0 end

  local take_id = get_take_stable_id(take)
  local cache_key = string.format(
    "%s|%s|%.2f|%.2f|%d|%.3f|%d|%.3f|%.3f",
    tostring(item_id or item),
    tostring(take_id),
    slice_start,
    slice_end,
    clip_cols,
    combined_gain,
    chan_mode,
    start_offs,
    playrate
  )
  local cached = lru_peaks_get(cache_key)
  if cached ~= nil then
    return cached
  end

  local src_start = start_offs + (slice_start - item_pos) * playrate
  local src_dur = (slice_end - slice_start) * playrate
  if src_dur <= 0.0005 then return nil end

  local chars_l = {}
  local chars_r = (out_ch == 2) and {} or nil
  local got_peaks = false

  if reaper.PCM_Source_GetPeaks and reaper.new_array then
    local peak_rate = clip_cols / math.max(src_dur, 0.001)
    local buf = reaper.new_array(clip_cols * req_ch * 2)
    local rv = reaper.PCM_Source_GetPeaks(src, peak_rate, src_start, req_ch, clip_cols, 0, buf)
    local sample_cnt = (rv and rv > 0) and (rv & 0xFFFFF) or 0
    if sample_cnt > 0 then
      local min_base = clip_cols * req_ch
      for c = 0, clip_cols - 1 do
        local col_idx = c
        if col_idx >= sample_cnt then col_idx = sample_cnt - 1 end
        local base = col_idx * req_ch
        if out_ch == 2 then
          local ch_l = (chan_mode == 1) and 1 or 0
          local ch_r = (chan_mode == 1) and 0 or 1
          local max_l = (buf[base + ch_l + 1] or 0.0) * combined_gain
          local min_l = (buf[min_base + base + ch_l + 1] or 0.0) * combined_gain
          if min_l > max_l then local t = max_l; max_l = min_l; min_l = t end
          local max_r = (buf[base + ch_r + 1] or 0.0) * combined_gain
          local min_r = (buf[min_base + base + ch_r + 1] or 0.0) * combined_gain
          if min_r > max_r then local t = max_r; max_r = min_r; min_r = t end
          local p = c * 2
          chars_l[p + 1] = quantize_bipolar_char(max_l)
          chars_l[p + 2] = quantize_bipolar_char(min_l)
          chars_r[p + 1] = quantize_bipolar_char(max_r)
          chars_r[p + 2] = quantize_bipolar_char(min_r)
        else
          local pick_ch = 0
          if req_ch == 2 and chan_mode == 4 then pick_ch = 1 end
          local max_v = (buf[base + pick_ch + 1] or 0.0) * combined_gain
          local min_v = (buf[min_base + base + pick_ch + 1] or 0.0) * combined_gain
          if min_v > max_v then local t = max_v; max_v = min_v; min_v = t end
          local p = c * 2
          chars_l[p + 1] = quantize_bipolar_char(max_v)
          chars_l[p + 2] = quantize_bipolar_char(min_v)
        end
      end
      got_peaks = true
    end
  end

  if not got_peaks and reaper.CreateTakeAudioAccessor and reaper.GetAudioAccessorSamples and reaper.new_array then
    local acc = reaper.CreateTakeAudioAccessor(take)
    if acc then
      local sr = 8000
      local acc_start = reaper.GetAudioAccessorStartTime(acc) or 0.0
      local col_dur = (slice_end - slice_start) / clip_cols
      local samples_per_col = math.max(4, math.min(64, math.floor(col_dur * sr)))
      local buf = reaper.new_array(samples_per_col * out_ch)
      for c = 0, clip_cols - 1 do
        buf.clear()
        local t_pos = acc_start + (slice_start - item_pos) + c * col_dur
        reaper.GetAudioAccessorSamples(acc, sr, out_ch, t_pos, samples_per_col, buf)
        if out_ch == 2 then
          local max_l, min_l = -1.0, 1.0
          local max_r, min_r = -1.0, 1.0
          local any_s = false
          for s = 0, samples_per_col - 1 do
            local vl = (buf[s * 2 + 1] or 0.0) * combined_gain
            local vr = (buf[s * 2 + 2] or 0.0) * combined_gain
            if not any_s then
              max_l, min_l, max_r, min_r = vl, vl, vr, vr
              any_s = true
            else
              if vl > max_l then max_l = vl end
              if vl < min_l then min_l = vl end
              if vr > max_r then max_r = vr end
              if vr < min_r then min_r = vr end
            end
          end
          if not any_s then max_l, min_l, max_r, min_r = 0.0, 0.0, 0.0, 0.0 end
          local p = c * 2
          chars_l[p + 1] = quantize_bipolar_char(max_l)
          chars_l[p + 2] = quantize_bipolar_char(min_l)
          chars_r[p + 1] = quantize_bipolar_char(max_r)
          chars_r[p + 2] = quantize_bipolar_char(min_r)
        else
          local max_v, min_v = 0.0, 0.0
          local any_s = false
          for s = 1, samples_per_col do
            local v = (buf[s] or 0.0) * combined_gain
            if not any_s then
              max_v, min_v = v, v
              any_s = true
            else
              if v > max_v then max_v = v end
              if v < min_v then min_v = v end
            end
          end
          local p = c * 2
          chars_l[p + 1] = quantize_bipolar_char(max_v)
          chars_l[p + 2] = quantize_bipolar_char(min_v)
        end
      end
      reaper.DestroyAudioAccessor(acc)
      got_peaks = true
    end
  end

  if not got_peaks then return nil end

  local result = {
    ch = out_ch,
    ws = slice_start,
    we = slice_end,
    gain_db = gain_db,
    wfL = table.concat(chars_l),
    wfR = chars_r and table.concat(chars_r) or nil
  }
  lru_peaks_put(cache_key, result)
  return result
end

local function extract_midi_notes_compact(take, item_pos, item_len)
  if not take or not item_len or item_len <= 0.001 or not reaper.MIDI_CountEvts then
    return nil, 48, 72
  end
  local _, note_cnt = reaper.MIDI_CountEvts(take)
  note_cnt = note_cnt or 0
  if note_cnt <= 0 then return {}, 48, 72 end

  local collected = {}
  local p_min = 127
  local p_max = 0
  for i = 0, note_cnt - 1 do
    local ok, _, muted, startppq, endppq, _, pitch = reaper.MIDI_GetNote(take, i)
    if ok and not muted then
      local t_start = reaper.MIDI_GetProjTimeFromPPQPos(take, startppq) or item_pos
      local t_end = reaper.MIDI_GetProjTimeFromPPQPos(take, endppq) or t_start
      local s_norm = (t_start - item_pos) / item_len
      local e_norm = (t_end - item_pos) / item_len
      if e_norm > 0.0 and s_norm < 1.0 then
        if s_norm < 0.0 then s_norm = 0.0 end
        if e_norm > 1.0 then e_norm = 1.0 end
        if e_norm > s_norm then
          local si = math.floor(s_norm * 1000.0 + 0.5)
          local ei = math.floor(e_norm * 1000.0 + 0.5)
          if ei <= si then ei = math.min(1000, si + 2) end
          local pi = math.max(0, math.min(127, math.floor(pitch or 60)))
          if pi < p_min then p_min = pi end
          if pi > p_max then p_max = pi end
          collected[#collected + 1] = { si, ei, pi }
        end
      end
    end
  end

  if #collected == 0 then return {}, 48, 72 end
  if #collected > 160 then
    local sub = {}
    local step = #collected / 160.0
    for k = 0, 159 do
      local idx = math.min(#collected, math.floor(k * step) + 1)
      sub[#sub + 1] = collected[idx]
    end
    collected = sub
  end
  return collected, p_min, p_max
end

local function get_cached_item_media_json(item, take, pos, len, item_id, view_start, view_end, target_cols)
  if not item or not take or len <= 0.001 then return "" end
  local is_midi = reaper.TakeIsMIDI and reaper.TakeIsMIDI(take) or false

  if is_midi then
    local start_offs = reaper.GetMediaItemTakeInfo_Value(take, "D_STARTOFFS") or 0.0
    local playrate = reaper.GetMediaItemTakeInfo_Value(take, "D_PLAYRATE") or 1.0
    local midi_hash = ""
    if reaper.MIDI_GetHash then
      local _, h = reaper.MIDI_GetHash(take, true, "")
      midi_hash = h or ""
    end
    local cache_key = string.format(
      "%s|%s|%.4f|%.4f|%.4f|m|%s",
      tostring(item_id),
      get_take_stable_id(take),
      start_offs,
      len,
      playrate,
      midi_hash
    )
    local cached = timeline_media_cache[cache_key]
    if cached ~= nil then return cached end
    if timeline_media_cache_count > 600 then
      timeline_media_cache = {}
      timeline_media_cache_count = 0
    end
    local notes, p_min, p_max = extract_midi_notes_compact(take, pos, len)
    local extra
    if notes and #notes > 0 then
      local n_arr = {}
      for _, n in ipairs(notes) do
        n_arr[#n_arr + 1] = string.format("[%d,%d,%d]", n[1], n[2], n[3])
      end
      extra = string.format(",\"mt\":\"m\",\"pMin\":%d,\"pMax\":%d,\"mn\":[%s]", p_min, p_max, table.concat(n_arr, ","))
    else
      extra = ",\"mt\":\"m\",\"pMin\":48,\"pMax\":72,\"mn\":[]"
    end
    timeline_media_cache[cache_key] = extra
    timeline_media_cache_count = timeline_media_cache_count + 1
    return extra
  end

  -- Audio clip: compute high-res bipolar Mono/Stereo waveform slice
  local slice_start = pos
  local slice_end = pos + len
  local clip_cols = 96
  if view_start and view_end and view_end > view_start + 0.05 then
    local item_end = pos + len
    if item_end > view_start and pos < view_end then
      slice_start = math.max(pos, view_start)
      slice_end = math.min(item_end, view_end)
      local view_dur = view_end - view_start
      local cols_budget = math.max(160, math.min(600, math.floor(target_cols or 360)))
      clip_cols = math.max(24, math.min(480, math.floor(((slice_end - slice_start) / view_dur) * cols_budget)))
    else
      clip_cols = 48
    end
  end

  local wf = extract_bipolar_waveform_slice(item, take, pos, len, slice_start, slice_end, clip_cols, item_id)
  if wf and wf.wfL and wf.wfL ~= "" then
    local gain_part = (math.abs(wf.gain_db) > 0.1) and string.format(",\"gainDb\":%.2f", wf.gain_db) or ""
    local r_part = (wf.ch == 2 and wf.wfR) and string.format(",\"wfR\":%s", json_str(wf.wfR)) or ""
    return string.format(
      ",\"mt\":\"a\",\"ch\":%d,\"ws\":%.4f,\"we\":%.4f%s,\"wfL\":%s%s",
      wf.ch,
      wf.ws,
      wf.we,
      gain_part,
      json_str(wf.wfL),
      r_part
    )
  end
  return ",\"mt\":\"a\",\"ch\":1"
end

local function publish_timeline(view_start, view_end, target_cols)
  local proj_len = reaper.GetProjectLength(0) or 0.0
  local loop_start, loop_end = reaper.GetSet_LoopTimeRange(false, true, 0, 0, false)
  local track_count = reaper.CountTracks(0)

  local tracks_json = {}
  local exported_items = 0
  local truncated = false

  for t = 1, track_count do
    local track = reaper.GetTrack(0, t - 1)
    if track then
      local _, tr_name = reaper.GetSetMediaTrackInfo_String(track, "P_NAME", "", false)
      if not tr_name or tr_name == "" then
        tr_name = "Track " .. tostring(t)
      end
      local custom_color = reaper.GetMediaTrackInfo_Value(track, "I_CUSTOMCOLOR")
      local tr_color_hex = (custom_color and custom_color ~= 0) and native_color_to_hex(math.floor(custom_color)) or ""

      local item_count = reaper.CountTrackMediaItems(track)
      local items_json = {}
      for m = 0, item_count - 1 do
        if exported_items >= MAX_TIMELINE_ITEMS then
          truncated = true
          break
        end
        local item = reaper.GetTrackMediaItem(track, m)
        if item then
          local pos = reaper.GetMediaItemInfo_Value(item, "D_POSITION") or 0.0
          local len = reaper.GetMediaItemInfo_Value(item, "D_LENGTH") or 0.0
          local muted = (reaper.GetMediaItemInfo_Value(item, "B_MUTE") or 0) ~= 0
          local item_col_raw = reaper.GetMediaItemInfo_Value(item, "I_CUSTOMCOLOR") or 0
          local item_col_hex = (item_col_raw ~= 0) and native_color_to_hex(math.floor(item_col_raw)) or ""
          local take = reaper.GetActiveTake(item)
          local take_name = ""
          if take then
            take_name = reaper.GetTakeName(take) or ""
          end
          local item_id = get_item_stable_id(item, t, m)
          local media_extra = get_cached_item_media_json(item, take, pos, len, item_id, view_start, view_end, target_cols)

          items_json[#items_json + 1] = string.format(
            "{\"id\":%s,\"p\":%.4f,\"l\":%.4f,\"m\":%s,\"c\":%s,\"n\":%s%s}",
            json_str(item_id),
            pos,
            len,
            muted and "true" or "false",
            json_str(item_col_hex),
            json_str(take_name),
            media_extra
          )
          exported_items = exported_items + 1
        end
      end

      tracks_json[#tracks_json + 1] = string.format(
        "{\"i\":%d,\"n\":%s,\"c\":%s,\"items\":[%s]}",
        t,
        json_str(tr_name),
        json_str(tr_color_hex),
        table.concat(items_json, ",")
      )
    end
  end

  local payload = string.format(
    "{\"ts\":%d,\"len\":%.4f,\"ls\":%.4f,\"le\":%.4f,\"tr\":%s,\"tracks\":[%s]}",
    now_ms(),
    proj_len,
    loop_start or 0.0,
    loop_end or 0.0,
    truncated and "true" or "false",
    table.concat(tracks_json, ",")
  )
  reaper.SetExtState(SECTION, TIMELINE_KEY, payload, false)
end

local function publish_timeline_peaks(view_start, view_end, target_cols, seq_tag)
  local vs = math.max(0.0, tonumber(view_start) or 0.0)
  local ve = tonumber(view_end) or (vs + 30.0)
  if ve <= vs + 0.05 then ve = vs + 10.0 end
  local cols_budget = math.max(160, math.min(600, math.floor(tonumber(target_cols) or 360)))
  local view_dur = ve - vs

  local slices = {}
  local track_count = reaper.CountTracks(0) or 0
  local exported = 0

  for t = 1, track_count do
    local track = reaper.GetTrack(0, t - 1)
    if track then
      local item_count = reaper.CountTrackMediaItems(track) or 0
      for m = 0, item_count - 1 do
        if exported >= 120 then break end
        local item = reaper.GetTrackMediaItem(track, m)
        if item then
          local pos = reaper.GetMediaItemInfo_Value(item, "D_POSITION") or 0.0
          local len = reaper.GetMediaItemInfo_Value(item, "D_LENGTH") or 0.0
          local item_end = pos + len
          if len > 0.001 and item_end > vs and pos < ve then
            local take = reaper.GetActiveTake(item)
            if take and not (reaper.TakeIsMIDI and reaper.TakeIsMIDI(take)) then
              local vis_start = math.max(pos, vs)
              local vis_end = math.min(item_end, ve)
              local frac = (vis_end - vis_start) / view_dur
              local clip_cols = math.max(24, math.min(480, math.floor(frac * cols_budget + 0.5)))
              local item_id = get_item_stable_id(item, t, m)
              local wf = extract_bipolar_waveform_slice(item, take, pos, len, vis_start, vis_end, clip_cols, item_id)
              if wf and wf.wfL and wf.wfL ~= "" then
                local gain_part = (math.abs(wf.gain_db) > 0.1) and string.format(",\"gainDb\":%.2f", wf.gain_db) or ""
                local r_part = (wf.ch == 2 and wf.wfR) and string.format(",\"wfR\":%s", json_str(wf.wfR)) or ""
                slices[#slices + 1] = string.format(
                  "{\"t\":%d,\"id\":%s,\"p\":%.4f,\"l\":%.4f,\"ch\":%d,\"ws\":%.4f,\"we\":%.4f%s,\"wfL\":%s%s}",
                  t,
                  json_str(item_id),
                  pos,
                  len,
                  wf.ch,
                  wf.ws,
                  wf.we,
                  gain_part,
                  json_str(wf.wfL),
                  r_part
                )
                exported = exported + 1
              end
            end
          end
        end
      end
    end
  end

  local payload = string.format(
    "{\"ts\":%d,\"seq\":%s,\"vs\":%.4f,\"ve\":%.4f,\"slices\":[%s]}",
    now_ms(),
    json_str(seq_tag or ""),
    vs,
    ve,
    table.concat(slices, ",")
  )
  reaper.SetExtState(SECTION, TIMELINE_PEAKS_KEY, payload, false)
end

local function publish_fx_info(track_idx, user_fx_idx, page, page_size, seq_tag, err_msg, optional_guid)
  local track = get_track(track_idx)
  local fx_idx = track and resolve_physical_fx_index(track, user_fx_idx, optional_guid) or nil
  if not track or fx_idx == nil or fx_idx < 0 or fx_idx >= reaper.TrackFX_GetCount(track) or is_rta_fx(track, fx_idx) then
    reaper.SetExtState(SECTION, FX_INFO_KEY, "{\"error\":\"FX not found\"}", false)
    return
  end

  local reported_fx_idx = get_user_fx_index_for_physical(track, fx_idx) or user_fx_idx or 0
  local fx_guid = (reaper.TrackFX_GetFXGUID and reaper.TrackFX_GetFXGUID(track, fx_idx)) or ""

  page = math.max(0, math.floor(page or 0))
  page_size = math.max(1, math.min(64, math.floor(page_size or 32)))

  local _, fx_name = reaper.TrackFX_GetFXName(track, fx_idx, "")
  local enabled = reaper.TrackFX_GetEnabled(track, fx_idx)
  local _, preset_name = reaper.TrackFX_GetPreset(track, fx_idx, "")
  local num_params = reaper.TrackFX_GetNumParams(track, fx_idx) or 0

  local wet_json = "null"
  local wet_scan_start = math.max(0, num_params - 5)
  for p = num_params - 1, wet_scan_start, -1 do
    local _, p_name = reaper.TrackFX_GetParamName(track, fx_idx, p, "")
    if p_name and p_name:lower() == "wet" then
      local w_val = reaper.TrackFX_GetParamNormalized(track, fx_idx, p) or 1.0
      local _, w_fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, p, "")
      wet_json = string.format(
        "{\"i\":%d,\"n\":%s,\"v\":%.6f,\"f\":%s}",
        p,
        json_str(p_name),
        w_val,
        json_str(w_fmt or "")
      )
      break
    end
  end

  local start_idx = page * page_size
  local end_idx = math.min(num_params - 1, start_idx + page_size - 1)
  local params_json = {}
  if start_idx < num_params then
    for p = start_idx, end_idx do
      local _, p_name = reaper.TrackFX_GetParamName(track, fx_idx, p, "")
      local p_val = reaper.TrackFX_GetParamNormalized(track, fx_idx, p) or 0.0
      local _, p_fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, p, "")
      params_json[#params_json + 1] = string.format(
        "{\"i\":%d,\"n\":%s,\"v\":%.6f,\"f\":%s}",
        p,
        json_str(p_name or ("Param " .. tostring(p + 1))),
        p_val,
        json_str(p_fmt or "")
      )
    end
  end

  local bands_json = {}
  local reaeq_json = "null"
  local eq_json = "null"
  local dynamics_json = "null"
  local is_reaeq = fx_name and fx_name:lower():find("reaeq", 1, true) ~= nil

  if is_reaeq then
    local rea_bands = inspect_reaeq_bands(track, fx_idx)
    local is_log_scale = detect_reaeq_log_scale(track, fx_idx, rea_bands)
    local rea_bands_json = {}
    local unified_bands = {}
    for _, rb in ipairs(rea_bands) do
      bands_json[#bands_json + 1] = string.format(
        "{\"b\":%d,\"t\":%d,\"tn\":%s,\"e\":%s}",
        rb.idx,
        rb.type,
        json_str(rb.typeName),
        rb.enabled and "true" or "false"
      )
      rea_bands_json[#rea_bands_json + 1] = string.format(
        "{\"idx\":%d,\"type\":%d,\"typeName\":%s,\"enabled\":%s,\"freqParam\":%d,\"gainParam\":%d,\"bwParam\":%d,\"freqHz\":%.3f,\"gainDb\":%.3f,\"gainRaw\":%.6f,\"gainMinDb\":%.2f,\"gainMaxDb\":%.2f,\"bwOct\":%.3f,\"freqNorm\":%.6f,\"gainNorm\":%.6f,\"bwNorm\":%.6f,\"gainMinRaw\":%.4f,\"gainMaxRaw\":%.4f}",
        rb.idx,
        rb.type,
        json_str(rb.typeName),
        rb.enabled and "true" or "false",
        rb.freqParam,
        rb.gainParam,
        rb.bwParam,
        rb.freqHz,
        rb.gainDb,
        rb.gainRaw,
        rb.gainMinDb,
        rb.gainMaxDb,
        rb.bwOct,
        rb.freqNorm,
        rb.gainNorm,
        rb.bwNorm,
        rb.gainMinRaw,
        rb.gainMaxRaw
      )
      unified_bands[#unified_bands + 1] = {
        idx = rb.idx,
        slot = rb.slot,
        enabled = rb.enabled,
        typeName = rb.typeName,
        rawTypeLabel = rb.typeName,
        shapeOptions = {},
        freqHz = rb.freqHz,
        gainDb = rb.gainDb,
        qOrBw = rb.bwOct,
        freqParam = rb.freqParam,
        gainParam = rb.gainParam,
        qParam = rb.bwParam,
        enableParam = nil,
        usedParam = nil,
        shapeParam = nil,
        freqNorm = rb.freqNorm,
        gainNorm = rb.gainNorm,
        qNorm = rb.bwNorm,
        freqFmt = rb.freqFmt,
        gainFmt = rb.gainFmt,
        qFmt = rb.bwFmt
      }
    end
    reaeq_json = string.format(
      "{\"bandCount\":%d,\"logScale\":%s,\"bands\":[%s]}",
      #rea_bands,
      is_log_scale and "true" or "false",
      table.concat(rea_bands_json, ",")
    )
    eq_json = serialize_eq_info_json({
      engine = "reaeq",
      qMode = "oct",
      minFreqHz = 20.0,
      maxFreqHz = 24000.0,
      minGainDb = -24.0,
      maxGainDb = 12.04,
      canAddBand = (#rea_bands < 24),
      canDeleteBand = (#rea_bands > 1),
      maxBands = 24,
      bands = unified_bands
    })
  else
    -- Universal third-party parametric EQ discovery across ALL parameters
    local generic_eq = inspect_generic_eq(track, fx_idx, fx_name)
    if generic_eq then
      eq_json = serialize_eq_info_json(generic_eq)
    else
      -- Core dynamics detection (Compressor, Gate/Expander, Limiter)
      local dyn = inspect_dynamics_plugin(track, fx_idx, fx_name)
      if dyn then
        dynamics_json = serialize_dynamics_json(dyn)
      end
    end
  end

  local err_json = (err_msg and err_msg ~= "") and json_str(err_msg) or "null"
  local payload = string.format(
    "{\"ts\":%d,\"seq\":%s,\"ti\":%d,\"fi\":%d,\"i\":%d,\"guid\":%s,\"n\":%s,\"en\":%s,\"pr\":%s,\"pc\":%d,\"pg\":%d,\"ps\":%d,\"wet\":%s,\"params\":[%s],\"bands\":[%s],\"reaeq\":%s,\"eq\":%s,\"dynamics\":%s,\"err\":%s}",
    now_ms(),
    json_str(seq_tag or ""),
    track_idx,
    reported_fx_idx,
    reported_fx_idx,
    json_str(fx_guid),
    json_str(fx_name or ""),
    enabled and "true" or "false",
    json_str(preset_name or ""),
    num_params,
    page,
    page_size,
    wet_json,
    table.concat(params_json, ","),
    table.concat(bands_json, ","),
    reaeq_json,
    eq_json,
    dynamics_json,
    err_json
  )
  reaper.SetExtState(SECTION, FX_INFO_KEY, payload, false)
end

local function parse_hex_color(hex)
  if not hex then return nil end
  local trimmed = tostring(hex):gsub("^%s+", ""):gsub("%s+$", ""):upper()
  local r_hex, g_hex, b_hex = trimmed:match("^#?([0-9A-F][0-9A-F])([0-9A-F][0-9A-F])([0-9A-F][0-9A-F])$")
  if not r_hex then return nil end
  return tonumber(r_hex, 16), tonumber(g_hex, 16), tonumber(b_hex, 16)
end

local function split_pipes(str)
  local parts = {}
  local start_idx = 1
  while true do
    local sep = str:find("|", start_idx, true)
    if not sep then
      parts[#parts + 1] = str:sub(start_idx)
      break
    end
    parts[#parts + 1] = str:sub(start_idx, sep - 1)
    start_idx = sep + 1
  end
  return parts
end

local function apply_reaeq_band_values(track, track_idx, fx_idx, band_idx, freq_str, gain_str, bw_str, enabled_str, seq, reported_user_idx)
  local base_p = band_idx * 3
  local freq_p = base_p
  local gain_p = base_p + 1
  local bw_p = base_p + 2
  local num_params = reaper.TrackFX_GetNumParams(track, fx_idx) or 0
  if bw_p >= num_params then return end

  local rea_bands = inspect_reaeq_bands(track, fx_idx)
  local is_log = detect_reaeq_log_scale(track, fx_idx, rea_bands)

  if freq_str ~= "-" and freq_str ~= "" then
    local target_hz = tonumber(freq_str)
    if target_hz then
      set_reaeq_freq_hz(track, fx_idx, freq_p, target_hz, is_log)
    end
  end

  if gain_str ~= "-" and gain_str ~= "" then
    local target_db = tonumber(gain_str)
    if target_db then
      local _, min_g, max_g = reaper.TrackFX_GetParam(track, fx_idx, gain_p)
      min_g = min_g or 0.0
      if max_g == nil or max_g <= 0.0 then max_g = 1.0 end
      local unity_raw = max_g / 4.0
      local linear_amp = (target_db <= -60.0) and 0.0 or (10.0 ^ (target_db / 20.0))
      local target_raw = math.max(min_g, math.min(max_g, linear_amp * unity_raw))
      reaper.TrackFX_SetParam(track, fx_idx, gain_p, target_raw)
    end
  end

  if bw_str ~= "-" and bw_str ~= "" then
    local target_bw = tonumber(bw_str)
    if target_bw then
      local _, min_b, max_b = reaper.TrackFX_GetParam(track, fx_idx, bw_p)
      min_b = min_b or 0.0
      if max_b == nil or max_b <= 0.0 then max_b = 1.0 end
      local target_raw_b = math.max(min_b, math.min(max_b, (target_bw / 4.0) * max_b))
      reaper.TrackFX_SetParam(track, fx_idx, bw_p, target_raw_b)
    end
  end

  if enabled_str and enabled_str ~= "-" and enabled_str ~= "" then
    local en_val = (enabled_str == "1" or enabled_str:lower() == "true") and "1" or "0"
    reaper.TrackFX_SetNamedConfigParm(track, fx_idx, "BANDENABLED" .. tostring(band_idx), en_val)
  end

  publish_reaeq_band_ack(track, track_idx, fx_idx, band_idx, freq_p, gain_p, bw_p, seq, reported_user_idx)
end

local function execute_command(raw_cmd)
  local parts = split_pipes(raw_cmd)
  if #parts < 1 then return end

  local known_actions = {
    RENAME = true,
    COLOR = true,
    ADD_FX = true,
    TOGGLE_FX = true,
    REMOVE_FX = true,
    LIST_FX = true,
    LIST_INSTALLED_FX = true,
    SET_TEMPO = true,
    GET_TIMELINE = true,
    GET_TIMELINE_PEAKS = true,
    SET_LOOP = true,
    CLEAR_LOOP = true,
    GET_FX_INFO = true,
    SET_FX_PARAM = true,
    SET_FX_CONFIG = true,
    FX_PRESET = true,
    SET_REAEQ_BAND = true,
    SET_REAEQ_BANDTYPE = true,
    ADD_REAEQ_BAND = true,
    DELETE_REAEQ_BAND = true,
    RESET_REAEQ_BAND = true,
    SET_EQ_BAND = true,
    ADD_EQ_BAND = true,
    DELETE_EQ_BAND = true,
    RESET_EQ_BAND = true,
    GET_INPUTS = true,
    SET_TRACK_INPUT = true,
    SET_AUTOMODE = true,
    SET_GLOBAL_AUTOMODE = true,
    RTA_ATTACH = true,
    RTA_DETACH = true,
    RTA_PING = true,
    SET_DYN_PARAM = true,
    GET_MARKERS = true,
    ADD_MARKER = true,
    ADD_REGION = true,
    EDIT_MARKER = true,
    DELETE_MARKER = true,
    STOP_REC_RETAKE = true,
    STOP_REC_NEW_TAKE = true,
    RUN_ACTION = true
  }

  local seq = ""
  local action, arg_offset
  if known_actions[parts[1]] then
    action = parts[1]
    arg_offset = 2
  else
    if #parts < 2 then return end
    seq = parts[1]
    if seq == last_seq then
      return
    end
    last_seq = seq
    action = parts[2]
    arg_offset = 3
  end

  -- Keep RTA watchdog alive whenever client interacts with FX or pings RTA
  if rta_state.active and (
    action == "RTA_PING"
    or action == "GET_FX_INFO"
    or action == "SET_FX_PARAM"
    or action == "SET_DYN_PARAM"
    or action == "SET_EQ_BAND"
    or action == "SET_REAEQ_BAND"
    or action == "TOGGLE_FX"
  ) then
    rta_state.last_ping = reaper.time_precise()
  end

  -- === RTA Audio Tap Commands ===

  if action == "RTA_PING" then
    return
  end

  if action == "RTA_ATTACH" then
    local track_idx = tonumber(parts[arg_offset])
    local target_fx_idx = tonumber(parts[arg_offset + 1]) or 0
    local position = parts[arg_offset + 2] or "post"
    local target_guid = parts[arg_offset + 3] or ""
    local ok, err_msg = attach_rta(track_idx, target_fx_idx, position, target_guid)
    if ok then
      publish_rta_data()
      publish_cmd_result(seq, true, "", string.format("\"pos\":%s", json_str(rta_state.position)))
    else
      publish_cmd_result(seq, false, err_msg or "Failed to attach RTA")
    end
    return
  end

  if action == "RTA_DETACH" then
    detach_rta()
    publish_cmd_result(seq, true, "")
    return
  end

  -- === Calibrated Dynamics Parameter Setter ===

  if action == "SET_DYN_PARAM" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local param_idx = tonumber(parts[arg_offset + 2])
    local target_val = tonumber(parts[arg_offset + 3])
    local unit_kind = (parts[arg_offset + 4] or "norm"):lower()
    local fallback_min = tonumber(parts[arg_offset + 5]) or 0.0
    local fallback_max = tonumber(parts[arg_offset + 6]) or 1.0
    local opt_guid = parts[arg_offset + 7] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx and param_idx and target_val then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      local norm_val = find_norm_for_dynamics_value(track, fx_idx, param_idx, target_val, unit_kind, fallback_min, fallback_max)
      reaper.TrackFX_SetParamNormalized(track, fx_idx, param_idx, norm_val)
      local actual = reaper.TrackFX_GetParamNormalized(track, fx_idx, param_idx) or norm_val
      local _, fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, param_idx, "")
      local parsed_val = parse_dynamics_unit_value(fmt, unit_kind) or target_val
      local ack = string.format(
        "{\"ts\":%d,\"seq\":%s,\"ti\":%d,\"fi\":%d,\"pi\":%d,\"v\":%.6f,\"f\":%s,\"val\":%.3f}",
        now_ms(),
        json_str(seq),
        track_idx,
        user_idx,
        param_idx,
        actual,
        json_str(fmt or ""),
        parsed_val
      )
      reaper.SetExtState(SECTION, FX_PARAM_ACK_KEY, ack, false)
    end
    return
  end

  -- === Complete Marker & Region CRUD ===

  if action == "GET_MARKERS" then
    publish_markers(seq)
    return
  end

  if action == "ADD_MARKER" then
    local pos_arg = tostring(parts[arg_offset] or "CUR"):gsub("^%s+", ""):gsub("%s+$", "")
    local name = parts[arg_offset + 1] or ""
    local color_arg = tostring(parts[arg_offset + 2] or "DEFAULT"):gsub("^%s+", ""):gsub("%s+$", ""):upper()
    local pos
    if pos_arg:upper() == "CUR" or pos_arg == "" then
      local ps = reaper.GetPlayState() or 0
      pos = ((ps & 1) ~= 0 or (ps & 4) ~= 0) and (reaper.GetPlayPosition() or 0.0) or (reaper.GetCursorPosition() or 0.0)
    else
      pos = math.max(0.0, tonumber(pos_arg) or 0.0)
    end
    local native_col = 0
    if color_arg ~= "DEFAULT" and color_arg ~= "0" and color_arg ~= "" then
      local r, g, b = parse_hex_color(color_arg)
      if r and g and b then
        native_col = reaper.ColorToNative(r, g, b) | 0x1000000
      end
    end
    reaper.Undo_BeginBlock()
    local new_id = reaper.AddProjectMarker2(0, false, pos, 0.0, name, -1, native_col)
    reaper.Undo_EndBlock("ReaMix: Add Marker", -1)
    publish_markers(seq)
    publish_cmd_result(seq, new_id ~= nil and new_id >= 0, (new_id and new_id >= 0) and "" or "Failed to add marker", string.format("\"id\":%d", new_id or -1))
    return
  end

  if action == "ADD_REGION" then
    local start_sec = math.max(0.0, tonumber(parts[arg_offset]) or 0.0)
    local end_sec = tonumber(parts[arg_offset + 1]) or (start_sec + 4.0)
    local name = parts[arg_offset + 2] or ""
    local color_arg = tostring(parts[arg_offset + 3] or "DEFAULT"):gsub("^%s+", ""):gsub("%s+$", ""):upper()
    if end_sec <= start_sec + 0.01 then
      publish_cmd_result(seq, false, "Region end must be after start (set a loop/time selection first).")
      return
    end
    local native_col = 0
    if color_arg ~= "DEFAULT" and color_arg ~= "0" and color_arg ~= "" then
      local r, g, b = parse_hex_color(color_arg)
      if r and g and b then
        native_col = reaper.ColorToNative(r, g, b) | 0x1000000
      end
    end
    reaper.Undo_BeginBlock()
    local new_id = reaper.AddProjectMarker2(0, true, start_sec, end_sec, name, -1, native_col)
    reaper.Undo_EndBlock("ReaMix: Add Region", -1)
    publish_markers(seq)
    publish_cmd_result(seq, new_id ~= nil and new_id >= 0, (new_id and new_id >= 0) and "" or "Failed to add region", string.format("\"id\":%d", new_id or -1))
    return
  end

  if action == "EDIT_MARKER" then
    local enum_idx = tonumber(parts[arg_offset])
    local is_rgn = (parts[arg_offset + 1] == "1" or tostring(parts[arg_offset + 1]):lower() == "true")
    local id_num = tonumber(parts[arg_offset + 2]) or -1
    local start_sec = math.max(0.0, tonumber(parts[arg_offset + 3]) or 0.0)
    local end_sec = math.max(start_sec, tonumber(parts[arg_offset + 4]) or start_sec)
    local new_name = parts[arg_offset + 5] or ""
    local color_arg = tostring(parts[arg_offset + 6] or "KEEP"):gsub("^%s+", ""):gsub("%s+$", ""):upper()

    if enum_idx == nil or enum_idx < 0 then
      publish_cmd_result(seq, false, "Invalid marker index.")
      return
    end

    local native_col = 0
    if color_arg == "DEFAULT" or color_arg == "0" then
      native_col = 0
    elseif color_arg == "KEEP" or color_arg == "" then
      local rv, _, _, _, _, _, cur_col = reaper.EnumProjectMarkers3(0, enum_idx)
      native_col = (rv ~= 0 and cur_col) and math.floor(cur_col) or 0
    else
      local r, g, b = parse_hex_color(color_arg)
      if r and g and b then
        native_col = reaper.ColorToNative(r, g, b) | 0x1000000
      end
    end

    local flags = (new_name == "") and 1 or 0
    reaper.Undo_BeginBlock()
    local ok = reaper.SetProjectMarkerByIndex2(0, enum_idx, is_rgn, start_sec, end_sec, id_num, new_name, native_col, flags)
    reaper.Undo_EndBlock("ReaMix: Edit Marker/Region", -1)
    publish_markers(seq)
    publish_cmd_result(seq, ok == true, ok and "" or "Failed to update marker/region.")
    return
  end

  if action == "DELETE_MARKER" then
    local enum_idx = tonumber(parts[arg_offset])
    if enum_idx == nil or enum_idx < 0 then
      publish_cmd_result(seq, false, "Invalid marker index.")
      return
    end
    reaper.Undo_BeginBlock()
    local ok = reaper.DeleteProjectMarkerByIndex(0, enum_idx)
    reaper.Undo_EndBlock("ReaMix: Delete Marker/Region", -1)
    publish_markers(seq)
    publish_cmd_result(seq, ok == true, ok and "" or "Failed to delete marker/region.")
    return
  end

  -- === Non-Blocking Recording Take Stacking & Deferred Restart ===

  if action == "STOP_REC_NEW_TAKE" then
    local target_pos = math.max(0.0, last_rec_start_pos or (reaper.GetCursorPosition() or 0.0))
    reaper.Main_OnCommand(40667, 0) -- Stop & Save All Recorded Media (zero PC popup)
    session_take_num = math.max(1, math.floor(session_take_num or 1)) + 1
    pending_restart_action = {
      execute_at = reaper.time_precise() + 0.12,
      target_pos = target_pos,
      kind = "new_take"
    }
    publish_state()
    publish_cmd_result(seq, true, "", string.format("\"takeNum\":%d", session_take_num))
    return
  end

  if action == "STOP_REC_RETAKE" then
    local target_pos = math.max(0.0, last_rec_start_pos or (reaper.GetCursorPosition() or 0.0))
    reaper.Main_OnCommand(40668, 0) -- Stop & Delete All Recorded Media (zero PC popup)
    pending_restart_action = {
      execute_at = reaper.time_precise() + 0.12,
      target_pos = target_pos,
      kind = "retake"
    }
    publish_state()
    publish_cmd_result(seq, true, "", string.format("\"takeNum\":%d", math.max(1, math.floor(session_take_num or 1))))
    return
  end

  -- === Universal Custom REAPER Action Runner (Numeric IDs & Named SWS/Script Commands) ===

  if action == "RUN_ACTION" then
    local raw_id = tostring(parts[arg_offset] or ""):gsub("^%s+", ""):gsub("%s+$", "")
    if raw_id == "" then
      publish_cmd_result(seq, false, "Unknown REAPER Action ID")
      return
    end
    local cmd_id = tonumber(raw_id)
    if cmd_id ~= nil then
      cmd_id = math.floor(cmd_id)
    elseif reaper.NamedCommandLookup then
      cmd_id = reaper.NamedCommandLookup(raw_id) or 0
    else
      cmd_id = 0
    end
    if cmd_id == nil or cmd_id == 0 then
      publish_cmd_result(seq, false, "Unknown REAPER Action ID")
      return
    end
    reaper.Main_OnCommand(cmd_id, 0)
    local tog = (reaper.GetToggleCommandState and reaper.GetToggleCommandState(cmd_id)) or -1
    publish_state()
    publish_cmd_result(seq, true, "", string.format("\"cmd\":%d,\"toggle\":%d", cmd_id, math.floor(tog)))
    return
  end

  -- === Automation Modes ===

  if action == "SET_AUTOMODE" then
    local track_idx = tonumber(parts[arg_offset])
    local mode = tonumber(parts[arg_offset + 1])
    local track = get_track(track_idx)
    if track and mode ~= nil and math.floor(mode) == mode and mode >= 0 and mode <= 5 then
      reaper.Undo_BeginBlock()
      reaper.SetTrackAutomationMode(track, mode)
      reaper.Undo_EndBlock("ReaMix: Set Track Automation Mode", -1)
      publish_state()
      publish_cmd_result(seq, true, "")
    else
      publish_cmd_result(seq, false, "Invalid track index or automation mode (expected 0..5).")
    end
    return
  end

  if action == "SET_GLOBAL_AUTOMODE" then
    local mode = tonumber(parts[arg_offset])
    if reaper.SetGlobalAutomationOverride and mode ~= nil and math.floor(mode) == mode and mode >= -1 and mode <= 6 then
      reaper.Undo_BeginBlock()
      reaper.SetGlobalAutomationOverride(mode)
      reaper.Undo_EndBlock("ReaMix: Set Global Automation Override", -1)
      publish_state()
      publish_cmd_result(seq, true, "")
    else
      publish_cmd_result(seq, false, "Invalid global automation override mode (expected -1..6).")
    end
    return
  end

  -- === Automatic Installed Plugin Catalog ===

  if action == "LIST_INSTALLED_FX" then
    local query = parts[arg_offset] or ""
    local fmt_filter = parts[arg_offset + 1] or "ALL"
    local page = tonumber(parts[arg_offset + 2]) or 0
    local page_size = tonumber(parts[arg_offset + 3]) or 40
    local force_refresh = (parts[arg_offset + 4] == "1")
    publish_installed_fx(query, fmt_filter, page, page_size, force_refresh, seq)
    publish_cmd_result(seq, true, "")
    return
  end

  -- === Universal Third-Party + ReaEQ Band Commands ===

  if action == "SET_EQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local slot_idx = tonumber(parts[arg_offset + 2])
    local freq_str = parts[arg_offset + 3] or "-"
    local gain_str = parts[arg_offset + 4] or "-"
    local q_str = parts[arg_offset + 5] or "-"
    local enabled_str = parts[arg_offset + 6] or "-"
    local shape_norm_str = parts[arg_offset + 7] or "-"
    local opt_guid = parts[arg_offset + 8] or ""

    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if not track or not fx_idx or not slot_idx or slot_idx < 1 then
      publish_cmd_result(seq, false, "Invalid track/FX/slot index.")
      return
    end
    local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx

    local _, fx_name = reaper.TrackFX_GetFXName(track, fx_idx, "")
    if fx_name and fx_name:lower():find("reaeq", 1, true) then
      apply_reaeq_band_values(track, track_idx, fx_idx, slot_idx - 1, freq_str, gain_str, q_str, enabled_str, seq, user_idx)
      if enabled_str ~= "-" and enabled_str ~= "" then
        publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
      end
      return
    end

    local struct = scan_generic_eq_structure(track, fx_idx, fx_name)
    local s = find_generic_slot(struct, slot_idx)
    if not struct or not s then
      publish_cmd_result(seq, false, "EQ band slot not found: " .. tostring(slot_idx))
      return
    end

    local structural_change = false
    if freq_str ~= "-" and freq_str ~= "" and s.freqParam ~= nil then
      local target_hz = tonumber(freq_str)
      if target_hz then
        local best_n = find_norm_for_target_value(
          track, fx_idx, s.freqParam, target_hz, "freq", struct.minFreqHz, struct.maxFreqHz
        )
        reaper.TrackFX_SetParamNormalized(track, fx_idx, s.freqParam, best_n)
      end
    end

    if gain_str ~= "-" and gain_str ~= "" and s.gainParam ~= nil then
      local target_db = tonumber(gain_str)
      if target_db then
        local best_n = find_norm_for_target_value(
          track, fx_idx, s.gainParam, target_db, "gain", struct.minGainDb, struct.maxGainDb
        )
        reaper.TrackFX_SetParamNormalized(track, fx_idx, s.gainParam, best_n)
      end
    end

    if q_str ~= "-" and q_str ~= "" and s.qParam ~= nil then
      local target_q = tonumber(q_str)
      if target_q then
        local q_min = (struct.qMode == "oct") and 0.05 or 0.025
        local q_max = (struct.qMode == "oct") and 4.0 or 40.0
        local best_n = find_norm_for_target_value(track, fx_idx, s.qParam, target_q, "q", q_min, q_max)
        reaper.TrackFX_SetParamNormalized(track, fx_idx, s.qParam, best_n)
      end
    end

    if enabled_str ~= "-" and enabled_str ~= "" and s.enableParam ~= nil then
      local want_on = (enabled_str == "1" or enabled_str:lower() == "true")
      local norm_en = s.enableInvert and (want_on and 0.0 or 1.0) or (want_on and 1.0 or 0.0)
      reaper.TrackFX_SetParamNormalized(track, fx_idx, s.enableParam, norm_en)
      structural_change = true
    end

    if shape_norm_str ~= "-" and shape_norm_str ~= "" and s.shapeParam ~= nil then
      local sn = tonumber(shape_norm_str)
      if sn then
        reaper.TrackFX_SetParamNormalized(track, fx_idx, s.shapeParam, math.max(0.0, math.min(1.0, sn)))
        structural_change = true
      end
    end

    publish_generic_eq_band_ack(track, track_idx, fx_idx, s, struct, seq, user_idx)
    if structural_change then
      publish_cmd_result(seq, true, "")
      publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
    end
    return
  end

  if action == "ADD_EQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local band_type_arg = parts[arg_offset + 2] or "band"
    local freq_hz = tonumber(parts[arg_offset + 3]) or 1000.0
    local opt_guid = parts[arg_offset + 4] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if not track or not fx_idx then
      publish_cmd_result(seq, false, "Invalid track or FX index.")
      return
    end
    local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx

    local _, fx_name = reaper.TrackFX_GetFXName(track, fx_idx, "")
    if fx_name and fx_name:lower():find("reaeq", 1, true) then
      local num_code = tonumber(band_type_arg)
      local canonical = num_code and resolve_reaeq_type_name(nil, num_code) or band_type_arg
      local ok, err = modify_reaeq_bands_via_vst_chunk(track, fx_idx, "ADD", canonical, freq_hz)
      publish_cmd_result(seq, ok, err)
      publish_fx_info(track_idx, user_idx, 0, 32, seq, ok and "" or err, opt_guid)
      return
    end

    local struct = scan_generic_eq_structure(track, fx_idx, fx_name)
    if not struct then
      publish_cmd_result(seq, false, "Plugin does not expose parametric EQ bands.")
      return
    end

    local target_slot = nil
    if struct.hasUsedParam then
      for _, s in ipairs(struct.slots) do
        if s.usedParam ~= nil then
          local u = reaper.TrackFX_GetParamNormalized(track, fx_idx, s.usedParam) or 0.0
          if u < 0.5 then
            target_slot = s
            break
          end
        end
      end
      if not target_slot then
        publish_cmd_result(seq, false, "Maximum band count reached for this EQ plugin.")
        publish_fx_info(track_idx, user_idx, 0, 32, seq, "Maximum band count reached.", opt_guid)
        return
      end
    else
      -- Fixed-band EQ fallback: enable the first currently disabled band
      for _, s in ipairs(struct.slots) do
        if s.enableParam ~= nil then
          local ev = reaper.TrackFX_GetParamNormalized(track, fx_idx, s.enableParam) or 1.0
          local is_on = s.enableInvert and (ev < 0.5) or (ev >= 0.5)
          if not is_on then
            target_slot = s
            break
          end
        end
      end
      if not target_slot then
        publish_cmd_result(seq, false, "All fixed bands on this EQ are already active.")
        publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
        return
      end
    end

    local canonical_req = tostring(band_type_arg or "band"):lower()
    reaper.Undo_BeginBlock()
    if target_slot.usedParam ~= nil then
      reaper.TrackFX_SetParamNormalized(track, fx_idx, target_slot.usedParam, 1.0)
    end
    if target_slot.enableParam ~= nil then
      reaper.TrackFX_SetParamNormalized(track, fx_idx, target_slot.enableParam, target_slot.enableInvert and 0.0 or 1.0)
    end
    if target_slot.shapeParam ~= nil then
      local opts = discover_shape_options(track, fx_idx, fx_name, target_slot.shapeParam)
      for _, o in ipairs(opts) do
        if o.typeName == canonical_req then
          reaper.TrackFX_SetParamNormalized(track, fx_idx, target_slot.shapeParam, o.norm)
          break
        end
      end
    end
    if target_slot.freqParam ~= nil then
      local fn = find_norm_for_target_value(
        track, fx_idx, target_slot.freqParam, freq_hz, "freq", struct.minFreqHz, struct.maxFreqHz
      )
      reaper.TrackFX_SetParamNormalized(track, fx_idx, target_slot.freqParam, fn)
    end
    if target_slot.gainParam ~= nil then
      local gn = find_norm_for_target_value(
        track, fx_idx, target_slot.gainParam, 0.0, "gain", struct.minGainDb, struct.maxGainDb
      )
      reaper.TrackFX_SetParamNormalized(track, fx_idx, target_slot.gainParam, gn)
    end
    if target_slot.qParam ~= nil then
      local qn = find_norm_for_target_value(
        track, fx_idx, target_slot.qParam, 1.0, "q",
        struct.qMode == "oct" and 0.05 or 0.025,
        struct.qMode == "oct" and 4.0 or 40.0
      )
      reaper.TrackFX_SetParamNormalized(track, fx_idx, target_slot.qParam, qn)
    end
    reaper.Undo_EndBlock("ReaMix: Add EQ Band", -1)

    publish_cmd_result(seq, true, "", string.format("\"slot\":%d", target_slot.slot))
    publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
    return
  end

  if action == "DELETE_EQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local slot_idx = tonumber(parts[arg_offset + 2])
    local opt_guid = parts[arg_offset + 3] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if not track or not fx_idx or not slot_idx or slot_idx < 1 then
      publish_cmd_result(seq, false, "Invalid track, FX, or band slot.")
      return
    end
    local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx

    local _, fx_name = reaper.TrackFX_GetFXName(track, fx_idx, "")
    if fx_name and fx_name:lower():find("reaeq", 1, true) then
      local ok, err = modify_reaeq_bands_via_vst_chunk(track, fx_idx, "DELETE", slot_idx - 1, nil)
      publish_cmd_result(seq, ok, err)
      publish_fx_info(track_idx, user_idx, 0, 32, seq, ok and "" or err, opt_guid)
      return
    end

    local struct = scan_generic_eq_structure(track, fx_idx, fx_name)
    local s = find_generic_slot(struct, slot_idx)
    if not struct or not s then
      publish_cmd_result(seq, false, "EQ band slot not found: " .. tostring(slot_idx))
      return
    end

    if s.usedParam ~= nil then
      reaper.Undo_BeginBlock()
      if s.gainParam ~= nil then
        local gn = find_norm_for_target_value(
          track, fx_idx, s.gainParam, 0.0, "gain", struct.minGainDb, struct.maxGainDb
        )
        reaper.TrackFX_SetParamNormalized(track, fx_idx, s.gainParam, gn)
      end
      reaper.TrackFX_SetParamNormalized(track, fx_idx, s.usedParam, 0.0)
      reaper.Undo_EndBlock("ReaMix: Delete EQ Band", -1)
      publish_cmd_result(seq, true, "")
      publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
    elseif s.enableParam ~= nil then
      reaper.Undo_BeginBlock()
      reaper.TrackFX_SetParamNormalized(track, fx_idx, s.enableParam, s.enableInvert and 1.0 or 0.0)
      reaper.Undo_EndBlock("ReaMix: Bypass EQ Band", -1)
      publish_cmd_result(seq, true, "")
      publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
    else
      publish_cmd_result(seq, false, "This EQ plugin does not support deleting bands.")
    end
    return
  end

  if action == "RESET_EQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local slot_idx = tonumber(parts[arg_offset + 2])
    local opt_guid = parts[arg_offset + 3] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if not track or not fx_idx or not slot_idx or slot_idx < 1 then
      publish_cmd_result(seq, false, "Invalid track, FX, or band slot.")
      return
    end
    local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx

    local _, fx_name = reaper.TrackFX_GetFXName(track, fx_idx, "")
    if fx_name and fx_name:lower():find("reaeq", 1, true) then
      local band_idx = slot_idx - 1
      local freq_p = band_idx * 3
      local gain_p = band_idx * 3 + 1
      local bw_p = band_idx * 3 + 2
      local num_params = reaper.TrackFX_GetNumParams(track, fx_idx) or 0
      if bw_p < num_params then
        local _, min_g, max_g = reaper.TrackFX_GetParam(track, fx_idx, gain_p)
        min_g = min_g or 0.0
        if max_g == nil or max_g <= 0.0 then max_g = 1.0 end
        local _, min_b, max_b = reaper.TrackFX_GetParam(track, fx_idx, bw_p)
        min_b = min_b or 0.0
        if max_b == nil or max_b <= 0.0 then max_b = 1.0 end
        reaper.Undo_BeginBlock()
        reaper.TrackFX_SetParam(track, fx_idx, gain_p, math.max(min_g, math.min(max_g, max_g / 4.0)))
        reaper.TrackFX_SetParam(track, fx_idx, bw_p, math.max(min_b, math.min(max_b, max_b / 4.0)))
        reaper.Undo_EndBlock("ReaMix: Reset ReaEQ Band", -1)
        publish_reaeq_band_ack(track, track_idx, fx_idx, band_idx, freq_p, gain_p, bw_p, seq, user_idx)
        publish_cmd_result(seq, true, "")
        publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
      end
      return
    end

    local struct = scan_generic_eq_structure(track, fx_idx, fx_name)
    local s = find_generic_slot(struct, slot_idx)
    if not struct or not s then
      publish_cmd_result(seq, false, "EQ band slot not found.")
      return
    end

    reaper.Undo_BeginBlock()
    if s.gainParam ~= nil then
      local gn = find_norm_for_target_value(
        track, fx_idx, s.gainParam, 0.0, "gain", struct.minGainDb, struct.maxGainDb
      )
      reaper.TrackFX_SetParamNormalized(track, fx_idx, s.gainParam, gn)
    end
    if s.qParam ~= nil then
      local qn = find_norm_for_target_value(
        track, fx_idx, s.qParam, 1.0, "q",
        struct.qMode == "oct" and 0.05 or 0.025,
        struct.qMode == "oct" and 4.0 or 40.0
      )
      reaper.TrackFX_SetParamNormalized(track, fx_idx, s.qParam, qn)
    end
    reaper.Undo_EndBlock("ReaMix: Reset EQ Band", -1)
    publish_generic_eq_band_ack(track, track_idx, fx_idx, s, struct, seq, user_idx)
    publish_cmd_result(seq, true, "")
    publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
    return
  end

  -- === Legacy ReaEQ Commands (Preserved 100% Backward Compatible) ===

  if action == "SET_REAEQ_BANDTYPE" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local band_idx = tonumber(parts[arg_offset + 2])
    local type_name = (parts[arg_offset + 3] or "band"):lower()
    local opt_guid = parts[arg_offset + 4] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx and band_idx and band_idx >= 0 then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      local target_int = canonical_type_to_reaeq_int(type_name)
      reaper.Undo_BeginBlock()
      reaper.TrackFX_SetNamedConfigParm(track, fx_idx, "BANDTYPE" .. tostring(band_idx), tostring(target_int))
      if type_name == "band" then
        local freq_p = band_idx * 3
        local _, pname = reaper.TrackFX_GetParamName(track, fx_idx, freq_p, "")
        if resolve_reaeq_type_name(pname, target_int) ~= "band" then
          reaper.TrackFX_SetNamedConfigParm(track, fx_idx, "BANDTYPE" .. tostring(band_idx), "2")
        end
      end
      reaper.Undo_EndBlock("ReaMix: Change ReaEQ Band Type", -1)
      publish_cmd_result(seq, true, "")
      publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
    else
      publish_cmd_result(seq, false, "Invalid track/FX/band index.")
    end
    return
  end

  if action == "SET_REAEQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local band_idx = tonumber(parts[arg_offset + 2])
    local freq_str = parts[arg_offset + 3] or "-"
    local gain_str = parts[arg_offset + 4] or "-"
    local bw_str = parts[arg_offset + 5] or "-"
    local opt_guid = parts[arg_offset + 6] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx and band_idx and band_idx >= 0 then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      apply_reaeq_band_values(track, track_idx, fx_idx, band_idx, freq_str, gain_str, bw_str, "-", seq, user_idx)
    end
    return
  end

  if action == "ADD_REAEQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local band_type_arg = parts[arg_offset + 2] or "band"
    local freq_hz = tonumber(parts[arg_offset + 3]) or 1000.0
    local opt_guid = parts[arg_offset + 4] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      local num_code = tonumber(band_type_arg)
      local canonical = num_code and resolve_reaeq_type_name(nil, num_code) or band_type_arg
      local ok, err = modify_reaeq_bands_via_vst_chunk(track, fx_idx, "ADD", canonical, freq_hz)
      publish_cmd_result(seq, ok, err)
      publish_fx_info(track_idx, user_idx, 0, 32, seq, ok and "" or err, opt_guid)
    else
      publish_cmd_result(seq, false, "Invalid track or FX index.")
    end
    return
  end

  if action == "DELETE_REAEQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local band_idx = tonumber(parts[arg_offset + 2])
    local opt_guid = parts[arg_offset + 3] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx and band_idx then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      local ok, err = modify_reaeq_bands_via_vst_chunk(track, fx_idx, "DELETE", band_idx, nil)
      publish_cmd_result(seq, ok, err)
      publish_fx_info(track_idx, user_idx, 0, 32, seq, ok and "" or err, opt_guid)
    else
      publish_cmd_result(seq, false, "Invalid track, FX, or band index.")
    end
    return
  end

  if action == "RESET_REAEQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local band_idx = tonumber(parts[arg_offset + 2])
    local opt_guid = parts[arg_offset + 3] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx and band_idx and band_idx >= 0 then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      local gain_p = band_idx * 3 + 1
      local bw_p = band_idx * 3 + 2
      local num_params = reaper.TrackFX_GetNumParams(track, fx_idx) or 0
      if bw_p < num_params then
        local freq_p = band_idx * 3
        local _, min_g, max_g = reaper.TrackFX_GetParam(track, fx_idx, gain_p)
        min_g = min_g or 0.0
        if max_g == nil or max_g <= 0.0 then max_g = 1.0 end
        local _, min_b, max_b = reaper.TrackFX_GetParam(track, fx_idx, bw_p)
        min_b = min_b or 0.0
        if max_b == nil or max_b <= 0.0 then max_b = 1.0 end
        reaper.Undo_BeginBlock()
        reaper.TrackFX_SetParam(track, fx_idx, gain_p, math.max(min_g, math.min(max_g, max_g / 4.0)))
        reaper.TrackFX_SetParam(track, fx_idx, bw_p, math.max(min_b, math.min(max_b, max_b / 4.0)))
        reaper.Undo_EndBlock("ReaMix: Reset ReaEQ Band", -1)
        publish_reaeq_band_ack(track, track_idx, fx_idx, band_idx, freq_p, gain_p, bw_p, seq, user_idx)
        publish_cmd_result(seq, true, "")
        publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
      end
    end
    return
  end

  -- === Recording Inputs ===

  if action == "GET_INPUTS" then
    publish_inputs(seq)
    publish_cmd_result(seq, true, "")
    return
  end

  if action == "SET_TRACK_INPUT" then
    local track_idx = tonumber(parts[arg_offset])
    local rec_input = tonumber(parts[arg_offset + 1])
    local track = (track_idx and track_idx >= 1) and get_track(track_idx) or nil
    local is_valid_input = rec_input ~= nil and math.floor(rec_input) == rec_input and (
      rec_input == -1 or (rec_input >= 0 and rec_input <= 16383)
    )
    if track and is_valid_input then
      reaper.Undo_BeginBlock()
      reaper.SetMediaTrackInfo_Value(track, "I_RECINPUT", rec_input)
      reaper.Undo_EndBlock("Set Track Input", -1)
      publish_inputs(seq)
      publish_cmd_result(seq, true, "")
    else
      publish_cmd_result(seq, false, "Invalid track index or I_RECINPUT value.")
    end
    return
  end

  -- === Timeline & Loop ===

  if action == "GET_TIMELINE" then
    local vs = tonumber(parts[arg_offset])
    local ve = tonumber(parts[arg_offset + 1])
    local tcols = tonumber(parts[arg_offset + 2])
    publish_timeline(vs, ve, tcols)
    return
  end

  if action == "GET_TIMELINE_PEAKS" then
    local vs = tonumber(parts[arg_offset]) or 0.0
    local ve = tonumber(parts[arg_offset + 1]) or (vs + 30.0)
    local tcols = tonumber(parts[arg_offset + 2]) or 360
    publish_timeline_peaks(vs, ve, tcols, seq)
    return
  end

  if action == "SET_LOOP" then
    local start_sec = tonumber(parts[arg_offset])
    local end_sec = tonumber(parts[arg_offset + 1])
    if start_sec and end_sec then
      if start_sec < 0 then start_sec = 0 end
      if end_sec < start_sec then
        local tmp = start_sec
        start_sec = end_sec
        end_sec = tmp
      end
      reaper.Undo_BeginBlock()
      reaper.GetSet_LoopTimeRange(true, true, start_sec, end_sec, false)
      reaper.Undo_EndBlock("ReaMix: Set Loop Range", -1)
      publish_timeline()
    end
    return
  end

  if action == "CLEAR_LOOP" then
    reaper.Undo_BeginBlock()
    reaper.GetSet_LoopTimeRange(true, true, 0, 0, false)
    reaper.Undo_EndBlock("ReaMix: Clear Loop Range", -1)
    publish_timeline()
    return
  end

  -- === Generic FX Inspection, Params & Presets ===

  if action == "GET_FX_INFO" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local page = tonumber(parts[arg_offset + 2]) or 0
    local page_size = tonumber(parts[arg_offset + 3]) or 32
    local opt_guid = parts[arg_offset + 4] or ""
    if track_idx and fx_idx then
      publish_fx_info(track_idx, fx_idx, page, page_size, seq, "", opt_guid)
    end
    return
  end

  if action == "SET_FX_PARAM" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local param_idx = tonumber(parts[arg_offset + 2])
    local norm_val = tonumber(parts[arg_offset + 3])
    local opt_guid = parts[arg_offset + 4] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx and param_idx and norm_val then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      if norm_val < 0.0 then norm_val = 0.0 end
      if norm_val > 1.0 then norm_val = 1.0 end
      reaper.TrackFX_SetParamNormalized(track, fx_idx, param_idx, norm_val)
      local actual = reaper.TrackFX_GetParamNormalized(track, fx_idx, param_idx) or norm_val
      local _, fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, param_idx, "")
      local ack = string.format(
        "{\"ts\":%d,\"seq\":%s,\"ti\":%d,\"fi\":%d,\"pi\":%d,\"v\":%.6f,\"f\":%s}",
        now_ms(),
        json_str(seq),
        track_idx,
        user_idx,
        param_idx,
        actual,
        json_str(fmt or "")
      )
      reaper.SetExtState(SECTION, FX_PARAM_ACK_KEY, ack, false)
    end
    return
  end

  if action == "SET_FX_CONFIG" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local parm_name = parts[arg_offset + 2] or ""
    local parm_val = parts[arg_offset + 3] or ""
    local opt_guid = parts[arg_offset + 4] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx and parm_name ~= "" then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      reaper.Undo_BeginBlock()
      reaper.TrackFX_SetNamedConfigParm(track, fx_idx, parm_name, parm_val)
      reaper.Undo_EndBlock("ReaMix: Set FX Config " .. parm_name, -1)
      publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
    end
    return
  end

  if action == "FX_PRESET" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local delta = tonumber(parts[arg_offset + 2]) or 1
    local opt_guid = parts[arg_offset + 3] or ""
    local track = get_track(track_idx)
    local fx_idx = track and resolve_physical_fx_index(track, raw_fx_idx, opt_guid) or nil
    if track and fx_idx then
      local user_idx = get_user_fx_index_for_physical(track, fx_idx) or raw_fx_idx
      reaper.Undo_BeginBlock()
      reaper.TrackFX_NavigatePresets(track, fx_idx, delta)
      reaper.Undo_EndBlock("ReaMix: Navigate FX Preset", -1)
      publish_fx_info(track_idx, user_idx, 0, 32, seq, "", opt_guid)
    end
    return
  end

  -- === Track FX Chain & Track Properties ===

  if action == "LIST_FX" then
    local track_idx = tonumber(parts[arg_offset])
    if track_idx then
      publish_fx_list(track_idx)
    end
    return
  end

  if action == "RENAME" then
    local track_idx = tonumber(parts[arg_offset])
    local new_name = parts[arg_offset + 1] or ""
    local track = get_track(track_idx)
    if track then
      reaper.Undo_BeginBlock()
      reaper.GetSetMediaTrackInfo_String(track, "P_NAME", new_name, true)
      reaper.Undo_EndBlock("ReaMix: Rename Track", -1)
    end
    return
  end

  if action == "COLOR" then
    local track_idx = tonumber(parts[arg_offset])
    local color_arg = tostring(parts[arg_offset + 1] or ""):gsub("^%s+", ""):gsub("%s+$", ""):upper()
    local track = get_track(track_idx)
    if not track then
      publish_cmd_result(seq, false, "Track not found")
      return
    end

    if color_arg == "DEFAULT" or color_arg == "0" then
      reaper.Undo_BeginBlock()
      reaper.SetMediaTrackInfo_Value(track, "I_CUSTOMCOLOR", 0)
      reaper.Undo_EndBlock("ReaMix: Reset Track Color", -1)
      publish_state()
      publish_cmd_result(seq, true, "", "\"color\":\"\"")
      return
    end

    if color_arg == "RANDOM" then
      local r, g, b = pick_random_studio_rgb(track)
      local hex_out = string.format("#%02X%02X%02X", r, g, b)
      reaper.Undo_BeginBlock()
      reaper.SetTrackColor(track, reaper.ColorToNative(r, g, b))
      reaper.Undo_EndBlock("ReaMix: Set Random Track Color", -1)
      publish_state()
      publish_cmd_result(seq, true, "", string.format("\"color\":%s", json_str(hex_out)))
      return
    end

    local r, g, b = parse_hex_color(color_arg)
    if r and g and b then
      local hex_out = string.format("#%02X%02X%02X", r, g, b)
      reaper.Undo_BeginBlock()
      reaper.SetTrackColor(track, reaper.ColorToNative(r, g, b))
      reaper.Undo_EndBlock("ReaMix: Set Track Color", -1)
      publish_state()
      publish_cmd_result(seq, true, "", string.format("\"color\":%s", json_str(hex_out)))
      return
    end

    publish_cmd_result(seq, false, "Invalid color value")
    return
  end

  if action == "ADD_FX" then
    local track_idx = tonumber(parts[arg_offset])
    local plugin_name = parts[arg_offset + 1] or ""
    local track = get_track(track_idx)
    if track and plugin_name ~= "" then
      local cached_meta = installed_fx_by_id[plugin_name]
      reaper.Undo_BeginBlock()
      local added_idx = reaper.TrackFX_AddByName(track, plugin_name, false, -1)
      if (added_idx == nil or added_idx < 0) and cached_meta and cached_meta.alt and cached_meta.alt ~= "" then
        added_idx = reaper.TrackFX_AddByName(track, cached_meta.alt, false, -1)
      end
      if (added_idx == nil or added_idx < 0) then
        local alt_src = (cached_meta and cached_meta.alt) or plugin_name
        local stripped = alt_src:match("^[%w]+:%s*(.+)$")
        if stripped and stripped ~= "" then
          added_idx = reaper.TrackFX_AddByName(track, stripped, false, -1)
        end
      end
      if (added_idx == nil or added_idx < 0) and cached_meta and cached_meta.n and cached_meta.n ~= "" then
        added_idx = reaper.TrackFX_AddByName(track, cached_meta.n, false, -1)
      end
      reaper.Undo_EndBlock("ReaMix: Add FX " .. ((cached_meta and cached_meta.n) or plugin_name), -1)
      publish_fx_list(track_idx)
      if added_idx ~= nil and added_idx >= 0 then
        local user_added_idx = get_user_fx_index_for_physical(track, added_idx) or added_idx
        local added_guid = (reaper.TrackFX_GetFXGUID and reaper.TrackFX_GetFXGUID(track, added_idx)) or ""
        local _, added_name = reaper.TrackFX_GetFXName(track, added_idx, "")
        local clean_added, _, _ = clean_plugin_display_name(added_name or (cached_meta and cached_meta.n) or plugin_name, plugin_name)
        publish_cmd_result(
          seq,
          true,
          "",
          string.format("\"fxIdx\":%d,\"guid\":%s,\"name\":%s", user_added_idx, json_str(added_guid), json_str(clean_added or added_name or plugin_name))
        )
      else
        local clean_err, _, _ = clean_plugin_display_name((cached_meta and cached_meta.n) or plugin_name, plugin_name)
        publish_cmd_result(seq, false, "Could not load plugin: " .. (clean_err or plugin_name))
      end
    else
      publish_cmd_result(seq, false, "Invalid track index or empty plugin name.")
    end
    return
  end

  if action == "TOGGLE_FX" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local opt_guid = parts[arg_offset + 2] or ""
    local track = get_track(track_idx)
    if not track then
      publish_cmd_result(seq, false, "Track not found")
      return
    end
    local phys_idx = resolve_physical_fx_index(track, raw_fx_idx, opt_guid)
    if phys_idx == nil then
      publish_cmd_result(seq, false, "FX not found")
      return
    end
    if is_rta_fx(track, phys_idx) then
      publish_cmd_result(seq, false, "Refused to modify internal RTA helper")
      return
    end
    reaper.Undo_BeginBlock()
    local currently_enabled = reaper.TrackFX_GetEnabled(track, phys_idx)
    reaper.TrackFX_SetEnabled(track, phys_idx, not currently_enabled)
    reaper.Undo_EndBlock("ReaMix: Toggle FX Bypass", -1)
    local confirmed_enabled = reaper.TrackFX_GetEnabled(track, phys_idx)
    local user_idx = get_user_fx_index_for_physical(track, phys_idx) or raw_fx_idx or 0
    local fx_guid = (reaper.TrackFX_GetFXGUID and reaper.TrackFX_GetFXGUID(track, phys_idx)) or ""
    publish_fx_list(track_idx)
    publish_cmd_result(
      seq,
      true,
      "",
      string.format("\"enabled\":%s,\"i\":%d,\"guid\":%s", confirmed_enabled and "true" or "false", user_idx, json_str(fx_guid))
    )
    return
  end

  if action == "REMOVE_FX" then
    local track_idx = tonumber(parts[arg_offset])
    local raw_fx_idx = tonumber(parts[arg_offset + 1])
    local opt_guid = parts[arg_offset + 2] or ""
    local track = get_track(track_idx)
    if not track then
      publish_cmd_result(seq, false, "Track not found")
      return
    end
    local phys_idx = resolve_physical_fx_index(track, raw_fx_idx, opt_guid)
    if phys_idx == nil then
      publish_cmd_result(seq, false, "FX not found")
      return
    end
    if is_rta_fx(track, phys_idx) then
      publish_cmd_result(seq, false, "Refused to modify internal RTA helper")
      return
    end
    reaper.Undo_BeginBlock()
    reaper.TrackFX_Delete(track, phys_idx)
    reaper.Undo_EndBlock("ReaMix: Remove FX", -1)
    publish_fx_list(track_idx)
    publish_cmd_result(seq, true, "")
    return
  end

  if action == "SET_TEMPO" then
    local bpm = tonumber(parts[arg_offset])
    if bpm then
      if bpm < 20.0 then bpm = 20.0 end
      if bpm > 400.0 then bpm = 400.0 end
      reaper.Undo_BeginBlock()
      reaper.SetCurrentBPM(0, bpm, true)
      reaper.Undo_EndBlock(string.format("ReaMix: Set Tempo %.2f BPM", bpm), -1)
      publish_state()
    end
    return
  end
end

local function loop()
  -- Yield cleanly if a newer ReaMix_Bridge.lua instance has taken over
  if reaper.GetExtState(SECTION, INSTANCE_KEY) ~= INSTANCE_TOKEN then
    return
  end

  local now = reaper.time_precise()

  -- Safe deferred restart queue (+120ms after 40667/40668 so REAPER closes WAV files cleanly before rolling next take)
  if pending_restart_action ~= nil and now >= pending_restart_action.execute_at then
    local job = pending_restart_action
    pending_restart_action = nil
    local target_pos = math.max(0.0, job.target_pos or 0.0)
    reaper.SetEditCurPos(target_pos, true, false)
    reaper.Main_OnCommand(1013, 0) -- Transport: Record
    was_recording = true
    pcall(publish_state)
  end

  -- Track recording start cursor & active session take number
  local ps = reaper.GetPlayState() or 0
  local is_rec_now = (ps & 4) ~= 0
  local cur_edit_pos = reaper.GetCursorPosition() or 0.0
  if is_rec_now and not was_recording then
    if pending_restart_action == nil then
      local play_pos = ((ps & 1) ~= 0 and reaper.GetPlayPosition) and (reaper.GetPlayPosition() or cur_edit_pos) or cur_edit_pos
      local start_pos = math.max(0.0, (math.abs(play_pos - cur_edit_pos) > 0.25) and play_pos or cur_edit_pos)
      if math.abs(start_pos - last_rec_start_pos) > 0.25 then
        session_take_num = 1
      end
      last_rec_start_pos = start_pos
    end
    was_recording = true
  elseif not is_rec_now and was_recording then
    was_recording = false
    if pending_restart_action == nil then
      session_take_num = 1
    end
  elseif not is_rec_now and pending_restart_action == nil and session_take_num > 1 then
    if math.abs(cur_edit_pos - last_rec_start_pos) > 0.25 then
      session_take_num = 1
    end
  end

  local raw_cmd = reaper.GetExtState(SECTION, CMD_KEY)
  if raw_cmd and raw_cmd ~= "" then
    reaper.SetExtState(SECTION, CMD_KEY, "", false)
    pcall(execute_command, raw_cmd)
  end

  now = reaper.time_precise()
  if (now - last_state_publish) >= STATE_INTERVAL_SEC then
    last_state_publish = now
    pcall(publish_state)
  end

  -- Fast RTA spectrum & GR telemetry while attached + 4.5s inactivity auto-cleanup watchdog
  if rta_state.active then
    if (now - rta_state.last_ping) > RTA_WATCHDOG_TIMEOUT_SEC then
      pcall(detach_rta)
    elseif (now - rta_state.last_publish) >= RTA_INTERVAL_SEC then
      rta_state.last_publish = now
      pcall(publish_rta_data)
    end
  end

  reaper.defer(loop)
end

reaper.atexit(function()
  pcall(detach_rta)
  if reaper.GetExtState(SECTION, INSTANCE_KEY) == INSTANCE_TOKEN then
    reaper.SetExtState(SECTION, STATE_KEY, "{\"status\":\"offline\",\"v\":\"" .. BRIDGE_VERSION .. "\"}", false)
  end
end)

publish_state()
loop()
