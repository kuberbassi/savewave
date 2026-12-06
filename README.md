<div align="center">
  <img src="public/pwa-icon-dark.png" width="112" alt="Savewave">

  # SAVEWAVE

  **Paste → Resolve → Save. 100% on your device.**

  No accounts. No servers. No tracking.

  [Download Latest Release](https://github.com/kuberbassi/savewave/releases/latest) · [Website](https://savewave.kuberbassi.com/)

  ![Rust](https://img.shields.io/badge/Core-Rust-DEA584?style=flat-square&logo=rust&logoColor=black)
  ![Tauri v2](https://img.shields.io/badge/Windows-Tauri_v2-24C8DB?style=flat-square&logo=tauri&logoColor=black)
  ![Kotlin](https://img.shields.io/badge/Android-Kotlin_+_Compose-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
  ![yt-dlp](https://img.shields.io/badge/yt--dlp-Auto--Updating-FF0000?style=flat-square)
  ![License](https://img.shields.io/badge/MIT-License-22c55e?style=flat-square)
</div>

---

## How It Works

One shared **Rust core** powers both Windows and Android. No cloud proxies, no backend database — everything runs locally on your machine.

```mermaid
flowchart LR
    URL["Paste / Share Link"] --> CORE["savewave-core (Rust)"]
    CORE -->|"YouTube · IG Reels · SoundCloud · Direct"| YTDLP["Auto-Updating yt-dlp + FFmpeg"]
    CORE -->|"Spotify Track"| SPOT["Spotify Matcher v2 (Odesli + YTM + Transliteration)"]
    SPOT --> YTDLP
    YTDLP --> WIN["Windows (.exe via Tauri v2)"]
    YTDLP --> AND["Android (.apk via Kotlin + Compose)"]
```

### Supported Sources
| Source | What Works |
| :--- | :--- |
| **YouTube** | Best video + audio, Shorts |
| **Spotify** | Smart Match v2 (handles Cyrillic/CJK/Bollywood/short links/regional URLs) |
| **Instagram Reels** | Public Reels + on-device login modal if IG asks |
| **SoundCloud** | Best audio |
| **Direct Links** | `.mp4`, `.mp3`, `.m4a`, `.png`, `.jpg`, `.webp`, etc. |

---

## v2.0 Rust Rewrite — Measured Gains

| Metric | v1 (Electron + JS + Capacitor) | v2 (Rust + Tauri v2 + Kotlin) | Change |
| :--- | :--- | :--- | :--- |
| **Windows Installer** | `181.0 MB` | **`49.6 MB`** | **-72.6% smaller** |
| **Android `arm64` APK** | `64.8 MB` | **`56.1 MB`** | **-13.5% smaller** |
| **Spotify Match Rate** | `93.3%` | **`100.0%`** | **0 failures** |
| **Spotify Avg / P95 Speed** | `3.67s` / `10.59s` | **`1.62s` / `3.02s`** | **2.3× – 3.5× faster** |
| **`yt-dlp` Updates** | Manual release every time | **Auto-updates every 24h in background** | **Zero maintenance** |

---

## Repo Layout

```text
crates/
  savewave-core/         # Shared Rust brain (source detection, Spotify v2, SSRF guard, updater)
  savewave-android-jni/  # JNI bridge -> libsavewave_core.so
src-tauri/               # Windows desktop app (Tauri v2 -> NSIS .exe)
android/                 # Native Android app (Kotlin + Jetpack Compose -> APK)
public/                  # Desktop UI (React + Tailwind) & website
scripts/                 # Sidecar & Android Rust build scripts
```

---

## Build Locally

Requires **Node.js 18+** and **Rust (Cargo)** (plus **Visual Studio C++ Build Tools / WebView2** for Windows Tauri v2, and **Android SDK/NDK** for Android APK).

```bash
git clone https://github.com/kuberbassi/savewave.git
cd savewave

# Install JS dependencies
npm install

# Rust core tests
cargo test -p savewave-core

# Run Windows desktop app in dev mode
npm run tauri:dev

# Windows .exe installer (Tauri v2 + bundled yt-dlp & FFmpeg)
npm run tauri:build

# Android APK (Rust .so + Kotlin Compose)
npm run android:rust
cd android && ./gradlew assembleRelease
```

---

## Releasing & Signing

Pushing a version tag (`vX.Y.Z`) triggers [`.github/workflows/release.yml`](.github/workflows/release.yml), which builds and publishes both the Windows NSIS installer (`.exe` + `.sha256`) and the signed Android `arm64` APK (`.apk` + `.sha256`) to GitHub Releases.

### Required GitHub Actions Secrets
No extra secrets are needed for Windows (`GITHUB_TOKEN` is automatic, and Windows updates are verified via `.sha256` rather than an Authenticode cert). Android release signing requires these 4 repository secrets (**Settings → Secrets and variables → Actions**):

| GitHub Secret | Purpose |
| :--- | :--- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded `Savewave-release.jks` release keystore |
| `ANDROID_KEY_ALIAS` | Key alias inside `Savewave-release.jks` |
| `ANDROID_STORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_PASSWORD` | Key password |

To generate `ANDROID_KEYSTORE_BASE64` from your local `Savewave-release.jks` backup:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("path\to\Savewave-release.jks")) | Set-Clipboard
```

For **local** signed Android release builds, set `SAVEWAVE_ANDROID_KEYSTORE`, `SAVEWAVE_ANDROID_KEY_ALIAS`, `SAVEWAVE_ANDROID_STORE_PASSWORD`, and `SAVEWAVE_ANDROID_KEY_PASSWORD` in your shell before running `./gradlew assembleRelease` (requires Java 17/21 with Gradle 8.14.3).

### Cutting a New Release (`vX.Y.Z`)
1. Bump version strings in `package.json`, `Cargo.toml`, `src-tauri/Cargo.toml`, `src-tauri/tauri.conf.json`, `crates/savewave-core/src/lib.rs`, `android/app/build.gradle` (`versionCode` + `versionName`), `android/.../SavewaveApp.kt`, `public/config.js`, and `public/client-version.json`.
2. (Optional) Update the bundled `yt-dlp` pin in `scripts/prepare-sidecars.js` and `crates/savewave-core/src/lib.rs` (runtime apps also auto-update `yt-dlp` every 24h).
3. Rebuild static assets (`npm run build`), verify tests (`npm run typecheck && cargo test -p savewave-core`), commit, and push:
   ```bash
   git push origin main
   git tag -a vX.Y.Z -m "Savewave vX.Y.Z"
   git push origin vX.Y.Z
   ```

---

Made by **Kuber Bassi** · [kuberbassi.com](https://kuberbassi.com/) · MIT License
