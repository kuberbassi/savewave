---
name: downloader-engine
description: Architecture and engineering rules for Savewave's hybrid 3-engine downloader (merge-free Rust HTTP Range, yt-dlp + FFmpeg, and optional managed aria2c JSON-RPC).
---

# Savewave Downloader Engine Rules

## 1. Hybrid Engine Routing
Never replace existing battle-tested engines with ad-hoc scrapers or raw HTTP chunkers:
- **Direct static files (`.mp4`, `.mp3`, `.zip`, images, etc.)**: route to `crates/savewave-core/src/direct.rs` (6-connection merge-free HTTP Range streaming with positional writes `seek_write`/`write_all_at`, 128 KiB coalescing, `.savewave.part` + `.savewave.meta` resume, `Content-Disposition`/RFC 5987, `ETag` checks, and SSRF redirect validation).
- **Media sites & adaptive streams (`.m3u8`, `.mpd`, YouTube, Reels, SoundCloud, Threads, Spotify Smart Match)**: route to bundled `yt-dlp` + `ffmpeg` (`src-tauri/src/sidecar.rs`). Use `--concurrent-fragments 4` for HLS/DASH manifests.
- **BitTorrent / `magnet:` / `.torrent` links**: route to the bundled, lazy-started `aria2c 1.37.0` JSON-RPC sidecar (`src-tauri/src/aria2.rs`, Windows-only; SHA-256 verified by `scripts/prepare-sidecars.js`). Keep `aria2c` lazy (zero idle RAM/CPU when unused).
- **Shared cookie authentication**: `src-tauri/src/auth.rs` owns all optional on-device WebView login flows (`Instagram`, `X/Twitter`, `Facebook`) and Netscape cookie file sanitization/cleanup. Never duplicate login flows per site in `commands.rs`.

## 2. Structured Progress Parsing
- Always pass `YTDLP_PROGRESS_TEMPLATE` (`--newline --progress-template "download:savewave-progress:..."`) to `yt-dlp` and parse with `parse_ytdlp_progress_line`.
- Never throw on `NA` / `None` fields — fall back gracefully to `downloaded_bytes / total_bytes_estimate`.
- Keep `src/core/media/contracts.ts` compatible with formatted string `speed` and `eta` values.

## 3. Process Lifecycle & Cleanup
- Set `kill_on_drop(true)` on every spawned `yt-dlp` and `aria2c` child process.
- On cancel, pause, or app exit (`RunEvent::Exit`), use `kill_child_tree` (`taskkill /PID <pid> /T /F` on Windows) so orphaned `ffmpeg` child processes never linger.
- Bind `aria2c` strictly to `127.0.0.1` (`--rpc-listen-all=false`) with a random per-session `--rpc-secret=<uuid>` and `--stop-with-process=<pid>`.

## 4. Crash-Safe Persistent Queue
- All queue states (`queued`, `active`, `paused`, `verifying`, `done`, `error`, `cancelled`) and valid transitions live in `crates/savewave-core/src/queue.rs`.
- Persist atomically (`queue.json.tmp` → `rename`) to `app_data_dir`.
- On startup and exit, recover interrupted `active` / `verifying` items back to `paused`.
- Direct pause sets `pause_on_cancel = true` so `.savewave.part` and `.savewave.meta` remain intact for instant resume. `yt-dlp` queue jobs use a stable `temp_dir` (`queue-<id>`) so `--continue` resumes cleanly.

## 5. Security & Disk Safety
- Validate every HTTP(S) URL and redirect hop with `validate_public_url` (blocks private/loopback/link-local IPv4 & IPv6).
- Run `check_free_disk_space` before starting jobs so downloads never silently fill the drive.
- Never bypass CAPTCHAs, anti-bot challenges, or DRM.

## 6. Android Parity
- Keep `crates/savewave-android-jni/src/lib.rs` and `MediaSource` enum JSON contracts backward compatible with existing Android Kotlin callers.
- Rebuild `public/core.js` and `public/app.js` with `npm run build` whenever editing `src/core/*` or `public/app.jsx`.
