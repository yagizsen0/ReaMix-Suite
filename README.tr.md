<div align="center">

<img src="docs/images/reamix-logo.png" alt="ReaMix Logo" width="110" />

# ReaMix

**Cockos REAPER için Wi-Fi ve USB Düşük Gecikmeli Mobil Stüdyo Mikseri, Canlı ReaEQ, Timeline & Tek Tık PC Companion**

[English](README.md) | **Türkçe**

[![Son Sürüm](https://img.shields.io/github/v/release/yagizsen0/ReaMix-Suite?style=flat-square&color=00E5FF)](https://github.com/yagizsen0/ReaMix-Suite/releases)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white)](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Remote.apk)
[![Windows 10/11](https://img.shields.io/badge/Windows-10%20%2F%2011-0078D6?style=flat-square&logo=windows&logoColor=white)](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Companion.exe)
[![Lisans: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue?style=flat-square)](LICENSE)
[![REAPER WebRC + Lua Bridge](https://img.shields.io/badge/REAPER-WebRC%20%2B%20Lua%20Bridge%20v2.11-FFB300?style=flat-square)](reaper_script/ReaMix_Bridge.lua)

<br />

<img src="docs/images/banner.png" alt="ReaMix Remote — Cockos REAPER için Kablosuz ve USB Stüdyo Mikseri" width="100%" />

</div>

---

## Doğrudan İndirme Bağlantıları

En güncel derlenmiş sürümleri doğrudan GitHub Releases üzerinden tek tıkla indirin (ek geliştirici aracı gerektirmez):

| Bileşen | Platform | Doğrudan İndir | Açıklama |
| --- | --- | --- | --- |
| **ReaMix Remote** | Android 8.0+ (ARM & Universal) | [**`ReaMix_Remote.apk` İndir**](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Remote.apk) | İmzalı sürüm APK (`com.biberzahi.reamixremote`, 16 KB uyumlu) |
| **ReaMix PC Companion** | Windows 10 / 11 (64-bit) | [**`ReaMix_Companion.exe` İndir**](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Companion.exe) | Taşınabilir EXE — Tek tık REAPER kurulumu, QR eşleştirme & USB tüneli |
| **ReaMix Bridge Betiği** | REAPER (Manuel / macOS / Linux) | [**`ReaMix_Bridge.lua` İndir**](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Bridge.lua) | Windows Companion içinde gömülüdür; macOS/Linux/manuel kurulum için indirin |

> Eski sürümler, değişiklik günlüğü ve SHA-256 doğrulama kodları için: [**Tüm Sürümler & Değişiklik Günlüğü**](https://github.com/yagizsen0/ReaMix-Suite/releases).

---

## Ekran Görüntüleri

### Android Uygulaması (`ReaMix Remote`)

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/android-mixer.png" alt="Android Stüdyo Mikser Konsolu" width="100%" />
      <br />
      <strong>Stüdyo Mikser Konsolu</strong> — Çoklu dokunmatik faderlar, peak-hold VU metreler, kayıt giriş çipleri ve sabitlenebilir Master kanalı
    </td>
    <td width="50%" align="center">
      <img src="docs/images/android-reaeq.png" alt="4096-pt Canlı RTA Spektrum Analizörlü Parametrik EQ" width="100%" />
      <br />
      <strong>Evrensel Parametrik EQ &amp; 4096-pt Canlı RTA</strong> — ReaEQ ve üçüncü parti EQ'lar (Pro-Q 4, TDR Nova) için 64 bant canlı RTA, +3 dB/okt eğim, bağımsız dBFS ekseni ve Band Ekle/Sil
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/android-dynamics.png" alt="Kompresör, Gate ve Limiter Grafiksel Dinamik Görselleştirici" width="100%" />
      <br />
      <strong>Grafiksel Dinamik Görselleştiriciler</strong> — Sürüklenebilir Threshold çizgili canlı dalga formu ve GR osiloskobu, Transfer Eğrisi, 16 segment GR LED metre ve analog düğmeler
    </td>
    <td width="50%" align="center">
      <img src="docs/images/android-timeline.png" alt="REAPER Tarzı Yüksek Çözünürlüklü Stereo/Mono Dalga Formlu Timeline" width="100%" />
      <br />
      <strong>Timeline &amp; HD Stereo/Mono Dalga Formları</strong> — Yakınlaştırmaya uyumlu REAPER tarzı bipolar Mono/Stereo L-R dalga formları, MIDI nota önizlemeleri, Marker/Region ekleme-düzenleme ve loop kontrolü
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/android-deck.png" alt="Analog Studio Deck ve Solo Kayıt Kabini" width="100%" />
      <br />
      <strong>Studio Deck &amp; Solo Kayıt Kabini</strong> — Işıklı donanım pad matrisi (<code>REC BOOTH</code>, <code>SESSION</code>, 12 <code>CUSTOM</code> pad), tek dokunuşla <code>Save &amp; New Take</code>, canlı Tally ve stereo LED VU
    </td>
    <td width="50%" align="center">
      <img src="docs/images/android-inputs-qr.png" alt="Ses/MIDI Giriş Seçici ve QR Hızlı Bağlantı" width="100%" />
      <br />
      <strong>Ses/MIDI Giriş Seçici &amp; QR Eşleştirme</strong> — Mono/Stereo veya MIDI cihaz/kanal atama ve PC QR koduyla 1 saniyede bağlantı
    </td>
  </tr>
</table>

### Windows PC Companion (`ReaMix PC Companion`)

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/images/pc-companion-dashboard.png" alt="PC Companion Tek Tık REAPER Kurulum ve Durum Paneli" width="100%" />
      <br />
      <strong>Tek Tık REAPER Kurulumu &amp; Canlı Durum</strong> — Satır koruyan güvenli <code>reaper.ini</code> güncellemesi, zaman damgalı yedekler ve canlı WebRC/Bridge göstergeleri
    </td>
    <td width="50%" align="center">
      <img src="docs/images/pc-companion-qr-usb.png" alt="PC Companion QR Kod Hızlı Eşleştirme ve USB Tünel Modu" width="100%" />
      <br />
      <strong>QR Kodla Hızlı Eşleştirme &amp; USB Modu</strong> — Aktif yerel ağ IP seçici, anlık <code>reamix://connect</code> QR kodu ve tak-çalıştır USB tünel göstergesi
    </td>
  </tr>
</table>

---

## Öne Çıkan Özellikler

- **Analog Studio Deck & Solo Kayıt Kabini (`DECK` Modu + `Save & New Take`):** Solo vokal ve enstrüman kayıtları için tasarlanmış üçüncü çalışma alanı (`MIXER | TIMELINE | DECK`): füme camlı canlı Kayıt Tally göstergesi (`● REC • TAKE #N`), otomatik algılanan Record-Armed kanal şeridi ve 60fps yatay stereo LED VU metre, tek dokunuşla Giriş Seçici, `OFF / ON / AUTO` Record Monitor döngüsü, Armed + Master hızlı faderlar, otomatik ekran uyanık tutma (Wake Lock) ve 3 ışıklı donanım pad sayfası: **`REC BOOTH`** (PC penceresiz `STOP & SAVE`, güvenli +120ms gecikmeli `SAVE & NEW TAKE` take yığma, `DELETE & RETAKE`, canlı senkronlu `METRONOME` / `PRE-ROLL` / `REC MODE` LED'leri, take seçme ve marker kontrolleri), **`SESSION`** (Proje Kaydet, Tap Tempo, Otomasyon Override, Un-Solo/Un-Mute All) ve **`CUSTOM`** (32 hazır REAPER eylemi veya herhangi bir sayısal / `_SWS_` / `_RS` komutuyla özelleştirilebilir 12 kalıcı pad).
- **Tam Ekran Analog Stüdyo Mikseri, LED VU Metreler & Birebir Renk Senkronu:** Gerçek tam ekran (**Fullscreen Immersive Mode**) desteğiyle fırçalanmış metal gövdeli 3D faderlar, döner Pan potansiyometreleri, 20 segment LED VU metreler, Mute/Solo/Rec Arm tuşları, PC ↔ Uygulama arası işletim sisteminden bağımsız birebir **Kanal Rengi Senkronizasyonu** ve canlı **Rastgele Renk**, ışıklı **Kanal ve Global Otomasyon Modu** kontrolleri (`Trim/Read`, `Read`, `Touch`, `Write`, `Latch`, `Latch Preview`, `Global Override`), Send yönetimi ve sağa sabitlenebilir Master kanalı.
- **Evrensel Parametrik EQ, 4096-pt Canlı RTA & Temiz İsimli Plugin Tarayıcısı:** Hem **ReaEQ** (`vst_chunk` Band Ekle/Sil) hem de üçüncü parti EQ'lar (**FabFilter Pro-Q 4/3**, **Kirchhoff-EQ**, **TDR Nova**, **Waves F6** vb.) arkasında otomatik kurulan sıfır gecikmeli **4096 noktalı 64 bant Canlı RTA Spektrum Analizörü** (`ReaMix_RTA.jsfx` + `gmem`), birebir `freqToX` hizalama, bağımsız `-90..0 dBFS` ekseni, `PRE/POST` ve `+3 dB/okt` eğim kontrolü — ayrıca dosya yolu göstermeyen temiz plugin tarayıcısı ve GUID korumalı güvenli FX bypass.
- **Grafiksel Dinamik Görselleştiriciler (Kompresör, Gate, Limiter):** ReaComp, ReaGate, ReaLimit, FabFilter Pro-C/G/L, SSL/1176/LA-2A ve benzeri eklentiler için canlı akan giriş + yerel `GainReduction_dB` osiloskobu, **sürüklenebilir Threshold çizgisi**, etkileşimli Transfer Eğrisi, 16 segment GR LED metre ve analog döner düğmeler.
- **HD Bipolar Stereo/Mono Dalga Formlu Timeline, Marker/Region Yönetimi & Mobil Kayıt Onayı:** Yakınlaştırmaya uyumlu REAPER tarzı bipolar Mono ve Stereo L/R dalga formları, MIDI nota önizlemeleri, klip kazanç etiketleri, tam **Marker & Region Ekleme/Düzenleme/Silme**, `MM:SS.mmm` + `Bars.Beats` zaman göstergesi, **TAP TEMPO** ve PC kayıt sonrası penceresini atlayarak doğrudan telefondan `SAVE / NEW TAKE / RETAKE / DISCARD` imkanı.
- **Ses (Mono/Stereo) ve MIDI Kanal Giriş Seçimi:** Kanal şeritlerinde tek dokunuşla açılan giriş çipleri, Track Inspector üzerinde Recording Input + Record Monitor (`Off` / `On` / `Auto`) seçimi ve donanım Audio Mono, Audio Stereo (opsiyonel örtüşen çiftlerle), **All MIDI Inputs**, **Virtual MIDI Keyboard**, fiziksel MIDI cihazları ve `1–16` / `All` MIDI kanal desteği.
- **Tek Tık Windows PC Companion (`ReaMix PC Companion`):** Standart (`%APPDATA%\REAPER`) veya Portable REAPER kurulumlarını otomatik bulur, REAPER açıkken `reaper.ini` yazımını engelleyen güvenlik koruması sunar, değişiklik öncesi `ReaMix_Backups\` içine zaman damgalı yedek alır, `reaper.ini` dosyasını satır bazında bozmadan günceller, SWS gerektirmeden `Scripts\__startup.lua` ile `ReaMix_Bridge.lua` (v2.11) otomatik başlatmayı kurar, isteğe bağlı Windows Güvenlik Duvarı kuralı ekler ve tek tıkla **Uninstall / Revert** geri alma özelliği sunar.
- **1 Saniyede QR Kodla Bağlantı:** CameraX + cihaz içi Google ML Kit barkod tarama (`reamix://connect?...`) ile IP adresi, port ve isteğe bağlı kullanıcı bilgilerini tek taramada otomatik doldurur.
- **Opsiyonel USB Ultra Düşük Gecikme Modu (~2–5 ms RTT):** PC Companion içinde tek tıkla Google Platform-Tools ADB kurucusu ve arka planda çalışan otomatik USB ters tünel servisi (`adb reverse tcp:8080 tcp:8080`), ayrıca USB Tethering otomatik tarama ve bağlantı koparsa Wi-Fi'ye otomatik geçiş desteği.
- **Tamamen Yerel ve Gizlilik Odaklı:** Tüm iletişim yalnızca kendi yerel Wi-Fi ağınızda veya USB bağlantısında kalır; reklam, izleme (analytics) veya harici sunucu bulunmaz ve QR kamera taraması tamamen cihaz üzerinde gerçekleşir.

---

## 3 Adımda Başla

1. **REAPER’ı Tek Tıkla Hazırlayın (Windows):**
   [`ReaMix_Companion.exe`](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Companion.exe) uygulamasını indirip çalıştırın. REAPER kapalıyken **Apply Configuration to REAPER** butonuna basın, ardından **Launch REAPER** ile REAPER'ı açın (üst çubukta yeşil **WebRC** ve **Bridge v2.11** bildirimlerini görün).
2. **Android Uygulamasını Kurun:**
   [`ReaMix_Remote.apk`](https://github.com/yagizsen0/ReaMix-Suite/releases/latest/download/ReaMix_Remote.apk) dosyasını Android 8.0+ telefon veya tabletinize indirip kurun.
3. **QR Kod Okutun veya USB Kablosunu Takın:**
   - **Wi-Fi (1 Saniye):** ReaMix Remote → **Connection & Settings** → **Scan PC QR Code** butonuna basın ve PC Companion'daki **Connect / QR** sekmesindeki QR kodu okutun.
   - **USB (~2–5 ms RTT):** Android'de USB Hata Ayıklama'yı açıp kabloyu bağlayın (ADB kuruluysa PC Companion tüneli otomatik başlatır), uygulamada **USB (ADB)** seçip **Connect USB** butonuna dokunun.

> **macOS / Linux / Manuel Kurulum:** REAPER'da **Web browser interface** arayüzünü etkinleştirin (`Options → Preferences → Control/OSC/web → Add → Port 8080`), [`ReaMix_Bridge.lua`](reaper_script/ReaMix_Bridge.lua) dosyasını REAPER'ın `Scripts/ReaMix/` klasörüne kopyalayın ve Action List üzerinden bir kez çalıştırın (veya `Scripts/__startup.lua` içine ekleyin).

---

## Proje Mimarisi & Kaynak Koddan Derleme

```text
ReaMix-Suite/
├── app/                     # Native Android uygulaması (Kotlin, Jetpack Compose, Material 3, MVVM)
├── pc_companion/            # Windows masaüstü yapılandırıcı ve USB tünel servisi (Python 3 + PyQt6)
│   ├── core/                # REAPER bulucu, satır koruyan reaper.ini düzenleyici, ADB servisi, QR üretici
│   ├── ui/                  # Stüdyo karanlık arayüz ve Windows Sistem Tepsisi
│   ├── packaging/           # PyInstaller build_exe.bat & Inno Setup ReaMix_Setup.iss
│   └── tests/               # Python birim testleri
├── reaper_script/           # ReaMix_Bridge.lua (v2.11) + ReaMix_RTA.jsfx (4096-pt gmem RTA)
├── branding/                # Ana SVG logo, ikon üretim hattı ve ekran görüntüsü betikleri
├── docs/                    # GitHub görselleri (docs/images/) ve sürüm notu şablonları
├── scripts/                 # Keystore oluşturma ve GitHub Release paketleme betikleri
└── LICENSE                  # GNU General Public License v3.0
```

### Android Uygulamasını Derleme (`ReaMix Remote`)
**JDK 17** ve `local.properties` içinde tanımlı **Android SDK (API 36)** gerektirir:
```bash
# JVM birim testlerini çalıştır
./gradlew testDebugUnitTest testReleaseUnitTest

# Debug APK derle -> app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleDebug

# İmzalı Release APK derle (yerel keystore.properties gerektirir)
# Yerel imzalama anahtarı oluşturmak için scripts/generate_release_keystore.bat (veya .sh) çalıştırın
./gradlew assembleRelease
```
*(Windows PowerShell/CMD üzerinde `./gradlew` yerine `gradlew.bat` kullanın.)*

### Windows PC Companion Derleme (`ReaMix PC Companion`)
**Python 3.10+** gerektirir:
```bat
REM 1. Python birim testlerini çalıştır
cd pc_companion
python -m unittest discover -s tests -v

REM 2. Kaynak koddan doğrudan çalıştır
python main.py

REM 3. Taşınabilir tek dosya EXE derle -> pc_companion\dist\ReaMix_Companion.exe
packaging\build_exe.bat

REM 4. İsteğe bağlı: Windows Kurulum Dosyası (PATH üzerinde Inno Setup 6 gerektirir)
iscc packaging\ReaMix_Setup.iss
```

### GitHub Release Dosyalarını Hazırlama
```bat
scripts\prepare_github_release.bat
```
`ReaMix_Remote.apk`, `ReaMix_Companion.exe` ve `ReaMix_Bridge.lua` dosyalarını `.gitignore` kapsamındaki `release_assets/` klasöründe toplar ve `SHA256SUMS.txt` dosyasını otomatik üretir.

---

## Lisans & Marka Uyarısı

Bu proje **GNU General Public License v3.0 (GPL-3.0)** ile lisanslanmıştır — ayrıntılar için [LICENSE](LICENSE) dosyasına bakın.

> *ReaMix bağımsız, üçüncü taraf bir açık kaynak projesidir; Cockos Incorporated ile herhangi bir bağlantısı, ortaklığı veya sponsorluğu bulunmamaktadır. REAPER, Cockos Incorporated'ın tescilli ticari markasıdır.*
