use regex::Regex;
use savewave_core::direct::{download_direct_to_dir, DirectDownloadConfig};
use savewave_core::errors::{classify_error_text, format_classified_error, ErrorCode, SavewaveError};
use savewave_core::filename::sanitize_filename;
use savewave_core::models::{
    DownloadProgress, DownloadRequest, DownloadState, EngineStatus, MediaMode, MediaSource,
    ResolvedMedia,
};
use savewave_core::quality::{automatic_format_arguments, create_download_policy};
use savewave_core::sources::{
    canonical_media_url, detect_source, is_stream_manifest_url, is_unavailable_source,
    validate_public_url,
};
use savewave_core::APP_VERSION;
use serde_json::Value;
use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::sync::atomic::AtomicBool;
use std::sync::{Arc, OnceLock};
use tokio::io::{AsyncBufReadExt, BufReader};
use tokio::process::{Child, Command};
use tokio::sync::{Mutex, RwLock};
use std::time::Duration;

#[cfg(target_os = "windows")]
const CREATE_NO_WINDOW: u32 = 0x08000000;

fn progress_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"\[download\]\s+([\d.]+)%").unwrap())
}

fn speed_eta_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"at\s+([^\s]+/s)\s+ETA\s+([0-9:]+)").unwrap())
}

pub const YTDLP_PROGRESS_PREFIX: &str = "savewave-progress:";
pub const YTDLP_PROGRESS_TEMPLATE: &str = "download:savewave-progress:%(progress._percent_str)s|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s";

#[derive(Debug, Clone, Default, PartialEq)]
pub struct ParsedYtDlpProgress {
    pub percent: Option<f64>,
    pub downloaded_bytes: Option<u64>,
    pub total_bytes: Option<u64>,
    pub speed: Option<String>,
    pub eta: Option<String>,
}

fn parse_opt_u64(raw: &str) -> Option<u64> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed.eq_ignore_ascii_case("NA") || trimmed.eq_ignore_ascii_case("None") {
        return None;
    }
    trimmed
        .parse::<u64>()
        .ok()
        .or_else(|| trimmed.parse::<f64>().ok().filter(|v| *v >= 0.0).map(|v| v.round() as u64))
}

fn parse_opt_f64(raw: &str) -> Option<f64> {
    let trimmed = raw.trim().trim_end_matches('%').trim();
    if trimmed.is_empty() || trimmed.eq_ignore_ascii_case("NA") || trimmed.eq_ignore_ascii_case("None") {
        return None;
    }
    trimmed.parse::<f64>().ok().filter(|v| v.is_finite() && *v >= 0.0)
}

/// Parses structured `--progress-template` output first, falling back to legacy `[download] XX%` lines.
pub fn parse_ytdlp_progress_line(line: &str) -> Option<ParsedYtDlpProgress> {
    let trimmed = line.trim();
    if let Some(payload) = trimmed.strip_prefix(YTDLP_PROGRESS_PREFIX) {
        let mut parts = payload.split('|');
        let pct_raw = parts.next().unwrap_or("");
        let dl_raw = parts.next().unwrap_or("");
        let total_raw = parts.next().unwrap_or("");
        let est_raw = parts.next().unwrap_or("");
        let speed_raw = parts.next().unwrap_or("");
        let eta_raw = parts.next().unwrap_or("");

        let downloaded_bytes = parse_opt_u64(dl_raw);
        let total_bytes = parse_opt_u64(total_raw).or_else(|| parse_opt_u64(est_raw));
        let percent = parse_opt_f64(pct_raw)
            .or_else(|| match (downloaded_bytes, total_bytes) {
                (Some(dl), Some(tot)) if tot > 0 => Some((dl as f64 / tot as f64) * 100.0),
                _ => None,
            })
            .map(|p| p.clamp(0.0, 100.0));
        let speed = parse_opt_f64(speed_raw).map(|bps| format_speed(bps.round() as u64));
        let eta = parse_opt_f64(eta_raw).map(|sec| format_eta(sec.round() as u64));

        if percent.is_none() && downloaded_bytes.is_none() && speed.is_none() && eta.is_none() {
            return None;
        }
        return Some(ParsedYtDlpProgress {
            percent,
            downloaded_bytes,
            total_bytes,
            speed,
            eta,
        });
    }

    if let Some(caps) = progress_re().captures(trimmed) {
        if let Ok(pct) = caps[1].parse::<f64>() {
            let mut out = ParsedYtDlpProgress {
                percent: Some(pct.clamp(0.0, 100.0)),
                ..Default::default()
            };
            if let Some(se) = speed_eta_re().captures(trimmed) {
                out.speed = Some(se[1].to_string());
                out.eta = Some(se[2].to_string());
            }
            return Some(out);
        }
    }
    None
}

