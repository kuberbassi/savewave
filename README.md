<div align="center">
  <img src="public/pwa-icon-dark.png" width="96" alt="Savewave logo">

  # Savewave

  **Save media, simply.**

  A Rust-powered media saving app for Windows and Android. Paste or share a link, preview the result, and save it locally.

  **Built with Rust and yt-dlp** · Windows and Android

  [Download for Windows or Android](https://github.com/kuberbassi/savewave/releases/latest) · [Website](https://savewave.kuberbassi.com/)

  ![Windows](https://img.shields.io/badge/Windows-10%2F11-333333?style=flat-square)
  ![Android](https://img.shields.io/badge/Android-10%2B-333333?style=flat-square&logo=android)
  ![License](https://img.shields.io/badge/License-GPL--3.0--only-333333?style=flat-square)
</div>

---

## Get started

1. [Download the latest release](https://github.com/kuberbassi/savewave/releases/latest) for Windows or Android.
2. Paste a supported link, or share one to Savewave on Android.
3. Choose video or audio, preview the result, and save.

## Supported sources

| Source | Media | Platform |
| --- | --- | --- |
| YouTube | Video, audio, and Shorts | Windows & Android |
| Reddit | Videos & media (`reddit.com`, `redd.it`) | Windows & Android |
| Instagram | Reels (optional local login if required) | Windows & Android |
| X / Twitter | Public & login-gated videos (optional local login) | Windows & Android |
| Facebook | Public & login-gated videos/Reels (optional local login) | Windows & Android |
| SoundCloud | Audio | Windows & Android |
| Threads | Videos & posts | Windows & Android |
| Spotify | Smart track matching to available audio | Windows & Android |
| Google Drive & Docs | Public files, Docs (`.docx`), Sheets (`.xlsx`), Slides (`.pptx`) | Windows & Android |
| Dropbox & GitHub | Public Dropbox shares (`?dl=1`) & GitHub raw files | Windows & Android |
| Direct files & streams | 90+ formats (archives, ROMs, docs, eBooks, installers, media) & HLS/DASH | Windows & Android |
| Webpage LinkGrabber | Scan a webpage (`Scan page`) for downloadable links | Windows |
| Magnet & `.torrent` links | Built-in `aria2` engine (nothing extra to install) | Windows only |
| Batch Downloads queue | Paste multiple links (one per line) with pause/resume | Windows only |

## How it works

1. **Identify the link.** Savewave detects the source and checks the link. On Android you can also share a link into the app.
2. **Resolve and preview.** The app retrieves metadata for supported media. Spotify track links take a different path: Savewave uses the track metadata to find an available YouTube recording, rather than downloading audio from Spotify.
3. **Choose and save.** Pick audio or video where supported. yt-dlp selects an available format, and the app saves the result to your device. Direct media files use a direct download path.

### Spotify matching

The shared Rust matcher reads an individual Spotify track's public metadata and searches YouTube Music, alongside an Odesli cross-platform lookup. It normalizes text and transliterates names where useful, then compares titles, artists, duration and album information when available. It also considers recording identifiers and catalog links. Version conflicts, such as a slowed or sped-up result for an original track, and other mismatches can reject a candidate.

The resolver can select a sufficiently strong match, ask you to choose between two plausible recordings, or report that it could not find a confident match. Matching is heuristic, depends on external metadata and availability, and is not guaranteed to identify every recording correctly. On Windows, eligible same-recording alternatives can be retried after certain download failures.

The Rust unit tests include transliterated artist matching, rejecting a slowed version, and matching a label upload; metadata parsing has a separate test. They exercise specific cases, not an overall accuracy guarantee. Run `cargo test -p savewave-core` to run the core tests. A network-dependent exploratory benchmark is available with `npm run test:spotify-rust`; its output is not a published performance or accuracy result.

### Automatic quality

For supported yt-dlp sources, audio mode uses `bestaudio/best` and extracts the best available audio format. Video mode generally requests `bestvideo+bestaudio/best`: separate best video and audio streams when available, falling back to a combined format. Windows asks yt-dlp to merge into MP4 or MKV; Android requests MP4. Instagram Reels use the combined `best` format. Actual quality, format and availability depend on the source and extraction tools. Direct media links are downloaded as files rather than going through this selection.

*(Note: While Savewave replaces everyday media, playlist, Spotify, direct-file, and magnet downloads, it is not designed to replace JDownloader 2 for specialized file-hoster lockers like Rapidgator/Mega/Nitroflare, DLC/CCF containers, auto-CAPTCHA solving, or auto-extracting split `.rar` archives.)*

### Architecture

```mermaid
flowchart LR
    W["Windows: Tauri + React"] --> R["Shared Rust core"]
    A["Android: Kotlin + Compose"] -->|"JNI bridge"| R
    R --> S["Link validation and Spotify matching"]
    W --> D["yt-dlp + FFmpeg sidecars"]
    A --> E["Android download engine"]
    E --> F["yt-dlp + FFmpeg"]
    D --> O["Local files"]
    F --> O
```

The Rust core provides source validation, Spotify resolution and matching, common models and other shared logic. Windows uses a Tauri shell with a React interface and native sidecar jobs. Android has a Kotlin/Compose interface, a JNI bridge to Rust and an Android-specific download and storage engine. Format selection is implemented separately on Android. The website is an installation landing page, not a web extraction service.

## Your data

- Processing and download history stay on your device.
- No Savewave account is required.
- Source sites and, for Spotify matching, metadata and catalog services receive requests from your device. Instagram authentication may store a local session when used.

## Third-party distribution

Windows release preparation bundles pinned, SHA-256-verified binaries for `yt-dlp`, `ffmpeg` (from `ffmpeg-static`), and `aria2c` (`1.37.0`). Those binaries have their own licenses and corresponding-source and notice requirements; the root project license does not replace them. Before distributing a release, verify the exact binaries and build configuration, include the required third-party notices, and provide the corresponding source where required. Android uses its own packaged extraction components, whose terms also need review.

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

Pushing `main` to the `release` branch runs the automated [release workflow](.github/workflows/release.yml), which computes the next patch version, bundles `yt-dlp`/`ffmpeg`/`aria2c` on Windows, builds the signed Android ARM64 APK (intentionally excluding torrents/`aria2c`), generates SHA-256 checksums + Ed25519 signature + SLSA build provenance attestation, and publishes everything to GitHub Releases.

Android signing requires these GitHub Actions secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEY_ALIAS`, `ANDROID_KEYSTORE_PASSWORD` (fallback: `ANDROID_STORE_PASSWORD`), and `ANDROID_KEY_PASSWORD`.

For a local signed Android build, set `SAVEWAVE_ANDROID_KEYSTORE`, `SAVEWAVE_ANDROID_KEY_ALIAS`, `SAVEWAVE_ANDROID_STORE_PASSWORD`, and `SAVEWAVE_ANDROID_KEY_PASSWORD`.

The release workflow stamps version files back to `main` automatically (`[skip ci]`).

</details>

---

[GPL-3.0-only](LICENSE) · Made by [Kuber Bassi](https://kuberbassi.com/)


Copyright © 2026 Kuber Bassi. Original project source code is licensed under the [GNU General Public License v3.0 only](LICENSE). Third-party components and assets retain their own licenses and notices.


## Android keystore recovery

If you need to restore `Savewave-release.jks` from your `ANDROID_KEYSTORE_BASE64` backup (PowerShell):

```powershell
[IO.File]::WriteAllBytes("C:\path\to\Savewave-release.jks", [Convert]::FromBase64String("PASTE_BASE64_HERE"))
```
