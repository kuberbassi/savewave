<div align="center">
  <img src="public/pwa-icon-dark.png" width="96" alt="Savewave logo">

  # Savewave

  **Save media, simply.**

  Paste or share a link. Preview it. Save it to your device.

  **Built with Rust and yt-dlp** · Windows and Android

  [Download for Windows or Android](https://github.com/kuberbassi/savewave/releases/latest) · [Website](https://savewave.kuberbassi.com/)

  ![Windows](https://img.shields.io/badge/Windows-10%2F11-333333?style=flat-square)
  ![Android](https://img.shields.io/badge/Android-10%2B-333333?style=flat-square&logo=android)
  ![License](https://img.shields.io/badge/License-MIT-333333?style=flat-square)
</div>

---

## Get started

1. [Download the latest release](https://github.com/kuberbassi/savewave/releases/latest) for Windows or Android.
2. Paste a supported link, or share one to Savewave on Android.
3. Choose video or audio, preview the result, and save.

## Supported sources

| Source | Media |
| --- | --- |
| YouTube | Video, audio and Shorts |
| Instagram | Reels; login may be required |
| SoundCloud | Audio |
| Spotify | Track matching to available audio |
| Direct links | Supported video, audio and image files |

## Under the hood

- **Automatic quality:** yt-dlp selects the best available format for the source and your chosen mode.
- **Spotify matching:** a Rust matcher uses track metadata to find available audio from other sources.
- **Shared core:** Rust powers both apps, with Tauri and React on Windows and Kotlin and Compose on Android.

## Your data

- Processing and download history stay on your device.
- No Savewave account is required.
- Source sites still receive your device's network requests.

## Development

**Stack:** Rust core · Tauri and React on Windows · Kotlin and Compose on Android

Requires Node.js 22 and Rust. Windows builds also need the Tauri prerequisites; Android builds need Java 17 or 21 and the Android SDK/NDK.

```bash
git clone https://github.com/kuberbassi/savewave.git
cd savewave
npm install
npm run tauri:dev
```

| Command | Purpose |
| --- | --- |
| `npm run build` | Build web assets |
| `npm run typecheck` | Check TypeScript |
| `cargo test -p savewave-core` | Test the shared core |
| `npm run tauri:build` | Build the Windows installer |
| `npm run android:rust` | Build Android Rust libraries |
| `cd android && ./gradlew assembleRelease` | Build Android release APK |

<details>
<summary>Release and signing</summary>

Pushing a `vX.Y.Z` tag runs the [release workflow](.github/workflows/release.yml), which builds the Windows installer and signed Android ARM64 APK, then publishes them with SHA-256 checksums. New Android APKs include the version in their filename.

Android signing requires these GitHub Actions secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEY_ALIAS`, `ANDROID_STORE_PASSWORD`, and `ANDROID_KEY_PASSWORD`.

For a local signed Android build, set `SAVEWAVE_ANDROID_KEYSTORE`, `SAVEWAVE_ANDROID_KEY_ALIAS`, `SAVEWAVE_ANDROID_STORE_PASSWORD`, and `SAVEWAVE_ANDROID_KEY_PASSWORD`.

To release, update `RELEASE_NOTES.md` and the version in `package.json`, `Cargo.toml`, `src-tauri/Cargo.toml`, `src-tauri/tauri.conf.json`, `crates/savewave-core/src/lib.rs`, `android/app/build.gradle` (including `versionCode`), `android/.../SavewaveApp.kt`, `public/config.js`, and `public/client-version.json`. Rebuild the web assets, run the checks, commit, and push the version tag.

</details>

---

[MIT License](LICENSE) · Made by [Kuber Bassi](https://kuberbassi.com/)