/// Terminates a spawned child process and any subprocesses it launched (e.g. ffmpeg under yt-dlp).
pub async fn kill_child_tree(child: &mut Child) {
    #[cfg(target_os = "windows")]
    if let Some(pid) = child.id() {
        let mut kill_cmd = Command::new("taskkill");
        kill_cmd
            .creation_flags(CREATE_NO_WINDOW)
            .args(["/PID", &pid.to_string(), "/T", "/F"])
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null());
        let _ = kill_cmd.status().await;
    }
    let _ = child.kill().await;
}

/// Best-effort pre-download disk space check to avoid filling the target drive unexpectedly.
#[cfg(target_os = "windows")]
pub fn check_free_disk_space(dir: &Path, required_bytes: u64) -> Result<(), SavewaveError> {
    use std::os::windows::ffi::OsStrExt;
    use windows::core::PCWSTR;
    use windows::Win32::Storage::FileSystem::GetDiskFreeSpaceExW;

    let mut path_wide: Vec<u16> = dir.as_os_str().encode_wide().collect();
    path_wide.push(0);
    let mut free_available: u64 = 0;
    let ok = unsafe {
        GetDiskFreeSpaceExW(
            PCWSTR(path_wide.as_ptr()),
            Some(&mut free_available),
            None,
            None,
        )
    };
    if ok.is_ok() && free_available < required_bytes {
        let free_mb = free_available / (1024 * 1024);
        let req_mb = (required_bytes / (1024 * 1024)).max(1);
        return Err(SavewaveError::new(
            ErrorCode::DownloadFailed,
            format!("Not enough free disk space ({free_mb} MiB free, need at least {req_mb} MiB)."),
        ));
    }
    Ok(())
}

#[cfg(not(target_os = "windows"))]
pub fn check_free_disk_space(_dir: &Path, _required_bytes: u64) -> Result<(), SavewaveError> {
    Ok(())
}

pub struct ActiveJob {
    pub progress: DownloadProgress,
    pub child: Option<Child>,
    pub cancel: Arc<AtomicBool>,
    pub temp_dir: PathBuf,
}

pub type JobStore = Arc<RwLock<HashMap<String, ActiveJob>>>;

pub(crate) fn format_speed(bps: u64) -> String {
    if bps >= 1_048_576 {
        format!("{:.1} MiB/s", bps as f64 / 1_048_576.0)
    } else if bps >= 1024 {
        format!("{:.0} KiB/s", bps as f64 / 1024.0)
    } else {
        format!("{bps} B/s")
    }
}

pub(crate) fn format_eta(seconds: u64) -> String {
    let h = seconds / 3600;
    let m = (seconds % 3600) / 60;
    let s = seconds % 60;
    if h > 0 {
        format!("{h:02}:{m:02}:{s:02}")
    } else {
        format!("{m:02}:{s:02}")
    }
}

pub fn managed_ytdlp_path() -> PathBuf {
    dirs::data_local_dir()
        .unwrap_or_else(std::env::temp_dir)
        .join("Savewave")
        .join("bin")
        .join(if cfg!(target_os = "windows") {
            "yt-dlp.exe"
        } else {
            "yt-dlp"
        })
}

pub fn resolve_binary(name: &str) -> PathBuf {
    if name == "yt-dlp" {
        let managed = managed_ytdlp_path();
        if managed.exists() {
            return managed;
        }
    }
    resolve_bundled_binary(name)
}

fn resolve_bundled_binary(name: &str) -> PathBuf {
    let exe_dir = std::env::current_exe()
        .ok()
        .and_then(|p| p.parent().map(|d| d.to_path_buf()))
        .unwrap_or_else(|| PathBuf::from("."));

    let ext = if cfg!(target_os = "windows") { ".exe" } else { "" };
    let target_triple = if cfg!(all(target_os = "windows", target_arch = "x86_64")) {
        "x86_64-pc-windows-msvc"
    } else if cfg!(all(target_os = "windows", target_arch = "aarch64")) {
        "aarch64-pc-windows-msvc"
    } else {
        "x86_64-unknown-linux-gnu"
    };

    let candidates = [
        exe_dir.join(format!("{name}{ext}")),
        exe_dir.join("binaries").join(format!("{name}-{target_triple}{ext}")),
        exe_dir.join(format!("{name}-{target_triple}{ext}")),
        PathBuf::from("src-tauri").join("binaries").join(format!("{name}-{target_triple}{ext}")),
        PathBuf::from("assets").join("binaries").join(format!("{name}-{target_triple}{ext}")),
    ];

    for cand in &candidates {
        if cand.exists() {
            return cand.clone();
        }
    }
    PathBuf::from(format!("{name}{ext}"))
}

