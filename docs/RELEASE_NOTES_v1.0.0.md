# ReaMix Suite v1.0.0 — Initial Public Release

**English** | [Türkçe](#türkçe-sürüm-notları)

---

## English Release Notes

First public release of **ReaMix Suite** — a wireless & ultra-low-latency USB studio remote mixer, interactive ReaEQ/plugin controller, arrangement timeline, track audio/MIDI input router, and 1-click Windows PC Companion for **Cockos REAPER**.

### Downloads
- **`ReaMix_Remote.apk`** — Signed Android release APK (Android 8.0+, API 36 target, 16 KB page-size aligned, `com.biberzahi.reamixremote`)
- **`ReaMix_Companion.exe`** — Portable Windows 10/11 (64-bit) 1-click REAPER configurator, QR pairing dashboard & automatic USB tunnel daemon (bundles `ReaMix_Bridge.lua` v2.6)
- **`ReaMix_Bridge.lua`** — Standalone REAPER Lua companion script (v2.6, single-instance guarded) for manual / macOS / Linux users
- **`SHA256SUMS.txt`** — SHA-256 verification checksums for all release files

### Highlights in v1.0.0
- **Multi-Touch Studio Mixer Console:** Simultaneous multi-finger faders with REAPER's logarithmic taper, optimistic anti-jitter drag locking, 60 fps peak-hold VU meters with clip LEDs, Pan, Mute/Solo/Rec Arm, Sends inspector, Track Management (Add/Insert/Duplicate/Delete/Rename/RGB Color/FX), and pinnable Master fader.
- **Desktop-Calibrated ReaEQ & Universal Plugin Editor:** Interactive `20 Hz – 24 kHz` logarithmic EQ curve with monotonic RBJ shelf/peaking filters, draggable color-coded band nodes, native `vst_chunk` **+ Add Band** / **Delete Band**, preset switching, Wet/Dry mix, plus a universal rotary parameter editor for any VST/VST3/CLAP/AU/JSFX plugin.
- **Interactive Arrangement Timeline:** Media item clips, touch playhead scrubbing, clickable Markers & Regions, draggable Loop handles, wall-clock `MM:SS.mmm` (`HH:MM:SS.mmm` ≥ 1 hr) + `Bars.Beats` transport display, and Tempo / **TAP TEMPO** control.
- **Track Recording Input Selection (`I_RECINPUT`):** Channel strip Input Chips + full picker for Audio Mono, Audio Stereo (with optional overlapping pairs), **All MIDI Inputs**, **Virtual MIDI Keyboard**, physical MIDI ports, and MIDI channels `1–16` / `All`, plus native Record Monitor (`Off` / `On` / `Auto`).
- **1-Click Windows PC Companion:** Safe line-preserving `reaper.ini` WebRC setup with running-REAPER guard, timestamped `ReaMix_Backups\`, zero-SWS `Scripts\__startup.lua` auto-start for `ReaMix_Bridge.lua` v2.6, optional Windows Firewall rule, instant **QR Code Quick-Connect**, 1-click Google ADB installer, and silent plug-and-play **USB Reverse Tunnel** (~2–5 ms RTT).

### Quick Start (3 Steps)
1. Run **`ReaMix_Companion.exe`** on Windows (with REAPER closed) → click **Apply Configuration to REAPER** → click **Launch REAPER**.
2. Install **`ReaMix_Remote.apk`** on your Android 8.0+ phone or tablet.
3. Open **Connection & Settings** in ReaMix Remote → tap **Scan PC QR Code** for 1-second Wi-Fi pairing, or plug in a USB cable for automatic low-latency USB mode.

### Checksum Verification (Windows PowerShell)
```powershell
Get-FileHash ReaMix_Remote.apk, ReaMix_Companion.exe, ReaMix_Bridge.lua -Algorithm SHA256
```
Compare output against `SHA256SUMS.txt` attached to this release.

---

## Türkçe Sürüm Notları

**Cockos REAPER** için geliştirilen kablosuz ve ultra düşük gecikmeli USB mobil stüdyo mikseri, etkileşimli ReaEQ/plugin editörü, timeline görünümü, ses/MIDI giriş yönlendirici ve tek tıkla kurulum yapan Windows PC Companion paketi **ReaMix Suite v1.0.0** ilk genel sürümüyle yayında.

### İndirilebilir Dosyalar
- **`ReaMix_Remote.apk`** — İmzalı Android sürüm APK'sı (Android 8.0+, API 36 hedef, 16 KB uyumlu, `com.biberzahi.reamixremote`)
- **`ReaMix_Companion.exe`** — Taşınabilir Windows 10/11 (64-bit) tek tık REAPER yapılandırıcı, QR eşleştirme paneli ve otomatik USB tünel servisi (`ReaMix_Bridge.lua` v2.6 gömülü)
- **`ReaMix_Bridge.lua`** — Manuel / macOS / Linux kullanıcıları için tek başına REAPER Lua köprü betiği (v2.6, tek-örnek korumalı)
- **`SHA256SUMS.txt`** — Tüm sürüm dosyaları için SHA-256 bütünlük doğrulama özetleri

### v1.0.0 Öne Çıkan Yenilikler
- **Çoklu Dokunmatik Stüdyo Mikseri:** Aynı anda birden fazla fader kontrolü, logaritmik REAPER fader eğrisi, titreşimsiz sürükleme kilidi, 60 fps peak-hold VU metreler, Pan, Mute/Solo/Rec Arm, Send yönetimi, kanal ekleme/silme/yeniden adlandırma/RGB renk ve sabitlenebilir Master fader.
- **Masaüstüyle Kalibreli ReaEQ & Evrensel Plugin Editörü:** `20 Hz – 24 kHz` logaritmik frekans tepki grafiği, rezonanssız monotonik RBJ shelf eğrileri, sürüklenebilir band düğümleri, doğrudan `vst_chunk` ile **+ Band Ekle** / **Band Sil**, preset geçişi, Wet/Dry ve tüm VST/VST3/CLAP/AU/JSFX eklentileri için parametre kontrolü.
- **Etkileşimli Timeline & Tempo:** Medya klipleri, dokunmatik playhead tarama, tıklanabilir Marker & Region listesi, sürüklenebilir loop sınırları, `MM:SS.mmm` + `Bars.Beats` gösterimi ve **TAP TEMPO** destekli BPM kontrolü.
- **Ses & MIDI Kanal Giriş Seçimi (`I_RECINPUT`):** Kanal şeritlerinde tıklanabilir giriş çipleri; Audio Mono, Audio Stereo, **All MIDI Inputs**, **Virtual MIDI Keyboard**, fiziksel MIDI cihazları, `1–16` / `All` MIDI kanalları ve Record Monitor (`Off` / `On` / `Auto`).
- **Tek Tık Windows PC Companion:** REAPER açıkken koruma, zaman damgalı yedekleme, satır koruyan `reaper.ini` WebRC kurulumu, SWS gerektirmeyen `__startup.lua` otomatik başlatma, güvenlik duvarı kuralı, 1 saniyede **QR Kodla Eşleştirme**, tek tık ADB kurulumu ve tak-çalıştır **USB Ters Tünel** (~2–5 ms RTT).

### 3 Adımda Hızlı Kurulum
1. Windows'ta REAPER kapalıyken **`ReaMix_Companion.exe`** dosyasını çalıştırın → **Apply Configuration to REAPER** → **Launch REAPER**.
2. Android 8.0+ cihazınıza **`ReaMix_Remote.apk`** dosyasını yükleyin.
3. Uygulamada **Connection & Settings → Scan PC QR Code** ile 1 saniyede Wi-Fi'dan bağlanın veya USB kablosuyla düşük gecikmeli USB modunu kullanın.

> *ReaMix is an independent third-party open-source project and is not affiliated with, endorsed by, or sponsored by Cockos Incorporated. REAPER is a registered trademark of Cockos Incorporated.*
