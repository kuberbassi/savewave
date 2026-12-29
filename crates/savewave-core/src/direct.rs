use crate::errors::{ErrorCode, SavewaveError};
use crate::filename::sanitize_filename;
use crate::sources::validate_public_url;
use reqwest::header::{ACCEPT_RANGES, CONTENT_DISPOSITION, CONTENT_LENGTH, CONTENT_RANGE, ETAG, RANGE};
use reqwest::{redirect, Client, StatusCode};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::fs::{self, File, OpenOptions};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::Arc;
use std::time::{Duration, Instant};

pub const SEGMENT_THRESHOLD_BYTES: u64 = 2 * 1024 * 1024; // 2 MiB
pub const DEFAULT_CONNECTIONS: usize = 12;
pub const MAX_SEGMENT_RETRIES: u32 = 3;
const MAX_REDIRECTS: usize = 10;
const WRITE_COALESCE_BYTES: usize = 512 * 1024;

#[derive(Debug, Clone)]
pub struct DirectProbe {
    pub final_url: String,
    pub content_length: Option<u64>,
    pub accept_ranges: bool,
    pub filename: Option<String>,
    pub etag: Option<String>,
}

#[derive(Debug, Clone)]
pub struct DirectProgress {
    pub downloaded_bytes: u64,
    pub total_bytes: Option<u64>,
    pub percent: Option<f64>,
    pub speed_bps: Option<u64>,
    pub eta_seconds: Option<u64>,
    pub connections_used: usize,
}

