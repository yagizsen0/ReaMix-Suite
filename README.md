<div align="center">

<img src="docs/images/reamix-logo.png" alt="ReaMix Logo" width="110" />

# ReaMix

**Wireless & USB Low-Latency Mobile Mixer, ReaEQ, Timeline & 1-Click PC Companion for Cockos REAPER**

**English** | [Türkçe](README.tr.md)

[![Latest Release](https://img.shields.io/github/v/release/yagizsen0/ReaMix-Suite?style=flat-square&color=00E5FF)](https://github.com/yagizsen0/ReaMix-Suite/releases)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Remote.apk)
[![Windows 10/11](https://img.shields.io/badge/Windows-10%20%2F%2011-0078D6?style=flat-square&logo=windows&logoColor=white)](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Companion.exe)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square)](LICENSE)
[![REAPER WebRC + Lua Bridge](https://img.shields.io/badge/REAPER-WebRC%20%2B%20Lua%20Bridge%20v2.11-FFB300?style=flat-square)](reaper_script/ReaMix_Bridge.lua)

<br />

<img src="docs/images/banner.png" alt="ReaMix Remote — Wireless & USB Studio Mixer for REAPER" width="100%" />

</div>

---

## Direct Downloads

Download the latest signed binaries directly from GitHub Releases — no build tools required:

| Component | Platform | Direct Download | Notes |
| --- | --- | --- | --- |
| **ReaMix Remote** | Android 8.0+ (ARM & Universal) | [**Download `ReaMix_Remote.apk`**](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Remote.apk) | Signed release APK (`com.biberzahi.reamixremote`, 16 KB aligned) |
| **ReaMix PC Companion** | Windows 10 / 11 (64-bit) | [**Download `ReaMix_Companion.exe`**](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Companion.exe) | Portable standalone EXE — 1-click REAPER setup, QR pairing & USB tunnel |
| **ReaMix Bridge Script** | REAPER (Manual / macOS / Linux) | [**Download `ReaMix_Bridge.lua`**](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Bridge.lua) | Bundled inside PC Companion; download directly for macOS/Linux/manual setup |

> Looking for older versions, release notes, or SHA-256 checksums? Visit [**All Releases & Changelog**](https://github.com/yagizsen0/ReaMix-Suite/releases).

---

## Screenshots

### Android App (`ReaMix Remote`)

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/android-mixer.png" alt="Android Studio Mixer Console" width="100%" />
      <br />
      <strong>Studio Mixer Console</strong> — Multi-touch faders, live peak-hold VU meters, input chips &amp; pinned Master fader
    </td>
    <td width="50%" align="center">
      <img src="docs/images/android-reaeq.png" alt="Interactive EQ with 4096-pt Live RTA Spectrum" width="100%" />
      <br />
      <strong>Universal Parametric EQ &amp; 4096-pt Live RTA</strong> — ReaEQ &amp; third-party EQs (Pro-Q 4, TDR Nova) with live 64-band RTA, +3 dB/oct tilt, independent dBFS axis &amp; Add/Delete Band
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/android-dynamics.png" alt="Graphical Dynamics Visualizer for Compressors, Gates and Limiters" width="100%" />
      <br />
      <strong>Graphical Dynamics Visualizers</strong> — Live scrolling waveform &amp; GR oscilloscope with draggable Threshold line, Transfer Curve, 16-segment GR meter &amp; analog knobs
    </td>
    <td width="50%" align="center">
      <img src="docs/images/android-timeline.png" alt="Interactive Timeline with REAPER-Style HD Stereo/Mono Waveforms" width="100%" />
      <br />
      <strong>Arrangement Timeline &amp; HD Waveforms</strong> — Zoom-adaptive REAPER-style bipolar Mono &amp; Stereo L/R waveforms, MIDI note previews, Marker/Region CRUD &amp; loop handles
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/android-deck.png" alt="Analog Studio Deck and Solo Recording Booth" width="100%" />
      <br />
      <strong>Studio Deck &amp; Solo Recording Booth</strong> — Illuminated hardware pad matrix (<code>REC BOOTH</code>, <code>SESSION</code>, 12 <code>CUSTOM</code> pads), one-tap <code>Save &amp; New Take</code> stacking, booth tally &amp; stereo LED VU
    </td>
    <td width="50%" align="center">
      <img src="docs/images/android-inputs-qr.png" alt="Track Audio/MIDI Input Picker and QR Quick-Connect" width="100%" />
      <br />
      <strong>Audio/MIDI Input Picker &amp; QR Pairing</strong> — Assign Mono/Stereo or MIDI device &amp; channel; scan PC QR code in 1 second
    </td>
  </tr>
</table>

### Windows PC Companion (`ReaMix PC Companion`)

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/pc-companion-dashboard.png" alt="PC Companion One-Click REAPER Setup and Status Dashboard" width="100%" />
      <br />
      <strong>One-Click REAPER Setup &amp; Live Telemetry</strong> — Safe line-preserving <code>reaper.ini</code> update, timestamped backups &amp; live WebRC/Bridge status
    </td>
    <td width="50%" align="center">
      <img src="docs/images/pc-companion-qr-usb.png" alt="PC Companion QR Code Quick-Pairing and USB Tunnel Mode" width="100%" />
      <br />
      <strong>QR Code Quick-Pairing &amp; USB Mode</strong> — Active LAN IP selector, instant <code>reamix://connect</code> QR code &amp; plug-and-play USB tunnel indicator
    </td>
  </tr>
</table>

---

## Key Features

- **Analog Studio Stream Deck & Solo Recording Booth (`DECK` Mode + `Save & New Take`):** Dedicated third workspace (`MIXER | TIMELINE | DECK`) built for solo vocalists and instrumentalists with a smoked-glass live Booth Tally (`● REC • TAKE #N`), auto-detected Record-Armed track strip with 60fps horizontal stereo LED VU meter, tappable Input Chip, `OFF / ON / AUTO` Record Monitor cycle, Armed + Master quick faders, automatic Wake Lock, and 3 tactile illuminated pad pages: **`REC BOOTH`** (one-tap zero-popup `STOP & SAVE`, `SAVE & NEW TAKE` safe deferred take-stacking, `DELETE & RETAKE`, synced `METRONOME` / `PRE-ROLL` / `REC MODE` LEDs, comping & marker controls), **`SESSION`** (Project Save, Tap Tempo, Automation Override, Un-Solo/Un-Mute All), and **`CUSTOM`** (12 DataStore-persisted pads supporting 32 built-in REAPER presets or any numeric / `_SWS_` / `_RS` action via `RUN_ACTION`).
- **Multi-Touch Analog Studio Console, Fullscreen Immersive Mode & Exact Track Color Sync:** Authentic SSL/Neve/API-inspired brushed gunmetal console running in true edge-to-edge **Fullscreen Immersive Mode** (hiding status/navigation bars with swipe-to-reveal), sculpted 3D faders, knurled rotary pan knobs, 20-segment LED ladder VU meters, Mute/Solo/Rec Arm switches, OS-independent PC ↔ App **Track Color Sync** & vivid **Random Color**, backlit **Track & Global Automation Mode** controls (`Trim/Read`, `Read`, `Touch`, `Write`, `Latch`, `Latch Preview`, `Global Override`), Sends inspection, and an optional pinned Master channel.
- **Universal Parametric EQ, 4096-pt Live RTA & Clean Installed Plugin Browser:** Desktop-calibrated `20 Hz – 24 kHz` CRT frequency response graph supporting both **ReaEQ** (native `vst_chunk` Add/Delete Band) and third-party parametric EQs (**FabFilter Pro-Q 4/3**, **Kirchhoff-EQ**, **TDR Nova**, **Waves F6**, etc.) backed by a zero-setup auto-deployed **4096-point complex FFT 64-band Real-Time Spectrum Analyzer (RTA)** (`ReaMix_RTA.jsfx` via `gmem`) with exact `freqToX` alignment, independent `-90..0 dBFS` scale, `PRE/POST` tap switching, and `+3 dB/oct` tilt — plus a searchable **Installed Plugin Browser** with clean names & vendors (zero file paths) and bulletproof GUID-based FX bypass.
- **Graphical Dynamics Visualizers (Compressor, Gate, Limiter):** Dedicated oscilloscope + transfer-curve visualizer for ReaComp, ReaGate, ReaLimit, FabFilter Pro-C/G/L, SSL/1176/LA-2A, and more, featuring live scrolling input & native `GainReduction_dB` history, a **draggable Threshold line**, interactive `Input → Output` transfer curve, 16-segment GR LED ladder meter, and analog rotary knobs.
- **HD Bipolar Stereo/Mono Timeline Waveforms, Marker/Region CRUD & Mobile Recording Review:** Zoom-adaptive REAPER-style bipolar Mono & stacked Stereo L/R audio waveforms, MIDI note bar previews, clip gain tags, full **Marker & Region Create/Edit/Delete**, wall-clock `MM:SS.mmm` + `Bars.Beats` transport readout, **TAP TEMPO**, and **REAPER PC Post-Recording Popup Bypass** with a live mobile `SAVE / NEW TAKE / RETAKE / DISCARD` bar & review dialog.
- **Audio (Mono/Stereo) & MIDI Track Input Selection:** Tappable Input Chips directly on channel strips, Track Inspector Recording Input + native Record Monitor (`Off` / `On` / `Auto`), and a full `I_RECINPUT` picker covering hardware Audio Mono, Audio Stereo pairs (with optional overlapping pairs), **All MIDI Inputs**, **Virtual MIDI Keyboard**, physical MIDI devices, and MIDI channels `1–16` / `All`.
- **1-Click Windows PC Companion (`ReaMix PC Companion`):** Auto-detects standard (`%APPDATA%\REAPER`) or Portable REAPER installations, enforces a running-REAPER safety guard, saves timestamped backups in `ReaMix_Backups\`, safely edits `reaper.ini` line-by-line, installs `ReaMix_Bridge.lua` (v2.11) with zero-SWS auto-start via `Scripts\__startup.lua`, optionally adds the Private-LAN Windows Firewall rule, and includes a clean 1-click **Uninstall / Revert**.
- **1-Second QR Code Pairing:** Powered by CameraX + on-device Google ML Kit Barcode Scanning (`reamix://connect?...`) to auto-fill IP, Port, and optional HTTP Basic credentials without typing.
- **Optional USB Ultra-Low Latency Mode (~2–5 ms RTT):** Built-in 1-click Google Platform-Tools ADB installer and silent background USB reverse-tunnel daemon (`adb reverse tcp:8080 tcp:8080`) in PC Companion, plus USB Tethering auto-discovery and automatic Wi-Fi fallback — zero Wi-Fi jitter.
- **Privacy First:** 100% local LAN / USB loopback communication, zero ads, zero telemetry, zero external servers, and strictly on-device QR scanning.

---

## Quick Start (3 Steps)

1. **Configure REAPER in 1 Click (Windows):**
   Download and run [`ReaMix_Companion.exe`](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Companion.exe). Close REAPER if open, click **Apply Configuration to REAPER**, then click **Launch REAPER** (confirm green **WebRC** and **Bridge v2.11** status badges).
2. **Install the Android App:**
   Download and install [`ReaMix_Remote.apk`](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Remote.apk) on your Android 8.0+ phone or tablet.
3. **Connect via QR Code or USB:**
   - **Wi-Fi (1 Second):** Open **Connection & Settings** in ReaMix Remote → tap **Scan PC QR Code** → point at the QR code in PC Companion's **Connect / QR** tab.
   - **USB (~2–5 ms RTT):** Enable USB Debugging on Android, plug in a USB cable (PC Companion starts the tunnel automatically once ADB is installed), select **USB (ADB)** in ReaMix Remote, and tap **Connect USB**.

> **macOS / Linux / Manual Setup:** Enable REAPER's built-in **Web browser interface** (`Options → Preferences → Control/OSC/web → Add → Port 8080`), copy [`ReaMix_Bridge.lua`](reaper_script/ReaMix_Bridge.lua) into REAPER's `Scripts/ReaMix/` folder, and run it once from the Action List (or load it from `Scripts/__startup.lua`).

---

## Project Architecture & Build From Source

```text
ReaMix-Suite/
├── app/                     # Native Android app (Kotlin, Jetpack Compose, Material 3, MVVM)
├── pc_companion/            # Windows desktop configurator & USB tunnel daemon (Python 3 + PyQt6)
│   ├── core/                # REAPER locator, line-preserving reaper.ini editor, ADB daemon, QR generator
│   ├── ui/                  # Studio-dark dashboard & Windows System Tray
│   ├── packaging/           # PyInstaller build_exe.bat & Inno Setup ReaMix_Setup.iss
│   └── tests/               # Python unit tests
├── reaper_script/           # ReaMix_Bridge.lua (v2.11) + ReaMix_RTA.jsfx (4096-pt gmem RTA tap)
├── branding/                # Master SVG logo, icon pipeline & screenshot capture scripts
├── docs/                    # GitHub visuals (docs/images/) & release notes templates
├── scripts/                 # Keystore generator & GitHub Release asset staging scripts
└── LICENSE                  # GNU General Public License v3.0
```

### Build Android App (`ReaMix Remote`)
Requires **JDK 17** and **Android SDK (API 36)** configured in `local.properties`:
```bash
# Run JVM unit tests
./gradlew testDebugUnitTest testReleaseUnitTest

# Build Debug APK -> app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleDebug

# Build signed Release APK (requires local keystore.properties)
# Run scripts/generate_release_keystore.bat (or .sh) once to create a local release keystore
./gradlew assembleRelease
```
*(On Windows PowerShell/CMD, use `gradlew.bat` instead of `./gradlew`.)*

### Build Windows PC Companion (`ReaMix PC Companion`)
Requires **Python 3.10+**:
```bat
REM 1. Run Python unit tests
cd pc_companion
python -m unittest discover -s tests -v

REM 2. Run directly from source
python main.py

REM 3. Build standalone portable executable -> pc_companion\dist\ReaMix_Companion.exe
packaging\build_exe.bat

REM 4. Optional: Build Windows Installer (requires Inno Setup 6 on PATH)
iscc packaging\ReaMix_Setup.iss
```

### Stage GitHub Release Assets
```bat
scripts\prepare_github_release.bat
```
Copies `ReaMix_Remote.apk`, `ReaMix_Companion.exe`, and `ReaMix_Bridge.lua` into gitignored `release_assets/` and generates `SHA256SUMS.txt`.

---

## License & Trademark Disclaimer

This project is licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) file for full details.

> *ReaMix is an independent third-party open-source project and is not affiliated with, endorsed by, or sponsored by Cockos Incorporated. REAPER is a registered trademark of Cockos Incorporated.*
