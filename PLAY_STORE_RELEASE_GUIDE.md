# ReaMix Remote — Google Play Store Release Guide

This guide covers everything needed to upload **ReaMix Remote** (`com.biberzahi.reamixremote`) to **Google Play Console** for Closed Testing and Production release.

---

## 1. Release Identity & Compliance Summary

| Field | Value |
| --- | --- |
| **App Name** | ReaMix Remote |
| **Application ID (Package Name)** | `com.biberzahi.reamixremote` |
| **Version** | `1.0.0` (`versionCode = 1`) |
| **Minimum SDK** | API 26 (Android 8.0) |
| **Compile & Target SDK** | API 36 (Android 16 — Google Play current requirement) |
| **16 KB Page Size Alignment** | Compliant (`AGP 8.9.1`, `useLegacyPackaging = false`, CameraX `1.4.2`, ML Kit `17.3.0`) |
| **Code Shrinking & Debug Symbols** | R8 enabled (`isMinifyEnabled = true`, `isShrinkResources = true`, `debugSymbolLevel = "FULL"`) |
| **Camera Hardware** | Optional (`android.hardware.camera` & `autofocus` marked `required="false"`) |
| **Privacy Policy URL** | `https://www.biberzahi.com/reamix-privacy` |

### Build Outputs
- **Google Play Upload Bundle (`.aab`):** `app/build/outputs/bundle/release/app-release.aab`
- **Signed Release APK (Direct Install / Website):** `app/build/outputs/apk/release/app-release.apk`

---

## 2. Signing Keystore Backup (CRITICAL — Do Before Uploading!)

A local gitignored upload keystore has been generated at:
- **Keystore:** `keystore/reamix-upload-key.jks` (RSA 2048-bit, alias `reamix_upload`, validity 10,000 days)
- **Credentials file:** `keystore.properties` (automatically loaded by `app/build.gradle.kts`, excluded by `.gitignore`)

### Before Your First Play Console Upload
1. **Optional — Regenerate With Your Own Private Password:**
   If you want to choose your own private keystore password before uploading for the very first time, run:
   - Windows: `scripts\generate_release_keystore.bat`
   - macOS / Linux: `./scripts/generate_release_keystore.sh`
   Then rebuild with `.\gradlew.bat bundleRelease assembleRelease`.
2. **Back Up Immediately:**
   Copy `keystore/reamix-upload-key.jks` and the contents of `keystore.properties` into a secure password manager (1Password, Bitwarden, KeePass) or encrypted offline drive.
   - **NEVER commit `keystore.properties` or `*.jks` to Git.**
   - **Never lose this keystore** — once enrolled in **Play App Signing**, every future app update must be signed with this upload key (losing it requires a Play Support upload-key reset).

---

## 3. Google Play Console — Data Safety Questionnaire

Use these exact answers under **Policy and programmes → App content → Data safety**:

| Question | Answer |
| --- | --- |
| Does your app collect or share any of the required user data types? | **No** |
| Is all of the user data collected by your app encrypted in transit? | *(Not applicable — no user data is collected or transmitted off-device)* |
| Do you provide a way for users to request that their data is deleted? | *(Not applicable — all settings are stored strictly locally on device)* |

**Technical Rationale (for review reference):**
- **Zero telemetry / analytics / ads:** No data leaves the device to external servers.
- **Camera (`CAMERA`):** Processed strictly on-device via Google ML Kit barcode scanning solely to read the user's local PC Companion QR code (`reamix://connect?...`). No images or frames are saved or uploaded.
- **Local Network (`INTERNET`, `ACCESS_NETWORK_STATE`):** Communicates strictly over the user's private Wi-Fi LAN or local USB ADB loopback (`127.0.0.1`) with Cockos REAPER's built-in WebRC interface.
- **Local Backup Exclusion:** `data_extraction_rules.xml` and `backup_rules.xml` exclude local Jetpack DataStore preferences (which may hold optional REAPER WebRC credentials) from Google cloud backups.

---

## 4. Google Play Console — App Content Declarations

