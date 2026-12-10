-- ReaMix_Bridge.lua (v2.6)
-- Companion background ReaScript for ReaMix Remote (Android)
-- Communicates over REAPER's existing built-in Web Control Interface (WebRC)
-- using native EXTSTATE commands — zero extra network ports or servers required.
--
-- Features (v2.6):
--   - Track Rename, Exact RGB Color, FX Chain List / Add / Bypass / Remove
--   - Track Recording Input Discovery & Assignment (Audio Mono, Audio Stereo, MIDI Device & Channel, None)
--   - Live Project Tempo (BPM) & Time Signature Telemetry + Direct BPM Control
--   - Arrangement Timeline Data (Tracks, Media Item Clips, Loop Range) & Loop Control
--   - Live FX Parameter Inspection, Real-Time Editing, Preset Navigation
--   - Calibrated ReaEQ v7 Engine:
--       * Canonical typeName derived from TrackFX_GetParamName + REAPER v7 BANDTYPE enum (8 = Band)
--       * Auto-scaled Gain (maxG / 4.0) & Bandwidth (4.0 / maxB) working identically for maxval = 1.0 or 4.0
--       * Native TrackFX_GetNamedConfigParm / SetNamedConfigParm("vst_chunk") Add & Delete Band
--       * Explicit cmd_result JSON reporting (zero silent failures) & version telemetry ("v":"2.6")
--
-- Installation / Upgrade:
--   1. Save this file to your REAPER Scripts folder (replacing any older ReaMix_Bridge.lua).
--   2. In REAPER, open Actions > Show action list... > New action... > Load ReaScript...
--   3. Run "Script: ReaMix_Bridge.lua" (if updating, stop and restart the running instance).

local BRIDGE_VERSION = "2.6"
local SECTION = "ReaMix"
local CMD_KEY = "cmd"
local STATE_KEY = "state"
local FX_LIST_KEY = "fx_list"
local TIMELINE_KEY = "timeline_data"
local FX_INFO_KEY = "fx_info"
local FX_PARAM_ACK_KEY = "fx_param_ack"
local CMD_RESULT_KEY = "cmd_result"
local INPUTS_KEY = "inputs_data"
local INSTANCE_KEY = "instance_token"

-- Single-instance guard: terminates any older defer loop cleanly (even across __startup.lua + SWS)
if reaper.set_action_options then
  reaper.set_action_options(1)
end
math.randomseed(math.floor(reaper.time_precise() * 1000000) % 2147483647)
local INSTANCE_TOKEN = string.format("%.6f_%d", reaper.time_precise(), math.random(100000, 999999))
reaper.SetExtState(SECTION, INSTANCE_KEY, INSTANCE_TOKEN, false)

local last_seq = ""
local last_state_publish = 0.0
local STATE_INTERVAL_SEC = 0.25
local MAX_TIMELINE_ITEMS = 250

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

local function publish_cmd_result(seq, ok, err_msg)
  local payload = string.format(
    "{\"seq\":%s,\"ok\":%s,\"err\":%s,\"ts\":%d}",
    json_str(seq or ""),
    ok and "true" or "false",
    json_str(err_msg or ""),
    now_ms()
  )
  reaper.SetExtState(SECTION, CMD_RESULT_KEY, payload, false)
end

local function native_color_to_hex(native_color)
  if not native_color or native_color == 0 then return "" end
  local r, g, b = reaper.ColorFromNative(native_color)
  return string.format("#%02X%02X%02X", r & 0xFF, g & 0xFF, b & 0xFF)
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

-- Parse first numeric value cleanly from a REAPER formatted parameter string (e.g. "0.80 oct", "1.20")
local function parse_formatted_number(fmt)
  if not fmt then return nil end
  local lower = tostring(fmt):lower():gsub(",", ".")
  return tonumber(lower:match("([-+]?%d+%.?%d*)"))
end

-- Parse numeric Hz cleanly from REAPER formatted frequency string (e.g. "61.5 Hz", "1.2 kHz", "100.0")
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