/// Keeps yt-dlp updated automatically in the background (at most once every 24h)
/// inside a user-writable folder so updates never require reinstalling Savewave.
static YTDLP_UPDATE_LOCK: Mutex<()> = Mutex::const_new(());

fn ytdlp_check_due(force: bool, elapsed: Option<Duration>) -> bool {
    force
        || elapsed
            .map(|age| age >= Duration::from_secs(86_400))
            .unwrap_or(true)
}

pub async fn update_ytdlp(force: bool) -> Result<String, String> {
    let _guard = YTDLP_UPDATE_LOCK.lock().await;
    let managed = managed_ytdlp_path();
    let bin_dir = managed
        .parent()
        .ok_or("Could not locate the yt-dlp folder.")?;
    let stamp = bin_dir.join(".last-ytdlp-update");
    let elapsed = tokio::fs::metadata(&stamp)
        .await
        .ok()
        .and_then(|meta| meta.modified().ok())
        .and_then(|modified| modified.elapsed().ok());
    if !ytdlp_check_due(force, elapsed) {
        return Ok("Already checked recently.".to_string());
    }

    tokio::fs::create_dir_all(bin_dir)
        .await
        .map_err(|e| e.to_string())?;
    if !managed.exists() {
        let bundled = resolve_bundled_binary("yt-dlp");
        if bundled.exists() {
            // Do not expose a partially copied executable to concurrent downloads.
            let temp = bin_dir.join(format!(".yt-dlp-{}.tmp", uuid::Uuid::new_v4()));
            let copy_result = async {
                tokio::fs::copy(&bundled, &temp).await?;
                tokio::fs::rename(&temp, &managed).await
            }
            .await;
            if let Err(error) = copy_result {
                let _ = tokio::fs::remove_file(&temp).await;
                // Another Savewave process may have initialized the same executable.
                if !managed.exists() {
                    return Err(error.to_string());
                }
            }
        }
    }
    if !managed.exists() {
        return Err("The bundled yt-dlp executable was not found.".to_string());
    }
    // Only a completed check should suppress a later automatic retry.
    let _ = tokio::fs::remove_file(&stamp).await;
    let mut command = new_command(&managed);
    command.arg("-U").kill_on_drop(true);
    let output = tokio::time::timeout(Duration::from_secs(120), command.output())
        .await
        .map_err(|_| "The update check timed out.".to_string())?
        .map_err(|e| e.to_string())?;
    if !output.status.success() {
        let error = String::from_utf8_lossy(&output.stderr).trim().to_string();
        return Err(if error.is_empty() {
            "yt-dlp could not be updated.".to_string()
        } else {
            error
        });
    }
    tokio::fs::write(&stamp, "ok")
        .await
        .map_err(|e| e.to_string())?;
    invalidate_version_cache().await;
    let message = String::from_utf8_lossy(&output.stdout).trim().to_string();
    Ok(if message.is_empty() {
        "Update check complete.".to_string()
    } else {
        message
    })
}

pub async fn auto_update_ytdlp_background() {
    let _ = update_ytdlp(false).await;
}

#[cfg(test)]
mod update_schedule_tests {
    use super::{format_eta, format_speed, ytdlp_check_due, Duration};

    #[test]
    fn checks_when_forced_missing_or_expired() {
        assert!(ytdlp_check_due(false, None));
        assert!(ytdlp_check_due(true, Some(Duration::from_secs(1))));
        assert!(!ytdlp_check_due(false, Some(Duration::from_secs(86_399))));
        assert!(ytdlp_check_due(false, Some(Duration::from_secs(86_400))));
    }

    #[test]
    fn formats_speed_and_eta_cleanly() {
        assert_eq!(format_speed(512), "512 B/s");
        assert_eq!(format_speed(2048), "2 KiB/s");
        assert_eq!(format_speed(2 * 1_048_576), "2.0 MiB/s");
        assert_eq!(format_eta(65), "01:05");
        assert_eq!(format_eta(3661), "01:01:01");
    }

    #[test]
    fn parses_structured_ytdlp_progress_template() {
        let line = "savewave-progress: 42.3%|4230000|10000000|NA|2097152.5|14";
        let parsed = super::parse_ytdlp_progress_line(line).unwrap();
        assert_eq!(parsed.percent, Some(42.3));
        assert_eq!(parsed.downloaded_bytes, Some(4_230_000));
        assert_eq!(parsed.total_bytes, Some(10_000_000));
        assert_eq!(parsed.speed.as_deref(), Some("2.0 MiB/s"));
        assert_eq!(parsed.eta.as_deref(), Some("00:14"));
    }

