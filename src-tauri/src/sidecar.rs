use regex::Regex;
use savewave_core::errors::{classify_error_text, ErrorCode, SavewaveError};
use savewave_core::filename::sanitize_filename;
use savewave_core::models::{
    DownloadProgress, DownloadRequest, DownloadState, EngineStatus, MediaMode, MediaSource,
    ResolvedMedia,
};
use savewave_core::quality::{automatic_format_arguments, create_download_policy};
use savewave_core::sources::{canonical_media_url, detect_source, is_unavailable_source, validate_public_url};
use savewave_core::APP_VERSION;
use serde_json::Value;
use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::sync::{Arc, OnceLock};
use tokio::io::{AsyncBufReadExt, AsyncWriteExt, BufReader};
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

pub struct ActiveJob {
    pub progress: DownloadProgress,
    pub child: Option<Child>,
    pub temp_dir: PathBuf,
}

pub type JobStore = Arc<RwLock<HashMap<String, ActiveJob>>>;

async fn write_unique_direct(directory: &Path, filename: &str, bytes: &[u8]) -> std::io::Result<String> {
    let path = Path::new(filename);
    let stem = path.file_stem().and_then(|s| s.to_str()).unwrap_or("media");
    let extension = path.extension().and_then(|s| s.to_str()).unwrap_or("");
    for index in 0..10_000 {
        let suffix = if index == 0 { String::new() } else { format!(" ({index})") };
        let name = if extension.is_empty() { format!("{stem}{suffix}") } else { format!("{stem}{suffix}.{extension}") };
        let destination = directory.join(&name);
        match tokio::fs::OpenOptions::new().write(true).create_new(true).open(&destination).await {
            Ok(mut file) => {
                if let Err(error) = file.write_all(bytes).await {
                    drop(file);
                    let _ = tokio::fs::remove_file(&destination).await;
                    return Err(error);
                }
                return Ok(name);
            }
            Err(error) if error.kind() == std::io::ErrorKind::AlreadyExists => continue,
            Err(error) => return Err(error),
        }
    }
    Err(std::io::Error::new(std::io::ErrorKind::AlreadyExists, "No available filename"))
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
    use super::{write_unique_direct, ytdlp_check_due, Duration};

    #[test]
    fn checks_when_forced_missing_or_expired() {
        assert!(ytdlp_check_due(false, None));
        assert!(ytdlp_check_due(true, Some(Duration::from_secs(1))));
        assert!(!ytdlp_check_due(false, Some(Duration::from_secs(86_399))));
        assert!(ytdlp_check_due(false, Some(Duration::from_secs(86_400))));
    }

    #[tokio::test]
    async fn direct_file_keeps_every_byte_and_does_not_overwrite() {
        let dir = std::env::temp_dir().join(format!("savewave-direct-test-{}", uuid::Uuid::new_v4()));
        tokio::fs::create_dir_all(&dir).await.unwrap();
        let animated_webp = b"RIFF\x20\x00\x00\x00WEBPANIM\x00\x00\x00\x00ANMF\x00\x00\x00\x00ANMF\x01\x02\x03\x04";
        tokio::fs::write(dir.join("image.webp"), b"existing").await.unwrap();
        let saved = write_unique_direct(&dir, "image.webp", animated_webp).await.unwrap();
        assert_eq!(saved, "image (1).webp");
        assert_eq!(tokio::fs::read(dir.join(&saved)).await.unwrap(), animated_webp);
        assert_eq!(tokio::fs::read(dir.join("image.webp")).await.unwrap(), b"existing");
        tokio::fs::remove_dir_all(dir).await.unwrap();
    }
}

fn new_command(program: &Path) -> Command {
    let mut cmd = Command::new(program);
    #[cfg(target_os = "windows")]
    cmd.creation_flags(CREATE_NO_WINDOW);
    cmd
}

pub fn instagram_cookie_path() -> PathBuf {
    dirs::data_local_dir()
        .unwrap_or_else(std::env::temp_dir)
        .join("Savewave")
        .join("instagram-session.txt")
}