local function publish_reaeq_band_ack(track, track_idx, fx_idx, band_idx, freq_p, gain_p, bw_p, seq)
  local _, f_fmt = reaper.TrackFX_GetFormattedParamValue(track, fx_idx, freq_p, "")
  local act_hz = parse_formatted_freq_hz(f_fmt) or 1000.0
  local act_db, act_linear_amp = reaeq_read_gain_db(track, fx_idx, gain_p)
  local act_bw = reaeq_read_bw_oct(track, fx_idx, bw_p)

  local ack = string.format(
    "{\"ts\":%d,\"seq\":%s,\"ti\":%d,\"fi\":%d,\"bi\":%d,\"freqHz\":%.3f,\"gainDb\":%.3f,\"gainRaw\":%.6f,\"bwOct\":%.3f,\"ff\":%s,\"gf\":%s,\"bf\":%s}",
    now_ms(),
    json_str(seq or ""),
    track_idx,
    fx_idx,
    band_idx,
    act_hz,
    act_db,
    act_linear_amp,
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
      gainMaxRaw = max_g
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
-- Reads/writes ONLY raw ReaEQ state via TrackFX_GetNamedConfigParm / TrackFX_SetNamedConfigParm("vst_chunk")
-- so REAPER handles the <FXCHAIN> and VST wrapper headers automatically.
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

  -- Primary layout check at byte offset 1: int32 version, int32 bandCount, followed by bandCount * 33-byte structs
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
    -- Fallback signature scan matching expected_count + Band 0's (freqHz, linearGain = normGain0 * 4.0, bwOct)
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

  -- Preserve ALL header prefix bytes before bandCount and ALL footer bytes after the band array untouched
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

local function publish_fx_list(track_idx)
  local track = get_track(track_idx)
  if not track then
    reaper.SetExtState(SECTION, FX_LIST_KEY, tostring(track_idx or -1) .. "|0|", false)
    return
  end

  local count = reaper.TrackFX_GetCount(track)
  local items = {}
  for i = 0, count - 1 do
    local _, fx_name = reaper.TrackFX_GetFXName(track, i, "")
    local enabled = reaper.TrackFX_GetEnabled(track, i) and "1" or "0"
    items[#items + 1] = tostring(i) .. "~" .. enabled .. "~" .. sanitize_legacy_field(fx_name)
  end

  local payload = tostring(track_idx) .. "|" .. tostring(count) .. "|" .. table.concat(items, ";")
  reaper.SetExtState(SECTION, FX_LIST_KEY, payload, false)
end

local function publish_state()
  local bpm = reaper.Master_GetTempo()
  local cursor_pos = reaper.GetCursorPosition()
  local _, _, _, ts_num, ts_den = reaper.TimeMap_GetTimeSigAtTime(0, cursor_pos)
  if not ts_num or ts_num <= 0 then ts_num = 4 end
  if not ts_den or ts_den <= 0 then ts_den = 4 end

  local hb = now_ms()
  local payload = string.format(
    "{\"status\":\"online\",\"v\":%s,\"bpm\":%.2f,\"ts_num\":%d,\"ts_den\":%d,\"hb\":%d}",
    json_str(BRIDGE_VERSION),
    bpm,
    math.floor(ts_num),
    math.floor(ts_den),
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

local function publish_timeline()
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

          items_json[#items_json + 1] = string.format(
            "{\"p\":%.4f,\"l\":%.4f,\"m\":%s,\"c\":%s,\"n\":%s}",
            pos,
            len,
            muted and "true" or "false",
            json_str(item_col_hex),
            json_str(take_name)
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

local function publish_fx_info(track_idx, fx_idx, page, page_size, seq_tag, err_msg)
  local track = get_track(track_idx)
  if not track or fx_idx == nil or fx_idx < 0 or fx_idx >= reaper.TrackFX_GetCount(track) then
    reaper.SetExtState(SECTION, FX_INFO_KEY, "{\"error\":\"FX not found\"}", false)
    return
  end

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
  if fx_name and fx_name:lower():find("reaeq", 1, true) then
    local rea_bands = inspect_reaeq_bands(track, fx_idx)
    local is_log_scale = detect_reaeq_log_scale(track, fx_idx, rea_bands)
    local rea_bands_json = {}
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
    end
    reaeq_json = string.format(
      "{\"bandCount\":%d,\"logScale\":%s,\"bands\":[%s]}",
      #rea_bands,
      is_log_scale and "true" or "false",
      table.concat(rea_bands_json, ",")
    )
  end

  local err_json = (err_msg and err_msg ~= "") and json_str(err_msg) or "null"
  local payload = string.format(
    "{\"ts\":%d,\"seq\":%s,\"ti\":%d,\"fi\":%d,\"n\":%s,\"en\":%s,\"pr\":%s,\"pc\":%d,\"pg\":%d,\"ps\":%d,\"wet\":%s,\"params\":[%s],\"bands\":[%s],\"reaeq\":%s,\"err\":%s}",
    now_ms(),
    json_str(seq_tag or ""),
    track_idx,
    fx_idx,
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
    err_json
  )
  reaper.SetExtState(SECTION, FX_INFO_KEY, payload, false)
end

local function parse_hex_color(hex)
  if not hex then return nil end
  local clean = hex:gsub("^#", "")
  if #clean ~= 6 then return nil end
  local r = tonumber(clean:sub(1, 2), 16)
  local g = tonumber(clean:sub(3, 4), 16)
  local b = tonumber(clean:sub(5, 6), 16)
  if not r or not g or not b then return nil end
  return r, g, b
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
    SET_TEMPO = true,
    GET_TIMELINE = true,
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
    GET_INPUTS = true,
    SET_TRACK_INPUT = true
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

  if action == "SET_REAEQ_BANDTYPE" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local band_idx = tonumber(parts[arg_offset + 2])
    local type_name = (parts[arg_offset + 3] or "band"):lower()
    local track = get_track(track_idx)
    if track and fx_idx and band_idx and band_idx >= 0 then
      local target_int = canonical_type_to_reaeq_int(type_name)
      reaper.Undo_BeginBlock()
      reaper.TrackFX_SetNamedConfigParm(track, fx_idx, "BANDTYPE" .. tostring(band_idx), tostring(target_int))
      -- Verify standard "band" via TrackFX_GetParamName; if not Band, fallback to legacy code 2
      if type_name == "band" then
        local freq_p = band_idx * 3
        local _, pname = reaper.TrackFX_GetParamName(track, fx_idx, freq_p, "")
        if resolve_reaeq_type_name(pname, target_int) ~= "band" then
          reaper.TrackFX_SetNamedConfigParm(track, fx_idx, "BANDTYPE" .. tostring(band_idx), "2")
        end
      end
      reaper.Undo_EndBlock("ReaMix: Change ReaEQ Band Type", -1)
      publish_cmd_result(seq, true, "")
      publish_fx_info(track_idx, fx_idx, 0, 32, seq, "")
    else
      publish_cmd_result(seq, false, "Invalid track/FX/band index.")
    end
    return
  end

  if action == "SET_REAEQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local band_idx = tonumber(parts[arg_offset + 2])
    local freq_str = parts[arg_offset + 3] or "-"
    local gain_str = parts[arg_offset + 4] or "-"
    local bw_str = parts[arg_offset + 5] or "-"
    local track = get_track(track_idx)
    if track and fx_idx and band_idx and band_idx >= 0 then
      local base_p = band_idx * 3
      local freq_p = base_p
      local gain_p = base_p + 1
      local bw_p = base_p + 2
      local num_params = reaper.TrackFX_GetNumParams(track, fx_idx) or 0
      if bw_p < num_params then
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

        -- Read back exact auto-scaled Gain & Bandwidth and publish ack
        publish_reaeq_band_ack(track, track_idx, fx_idx, band_idx, freq_p, gain_p, bw_p, seq)
      end
    end
    return
  end

  if action == "ADD_REAEQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local band_type_arg = parts[arg_offset + 2] or "band"
    local freq_hz = tonumber(parts[arg_offset + 3]) or 1000.0
    local track = get_track(track_idx)
    if track and fx_idx then
      -- Accept either canonical typeName ("band", "low_shelf", ...) or legacy numeric code
      local num_code = tonumber(band_type_arg)
      local canonical = num_code and resolve_reaeq_type_name(nil, num_code) or band_type_arg
      local ok, err = modify_reaeq_bands_via_vst_chunk(track, fx_idx, "ADD", canonical, freq_hz)
      publish_cmd_result(seq, ok, err)
      publish_fx_info(track_idx, fx_idx, 0, 32, seq, ok and "" or err)
    else
      publish_cmd_result(seq, false, "Invalid track or FX index.")
    end
    return
  end

  if action == "DELETE_REAEQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local band_idx = tonumber(parts[arg_offset + 2])
    local track = get_track(track_idx)
    if track and fx_idx and band_idx then
      local ok, err = modify_reaeq_bands_via_vst_chunk(track, fx_idx, "DELETE", band_idx, nil)
      publish_cmd_result(seq, ok, err)
      publish_fx_info(track_idx, fx_idx, 0, 32, seq, ok and "" or err)
    else
      publish_cmd_result(seq, false, "Invalid track, FX, or band index.")
    end
    return
  end

  if action == "RESET_REAEQ_BAND" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local band_idx = tonumber(parts[arg_offset + 2])
    local track = get_track(track_idx)
    if track and fx_idx and band_idx and band_idx >= 0 then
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
        -- Auto-scaled defaults: maxG / 4.0 = exact 0.0 dB; maxB / 4.0 = exact 1.00 oct
        reaper.TrackFX_SetParam(track, fx_idx, gain_p, math.max(min_g, math.min(max_g, max_g / 4.0)))
        reaper.TrackFX_SetParam(track, fx_idx, bw_p, math.max(min_b, math.min(max_b, max_b / 4.0)))
        reaper.Undo_EndBlock("ReaMix: Reset ReaEQ Band", -1)
        publish_reaeq_band_ack(track, track_idx, fx_idx, band_idx, freq_p, gain_p, bw_p, seq)
        publish_cmd_result(seq, true, "")
        publish_fx_info(track_idx, fx_idx, 0, 32, seq, "")
      end
    end
    return
  end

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

  if action == "GET_TIMELINE" then
    publish_timeline()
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

  if action == "GET_FX_INFO" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local page = tonumber(parts[arg_offset + 2]) or 0
    local page_size = tonumber(parts[arg_offset + 3]) or 32
    if track_idx and fx_idx then
      publish_fx_info(track_idx, fx_idx, page, page_size, seq, "")
    end
    return
  end

  if action == "SET_FX_PARAM" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local param_idx = tonumber(parts[arg_offset + 2])
    local norm_val = tonumber(parts[arg_offset + 3])
    local track = get_track(track_idx)
    if track and fx_idx and param_idx and norm_val then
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
        fx_idx,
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
    local fx_idx = tonumber(parts[arg_offset + 1])
    local parm_name = parts[arg_offset + 2] or ""
    local parm_val = parts[arg_offset + 3] or ""
    local track = get_track(track_idx)
    if track and fx_idx and parm_name ~= "" then
      reaper.Undo_BeginBlock()
      reaper.TrackFX_SetNamedConfigParm(track, fx_idx, parm_name, parm_val)
      reaper.Undo_EndBlock("ReaMix: Set FX Config " .. parm_name, -1)
      publish_fx_info(track_idx, fx_idx, 0, 32, seq, "")
    end
    return
  end

  if action == "FX_PRESET" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local delta = tonumber(parts[arg_offset + 2]) or 1
    local track = get_track(track_idx)
    if track and fx_idx then
      reaper.Undo_BeginBlock()
      reaper.TrackFX_NavigatePresets(track, fx_idx, delta)
      reaper.Undo_EndBlock("ReaMix: Navigate FX Preset", -1)
      publish_fx_info(track_idx, fx_idx, 0, 32, seq, "")
    end
    return
  end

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
    local color_arg = (parts[arg_offset + 1] or ""):upper()
    local track = get_track(track_idx)
    if track then
      reaper.Undo_BeginBlock()
      if color_arg == "DEFAULT" or color_arg == "0" or color_arg == "" then
        reaper.SetMediaTrackInfo_Value(track, "I_CUSTOMCOLOR", 0)
      else
        local r, g, b = parse_hex_color(color_arg)
        if r and g and b then
          reaper.SetTrackColor(track, reaper.ColorToNative(r, g, b))
        end
      end
      reaper.Undo_EndBlock("ReaMix: Set Track Color", -1)
    end
    return
  end

  if action == "ADD_FX" then
    local track_idx = tonumber(parts[arg_offset])
    local plugin_name = parts[arg_offset + 1] or ""
    local track = get_track(track_idx)
    if track and plugin_name ~= "" then
      reaper.Undo_BeginBlock()
      reaper.TrackFX_AddByName(track, plugin_name, false, -1)
      reaper.Undo_EndBlock("ReaMix: Add FX " .. plugin_name, -1)
      publish_fx_list(track_idx)
    end
    return
  end

  if action == "TOGGLE_FX" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local track = get_track(track_idx)
    if track and fx_idx and fx_idx >= 0 and fx_idx < reaper.TrackFX_GetCount(track) then
      reaper.Undo_BeginBlock()
      local currently_enabled = reaper.TrackFX_GetEnabled(track, fx_idx)
      reaper.TrackFX_SetEnabled(track, fx_idx, not currently_enabled)
      reaper.Undo_EndBlock("ReaMix: Toggle FX Bypass", -1)
      publish_fx_list(track_idx)
    end
    return
  end

  if action == "REMOVE_FX" then
    local track_idx = tonumber(parts[arg_offset])
    local fx_idx = tonumber(parts[arg_offset + 1])
    local track = get_track(track_idx)
    if track and fx_idx and fx_idx >= 0 and fx_idx < reaper.TrackFX_GetCount(track) then
      reaper.Undo_BeginBlock()
      reaper.TrackFX_Delete(track, fx_idx)
      reaper.Undo_EndBlock("ReaMix: Remove FX", -1)
      publish_fx_list(track_idx)
    end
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

  local raw_cmd = reaper.GetExtState(SECTION, CMD_KEY)
  if raw_cmd and raw_cmd ~= "" then
    reaper.SetExtState(SECTION, CMD_KEY, "", false)
    pcall(execute_command, raw_cmd)
  end

  local now = reaper.time_precise()
  if (now - last_state_publish) >= STATE_INTERVAL_SEC then
    last_state_publish = now
    pcall(publish_state)
  end

  reaper.defer(loop)
end

reaper.atexit(function()
  if reaper.GetExtState(SECTION, INSTANCE_KEY) == INSTANCE_TOKEN then
    reaper.SetExtState(SECTION, STATE_KEY, "{\"status\":\"offline\",\"v\":\"" .. BRIDGE_VERSION .. "\"}", false)
  end
end)

publish_state()
loop()