    #[test]
    fn parses_estimated_total_and_na_fields_gracefully() {
        let line = "savewave-progress:NA|500|NA|1000|NA|NA";
        let parsed = super::parse_ytdlp_progress_line(line).unwrap();
        assert_eq!(parsed.percent, Some(50.0));
        assert_eq!(parsed.total_bytes, Some(1000));
        assert_eq!(parsed.speed, None);
        assert_eq!(parsed.eta, None);
        assert!(super::parse_ytdlp_progress_line("savewave-progress:NA|NA|NA|NA|NA|NA").is_none());
    }

    #[test]
    fn falls_back_to_legacy_download_percent_line() {
        let parsed = super::parse_ytdlp_progress_line(
            "[download]  67.5% of   12.34MiB at  3.21MiB/s ETA 00:02",
        )
        .unwrap();
        assert_eq!(parsed.percent, Some(67.5));
        assert_eq!(parsed.speed.as_deref(), Some("3.21MiB/s"));
        assert_eq!(parsed.eta.as_deref(), Some("00:02"));
    }
}

pub(crate) fn new_command(program: &Path) -> Command {
    let mut cmd = Command::new(program);
    #[cfg(target_os = "windows")]
    cmd.creation_flags(CREATE_NO_WINDOW);
    cmd
}

pub fn instagram_cookie_path() -> PathBuf {
    crate::auth::cookie_path_for(MediaSource::Instagram).unwrap_or_else(|| {
        dirs::data_local_dir()
            .unwrap_or_else(std::env::temp_dir)
            .join("Savewave")
            .join("instagram-session.txt")
    })
}

static VERSION_CACHE: Mutex<Option<CachedVersions>> = Mutex::const_new(None);

#[derive(Clone)]
struct CachedVersions {
    ytdlp_path: PathBuf,
    ytdlp_len: u64,
    ytdlp_ver: String,
    ffmpeg_path: PathBuf,
    ffmpeg_len: u64,
    ffmpeg_ver: String,
}

pub async fn invalidate_version_cache() {
    *VERSION_CACHE.lock().await = None;
}

pub async fn check_engine_status() -> EngineStatus {
    let ytdlp = resolve_binary("yt-dlp");
    let ffmpeg = resolve_binary("ffmpeg");
    let ytdlp_len = tokio::fs::metadata(&ytdlp).await.ok().map(|m| m.len()).unwrap_or(0);
    let ffmpeg_len = tokio::fs::metadata(&ffmpeg).await.ok().map(|m| m.len()).unwrap_or(0);

    let aria2_info = match crate::aria2::resolve_aria2_binary() {
        Some(bin) => {
            let ver = crate::aria2::probe_aria2_version_cached(&bin).await;
            (ver.is_some() || bin.exists(), ver)
        }
        None => (false, None),
    };

    if let Some(cached) = VERSION_CACHE.lock().await.clone() {
        if cached.ytdlp_path == ytdlp
            && cached.ytdlp_len == ytdlp_len
            && cached.ffmpeg_path == ffmpeg
            && cached.ffmpeg_len == ffmpeg_len
        {
            return EngineStatus {
                available: true,
                initializing: false,
                version: APP_VERSION.to_string(),
                engine_version: Some(cached.ytdlp_ver),
                ffmpeg_version: Some(cached.ffmpeg_ver),
                aria2_available: aria2_info.0,
                aria2_version: aria2_info.1,
                update_available: false,
                error: None,
            };
        }
    }

    let (yt_out, ff_out) = tokio::join!(
        new_command(&ytdlp).arg("--version").output(),
        new_command(&ffmpeg).arg("-version").output(),
    );

    match (yt_out, ff_out) {
        (Ok(y), Ok(f)) if y.status.success() && f.status.success() => {
            let engine_version = String::from_utf8_lossy(&y.stdout).trim().to_string();
            let ffmpeg_version = String::from_utf8_lossy(&f.stdout)
                .lines()
                .next()
                .unwrap_or("bundled")
                .trim()
                .to_string();
            *VERSION_CACHE.lock().await = Some(CachedVersions {
                ytdlp_path: ytdlp,
                ytdlp_len,
                ytdlp_ver: engine_version.clone(),
                ffmpeg_path: ffmpeg,
                ffmpeg_len,
                ffmpeg_ver: ffmpeg_version.clone(),
            });
            EngineStatus {
                available: true,
                initializing: false,
                version: APP_VERSION.to_string(),
                engine_version: Some(engine_version),
                ffmpeg_version: Some(ffmpeg_version),
                aria2_available: aria2_info.0,
                aria2_version: aria2_info.1,
                update_available: false,
                error: None,
            }
        }
        _ => EngineStatus {
            available: false,
            initializing: false,
            version: APP_VERSION.to_string(),
            engine_version: None,
            ffmpeg_version: None,
            aria2_available: aria2_info.0,
            aria2_version: aria2_info.1,
            update_available: false,
            error: Some("Bundled yt-dlp or FFmpeg binary not found.".to_string()),
        },
    }
}