pub async fn check_engine_status() -> EngineStatus {
    let ytdlp = resolve_binary("yt-dlp");
    let ffmpeg = resolve_binary("ffmpeg");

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
            EngineStatus {
                available: true,
                initializing: false,
                version: APP_VERSION.to_string(),
                engine_version: Some(engine_version),
                ffmpeg_version: Some(ffmpeg_version),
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

    // Spotify is resolved 100% natively in Rust (savewave-core Spotify Matcher v2)!
    if source == MediaSource::Spotify {
        return savewave_core::spotify::resolve_spotify_smart_match(&url).await;
    }

    // Direct media links don't need yt-dlp metadata extraction
    if source == MediaSource::Direct {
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
        .arg("2")
        .arg("--force-ipv4");

    if source == MediaSource::Instagram {
        let cookie_file = instagram_cookie_path();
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
        let code = classify_error_text(&stderr);
        if source == MediaSource::Instagram
            && matches!(
                code,
                ErrorCode::AuthRequired | ErrorCode::SourceForbidden | ErrorCode::SourceRejected
            )
        {
            let _ = std::fs::remove_file(instagram_cookie_path());
        }
        return Err(SavewaveError::from_code(code));
    }

    let info: Value = serde_json::from_slice(&output.stdout)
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

    // Direct media links (.mp4, .mp3, .png, .jpg, .webp, etc.) download natively via HTTP
    // instead of yt-dlp, so direct images and raw media files always succeed instantaneously.
    if source == MediaSource::Direct {
        let parsed = url::Url::parse(&request.url)
            .map_err(|_| SavewaveError::from_code(ErrorCode::InvalidUrl))?;
        let raw_name = parsed
            .path_segments()
            .and_then(|mut s| s.next_back())
            .filter(|s| !s.is_empty())
            .unwrap_or("direct-media");
        let ext = Path::new(raw_name)
            .extension()
            .and_then(|e| e.to_str())
            .unwrap_or("bin");
        let stem = request
            .title
            .as_deref()
            .map(|t| sanitize_filename(t, 100))
            .unwrap_or_else(|| sanitize_filename(raw_name, 100));
        let filename = if stem.to_ascii_lowercase().ends_with(&format!(".{}", ext.to_ascii_lowercase())) {
            stem
        } else {
            format!("{stem}.{ext}")
        };
        let initial = DownloadProgress {
            job_id: job_id.clone(),
            state: DownloadState::Downloading,
            percent: Some(5.0),
            downloaded_bytes: None,
            total_bytes: None,
            speed: None,
            eta: None,
            filename: Some(filename.clone()),
            filenames: vec![filename.clone()],
            error_code: None,
            error_message: None,
        };
        store.write().await.insert(
            job_id.clone(),
            ActiveJob {
                progress: initial.clone(),
                child: None,
                temp_dir: temp_dir.clone(),
            },
        );

        let store_bg = Arc::clone(&store);
        let job_id_bg = job_id.clone();
        let req_url = request.url.clone();
        tokio::spawn(async move {
            let client = reqwest::Client::builder()
                .timeout(std::time::Duration::from_secs(120))
                .user_agent("Savewave/2.0")
                .build();
            let res = match client {
                Ok(c) => match c.get(&req_url).send().await {
                    Ok(r) if r.status().is_success() => r.bytes().await.map_err(|e| e.to_string()),
                    Ok(r) => Err(format!("HTTP error {}", r.status().as_u16())),
                    Err(e) => Err(e.to_string()),
                },
                Err(e) => Err(e.to_string()),
            };
            let cancelled = store_bg.read().await.get(&job_id_bg)
                .map(|job| job.progress.state == DownloadState::Cancelled).unwrap_or(true);
            let write_res = match res {
                Ok(bytes) if !cancelled => write_unique_direct(&downloads_dir, &filename, &bytes).await.map_err(|e| e.to_string()),
                Ok(_) => Err("Download cancelled".to_string()),
                Err(e) => Err(e),
            };
            let mut guard = store_bg.write().await;
            if let Some(job) = guard.get_mut(&job_id_bg) {
                if job.progress.state != DownloadState::Cancelled {
                    match write_res {
                        Ok(name) => {
                            job.progress.state = DownloadState::Completed;
                            job.progress.percent = Some(100.0);
                            job.progress.filename = Some(name.clone());
                            job.progress.filenames = vec![name];
                        }
                        Err(err_text) => {
                            let code = classify_error_text(&err_text);
                            job.progress.state = DownloadState::Error;
                            job.progress.error_code = Some(code.as_str().to_string());
                            job.progress.error_message = Some(code.user_message().to_string());
                        }
                    }
                } else if let Ok(name) = write_res {
                    let _ = tokio::fs::remove_file(downloads_dir.join(name)).await;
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
    if source == MediaSource::Instagram {
        let cookie_file = instagram_cookie_path();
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
        "--newline".into(),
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
        "--force-ipv4".into(),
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
    args.extend(automatic_format_arguments(request.mode, Some(source)));
    args.push(canonical_media_url(&request.url));

    let mut child = new_command(&ytdlp)
        .args(&args)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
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
                    if let Some(caps) = progress_re().captures(&line) {
                        if let Ok(pct) = caps[1].parse::<f64>() {
                            let mut guard = store_out.write().await;
                            if let Some(job) = guard.get_mut(&jid_out) {
                                job.progress.percent = Some(pct.min(100.0));
                                if let Some(se) = speed_eta_re().captures(&line) {
                                    job.progress.speed = Some(se[1].to_string());
                                    job.progress.eta = Some(se[2].to_string());
                                }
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
                    let code = classify_error_text(&stderr_buf);
                    if url_source == MediaSource::Instagram
                        && matches!(
                            code,
                            ErrorCode::AuthRequired
                                | ErrorCode::SourceForbidden
                                | ErrorCode::SourceRejected
                        )
                    {
                        let _ = std::fs::remove_file(instagram_cookie_path());
                    }
                    job.progress.state = DownloadState::Error;
                    job.progress.error_code = Some(code.as_str().to_string());
                    job.progress.error_message = Some(code.user_message().to_string());
                }
            }
        }
        let _ = tokio::fs::remove_dir_all(&temp_dir).await;
    });

    Ok(initial)
}
