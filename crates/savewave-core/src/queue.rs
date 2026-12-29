use crate::models::{MediaMode, MediaSource};
use crate::sources::{detect_source, is_aria2_link, is_stream_manifest_url};
use serde::{Deserialize, Serialize};
use std::collections::HashSet;
use std::fs;
use std::path::{Path, PathBuf};

pub const QUEUE_SCHEMA_VERSION: u32 = 1;
pub const DEFAULT_MAX_CONCURRENT: usize = 2;
pub const MAX_QUEUE_ITEMS: usize = 200;
pub const MAX_BATCH_URLS: usize = 100;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum QueueEngine {
    Direct,
    YtDlp,
    Aria2,
}

impl QueueEngine {
    pub fn as_str(&self) -> &'static str {
        match self {
            QueueEngine::Direct => "direct",
            QueueEngine::YtDlp => "ytdlp",
            QueueEngine::Aria2 => "aria2",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum QueueItemState {
    Queued,
    Active,
    Paused,
    Verifying,
    Done,
    Error,
    Cancelled,
}

impl QueueItemState {
    pub fn is_terminal(self) -> bool {
        matches!(self, QueueItemState::Done | QueueItemState::Cancelled)
    }

    pub fn is_running(self) -> bool {
        matches!(self, QueueItemState::Active | QueueItemState::Verifying)
    }
}

pub fn can_transition(from: QueueItemState, to: QueueItemState) -> bool {
    if from == to {
        return true;
    }
    use QueueItemState::*;
    matches!(
        (from, to),
        (Queued, Active | Paused | Cancelled | Error)
            | (Active, Paused | Verifying | Done | Error | Cancelled)
            | (Verifying, Done | Error | Paused | Cancelled)
            | (Paused, Queued | Active | Cancelled)
            | (Error, Queued | Cancelled)
            | (Cancelled, Queued)
    )
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct QueueItem {
    pub id: String,
    pub url: String,
    pub title: String,
    pub mode: MediaMode,
    pub engine: QueueEngine,
    pub state: QueueItemState,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub percent: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub downloaded_bytes: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub total_bytes: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub speed: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub eta: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub filename: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub error_message: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub aria2_gid: Option<String>,
    pub created_at_ms: i64,
    pub updated_at_ms: i64,
}

impl QueueItem {
    pub fn transition_to(&mut self, next: QueueItemState, now_ms: i64) -> bool {
        if !can_transition(self.state, next) {
            return false;
        }
        self.state = next;
        self.updated_at_ms = now_ms;
        if matches!(
            next,
            QueueItemState::Queued | QueueItemState::Paused | QueueItemState::Done | QueueItemState::Cancelled
        ) {
            self.speed = None;
            self.eta = None;
        }
        if matches!(next, QueueItemState::Queued | QueueItemState::Active | QueueItemState::Done) {
            self.error_message = None;
        }
        if next == QueueItemState::Done {
            self.percent = Some(100.0);
        }
        true
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct QueueStoreData {
    #[serde(default = "default_schema_version")]
    pub version: u32,
    #[serde(default = "default_max_concurrent")]
    pub max_concurrent: usize,
    #[serde(default)]
    pub items: Vec<QueueItem>,
}

fn default_schema_version() -> u32 {
    QUEUE_SCHEMA_VERSION
}

fn default_max_concurrent() -> usize {
    DEFAULT_MAX_CONCURRENT
}

impl Default for QueueStoreData {
    fn default() -> Self {
        Self {
            version: QUEUE_SCHEMA_VERSION,
            max_concurrent: DEFAULT_MAX_CONCURRENT,
            items: Vec::new(),
        }
    }
}

impl QueueStoreData {
    pub fn normalized(mut self) -> Self {
        self.version = QUEUE_SCHEMA_VERSION;
        self.max_concurrent = self.max_concurrent.clamp(1, 6);
        if self.items.len() > MAX_QUEUE_ITEMS {
            self.items.truncate(MAX_QUEUE_ITEMS);
        }
        self
    }

    /// Converts items left Active/Verifying by an unexpected exit into Paused so they can resume cleanly.
    pub fn recover_interrupted(&mut self, now_ms: i64) -> usize {
        let mut recovered = 0usize;
        for item in &mut self.items {
            if item.state.is_running() {
                item.state = QueueItemState::Paused;
                item.speed = None;
                item.eta = None;
                item.updated_at_ms = now_ms;
                recovered += 1;
            }
        }
        recovered
    }

    pub fn active_count(&self) -> usize {
        self.items.iter().filter(|i| i.state.is_running()).count()
    }

    pub fn clear_completed(&mut self) -> usize {
        let before = self.items.len();
        self.items.retain(|i| !i.state.is_terminal());
        before - self.items.len()
    }
}

pub fn classify_queue_engine(url: &str) -> QueueEngine {
    if is_aria2_link(url) {
        return QueueEngine::Aria2;
    }
    let source = detect_source(url);
    if source == MediaSource::Direct && !is_stream_manifest_url(url) {
        QueueEngine::Direct
    } else {
        QueueEngine::YtDlp
    }
}

pub fn parse_batch_urls(raw: &str) -> Vec<String> {
    let mut seen = HashSet::new();
    let mut out = Vec::new();
    for line in raw.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() || trimmed.starts_with('#') {
            continue;
        }
        if seen.insert(trimmed.to_string()) {
            out.push(trimmed.to_string());
            if out.len() >= MAX_BATCH_URLS {
                break;
            }
        }
    }
    out
}

pub fn derive_queue_title(url: &str) -> String {
    let trimmed = url.trim();
    if let Some((_, label)) = crate::sources::resolve_cloud_direct_url(trimmed) {
        return label.to_string();
    }
    if let Some(dn_pos) = trimmed.to_ascii_lowercase().find("dn=") {
        let rest = &trimmed[dn_pos + 3..];
        let raw_dn = rest.split('&').next().unwrap_or("");
        let decoded = raw_dn.replace('+', " ");
        let cleaned = percent_decode_simple(&decoded);
        if !cleaned.trim().is_empty() {
            return cleaned.trim().chars().take(100).collect();
        }
    }
    if let Ok(parsed) = url::Url::parse(trimmed) {
        if let Some(last) = parsed
            .path_segments()
            .and_then(|mut s| s.next_back())
            .filter(|s| !s.is_empty())
        {
            let decoded = percent_decode_simple(last);
            if !decoded.trim().is_empty() {
                return decoded.trim().chars().take(100).collect();
            }
        }
        if let Some(host) = parsed.host_str() {
            return host.to_string();
        }
    }
    trimmed.chars().take(80).collect()
}

fn percent_decode_simple(input: &str) -> String {
    let bytes = input.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' && i + 2 < bytes.len() {
            if let (Some(h), Some(l)) = (hex_nibble(bytes[i + 1]), hex_nibble(bytes[i + 2])) {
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

fn hex_nibble(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}

pub fn queue_file_path(app_data_dir: &Path) -> PathBuf {
    app_data_dir.join("queue.json")
}

pub fn load_queue(app_data_dir: &Path, now_ms: i64) -> QueueStoreData {
    let path = queue_file_path(app_data_dir);
    let Ok(raw) = fs::read_to_string(path) else {
        return QueueStoreData::default();
    };
    let mut data = serde_json::from_str::<QueueStoreData>(&raw)
        .unwrap_or_default()
        .normalized();
    data.recover_interrupted(now_ms);
    data
}

pub fn save_queue_atomic(app_data_dir: &Path, data: &QueueStoreData) -> Result<(), String> {
    fs::create_dir_all(app_data_dir)
        .map_err(|e| format!("Failed to create app data directory: {e}"))?;
    let json = serde_json::to_vec_pretty(data)
        .map_err(|e| format!("Failed to serialize download queue: {e}"))?;
    let dest = queue_file_path(app_data_dir);
    let tmp = app_data_dir.join("queue.json.tmp");
    fs::write(&tmp, json).map_err(|e| format!("Failed to write temporary queue file: {e}"))?;
    if dest.exists() {
        let _ = fs::remove_file(&dest);
    }
    fs::rename(&tmp, &dest).map_err(|e| format!("Failed to finalize queue file: {e}"))?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::atomic::{AtomicU64, Ordering};

    fn make_item(id: &str, state: QueueItemState) -> QueueItem {
        QueueItem {
            id: id.to_string(),
            url: "https://cdn.example.com/file.mp4".to_string(),
            title: "file.mp4".to_string(),
            mode: MediaMode::Video,
            engine: QueueEngine::Direct,
            state,
            percent: None,
            downloaded_bytes: None,
            total_bytes: None,
            speed: Some("1.0 MiB/s".to_string()),
            eta: Some("00:10".to_string()),
            filename: None,
            error_message: None,
            aria2_gid: None,
            created_at_ms: 100,
            updated_at_ms: 100,
        }
    }

    fn temp_dir(label: &str) -> PathBuf {
        static CTR: AtomicU64 = AtomicU64::new(0);
        let id = CTR.fetch_add(1, Ordering::Relaxed);
        std::env::temp_dir().join(format!("savewave-queue-{label}-{}-{id}", std::process::id()))
    }

    #[test]
    fn enforces_valid_state_transitions() {
        assert!(can_transition(QueueItemState::Queued, QueueItemState::Active));
        assert!(can_transition(QueueItemState::Active, QueueItemState::Paused));
        assert!(can_transition(QueueItemState::Active, QueueItemState::Verifying));
        assert!(can_transition(QueueItemState::Verifying, QueueItemState::Done));
        assert!(can_transition(QueueItemState::Paused, QueueItemState::Queued));
        assert!(can_transition(QueueItemState::Error, QueueItemState::Queued));
        assert!(!can_transition(QueueItemState::Done, QueueItemState::Active));
        assert!(!can_transition(QueueItemState::Cancelled, QueueItemState::Done));
    }

    #[test]
    fn classifies_engines_accurately() {
        assert_eq!(classify_queue_engine("https://cdn.example.com/clip.mp4"), QueueEngine::Direct);
        assert_eq!(classify_queue_engine("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQr/view"), QueueEngine::Direct);
        assert_eq!(classify_queue_engine("https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQr/edit"), QueueEngine::Direct);
        assert_eq!(classify_queue_engine("https://www.dropbox.com/s/abc123/pack.zip?dl=0"), QueueEngine::Direct);
        assert_eq!(classify_queue_engine("https://github.com/kuberbassi/plico/blob/main/release.apk"), QueueEngine::Direct);
        assert_eq!(classify_queue_engine("https://example.org/roms/homebrew.nds"), QueueEngine::Direct);
        assert_eq!(classify_queue_engine("https://cdn.example.com/live/master.m3u8"), QueueEngine::YtDlp);
        assert_eq!(classify_queue_engine("https://youtu.be/dQw4w9WgXcQ"), QueueEngine::YtDlp);
        assert_eq!(classify_queue_engine("https://open.spotify.com/track/1EwIdgeVfiXTIDfFHpgqfI"), QueueEngine::YtDlp);
        assert_eq!(classify_queue_engine("magnet:?xt=urn:btih:0123456789abcdef"), QueueEngine::Aria2);
        assert_eq!(classify_queue_engine("https://example.com/distro.torrent"), QueueEngine::Aria2);
    }

    #[test]
    fn parses_and_deduplicates_batch_urls() {
        let input = "\n# comment\nhttps://a.example/1.mp4\n\nhttps://b.example/2.mp4  \nhttps://a.example/1.mp4\n";
        let urls = parse_batch_urls(input);
        assert_eq!(urls, vec!["https://a.example/1.mp4", "https://b.example/2.mp4"]);
    }

    #[test]
    fn derives_friendly_titles_for_magnet_and_direct_urls() {
        assert_eq!(
            derive_queue_title("magnet:?xt=urn:btih:abc&dn=Ubuntu%2024.04+Desktop"),
            "Ubuntu 24.04 Desktop"
        );
        assert_eq!(
            derive_queue_title("https://cdn.example.com/clips/my%20video.mp4?token=1"),
            "my video.mp4"
        );
    }

    #[test]
    fn saves_atomically_and_recovers_interrupted_items_to_paused() {
        let dir = temp_dir("persist");
        let mut data = QueueStoreData::default();
        data.max_concurrent = 99;
        data.items.push(make_item("1", QueueItemState::Active));
        data.items.push(make_item("2", QueueItemState::Verifying));
        data.items.push(make_item("3", QueueItemState::Done));
        data.items.push(make_item("4", QueueItemState::Queued));

        save_queue_atomic(&dir, &data).unwrap();
        let loaded = load_queue(&dir, 999);
        assert_eq!(loaded.max_concurrent, 6);
        assert_eq!(loaded.items[0].state, QueueItemState::Paused);
        assert_eq!(loaded.items[0].speed, None);
        assert_eq!(loaded.items[1].state, QueueItemState::Paused);
        assert_eq!(loaded.items[2].state, QueueItemState::Done);
        assert_eq!(loaded.items[3].state, QueueItemState::Queued);

        let _ = fs::remove_dir_all(&dir);
    }
}
