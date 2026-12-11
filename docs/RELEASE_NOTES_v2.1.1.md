# ReaMix Suite v2.1.1 — Universal EQ, Clean Plugin Browser, Automation, Exact Color Sync & Fullscreen Immersive Mode

**ReaMix Remote v2.1.1** (`versionCode = 4`), **ReaMix PC Companion v2.1.1**, and **`ReaMix_Bridge.lua` v2.8** bring universal third-party parametric EQ control, a clean installed plugin browser, per-track and global automation modes, OS-independent PC ↔ App track color sync, and true edge-to-edge Fullscreen Immersive Mode — all inside the Analog Studio Mixing Console theme.

## Highlights

### Universal Third-Party Parametric EQ (v2.1.0+)
- Live CRT frequency-response curve and draggable band nodes for both **ReaEQ** (native `vst_chunk` Add/Delete Band) and third-party parametric EQs (**FabFilter Pro-Q 4 / Pro-Q 3**, **Kirchhoff-EQ**, **TDR Nova**, **Waves F6**, etc.).
- Automatic Q vs. octave bandwidth detection, dynamic filter shapes, `±12` / `±18` / `±30 dB` graph scales, and anti-jump parameter locking.

### Clean Installed Plugin Browser (Fixed in v2.1.1)
- Scans all installed **VST3**, **VST**, **CLAP**, **AU**, and **JSFX** plugins on your PC with instant search, format tabs, Favorites, and Recent history.
- Fixed `reaper.EnumInstalledFX` argument order and added strict display-name sanitization in both Lua (`v2.8`) and Android (`PluginNameSanitizer`) so plugin lists, favorites, recents, and `"Added <name>"` notifications show clean plugin names & vendors only — zero file paths or extensions.

### Track & Global Automation Modes (v2.1.0+)
- Hardware-styled **Automation Mode** badges on channel strips (`TRIM`, `READ`, `TCH`, `WRT`, `LTCH`, `PRV`), Track Inspector picker, and **Global Automation Override** control in the top transport bar.

### Exact PC ↔ App Track Color Sync & Random Color Fix (v2.1.1)
- `ReaMix_Bridge.lua` v2.8 exports OS-independent `#RRGGBB` track colors (`tc`) via `GetTrackColor` + `ColorFromNative`, eliminating Windows BGR vs. macOS RGB mismatches.
- Upgraded `COLOR` bridge command (`DEFAULT`, `RANDOM`, and strict `#RRGGBB`) with 700 ms optimistic cooldown so custom colors and **Random Color** match REAPER accurately.

### True Fullscreen Immersive Mode (v2.1.1)
- Edge-to-edge display cutout support with `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`, hiding Android status and navigation bars across the main mixer, timeline, EQ editor, dialogs, and bottom sheets.
- Configurable **Fullscreen Immersive Mode** toggle in **Connection & Settings** (enabled by default).

## Included Release Assets
- **`ReaMix_Remote.apk`** — Signed Android 8.0+ Release APK (`com.biberzahi.reamixremote`, `v2.1.1`)
- **`ReaMix_Companion.exe`** — Portable Windows 10/11 PC Companion (`v2.1.1`, bundling `ReaMix_Bridge.lua` v2.8)
- **`ReaMix_Bridge.lua`** — Standalone REAPER Companion Bridge Script (`v2.8`)
- **`SHA256SUMS.txt`** — SHA-256 verification checksums

> **Upgrade Note:** After installing or updating to `v2.1.1`, run **Apply Configuration to REAPER** in `ReaMix_Companion.exe` (or update `ReaMix_Bridge.lua` manually) and restart REAPER so `ReaMix_Bridge.lua` **v2.8** is active.