Complete each section under **Policy and programmes → App content**:

1. **Privacy Policy:**
   - URL: `https://www.biberzahi.com/reamix-privacy`
   - Deploy the updated `biberzahi-portfolio/dist/` build to `www.biberzahi.com` **before** submitting your Play Store review so the URL returns HTTP `200`.
2. **Ads:**
   - Select: **No, my app does not contain ads**.
3. **App Access:**
   - Select: **All functionality in my app is available without any access restrictions**.
   - *(Optional reviewer note if Play Review asks how to test)*: Explain that ReaMix Remote connects to a user's local Cockos REAPER desktop installation (with REAPER WebRC enabled) on the same LAN or via USB ADB reverse, and that the Connection & Settings screen, Setup Guide, and QR Scanner can be inspected directly without an account.
4. **Content Rating (IARC):**
   - Category: **Utility, Productivity, Communication, or Other** (Music & Audio studio tool).
   - Answer **No** to violence, sexual content, profanity, controlled substances, user-generated sharing, and location sharing → yields **Everyone / PEGI 3**.
5. **Target Audience & Content:**
   - Target age groups: **13–15, 16–17, 18 and over** (general music production utility, not specifically designed for children under 13).
6. **Government Apps / Financial Features / Health:**
   - Select **No / Not applicable**.

---

## 5. Store Listing Graphic Assets (Ready to Upload)

All Play Console graphics are pre-generated in `branding/play_store/`:

| Play Console Slot | File Path | Dimensions |
| --- | --- | --- |
| **App Icon** | `branding/play_store/ic_play_store_512.png` | `512 × 512` PNG |
| **Feature Graphic** | `branding/play_store/feature_graphic_1024x500.png` | `1024 × 500` PNG |
| **Phone Screenshots (4)** | `branding/play_store/screenshots/phone/01-mixer.png` .. `04-inputs-qr.png` | `1440 × 810` (16:9) |
| **7" & 10" Tablet Screenshots (4)** | `branding/play_store/screenshots/tablet/01-mixer-tablet.png` .. `04-inputs-qr-tablet.png` | `1920 × 1200` (16:10) |

### Suggested Store Listing Copy (English)
- **Short description (≤ 80 chars):**
  `Multi-touch Wi-Fi & USB studio mixer, live ReaEQ & timeline remote for REAPER.`
- **Trademark notice (include at bottom of full description):**
  `ReaMix Remote is an independent third-party application and is not affiliated with, endorsed by, or sponsored by Cockos Incorporated. REAPER is a registered trademark of Cockos Incorporated.`

---

## 6. Uploading `app-release.aab` to Closed Testing & Production

1. Open **Google Play Console** → **Create app** → App name: **ReaMix Remote**, Default language: **English (United States)**, App or game: **App**, Free or paid: **Free**.
2. Enroll in **Play App Signing** (automatic for new apps) when creating your first release.
3. Go to **Test and release → Testing → Closed testing** (or **Production** if using an Organization account):
   - Create a new release.
   - Upload `app/build/outputs/bundle/release/app-release.aab`.
   - Confirm native debug symbols are automatically included inside the `.aab` (`debugSymbolLevel = "FULL"`).
   - Enter release notes (e.g., `Initial production release: Multi-touch mixer console, live ReaEQ with Add/Delete Band, Arrangement Timeline, Audio/MIDI Input Selection, 1-second QR pairing, and USB low-latency mode.`).
   - Click **Next → Save → Send changes for review**.
4. *(Personal Developer Accounts)*: Complete Google Play's mandatory Closed Testing requirement (12 opted-in testers for 14 continuous days), then click **Apply for access to production** and promote the verified release to **Production**.

### Building Future Updates
1. Increment `versionCode` (e.g., `2`) and `versionName` (e.g., `"1.0.1"`) in `app/build.gradle.kts`.
2. Run:
   ```bash
   ./gradlew testReleaseUnitTest bundleRelease assembleRelease
   ```
3. Upload the new `app/build/outputs/bundle/release/app-release.aab` to Play Console.