pub async fn resolve_media_with_sidecar(
    raw_url: &str,
    mode: MediaMode,
) -> Result<ResolvedMedia, SavewaveError> {
    let source = detect_source(raw_url);
    if is_unavailable_source(source, Some(raw_url)) {
        return Err(SavewaveError::from_code(ErrorCode::UnsupportedSource));
    }
    validate_public_url(raw_url)?;
    let url = canonical_media_url(raw_url);

    // Spotify is resolved natively in Rust (savewave-core Spotify Matcher v2),
    // with a yt-dlp ytsearch5 fallback when Innertube/web search are throttled!
    if source == MediaSource::Spotify {
        return match savewave_core::spotify::resolve_spotify_smart_match(&url).await {
            Ok(media) => Ok(media),
            Err(err) if err.code() == ErrorCode::MatchConfidenceLow => {
                let track = savewave_core::spotify::metadata::get_spotify_metadata(&url).await?;
                let ytdlp = resolve_binary("yt-dlp");
                let queries = [
                    format!("ytsearch5:{} {} official audio", track.primary_artist, track.title),
                    format!("ytsearch5:{} {}", track.primary_artist, track.title),
                ];
                let mut extra = Vec::new();
                let mut best_choice = None;
                for q in queries {
                    let out = new_command(&ytdlp)
                        .args(["--flat-playlist", "--dump-single-json", "--no-warnings", "--socket-timeout", "12", &q])
                        .output()
                        .await;
                    if let Ok(resp) = out {
                        if resp.status.success() {
                            let stdout_text = String::from_utf8_lossy(&resp.stdout);
                            if let Some(json_line) = stdout_text.lines().rev().find(|l| l.trim_start().starts_with('{')) {
                                if let Ok(payload) = serde_json::from_str::<Value>(json_line) {
                                    if let Some(entries) = payload.get("entries").and_then(|v| v.as_array()) {
                                        for e in entries {
                                            let Some(id) = e.get("id").and_then(|v| v.as_str()).filter(|s| s.len() == 11) else {
                                                continue;
                                            };
                                            let title = e.get("title").and_then(|v| v.as_str()).unwrap_or("").trim().to_string();
                                            let uploader = e.get("channel").or_else(|| e.get("uploader")).and_then(|v| v.as_str()).unwrap_or("").trim().to_string();
                                            if title.is_empty() || uploader.is_empty() {
                                                continue;
                                            }
                                            let is_topic = uploader.to_ascii_lowercase().ends_with(" - topic");
                                            let artist = if is_topic {
                                                uploader[..uploader.len() - " - topic".len()].trim().to_string()
                                            } else {
                                                uploader.clone()
                                            };
                                            let duration = e.get("duration").and_then(|v| v.as_f64()).map(|d| d.round() as u64);
                                            extra.push(savewave_core::spotify::MatchCandidate {
                                                video_id: id.to_string(),
                                                url: format!("https://www.youtube.com/watch?v={id}"),
                                                result_type: if is_topic { "song".into() } else { "video".into() },
                                                title,
                                                artists: vec![artist.clone()],
                                                artist: Some(artist),
                                                uploader: Some(uploader),
                                                album: None,
                                                duration,
                                                explicit: None,
                                                isrc: None,
                                                verified: is_topic,
                                                odesli_linked: false,
                                                search_stage: Some("ytdlp-ytsearch".into()),
                                            });
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if let Ok(media) = savewave_core::spotify::resolve_spotify_from_candidates(&track, extra.clone()) {
                        if !media.selection_required {
                            return Ok(media);
                        }
                        best_choice = Some(media);
                    }
                }
                if let Some(choice) = best_choice {
                    return Ok(choice);
                }
                Err(err)
            }
            Err(err) => Err(err),
        };
    }

    // Direct static media links don't need yt-dlp metadata extraction;
    // HLS/DASH manifests (.m3u8/.mpd) fall through to yt-dlp below.
    if source == MediaSource::Direct && !is_stream_manifest_url(&url) {
        let filename = url
            .split('/')
            .next_back()
            .unwrap_or("direct-media")
            .split('?')
            .next()
            .unwrap_or("direct-media");
        let lower = filename.to_ascii_lowercase();
        let media_type = if lower.ends_with(".jpg")
            || lower.ends_with(".jpeg")
            || lower.ends_with(".png")
            || lower.ends_with(".webp")
        {
            "image"
        } else if lower.ends_with(".mp3")
            || lower.ends_with(".m4a")
            || lower.ends_with(".wav")
            || lower.ends_with(".flac")
            || lower.ends_with(".ogg")
            || lower.ends_with(".aac")
        {
            "audio"
        } else {
            "video"
        };
        return Ok(ResolvedMedia {
            success: true,
            platform: MediaSource::Direct,
            title: sanitize_filename(filename, 120),
            creator: "Direct Link".to_string(),
            thumbnail: if media_type == "image" {
                Some(url.clone())
            } else {
                None
            },
            duration: None,
            media_type: media_type.to_string(),
            quality_label: "Original direct file".to_string(),
            source_url: url,
            fallback_source_urls: Vec::new(),
            selection_required: false,
            match_options: Vec::new(),
        });
    }

    // YouTube, Instagram Reels, SoundCloud, Threads -> yt-dlp --dump-single-json
    let ytdlp = resolve_binary("yt-dlp");
    let mut cmd = new_command(&ytdlp);
    cmd.arg("--dump-single-json")
        .arg("--no-warnings")
        .arg("--no-playlist")
        .arg("--skip-download")
        .arg("--socket-timeout")
        .arg("15")
        .arg("--retries")
        .arg("2");

    if let Some(cookie_file) = crate::auth::cookie_path_for(source) {
        if cookie_file.exists() {
            cmd.arg("--cookies").arg(cookie_file);
        }
    }
    cmd.arg(&url);

    let output = cmd
        .output()
        .await
        .map_err(|_| SavewaveError::from_code(ErrorCode::EngineUnavailable))?;

    if !output.status.success() {
        let stderr = String::from_utf8_lossy(&output.stderr);
        let (code, message) = format_classified_error(&stderr);
        if code == ErrorCode::AuthRequired {
            crate::auth::clear_site_cookies(source);
        }
        return Err(SavewaveError::new(code, message));
    }

    let stdout_text = String::from_utf8_lossy(&output.stdout);
    let json_line = stdout_text
        .lines()
        .rev()
        .find(|line| line.trim_start().starts_with('{'))
        .ok_or_else(|| SavewaveError::from_code(ErrorCode::NoMediaFound))?;
    let info: Value = serde_json::from_str(json_line)
        .map_err(|_| SavewaveError::from_code(ErrorCode::NoMediaFound))?;

    let title = info
        .get("title")
        .and_then(|v| v.as_str())
        .unwrap_or("Untitled media")
        .trim()
        .to_string();
    let creator = info
        .get("uploader")
        .or_else(|| info.get("channel"))
        .or_else(|| info.get("artist"))
        .and_then(|v| v.as_str())
        .unwrap_or(source.as_str())
        .trim()
        .to_string();
    let thumbnail = info
        .get("thumbnail")
        .and_then(|v| v.as_str())
        .map(|s| s.to_string());
    let duration = info
        .get("duration")
        .and_then(|v| v.as_f64())
        .map(|d| d.round() as u64);

    let media_type = match mode {
        MediaMode::Audio => "audio",
        MediaMode::Video => "video",
    };
    let quality_label = match mode {
        MediaMode::Audio => "Best available audio".to_string(),
        MediaMode::Video => {
            if let Some(h) = info.get("height").and_then(|v| v.as_u64()) {
                format!("Up to {h}p (Auto Best)")
            } else {
                "Best available quality".to_string()
            }
        }
    };

    Ok(ResolvedMedia {
        success: true,
        platform: source,
        title,
        creator,
        thumbnail,
        duration,
        media_type: media_type.to_string(),
        quality_label,
        source_url: url,
        fallback_source_urls: Vec::new(),
        selection_required: false,
        match_options: Vec::new(),
    })
}

pub async fn start_download_job(
    store: JobStore,
    request: DownloadRequest,
) -> Result<DownloadProgress, SavewaveError> {
    let source = request.source.unwrap_or_else(|| detect_source(&request.url));
    if is_unavailable_source(source, Some(&request.url)) {
        return Err(SavewaveError::from_code(ErrorCode::UnsupportedSource));
    }
    validate_public_url(&request.url)?;

    let job_id = uuid::Uuid::new_v4().to_string();
    let temp_dir = std::env::temp_dir().join("savewave").join(&job_id);
    tokio::fs::create_dir_all(&temp_dir)
        .await
        .map_err(|_| SavewaveError::from_code(ErrorCode::DownloadFailed))?;

    let downloads_dir = dirs::download_dir().unwrap_or_else(std::env::temp_dir);
    check_free_disk_space(&downloads_dir, 64 * 1024 * 1024)?;

    // Direct static media links (.mp4, .mp3, .png, .jpg, .webp, etc.) download natively via
    // multi-connection HTTP Range streaming with resume and SSRF redirect validation.
    // HLS/DASH manifests (.m3u8/.mpd) fall through to yt-dlp below.
    if source == MediaSource::Direct && !is_stream_manifest_url(&request.url) {
        let cancel_flag = Arc::new(AtomicBool::new(false));
        let initial = DownloadProgress {
            job_id: job_id.clone(),
            state: DownloadState::Downloading,
            percent: Some(0.0),
            downloaded_bytes: Some(0),
            total_bytes: None,
            speed: None,
            eta: None,
            filename: request.title.clone(),
            filenames: Vec::new(),
            error_code: None,
            error_message: None,
        };
        store.write().await.insert(
            job_id.clone(),
            ActiveJob {
                progress: initial.clone(),
                child: None,
                cancel: Arc::clone(&cancel_flag),
                temp_dir: temp_dir.clone(),
            },
        );

        let store_bg = Arc::clone(&store);
        let job_id_bg = job_id.clone();
        let mut cfg = DirectDownloadConfig::new(request.url.clone(), downloads_dir);
        cfg.preferred_filename = request.title.clone().filter(|t| !t.trim().is_empty());

        tokio::spawn(async move {
            let store_prog = Arc::clone(&store_bg);
            let jid_prog = job_id_bg.clone();
            let progress_cb = Arc::new(move |p: savewave_core::direct::DirectProgress| {
                if let Ok(mut guard) = store_prog.try_write() {
                    if let Some(job) = guard.get_mut(&jid_prog) {
                        if job.progress.state == DownloadState::Downloading {
                            job.progress.percent = p.percent;
                            job.progress.downloaded_bytes = Some(p.downloaded_bytes);
                            job.progress.total_bytes = p.total_bytes;
                            job.progress.speed = p.speed_bps.map(format_speed);
                            job.progress.eta = p.eta_seconds.map(format_eta);
                        }
                    }
                }
            });

            let result = download_direct_to_dir(cfg, cancel_flag, Some(progress_cb)).await;
            let mut guard = store_bg.write().await;
            if let Some(job) = guard.get_mut(&job_id_bg) {
                if job.progress.state != DownloadState::Cancelled {
                    match result {
                        Ok(outcome) => {
                            job.progress.state = DownloadState::Completed;
                            job.progress.percent = Some(100.0);
                            job.progress.downloaded_bytes = Some(outcome.bytes);
                            job.progress.total_bytes = Some(outcome.bytes);
                            job.progress.filename = Some(outcome.filename.clone());
                            job.progress.filenames = vec![outcome.filename];
                        }
                        Err(err) if err.code() == ErrorCode::Cancelled => {
                            job.progress.state = DownloadState::Cancelled;
                        }
                        Err(err) => {
                            let code = classify_error_text(err.message());
                            let final_code = if code == ErrorCode::DownloadFailed {
                                err.code()
                            } else {
                                code
                            };
                            job.progress.state = DownloadState::Error;
                            job.progress.error_code = Some(final_code.as_str().to_string());
                            job.progress.error_message = Some(final_code.user_message().to_string());
                        }
                    }
                }
            }
            let _ = tokio::fs::remove_dir_all(&temp_dir).await;
        });

        return Ok(initial);
    }

    let policy = create_download_policy(request.mode, Some(source));
    let safe_title = sanitize_filename(request.title.as_deref().unwrap_or("media"), 100);
    let ytdlp = resolve_binary("yt-dlp");
    let ffmpeg = resolve_binary("ffmpeg");

    let mut args: Vec<String> = Vec::new();
    if let Some(cookie_file) = crate::auth::cookie_path_for(source) {
        if cookie_file.exists() {
            args.push("--cookies".into());
            args.push(cookie_file.to_string_lossy().into_owned());
        }
    }
    if policy.max_items > 1 {
        args.push("--yes-playlist".into());
        args.push("--playlist-end".into());
        args.push(policy.max_items.to_string());
    } else {
        args.push("--no-playlist".into());
    }
    args.extend([
        "--no-simulate".into(),
        "--progress".into(),
        "--newline".into(),
        "--progress-template".into(),
        YTDLP_PROGRESS_TEMPLATE.into(),
        "--continue".into(),
        "--socket-timeout".into(),
        policy.socket_timeout_seconds.to_string(),
        "--retries".into(),
        policy.retries.to_string(),
        "--fragment-retries".into(),
        policy.fragment_retries.to_string(),
        "--extractor-retries".into(),
        policy.extractor_retries.to_string(),
        "--file-access-retries".into(),
        "3".into(),
        "--retry-sleep".into(),
        "1".into(),
        "--no-overwrites".into(),
        "--paths".into(),
        downloads_dir.to_string_lossy().into_owned(),
        "--paths".into(),
        format!("temp:{}", temp_dir.to_string_lossy()),
        "--ffmpeg-location".into(),
        ffmpeg.to_string_lossy().into_owned(),
        "--print".into(),
        "after_move:savewave-file:%(filepath)s".into(),
        "-o".into(),
        if policy.max_items > 1 {
            format!("{safe_title}-%(playlist_index)02d-%(id)s.%(ext)s")
        } else {
            format!("{safe_title}-%(id)s.%(ext)s")
        },
    ]);
    if is_stream_manifest_url(&request.url) {
        args.push("--concurrent-fragments".into());
        args.push("4".into());
    }
    args.extend(automatic_format_arguments(request.mode, Some(source)));
    args.push(canonical_media_url(&request.url));

    let mut child = new_command(&ytdlp)
        .args(&args)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .kill_on_drop(true)
        .spawn()
        .map_err(|_| SavewaveError::from_code(ErrorCode::EngineUnavailable))?;

    let stdout = child.stdout.take();
    let stderr = child.stderr.take();

    let initial = DownloadProgress {
        job_id: job_id.clone(),
        state: DownloadState::Downloading,
        percent: Some(0.0),
        downloaded_bytes: None,
        total_bytes: None,
        speed: None,
        eta: None,
        filename: None,
        filenames: Vec::new(),
        error_code: None,
        error_message: None,
    };

    store.write().await.insert(
        job_id.clone(),
        ActiveJob {
            progress: initial.clone(),
            child: Some(child),
            cancel: Arc::new(AtomicBool::new(false)),
            temp_dir: temp_dir.clone(),
        },
    );

    let store_bg = Arc::clone(&store);
    let job_id_bg = job_id.clone();
    let url_source = source;

    tokio::spawn(async move {
        let mut stderr_buf = String::new();

        let store_out = Arc::clone(&store_bg);
        let jid_out = job_id_bg.clone();
        let stdout_task = tokio::spawn(async move {
            if let Some(out) = stdout {
                let mut reader = BufReader::new(out).lines();
                while let Ok(Some(line)) = reader.next_line().await {
                    if let Some(parsed) = parse_ytdlp_progress_line(&line) {
                        let mut guard = store_out.write().await;
                        if let Some(job) = guard.get_mut(&jid_out) {
                            if let Some(pct) = parsed.percent {
                                job.progress.percent = Some(pct);
                            }
                            if let Some(dl) = parsed.downloaded_bytes {
                                job.progress.downloaded_bytes = Some(dl);
                            }
                            if let Some(tot) = parsed.total_bytes {
                                job.progress.total_bytes = Some(tot);
                            }
                            if let Some(speed) = parsed.speed {
                                job.progress.speed = Some(speed);
                            }
                            if let Some(eta) = parsed.eta {
                                job.progress.eta = Some(eta);
                            }
                        }
                    }
                    if let Some(path_str) = line.strip_prefix("savewave-file:") {
                        let name = Path::new(path_str.trim())
                            .file_name()
                            .and_then(|n| n.to_str())
                            .unwrap_or("saved-media")
                            .to_string();
                        let mut guard = store_out.write().await;
                        if let Some(job) = guard.get_mut(&jid_out) {
                            job.progress.filename = Some(name.clone());
                            if !job.progress.filenames.contains(&name) {
                                job.progress.filenames.push(name);
                            }
                        }
                    }
                }
            }
        });

        let stderr_task = tokio::spawn(async move {
            let mut acc = String::new();
            if let Some(err) = stderr {
                let mut reader = BufReader::new(err).lines();
                while let Ok(Some(line)) = reader.next_line().await {
                    if acc.len() < 16_000 {
                        acc.push_str(&line);
                        acc.push('\n');
                    }
                }
            }
            acc
        });

        let _ = stdout_task.await;
        if let Ok(err_text) = stderr_task.await {
            stderr_buf = err_text;
        }

        let mut child_opt = {
            let mut guard = store_bg.write().await;
            guard.get_mut(&job_id_bg).and_then(|j| j.child.take())
        };

        let status = match child_opt.as_mut() {
            Some(c) => c.wait().await.ok(),
            None => None,
        };

        let mut guard = store_bg.write().await;
        if let Some(job) = guard.get_mut(&job_id_bg) {
            if job.progress.state != DownloadState::Cancelled {
                if status.map(|s| s.success()).unwrap_or(false) {
                    job.progress.state = DownloadState::Completed;
                    job.progress.percent = Some(100.0);
                } else {
                    let (code, message) = format_classified_error(&stderr_buf);
                    if code == ErrorCode::AuthRequired {
                        crate::auth::clear_site_cookies(url_source);
                    }
                    job.progress.state = DownloadState::Error;
                    job.progress.error_code = Some(code.as_str().to_string());
                    job.progress.error_message = Some(message);
                }
            }
        }
        let _ = tokio::fs::remove_dir_all(&temp_dir).await;
    });

    Ok(initial)
}