#[derive(Debug, Clone)]
pub struct DirectDownloadOutcome {
    pub filename: String,
    pub path: PathBuf,
    pub bytes: u64,
    pub connections_used: usize,
    pub resumed_bytes: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
struct SegmentState {
    start: u64,
    end: u64,
    done: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
struct ResumeMeta {
    url: String,
    total_bytes: u64,
    etag: Option<String>,
    segments: Vec<SegmentState>,
}

pub fn parse_content_range_total(header_value: &str) -> Option<u64> {
    let trimmed = header_value.trim();
    let (_, total_part) = trimmed.split_once('/')?;
    let total_str = total_part.trim();
    if total_str == "*" {
        return None;
    }
    total_str.parse::<u64>().ok().filter(|&n| n > 0)
}

pub fn parse_content_disposition_filename(header_value: &str) -> Option<String> {
    let mut plain: Option<String> = None;
    let mut ext_utf8: Option<String> = None;

    for raw_part in header_value.split(';') {
        let part = raw_part.trim();
        let Some((key, val)) = part.split_once('=') else {
            continue;
        };
        let key_lc = key.trim().to_ascii_lowercase();
        let val = val.trim();
        if key_lc == "filename*" {
            let encoded = val
                .trim_matches('"')
                .split_once("''")
                .map(|(_, rest)| rest)
                .unwrap_or(val.trim_matches('"'));
            let decoded = percent_decode(encoded);
            let candidate = clean_disposition_candidate(&decoded);
            if let Some(name) = candidate {
                ext_utf8 = Some(name);
            }
        } else if key_lc == "filename" {
            let unquoted = val.trim_matches('"').trim_matches('\'');
            if let Some(name) = clean_disposition_candidate(unquoted) {
                plain = Some(name);
            }
        }
    }

    ext_utf8.or(plain)
}

fn clean_disposition_candidate(raw: &str) -> Option<String> {
    let basename = raw.rsplit(['/', '\\']).next().unwrap_or(raw).trim();
    if basename.is_empty() || basename == "." || basename == ".." {
        return None;
    }
    Some(sanitize_filename(basename, 120))
}

fn percent_decode(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            if let (Some(h), Some(l)) = (hex_val(bytes[i + 1]), hex_val(bytes[i + 2])) {
                out.push((h << 4) | l);
                i += 3;
                continue;
            }
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

fn hex_val(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}

pub fn compute_segments(total_bytes: u64, connections: usize) -> Vec<(u64, u64)> {
    if total_bytes == 0 {
        return Vec::new();
    }
    let count = connections.clamp(1, 16).min(total_bytes as usize) as u64;
    let base = total_bytes / count;
    let rem = total_bytes % count;
    let mut segments = Vec::with_capacity(count as usize);
    let mut cursor = 0u64;
    for i in 0..count {
        let len = base + u64::from(i < rem);
        if len == 0 {
            continue;
        }
        let end = cursor + len - 1;
        segments.push((cursor, end));
        cursor = end + 1;
    }
    segments
}

pub fn build_safe_client(timeout_secs: u64, user_agent: &str) -> Result<Client, SavewaveError> {
    build_client_inner(timeout_secs, user_agent, true)
}

fn build_client_inner(
    timeout_secs: u64,
    user_agent: &str,
    validate_redirects: bool,
) -> Result<Client, SavewaveError> {
    let policy = redirect::Policy::custom(move |attempt| {
        if attempt.previous().len() >= MAX_REDIRECTS {
            return attempt.error("Too many redirects");
        }
        if validate_redirects && validate_public_url(attempt.url().as_str()).is_err() {
            return attempt.error("Redirect target is not a valid public HTTP(S) URL");
        }
        attempt.follow()
    });

    Client::builder()
        .redirect(policy)
        .connect_timeout(Duration::from_secs(20))
        .timeout(Duration::from_secs(timeout_secs))
        .user_agent(user_agent)
        .build()
        .map_err(|_| SavewaveError::from_code(ErrorCode::NetworkError))
}

fn short_url_hash(url: &str) -> String {
    let mut hasher = Sha256::new();
    hasher.update(url.as_bytes());
    let full = hex::encode(hasher.finalize());
    full[..12].to_string()
}

pub fn write_at_offset(file: &File, offset: u64, data: &[u8]) -> std::io::Result<()> {
    #[cfg(windows)]
    {
        use std::os::windows::fs::FileExt;
        let mut written = 0usize;
        while written < data.len() {
            let n = file.seek_write(&data[written..], offset + written as u64)?;
            if n == 0 {
                return Err(std::io::Error::new(
                    std::io::ErrorKind::WriteZero,
                    "short write at offset",
                ));
            }
            written += n;
        }
        Ok(())
    }
    #[cfg(unix)]
    {
        use std::os::unix::fs::FileExt;
        file.write_all_at(data, offset)
    }
    #[cfg(not(any(windows, unix)))]
    {
        use std::io::Seek;
        let _ = (file, offset, data);
        Err(std::io::Error::new(
            std::io::ErrorKind::Unsupported,
            "positional writes unsupported on this target",
        ))
    }
}

fn unique_final_path(directory: &Path, filename: &str) -> std::io::Result<(String, PathBuf)> {
    let path = Path::new(filename);
    let stem = path.file_stem().and_then(|s| s.to_str()).unwrap_or("media");
    let extension = path.extension().and_then(|s| s.to_str()).unwrap_or("");
    for index in 0..10_000 {
        let suffix = if index == 0 {
            String::new()
        } else {
            format!(" ({index})")
        };
        let name = if extension.is_empty() {
            format!("{stem}{suffix}")
        } else {
            format!("{stem}{suffix}.{extension}")
        };
        let candidate = directory.join(&name);
        if !candidate.exists() {
            return Ok((name, candidate));
        }
    }
    Err(std::io::Error::new(
        std::io::ErrorKind::AlreadyExists,
        "No available filename",
    ))
}

fn finalize_part_file(part_path: &Path, directory: &Path, filename: &str) -> std::io::Result<(String, PathBuf)> {
    let (name, dest) = unique_final_path(directory, filename)?;
    if let Err(err) = fs::rename(part_path, &dest) {
        fs::copy(part_path, &dest)?;
        let _ = fs::remove_file(part_path);
        let _ = err;
    }
    Ok((name, dest))
}

fn ensure_filename_extension(stem_or_name: &str, url: &str) -> String {
    let cleaned = sanitize_filename(stem_or_name, 120);
    if Path::new(&cleaned).extension().is_some() {
        return cleaned;
    }
    if let Ok(parsed) = url::Url::parse(url) {
        if let Some(last) = parsed.path_segments().and_then(|mut s| s.next_back()) {
            if let Some(ext) = Path::new(last).extension().and_then(|e| e.to_str()) {
                if !ext.is_empty() && ext.len() <= 10 && ext.bytes().all(|b| b.is_ascii_alphanumeric()) {
                    return format!("{cleaned}.{ext}");
                }
            }
        }
    }
    cleaned
}

fn fallback_filename_from_url(url: &str) -> String {
    if let Ok(parsed) = url::Url::parse(url) {
        let host = parsed.host_str().unwrap_or_default().to_ascii_lowercase();
        if host == "docs.google.com" {
            let fmt = parsed
                .query_pairs()
                .find(|(k, _)| k == "format")
                .map(|(_, v)| v.into_owned())
                .unwrap_or_else(|| "docx".to_string());
            let base = if parsed.path().starts_with("/spreadsheets/") {
                "google-sheet"
            } else if parsed.path().starts_with("/presentation/") {
                "google-slides"
            } else {
                "google-doc"
            };
            return sanitize_filename(&format!("{base}.{fmt}"), 120);
        }
        if host == "drive.usercontent.google.com" && parsed.path() == "/download" {
            return "google-drive-file.bin".to_string();
        }
    }
    url::Url::parse(url)
        .ok()
        .and_then(|parsed| {
            parsed
                .path_segments()
                .and_then(|mut s| s.next_back())
                .filter(|s| !s.is_empty())
                .map(|s| sanitize_filename(&percent_decode(s), 120))
        })
        .unwrap_or_else(|| "direct-media.bin".to_string())
}

fn is_cloud_html_block(url: &url::Url, content_type: &str) -> bool {
    let host = url.host_str().unwrap_or_default().to_ascii_lowercase();
    let ct = content_type.to_ascii_lowercase();
    (host.ends_with("google.com")
        || host.ends_with("googleusercontent.com")
        || host.ends_with("dropbox.com"))
        && ct.contains("text/html")
}

pub async fn probe_direct(client: &Client, url: &str) -> Result<DirectProbe, SavewaveError> {
    let mut final_url = url.to_string();
    let mut content_length: Option<u64> = None;
    let mut accept_ranges = false;
    let mut filename: Option<String> = None;
    let mut etag: Option<String> = None;

    if let Ok(resp) = client.head(url).send().await {
        if resp.status().is_success() {
            final_url = resp.url().as_str().to_string();
            content_length = resp
                .headers()
                .get(CONTENT_LENGTH)
                .and_then(|v| v.to_str().ok())
                .and_then(|s| s.trim().parse::<u64>().ok())
                .filter(|&n| n > 0);
            accept_ranges = resp
                .headers()
                .get(ACCEPT_RANGES)
                .and_then(|v| v.to_str().ok())
                .map(|s| s.to_ascii_lowercase().contains("bytes"))
                .unwrap_or(false);
            filename = resp
                .headers()
                .get(CONTENT_DISPOSITION)
                .and_then(|v| v.to_str().ok())
                .and_then(parse_content_disposition_filename);
            etag = resp
                .headers()
                .get(ETAG)
                .and_then(|v| v.to_str().ok())
                .map(|s| s.trim().to_string());
        }
    }

    // If HEAD didn't give us Range support + length (many servers reject HEAD or omit headers),
    // probe with Range: bytes=0-0.
    if !accept_ranges || content_length.is_none() {
        if let Ok(resp) = client.get(&final_url).header(RANGE, "bytes=0-0").send().await {
            if resp.status() == StatusCode::PARTIAL_CONTENT {
                final_url = resp.url().as_str().to_string();
                accept_ranges = true;
                if let Some(total) = resp
                    .headers()
                    .get(CONTENT_RANGE)
                    .and_then(|v| v.to_str().ok())
                    .and_then(parse_content_range_total)
                {
                    content_length = Some(total);
                }
                if filename.is_none() {
                    filename = resp
                        .headers()
                        .get(CONTENT_DISPOSITION)
                        .and_then(|v| v.to_str().ok())
                        .and_then(parse_content_disposition_filename);
                }
                if etag.is_none() {
                    etag = resp
                        .headers()
                        .get(ETAG)
                        .and_then(|v| v.to_str().ok())
                        .map(|s| s.trim().to_string());
                }
            } else if resp.status().is_success() {
                final_url = resp.url().as_str().to_string();
                if content_length.is_none() {
                    content_length = resp
                        .headers()
                        .get(CONTENT_LENGTH)
                        .and_then(|v| v.to_str().ok())
                        .and_then(|s| s.trim().parse::<u64>().ok())
                        .filter(|&n| n > 0);
                }
                if filename.is_none() {
                    filename = resp
                        .headers()
                        .get(CONTENT_DISPOSITION)
                        .and_then(|v| v.to_str().ok())
                        .and_then(parse_content_disposition_filename);
                }
            }
            drop(resp);
        }
    }

    Ok(DirectProbe {
        final_url,
        content_length,
        accept_ranges,
        filename,
        etag,
    })
}

fn load_matching_meta(meta_path: &Path, part_path: &Path, url: &str, total: u64, etag: &Option<String>) -> Option<ResumeMeta> {
    let raw = fs::read_to_string(meta_path).ok()?;
    let meta: ResumeMeta = serde_json::from_str(&raw).ok()?;
    let part_len = fs::metadata(part_path).ok()?.len();
    if meta.url != url || meta.total_bytes != total || part_len != total {
        return None;
    }
    if let (Some(expected), Some(saved)) = (etag.as_deref(), meta.etag.as_deref()) {
        if expected != saved {
            return None;
        }
    }
    Some(meta)
}

fn save_meta(meta_path: &Path, meta: &ResumeMeta) -> std::io::Result<()> {
    let tmp = meta_path.with_extension("meta.tmp");
    let json = serde_json::to_vec(meta)
        .map_err(|e| std::io::Error::new(std::io::ErrorKind::InvalidData, e))?;
    fs::write(&tmp, json)?;
    let _ = fs::remove_file(meta_path);
    fs::rename(&tmp, meta_path)
}

fn emit_progress(
    cb: &Option<Arc<dyn Fn(DirectProgress) + Send + Sync>>,
    downloaded: u64,
    total: Option<u64>,
    started: Instant,
    resumed_bytes: u64,
    connections_used: usize,
) {
    let Some(callback) = cb else {
        return;
    };
    let elapsed = started.elapsed().as_secs_f64().max(0.001);
    let session_bytes = downloaded.saturating_sub(resumed_bytes);
    let speed_bps = if session_bytes > 0 {
        Some((session_bytes as f64 / elapsed) as u64)
    } else {
        None
    };
    let percent = total.map(|t| {
        if t == 0 {
            100.0
        } else {
            ((downloaded as f64 / t as f64) * 100.0).clamp(0.0, 99.9)
        }
    });
    let eta_seconds = match (total, speed_bps) {
        (Some(t), Some(spd)) if spd > 0 && t > downloaded => Some((t - downloaded) / spd),
        _ => None,
    };
    callback(DirectProgress {
        downloaded_bytes: downloaded,
        total_bytes: total,
        percent,
        speed_bps,
        eta_seconds,
        connections_used,
    });
}

async fn download_segment_with_retry(
    client: &Client,
    url: &str,
    part_path: &Path,
    start: u64,
    end: u64,
    downloaded: Arc<AtomicU64>,
    cancel: Arc<AtomicBool>,
    progress_cb: Option<Arc<dyn Fn(DirectProgress) + Send + Sync>>,
    total_bytes: u64,
    started: Instant,
    resumed_bytes: u64,
    connections_used: usize,
) -> Result<(), SavewaveError> {
    let expected_len = end - start + 1;
    let range_header = format!("bytes={start}-{end}");
    let mut last_err = SavewaveError::from_code(ErrorCode::DownloadFailed);

    for attempt in 0..MAX_SEGMENT_RETRIES {
        if cancel.load(Ordering::SeqCst) {
            return Err(SavewaveError::from_code(ErrorCode::Cancelled));
        }

        let mut seg_written: u64 = 0;
        let attempt_res: Result<(), SavewaveError> = async {
            let mut resp = client
                .get(url)
                .header(RANGE, &range_header)
                .send()
                .await
                .map_err(|e| SavewaveError::new(ErrorCode::NetworkError, e.to_string()))?;

            if resp.status() != StatusCode::PARTIAL_CONTENT {
                return Err(SavewaveError::new(
                    ErrorCode::DownloadFailed,
                    format!("Expected HTTP 206 for range {range_header}, got {}", resp.status().as_u16()),
                ));
            }

            let file = OpenOptions::new()
                .write(true)
                .open(part_path)
                .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;

            let mut buf = Vec::with_capacity(WRITE_COALESCE_BYTES);
            let mut flush_offset = start;
            let mut last_emit = Instant::now();

            while let Some(chunk) = resp
                .chunk()
                .await
                .map_err(|e| SavewaveError::new(ErrorCode::NetworkError, e.to_string()))?
            {
                if cancel.load(Ordering::SeqCst) {
                    return Err(SavewaveError::from_code(ErrorCode::Cancelled));
                }
                let remaining = expected_len.saturating_sub(seg_written);
                if remaining == 0 {
                    break;
                }
                let slice_len = (chunk.len() as u64).min(remaining) as usize;
                let slice = &chunk[..slice_len];
                buf.extend_from_slice(slice);
                seg_written += slice_len as u64;

                if buf.len() >= WRITE_COALESCE_BYTES {
                    write_at_offset(&file, flush_offset, &buf)
                        .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
                    flush_offset += buf.len() as u64;
                    buf.clear();
                }

                let total_dl = downloaded.fetch_add(slice_len as u64, Ordering::Relaxed) + slice_len as u64;
                if last_emit.elapsed() >= Duration::from_millis(120) {
                    last_emit = Instant::now();
                    emit_progress(
                        &progress_cb,
                        total_dl,
                        Some(total_bytes),
                        started,
                        resumed_bytes,
                        connections_used,
                    );
                }
            }

            if !buf.is_empty() {
                write_at_offset(&file, flush_offset, &buf)
                    .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
            }

            if seg_written != expected_len {
                return Err(SavewaveError::new(
                    ErrorCode::NetworkError,
                    format!("Incomplete segment {range_header}: got {seg_written}/{expected_len}"),
                ));
            }
            Ok(())
        }
        .await;

        match attempt_res {
            Ok(()) => return Ok(()),
            Err(err) if err.code() == ErrorCode::Cancelled => return Err(err),
            Err(err) => {
                // Roll back bytes counted for the failed attempt so progress stays accurate.
                downloaded.fetch_sub(seg_written, Ordering::Relaxed);
                last_err = err;
                if attempt + 1 < MAX_SEGMENT_RETRIES {
                    let backoff_ms = 300u64 << attempt;
                    tokio::time::sleep(Duration::from_millis(backoff_ms)).await;
                }
            }
        }
    }

    Err(last_err)
}

async fn download_single_stream(
    client: &Client,
    url: &str,
    part_path: &Path,
    known_total: Option<u64>,
    cancel: Arc<AtomicBool>,
    pause_on_cancel: bool,
    progress_cb: Option<Arc<dyn Fn(DirectProgress) + Send + Sync>>,
) -> Result<u64, SavewaveError> {
    let mut resp = client
        .get(url)
        .send()
        .await
        .map_err(|e| SavewaveError::new(ErrorCode::NetworkError, e.to_string()))?;

    if !resp.status().is_success() {
        return Err(SavewaveError::new(
            ErrorCode::DownloadFailed,
            format!("HTTP error {}", resp.status().as_u16()),
        ));
    }

    let content_type = resp
        .headers()
        .get(reqwest::header::CONTENT_TYPE)
        .and_then(|v| v.to_str().ok())
        .unwrap_or("");
    if is_cloud_html_block(resp.url(), content_type) {
        return Err(SavewaveError::new(
            ErrorCode::DownloadFailed,
            "This cloud link is private or returned a web page instead of a file. Set sharing to 'Anyone with the link'.",
        ));
    }

    let total = resp
        .content_length()
        .filter(|&n| n > 0)
        .or(known_total);
    let mut file = File::create(part_path)
        .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
    let mut downloaded: u64 = 0;
    let started = Instant::now();
    let mut last_emit = Instant::now();

    while let Some(chunk) = resp
        .chunk()
        .await
        .map_err(|e| SavewaveError::new(ErrorCode::NetworkError, e.to_string()))?
    {
        if cancel.load(Ordering::SeqCst) {
            drop(file);
            if !pause_on_cancel {
                let _ = fs::remove_file(part_path);
            }
            return Err(SavewaveError::from_code(ErrorCode::Cancelled));
        }
        file.write_all(&chunk)
            .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
        downloaded += chunk.len() as u64;
        if last_emit.elapsed() >= Duration::from_millis(120) {
            last_emit = Instant::now();
            emit_progress(&progress_cb, downloaded, total, started, 0, 1);
        }
    }
    file.flush()
        .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
    Ok(downloaded)
}

#[derive(Clone)]
pub struct DirectDownloadConfig {
    pub url: String,
    pub downloads_dir: PathBuf,
    pub preferred_filename: Option<String>,
    pub connections: usize,
    pub segment_threshold_bytes: u64,
    pub timeout_secs: u64,
    pub user_agent: String,
    /// When true, cancelling leaves `.savewave.part` and `.savewave.meta` intact for instant resume.
    pub pause_on_cancel: bool,
}

impl DirectDownloadConfig {
    pub fn new(url: String, downloads_dir: PathBuf) -> Self {
        Self {
            url,
            downloads_dir,
            preferred_filename: None,
            connections: DEFAULT_CONNECTIONS,
            segment_threshold_bytes: SEGMENT_THRESHOLD_BYTES,
            timeout_secs: 180,
            user_agent: "Savewave/2.0".to_string(),
            pause_on_cancel: false,
        }
    }
}

pub async fn download_direct_to_dir(
    config: DirectDownloadConfig,
    cancel: Arc<AtomicBool>,
    progress_cb: Option<Arc<dyn Fn(DirectProgress) + Send + Sync>>,
) -> Result<DirectDownloadOutcome, SavewaveError> {
    validate_public_url(&config.url)?;
    download_direct_inner(config, cancel, progress_cb, true).await
}

async fn download_direct_inner(
    config: DirectDownloadConfig,
    cancel: Arc<AtomicBool>,
    progress_cb: Option<Arc<dyn Fn(DirectProgress) + Send + Sync>>,
    validate_redirects: bool,
) -> Result<DirectDownloadOutcome, SavewaveError> {
    fs::create_dir_all(&config.downloads_dir)
        .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;

    let client = build_client_inner(config.timeout_secs, &config.user_agent, validate_redirects)?;
    let probe = probe_direct(&client, &config.url).await?;

    if cancel.load(Ordering::SeqCst) {
        return Err(SavewaveError::from_code(ErrorCode::Cancelled));
    }

    let raw_filename = config
        .preferred_filename
        .as_deref()
        .filter(|s| !s.trim().is_empty())
        .map(|s| ensure_filename_extension(s, &probe.final_url))
        .or(probe.filename.clone())
        .unwrap_or_else(|| fallback_filename_from_url(&probe.final_url));
    let safe_name = sanitize_filename(&raw_filename, 120);
    let url_hash = short_url_hash(&config.url);
    let part_path = config
        .downloads_dir
        .join(format!(".{safe_name}.{url_hash}.savewave.part"));
    let meta_path = config
        .downloads_dir
        .join(format!(".{safe_name}.{url_hash}.savewave.meta"));

    let use_segmented = probe.accept_ranges
        && probe
            .content_length
            .map(|len| len >= config.segment_threshold_bytes)
            .unwrap_or(false)
        && config.connections > 1;

    if use_segmented {
        let total = probe.content_length.unwrap_or(0);
        let meta = load_matching_meta(&meta_path, &part_path, &config.url, total, &probe.etag)
            .unwrap_or_else(|| {
                let segments = compute_segments(total, config.connections)
                    .into_iter()
                    .map(|(start, end)| SegmentState {
                        start,
                        end,
                        done: false,
                    })
                    .collect();
                ResumeMeta {
                    url: config.url.clone(),
                    total_bytes: total,
                    etag: probe.etag.clone(),
                    segments,
                }
            });

        // Preallocate the destination .part file once if it isn't already sized.
        let need_alloc = fs::metadata(&part_path)
            .map(|m| m.len() != total)
            .unwrap_or(true);
        if need_alloc {
            let f = File::create(&part_path)
                .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
            f.set_len(total)
                .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
        }
        let _ = save_meta(&meta_path, &meta);

        let resumed_bytes: u64 = meta
            .segments
            .iter()
            .filter(|s| s.done)
            .map(|s| s.end - s.start + 1)
            .sum();
        let connections_used = meta.segments.len();
        let downloaded = Arc::new(AtomicU64::new(resumed_bytes));
        let started = Instant::now();
        let meta_mutex = Arc::new(tokio::sync::Mutex::new(meta.clone()));
        let mut handles = Vec::new();

        for (idx, seg) in meta.segments.iter().enumerate() {
            if seg.done {
                continue;
            }
            let client_c = client.clone();
            let url_c = probe.final_url.clone();
            let part_c = part_path.clone();
            let meta_path_c = meta_path.clone();
            let meta_mutex_c = Arc::clone(&meta_mutex);
            let downloaded_c = Arc::clone(&downloaded);
            let cancel_c = Arc::clone(&cancel);
            let cb_c = progress_cb.clone();
            let (start, end) = (seg.start, seg.end);

            handles.push(tokio::spawn(async move {
                let res = download_segment_with_retry(
                    &client_c,
                    &url_c,
                    &part_c,
                    start,
                    end,
                    downloaded_c,
                    cancel_c,
                    cb_c,
                    total,
                    started,
                    resumed_bytes,
                    connections_used,
                )
                .await;
                if res.is_ok() {
                    let mut guard = meta_mutex_c.lock().await;
                    if let Some(slot) = guard.segments.get_mut(idx) {
                        slot.done = true;
                    }
                    let _ = save_meta(&meta_path_c, &guard);
                }
                res
            }));
        }

        let mut first_err: Option<SavewaveError> = None;
        for h in handles {
            match h.await {
                Ok(Ok(())) => {}
                Ok(Err(e)) => {
                    if first_err.is_none() {
                        first_err = Some(e);
                    }
                }
                Err(_) => {
                    if first_err.is_none() {
                        first_err = Some(SavewaveError::from_code(ErrorCode::DownloadFailed));
                    }
                }
            }
        }

        if let Some(err) = first_err {
            if err.code() == ErrorCode::Cancelled && !config.pause_on_cancel {
                let _ = fs::remove_file(&part_path);
                let _ = fs::remove_file(&meta_path);
            }
            return Err(err);
        }

        let _ = fs::remove_file(&meta_path);
        let (final_name, final_path) = finalize_part_file(&part_path, &config.downloads_dir, &safe_name)
            .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
        return Ok(DirectDownloadOutcome {
            filename: final_name,
            path: final_path,
            bytes: total,
            connections_used,
            resumed_bytes,
        });
    }

    // Fallback: single-stream direct write to disk (never buffers full file in RAM).
    let _ = fs::remove_file(&meta_path);
    let bytes = download_single_stream(
        &client,
        &probe.final_url,
        &part_path,
        probe.content_length,
        cancel,
        config.pause_on_cancel,
        progress_cb,
    )
    .await?;
    let (final_name, final_path) = finalize_part_file(&part_path, &config.downloads_dir, &safe_name)
        .map_err(|e| SavewaveError::new(ErrorCode::DownloadFailed, e.to_string()))?;
    Ok(DirectDownloadOutcome {
        filename: final_name,
        path: final_path,
        bytes,
        connections_used: 1,
        resumed_bytes: 0,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use tokio::io::{AsyncReadExt, AsyncWriteExt};
    use tokio::net::TcpListener;

    #[test]
    fn parses_content_range_headers() {
        assert_eq!(parse_content_range_total("bytes 0-0/123456"), Some(123456));
        assert_eq!(parse_content_range_total("bytes 100-199/500"), Some(500));
        assert_eq!(parse_content_range_total("bytes 0-10/*"), None);
        assert_eq!(parse_content_range_total("invalid"), None);
    }

    #[test]
    fn parses_content_disposition_filenames() {
        assert_eq!(
            parse_content_disposition_filename(r#"attachment; filename="holiday clip.mp4""#).as_deref(),
            Some("holiday clip.mp4")
        );
        assert_eq!(
            parse_content_disposition_filename(
                r#"attachment; filename=fallback.mp4; filename*=UTF-8''my%20video%20%284K%29.mp4"#
            )
            .as_deref(),
            Some("my video (4K).mp4")
        );
        assert_eq!(
            parse_content_disposition_filename(r#"attachment; filename="../../evil.exe""#).as_deref(),
            Some("evil.exe")
        );
        assert!(parse_content_disposition_filename("inline").is_none());
    }

    #[test]
    fn computes_exact_contiguous_segments() {
        let segs = compute_segments(100, 6);
        assert_eq!(segs.len(), 6);
        assert_eq!(segs.first().unwrap().0, 0);
        assert_eq!(segs.last().unwrap().1, 99);
        for w in segs.windows(2) {
            assert_eq!(w[0].1 + 1, w[1].0);
        }
        assert_eq!(compute_segments(3, 6), vec![(0, 0), (1, 1), (2, 2)]);
        assert!(compute_segments(0, 4).is_empty());
    }

    async fn spawn_mock_http_server(
        payload: Arc<Vec<u8>>,
        support_range: bool,
        disposition: Option<&'static str>,
    ) -> (String, tokio::task::JoinHandle<()>) {
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = listener.local_addr().unwrap();
        let url = format!("http://{addr}/test-video.bin");

        let handle = tokio::spawn(async move {
            loop {
                let Ok((mut sock, _)) = listener.accept().await else {
                    break;
                };
                let payload_c = Arc::clone(&payload);
                tokio::spawn(async move {
                    let mut req_buf = vec![0u8; 4096];
                    let Ok(n) = sock.read(&mut req_buf).await else {
                        return;
                    };
                    if n == 0 {
                        return;
                    }
                    let req = String::from_utf8_lossy(&req_buf[..n]);
                    let first_line = req.lines().next().unwrap_or("");
                    let is_head = first_line.starts_with("HEAD ");
                    let range_line = req
                        .lines()
                        .find(|l| l.to_ascii_lowercase().starts_with("range:"))
                        .and_then(|l| l.split_once(':').map(|(_, v)| v.trim().to_string()));
                    let disp_hdr = disposition
                        .map(|d| format!("Content-Disposition: {d}\r\n"))
                        .unwrap_or_default();

                    if is_head {
                        let ar = if support_range {
                            "Accept-Ranges: bytes\r\n"
                        } else {
                            "Accept-Ranges: none\r\n"
                        };
                        let headers = format!(
                            "HTTP/1.1 200 OK\r\nContent-Length: {}\r\n{ar}{disp_hdr}Connection: close\r\n\r\n",
                            payload_c.len()
                        );
                        let _ = sock.write_all(headers.as_bytes()).await;
                        return;
                    }

                    if support_range {
                        if let Some(r) = range_line.and_then(|v| v.strip_prefix("bytes=").map(str::to_string)) {
                            if let Some((s_str, e_str)) = r.split_once('-') {
                                let start = s_str.parse::<usize>().unwrap_or(0);
                                let end = e_str
                                    .parse::<usize>()
                                    .unwrap_or(payload_c.len().saturating_sub(1))
                                    .min(payload_c.len().saturating_sub(1));
                                let slice = &payload_c[start..=end];
                                let headers = format!(
                                    "HTTP/1.1 206 Partial Content\r\nAccept-Ranges: bytes\r\nContent-Range: bytes {start}-{end}/{}\r\nContent-Length: {}\r\n{disp_hdr}Connection: close\r\n\r\n",
                                    payload_c.len(),
                                    slice.len()
                                );
                                let _ = sock.write_all(headers.as_bytes()).await;
                                let _ = sock.write_all(slice).await;
                                return;
                            }
                        }
                    }

                    let headers = format!(
                        "HTTP/1.1 200 OK\r\nContent-Length: {}\r\n{disp_hdr}Connection: close\r\n\r\n",
                        payload_c.len()
                    );
                    let _ = sock.write_all(headers.as_bytes()).await;
                    let _ = sock.write_all(&payload_c).await;
                });
            }
        });

        (url, handle)
    }

    fn unique_test_dir(prefix: &str) -> PathBuf {
        static COUNTER: AtomicU64 = AtomicU64::new(0);
        let id = COUNTER.fetch_add(1, Ordering::Relaxed);
        let nanos = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .map(|d| d.as_nanos())
            .unwrap_or(0);
        std::env::temp_dir().join(format!("savewave-{prefix}-{nanos}-{id}"))
    }

    #[tokio::test]
    async fn segmented_parallel_range_download_reassembles_exact_bytes() {
        let size = 128 * 1024;
        let payload: Vec<u8> = (0..size).map(|i| ((i * 31 + 7) % 251) as u8).collect();
        let payload_arc = Arc::new(payload.clone());
        let (url, server) = spawn_mock_http_server(
            payload_arc,
            true,
            Some(r#"attachment; filename="mock-clip.mp4""#),
        )
        .await;

        let dir = unique_test_dir("seg-test");
        let mut cfg = DirectDownloadConfig::new(url, dir.clone());
        cfg.connections = 4;
        cfg.segment_threshold_bytes = 1024; // trigger multi-connection on small test payload

        let outcome = download_direct_inner(cfg, Arc::new(AtomicBool::new(false)), None, false)
            .await
            .unwrap();
        assert_eq!(outcome.filename, "mock-clip.mp4");
        assert_eq!(outcome.connections_used, 4);
        assert_eq!(outcome.bytes, size as u64);
        assert_eq!(fs::read(&outcome.path).unwrap(), payload);

        server.abort();
        let _ = fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn resumes_unfinished_segments_without_redownloading_completed_ones() {
        let size = 64 * 1024;
        let payload: Vec<u8> = (0..size).map(|i| ((i * 17 + 3) % 251) as u8).collect();
        let (url, server) = spawn_mock_http_server(Arc::new(payload.clone()), true, None).await;

        let dir = unique_test_dir("resume-test");
        fs::create_dir_all(&dir).unwrap();
        let url_hash = short_url_hash(&url);
        let part_path = dir.join(format!(".test-video.bin.{url_hash}.savewave.part"));
        let meta_path = dir.join(format!(".test-video.bin.{url_hash}.savewave.meta"));

        let segments = compute_segments(size as u64, 4);
        let mut partial = vec![0u8; size];
        // Pre-populate segments 0 and 2 as already downloaded.
        for &idx in &[0usize, 2usize] {
            let (s, e) = segments[idx];
            partial[s as usize..=e as usize].copy_from_slice(&payload[s as usize..=e as usize]);
        }
        fs::write(&part_path, &partial).unwrap();
        let meta = ResumeMeta {
            url: url.clone(),
            total_bytes: size as u64,
            etag: None,
            segments: segments
                .iter()
                .enumerate()
                .map(|(i, &(start, end))| SegmentState {
                    start,
                    end,
                    done: i == 0 || i == 2,
                })
                .collect(),
        };
        save_meta(&meta_path, &meta).unwrap();

        let mut cfg = DirectDownloadConfig::new(url, dir.clone());
        cfg.connections = 4;
        cfg.segment_threshold_bytes = 1024;

        let outcome = download_direct_inner(cfg, Arc::new(AtomicBool::new(false)), None, false)
            .await
            .unwrap();
        assert_eq!(outcome.resumed_bytes, (size / 2) as u64);
        assert_eq!(fs::read(&outcome.path).unwrap(), payload);
        assert!(!meta_path.exists());

        server.abort();
        let _ = fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn falls_back_to_single_stream_when_range_unsupported() {
        let payload: Vec<u8> = (0..32_768).map(|i| (i % 199) as u8).collect();
        let (url, server) = spawn_mock_http_server(Arc::new(payload.clone()), false, None).await;

        let dir = unique_test_dir("fb-test");
        let mut cfg = DirectDownloadConfig::new(url, dir.clone());
        cfg.connections = 4;
        cfg.segment_threshold_bytes = 1024;

        let outcome = download_direct_inner(cfg, Arc::new(AtomicBool::new(false)), None, false)
            .await
            .unwrap();
        assert_eq!(outcome.connections_used, 1);
        assert_eq!(fs::read(&outcome.path).unwrap(), payload);

        server.abort();
        let _ = fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn safe_client_rejects_redirect_to_loopback() {
        let listener = TcpListener::bind("127.0.0.1:0").await.unwrap();
        let addr = listener.local_addr().unwrap();
        let server = tokio::spawn(async move {
            if let Ok((mut sock, _)) = listener.accept().await {
                let mut buf = [0u8; 1024];
                let _ = sock.read(&mut buf).await;
                let resp = "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nhi";
                let _ = sock.write_all(resp.as_bytes()).await;
            }
        });
        let dir = unique_test_dir("ssrf-test");
        let cfg = DirectDownloadConfig::new(format!("http://{addr}/secret"), dir.clone());
        let err = download_direct_to_dir(cfg, Arc::new(AtomicBool::new(false)), None).await;
        assert!(err.is_err());
        server.abort();
        let _ = fs::remove_dir_all(&dir);
    }

    #[tokio::test]
    async fn sixteen_connection_parallel_download_reassembles_exact_bytes() {
        let size = 512 * 1024; // 512 KiB split cleanly across 16 connections
        let payload: Vec<u8> = (0..size).map(|i| ((i * 53 + 11) % 251) as u8).collect();
        let (url, server) = spawn_mock_http_server(
            Arc::new(payload.clone()),
            true,
            Some("attachment; filename*=UTF-8''Retro%20Game%20Demo.gba"),
        )
        .await;

        let dir = unique_test_dir("seg16-test");
        let mut cfg = DirectDownloadConfig::new(url, dir.clone());
        cfg.connections = 16;
        cfg.segment_threshold_bytes = 1024;

        let outcome = download_direct_inner(cfg, Arc::new(AtomicBool::new(false)), None, false)
            .await
            .unwrap();
        assert_eq!(outcome.connections_used, 16);
        assert_eq!(outcome.filename, "Retro Game Demo.gba");
        assert_eq!(fs::read(&outcome.path).unwrap(), payload);

        server.abort();
        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn cloud_html_block_and_fallback_filenames_work() {
        assert!(is_cloud_html_block(
            &url::Url::parse("https://drive.usercontent.google.com/download?id=abc").unwrap(),
            "text/html; charset=utf-8"
        ));
        assert!(is_cloud_html_block(
            &url::Url::parse("https://accounts.google.com/ServiceLogin").unwrap(),
            "text/html"
        ));
        assert!(is_cloud_html_block(
            &url::Url::parse("https://www.dropbox.com/s/abc/file.zip?dl=1").unwrap(),
            "text/html; charset=utf-8"
        ));
        assert!(!is_cloud_html_block(
            &url::Url::parse("https://drive.usercontent.google.com/download?id=abc").unwrap(),
            "application/octet-stream"
        ));
        assert_eq!(
            fallback_filename_from_url("https://docs.google.com/document/d/1234567890/export?format=docx"),
            "google-doc.docx"
        );
        assert_eq!(
            fallback_filename_from_url("https://docs.google.com/spreadsheets/d/1234567890/export?format=xlsx"),
            "google-sheet.xlsx"
        );
        assert_eq!(
            fallback_filename_from_url("https://docs.google.com/presentation/d/1234567890/export?format=pptx"),
            "google-slides.pptx"
        );
        assert_eq!(
            fallback_filename_from_url("https://drive.usercontent.google.com/download?id=1234567890&export=download&confirm=t"),
            "google-drive-file.bin"
        );
    }

    #[test]
    fn compute_segments_allows_up_to_16_and_clamps_higher() {
        assert_eq!(compute_segments(1024 * 1024, 16).len(), 16);
        assert_eq!(compute_segments(1024 * 1024, 64).len(), 16);
        assert_eq!(compute_segments(5, 16).len(), 5);
    }
}
