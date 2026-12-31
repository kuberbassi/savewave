use crate::aria2::Aria2Manager;
use crate::sidecar::{
    check_free_disk_space, format_eta, format_speed, kill_child_tree,
    new_command, parse_ytdlp_progress_line, resolve_binary, YTDLP_PROGRESS_TEMPLATE,
};
use savewave_core::direct::{download_direct_to_dir, DirectDownloadConfig};
use savewave_core::errors::{classify_error_text, ErrorCode};
use savewave_core::filename::sanitize_filename;
use savewave_core::models::{MediaMode, MediaSource};
use savewave_core::quality::{automatic_format_arguments, create_download_policy};
use savewave_core::queue::{
    classify_queue_engine, derive_queue_title, load_queue, parse_batch_urls, save_queue_atomic,
    QueueEngine, QueueItem, QueueItemState, QueueStoreData, MAX_QUEUE_ITEMS,
};
use savewave_core::sources::{
    canonical_media_url, detect_source, is_aria2_link, is_stream_manifest_url,
    is_unavailable_source, validate_public_url,
};
use std::collections::HashMap;
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::Arc;
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};
use tauri::{AppHandle, Emitter};
use tokio::io::{AsyncBufReadExt, BufReader};
use tokio::process::Child;
use tokio::sync::Mutex;

const ARIA2_IDLE_SHUTDOWN_SECS: u64 = 30;

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

#[derive(Clone)]
enum ActiveControl {
    Direct { cancel: Arc<AtomicBool> },
    YtDlp {
        paused: Arc<AtomicBool>,
        child: Arc<Mutex<Option<Child>>>,
    },
    Aria2 { stop_poll: Arc<AtomicBool> },
}

pub struct QueueManager {
    app_data_dir: PathBuf,
    downloads_dir: Arc<std::sync::Mutex<PathBuf>>,
    concurrent_fragments: Arc<std::sync::atomic::AtomicU8>,
    data: Arc<Mutex<QueueStoreData>>,
    controls: Arc<Mutex<HashMap<String, ActiveControl>>>,
    aria2: Arc<Aria2Manager>,
    aria2_idle_gen: Arc<AtomicU64>,
}

impl QueueManager {
    pub fn new(
        app_data_dir: PathBuf,
        downloads_dir: PathBuf,
        concurrent_fragments: u8,
        aria2: Arc<Aria2Manager>,
    ) -> Self {
        let loaded = load_queue(&app_data_dir, now_ms());
        Self {
            app_data_dir,
            downloads_dir: Arc::new(std::sync::Mutex::new(downloads_dir)),
            concurrent_fragments: Arc::new(std::sync::atomic::AtomicU8::new(
                concurrent_fragments.clamp(1, 16),
            )),
            data: Arc::new(Mutex::new(loaded)),
            controls: Arc::new(Mutex::new(HashMap::new())),
            aria2,
            aria2_idle_gen: Arc::new(AtomicU64::new(0)),
        }
    }

    pub fn set_runtime_prefs(&self, downloads_dir: PathBuf, concurrent_fragments: u8) {
        if let Ok(mut guard) = self.downloads_dir.lock() {
            *guard = downloads_dir;
        }
        self.concurrent_fragments
            .store(concurrent_fragments.clamp(1, 16), Ordering::SeqCst);
    }

    fn current_downloads_dir(&self) -> PathBuf {
        self.downloads_dir
            .lock()
            .map(|g| g.clone())
            .unwrap_or_else(|_| dirs::download_dir().unwrap_or_else(std::env::temp_dir))
    }

    pub async fn has_aria2_work(&self) -> bool {
        let guard = self.data.lock().await;
        guard.items.iter().any(|i| {
            i.engine == QueueEngine::Aria2
                && matches!(
                    i.state,
                    QueueItemState::Queued | QueueItemState::Active | QueueItemState::Verifying
                )
        })
    }

    /// Shuts down the idle aria2c RPC daemon immediately when no torrent/magnet work is queued or running.
    pub async fn shutdown_aria2_if_idle(&self) {
        if !self.has_aria2_work().await && self.aria2.is_running().await {
            self.aria2.shutdown().await;
        }
    }

    fn schedule_aria2_idle_shutdown(self: &Arc<Self>) {
        let gen_id = self.aria2_idle_gen.fetch_add(1, Ordering::SeqCst) + 1;
        let mgr = Arc::clone(self);
        tokio::spawn(async move {
            tokio::time::sleep(Duration::from_secs(ARIA2_IDLE_SHUTDOWN_SECS)).await;
            if mgr.aria2_idle_gen.load(Ordering::SeqCst) == gen_id {
                mgr.shutdown_aria2_if_idle().await;
            }
        });
    }

    pub async fn snapshot(&self) -> QueueStoreData {
        self.data.lock().await.clone()
    }

    async fn persist_and_emit(&self, app: &AppHandle, snapshot: &QueueStoreData) {
        let _ = save_queue_atomic(&self.app_data_dir, snapshot);
        let _ = app.emit("queue-updated", snapshot.clone());
    }

    pub async fn add_batch(
        self: &Arc<Self>,
        app: &AppHandle,
        raw_urls: &str,
        mode: MediaMode,
    ) -> Result<(QueueStoreData, usize, Vec<String>), String> {
        let urls = parse_batch_urls(raw_urls);
        if urls.is_empty() {
            return Err("Paste at least one supported link.".to_string());
        }

        let mut rejected = Vec::new();
        let mut added = 0usize;
        let ts = now_ms();

        let snapshot = {
            let mut guard = self.data.lock().await;
            for raw_url in urls {
                if guard.items.len() >= MAX_QUEUE_ITEMS {
                    rejected.push("Queue limit reached (200 items). Clear completed items first.".to_string());
                    break;
                }
                let url = if is_aria2_link(&raw_url) {
                    if !raw_url.to_ascii_lowercase().starts_with("magnet:?")
                        && validate_public_url(&raw_url).is_err()
                    {
                        rejected.push(raw_url);
                        continue;
                    }
                    raw_url
                } else {
                    if validate_public_url(&raw_url).is_err() {
                        rejected.push(raw_url);
                        continue;
                    }
                    let source = detect_source(&raw_url);
                    if is_unavailable_source(source, Some(&raw_url)) {
                        rejected.push(raw_url);
                        continue;
                    }
                    canonical_media_url(&raw_url)
                };

                let engine = classify_queue_engine(&url);
                let title = derive_queue_title(&url);
                // Smart per-link mode: audio-only platforms always use Audio even in mixed batches.
                let effective_mode = if engine == QueueEngine::YtDlp
                    && matches!(
                        detect_source(&url),
                        MediaSource::Spotify | MediaSource::Soundcloud
                    )
                {
                    MediaMode::Audio
                } else {
                    mode
                };
                if engine == QueueEngine::Aria2 {
                    self.aria2_idle_gen.fetch_add(1, Ordering::SeqCst);
                }
                guard.items.insert(
                    0,
                    QueueItem {
                        id: uuid::Uuid::new_v4().to_string(),
                        url,
                        title,
                        mode: effective_mode,
                        engine,
                        state: QueueItemState::Queued,
                        percent: Some(0.0),
                        downloaded_bytes: Some(0),
                        total_bytes: None,
                        speed: None,
                        eta: None,
                        filename: None,
                        error_message: None,
                        aria2_gid: None,
                        created_at_ms: ts,
                        updated_at_ms: ts,
                    },
                );
                added += 1;
            }
            guard.clone()
        };

        self.persist_and_emit(app, &snapshot).await;
        self.dispatch(app.clone()).await;
        Ok((self.snapshot().await, added, rejected))
    }

    pub async fn pause(self: &Arc<Self>, app: &AppHandle, id: &str) -> Result<QueueStoreData, String> {
        let gid_opt = {
            let mut guard = self.data.lock().await;
            let item = guard
                .items
                .iter_mut()
                .find(|i| i.id == id)
                .ok_or_else(|| "Queue item not found.".to_string())?;
            let gid = item.aria2_gid.clone();
            if item.state == QueueItemState::Queued {
                item.transition_to(QueueItemState::Paused, now_ms());
            } else if item.state.is_running() {
                item.transition_to(QueueItemState::Paused, now_ms());
            }
            let snap = guard.clone();
            drop(guard);
            self.persist_and_emit(app, &snap).await;
            gid
        };

        if let Some(ctrl) = self.controls.lock().await.remove(id) {
            match ctrl {
                ActiveControl::Direct { cancel } => cancel.store(true, Ordering::SeqCst),
                ActiveControl::YtDlp { paused, child } => {
                    paused.store(true, Ordering::SeqCst);
                    if let Some(mut c) = child.lock().await.take() {
                        kill_child_tree(&mut c).await;
                    }
                }
                ActiveControl::Aria2 { stop_poll } => {
                    stop_poll.store(true, Ordering::SeqCst);
                    if let Some(gid) = gid_opt {
                        let _ = self.aria2.pause(&gid).await;
                    }
                }
            }
        }
        self.schedule_dispatch(app.clone());
        self.schedule_aria2_idle_shutdown();
        Ok(self.snapshot().await)
    }

    pub async fn resume(self: &Arc<Self>, app: &AppHandle, id: &str) -> Result<QueueStoreData, String> {
        let snap = {
            let mut guard = self.data.lock().await;
            let item = guard
                .items
                .iter_mut()
                .find(|i| i.id == id)
                .ok_or_else(|| "Queue item not found.".to_string())?;
            if !item.transition_to(QueueItemState::Queued, now_ms()) {
                return Err("This item cannot be resumed from its current state.".to_string());
            }
            guard.clone()
        };
        self.persist_and_emit(app, &snap).await;
        self.dispatch(app.clone()).await;
        Ok(self.snapshot().await)
    }

    pub async fn retry(self: &Arc<Self>, app: &AppHandle, id: &str) -> Result<QueueStoreData, String> {
        self.resume(app, id).await
    }

    pub async fn remove(self: &Arc<Self>, app: &AppHandle, id: &str) -> Result<QueueStoreData, String> {
        let gid_opt = {
            let guard = self.data.lock().await;
            guard
                .items
                .iter()
                .find(|i| i.id == id)
                .and_then(|i| i.aria2_gid.clone())
        };
        if let Some(ctrl) = self.controls.lock().await.remove(id) {
            match ctrl {
                ActiveControl::Direct { cancel } => cancel.store(true, Ordering::SeqCst),
                ActiveControl::YtDlp { paused, child } => {
                    paused.store(true, Ordering::SeqCst);
                    if let Some(mut c) = child.lock().await.take() {
                        kill_child_tree(&mut c).await;
                    }
                }
                ActiveControl::Aria2 { stop_poll } => {
                    stop_poll.store(true, Ordering::SeqCst);
                }
            }
        }
        if let Some(gid) = gid_opt {
            let _ = self.aria2.remove(&gid).await;
        }
        let temp_dir = std::env::temp_dir().join("savewave").join(format!("queue-{id}"));
        let _ = tokio::fs::remove_dir_all(&temp_dir).await;

        let snap = {
            let mut guard = self.data.lock().await;
            guard.items.retain(|i| i.id != id);
            guard.clone()
        };
        self.persist_and_emit(app, &snap).await;
        self.schedule_dispatch(app.clone());
        self.schedule_aria2_idle_shutdown();
        Ok(snap)
    }

    pub async fn clear_completed(&self, app: &AppHandle) -> QueueStoreData {
        let snap = {
            let mut guard = self.data.lock().await;
            guard.clear_completed();
            guard.clone()
        };
        self.persist_and_emit(app, &snap).await;
        snap
    }

    pub async fn dispatch(self: &Arc<Self>, app: AppHandle) {
        self.dispatch_once(app).await;
    }

    fn schedule_dispatch(self: &Arc<Self>, app: AppHandle) {
        let mgr = Arc::clone(self);
        tokio::spawn(async move {
            mgr.dispatch_once(app).await;
        });
    }

    async fn dispatch_once(self: &Arc<Self>, app: AppHandle) {
        let to_start: Vec<QueueItem> = {
            let mut guard = self.data.lock().await;
            let active = guard.active_count();
            if active >= guard.max_concurrent {
                return;
            }
            let available_slots = guard.max_concurrent - active;
            let mut picked = Vec::new();
            // Start oldest queued items first (items are stored newest-first for UI display).
            for item in guard.items.iter_mut().rev() {
                if picked.len() >= available_slots {
                    break;
                }
                if item.state == QueueItemState::Queued && item.transition_to(QueueItemState::Active, now_ms()) {
                    picked.push(item.clone());
                }
            }
            if !picked.is_empty() {
                let snap = guard.clone();
                drop(guard);
                self.persist_and_emit(&app, &snap).await;
            }
            picked
        };

        for item in to_start {
            let mgr = Arc::clone(self);
            let app_c = app.clone();
            tokio::spawn(async move {
                match item.engine {
                    QueueEngine::Direct => mgr.run_direct_item(app_c, item).await,
                    QueueEngine::YtDlp => mgr.run_ytdlp_item(app_c, item).await,
                    QueueEngine::Aria2 => mgr.run_aria2_item(app_c, item).await,
                }
            });
        }
    }

    async fn run_direct_item(self: Arc<Self>, app: AppHandle, item: QueueItem) {
        let downloads_dir = self.current_downloads_dir();
        let _ = tokio::fs::create_dir_all(&downloads_dir).await;
        if let Err(err) = check_free_disk_space(&downloads_dir, 64 * 1024 * 1024) {
            self.finish_error(&app, &item.id, err.message().to_string()).await;
            return;
        }
        let cancel = Arc::new(AtomicBool::new(false));
        self.controls.lock().await.insert(
            item.id.clone(),
            ActiveControl::Direct {
                cancel: Arc::clone(&cancel),
            },
        );

        let mut cfg = DirectDownloadConfig::new(item.url.clone(), downloads_dir);
        cfg.pause_on_cancel = true;
        let data_ref = Arc::clone(&self.data);
        let app_ref = app.clone();
        let id_ref = item.id.clone();
        let last_emit = Arc::new(std::sync::Mutex::new(Instant::now() - Duration::from_secs(1)));

        let cb = Arc::new(move |p: savewave_core::direct::DirectProgress| {
            let should_emit = last_emit
                .lock()
                .map(|mut t| {
                    if t.elapsed() >= Duration::from_millis(250) {
                        *t = Instant::now();
                        true
                    } else {
                        false
                    }
                })
                .unwrap_or(false);
            if !should_emit {
                return;
            }
            if let Ok(mut guard) = data_ref.try_lock() {
                if let Some(slot) = guard.items.iter_mut().find(|i| i.id == id_ref) {
                    if slot.state == QueueItemState::Active {
                        slot.percent = p.percent;
                        slot.downloaded_bytes = Some(p.downloaded_bytes);
                        slot.total_bytes = p.total_bytes;
                        slot.speed = p.speed_bps.map(format_speed);
                        slot.eta = p.eta_seconds.map(format_eta);
                        slot.updated_at_ms = now_ms();
                        let _ = app_ref.emit("queue-updated", guard.clone());
                    }
                }
            }
        });

        let result = download_direct_to_dir(cfg, cancel, Some(cb)).await;
        self.controls.lock().await.remove(&item.id);

        match result {
            Ok(outcome) => {
                self.finish_done(
                    &app,
                    &item.id,
                    Some(outcome.filename),
                    Some(outcome.bytes),
                )
                .await;
            }
            Err(err) if err.code() == ErrorCode::Cancelled => {
                // Keep Paused state as already persisted by pause().
            }
            Err(err) => {
                self.finish_error(&app, &item.id, err.message().to_string()).await;
            }
        }
        self.schedule_dispatch(app);
    }

    async fn run_ytdlp_item(self: Arc<Self>, app: AppHandle, item: QueueItem) {
        let downloads_dir = self.current_downloads_dir();
        let _ = tokio::fs::create_dir_all(&downloads_dir).await;
        if let Err(err) = check_free_disk_space(&downloads_dir, 64 * 1024 * 1024) {
            self.finish_error(&app, &item.id, err.message().to_string()).await;
            return;
        }
        let source = detect_source(&item.url);
        let mut target_url = canonical_media_url(&item.url);
        let mut display_title = item.title.clone();
        let mut effective_mode = item.mode;

        // Spotify tracks must be matched to a downloadable recording before invoking yt-dlp.
        if source == MediaSource::Spotify {
            effective_mode = MediaMode::Audio;
            match savewave_core::spotify::resolve_spotify_smart_match(&item.url).await {
                Ok(resolved) if !resolved.source_url.trim().is_empty() => {
                    target_url = resolved.source_url;
                    if !resolved.title.trim().is_empty() {
                        display_title = resolved.title.clone();
                        let mut guard = self.data.lock().await;
                        if let Some(slot) = guard.items.iter_mut().find(|i| i.id == item.id) {
                            slot.title = resolved.title;
                            slot.mode = MediaMode::Audio;
                            slot.updated_at_ms = now_ms();
                            let _ = app.emit("queue-updated", guard.clone());
                        }
                    }
                }
                Ok(_) => {
                    self.finish_error(
                        &app,
                        &item.id,
                        "Could not match this Spotify track.".to_string(),
                    )
                    .await;
                    self.schedule_dispatch(app);
                    return;
                }
                Err(err) => {
                    self.finish_error(&app, &item.id, err.message().to_string()).await;
                    self.schedule_dispatch(app);
                    return;
                }
            }
        } else if source == MediaSource::Soundcloud {
            effective_mode = MediaMode::Audio;
        }

        let effective_source = detect_source(&target_url);
        let policy = create_download_policy(effective_mode, Some(effective_source));
        let temp_dir = std::env::temp_dir()
            .join("savewave")
            .join(format!("queue-{}", item.id));
        let _ = tokio::fs::create_dir_all(&temp_dir).await;

        let safe_title = sanitize_filename(&display_title, 90);
        let ytdlp = resolve_binary("yt-dlp");
        let ffmpeg = resolve_binary("ffmpeg");

        let mut args: Vec<String> = Vec::new();
        if let Some(cookie_file) = crate::auth::cookie_path_for(effective_source) {
            if cookie_file.exists() {
                args.push("--cookies".into());
                args.push(cookie_file.to_string_lossy().into_owned());
            }
        }
        args.push("--no-playlist".into());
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
            "--force-ipv4".into(),
            "--no-overwrites".into(),
            "--paths".into(),
            downloads_dir.to_string_lossy().into_owned(),
            "--paths".into(),
            format!("temp:{}", temp_dir.to_string_lossy()),
            "--ffmpeg-location".into(),
            ffmpeg.to_string_lossy().into_owned(),
            "--print".into(),
            "before_dl:savewave-title:%(title)s".into(),
            "--print".into(),
            "after_move:savewave-file:%(filepath)s".into(),
            "-o".into(),
            format!("{safe_title}-%(id)s.%(ext)s"),
        ]);
        if is_stream_manifest_url(&target_url) {
            args.push("--concurrent-fragments".into());
            args.push(self.concurrent_fragments.load(Ordering::SeqCst).clamp(1, 16).to_string());
        }
        args.extend(automatic_format_arguments(effective_mode, Some(effective_source)));
        args.push(target_url);

        let mut child = match new_command(&ytdlp)
            .args(&args)
            .stdin(Stdio::null())
            .stdout(Stdio::piped())
            .stderr(Stdio::piped())
            .kill_on_drop(true)
            .spawn()
        {
            Ok(c) => c,
            Err(_) => {
                self.finish_error(&app, &item.id, "Bundled yt-dlp executable could not be started.".to_string())
                    .await;
                self.schedule_dispatch(app);
                return;
            }
        };

        let stdout = child.stdout.take();
        let stderr = child.stderr.take();
        let paused = Arc::new(AtomicBool::new(false));
        let child_slot = Arc::new(Mutex::new(Some(child)));
        self.controls.lock().await.insert(
            item.id.clone(),
            ActiveControl::YtDlp {
                paused: Arc::clone(&paused),
                child: Arc::clone(&child_slot),
            },
        );

        let data_out = Arc::clone(&self.data);
        let app_out = app.clone();
        let id_out = item.id.clone();
        let stdout_task = tokio::spawn(async move {
            let mut last_emit = Instant::now() - Duration::from_secs(1);
            if let Some(out) = stdout {
                let mut reader = BufReader::new(out).lines();
                while let Ok(Some(line)) = reader.next_line().await {
                    if let Some(parsed) = parse_ytdlp_progress_line(&line) {
                        if last_emit.elapsed() >= Duration::from_millis(250) {
                            last_emit = Instant::now();
                            let mut guard = data_out.lock().await;
                            if let Some(slot) = guard.items.iter_mut().find(|i| i.id == id_out) {
                                if slot.state == QueueItemState::Active {
                                    if let Some(pct) = parsed.percent {
                                        slot.percent = Some(pct);
                                    }
                                    if let Some(dl) = parsed.downloaded_bytes {
                                        slot.downloaded_bytes = Some(dl);
                                    }
                                    if let Some(tot) = parsed.total_bytes {
                                        slot.total_bytes = Some(tot);
                                    }
                                    if let Some(speed) = parsed.speed {
                                        slot.speed = Some(speed);
                                    }
                                    if let Some(eta) = parsed.eta {
                                        slot.eta = Some(eta);
                                    }
                                    slot.updated_at_ms = now_ms();
                                    let _ = app_out.emit("queue-updated", guard.clone());
                                }
                            }
                        }
                    }
                    if let Some(title_str) = line.strip_prefix("savewave-title:") {
                        let nice = title_str.trim();
                        if !nice.is_empty() && nice != "NA" {
                            let mut guard = data_out.lock().await;
                            if let Some(slot) = guard.items.iter_mut().find(|i| i.id == id_out) {
                                slot.title = nice.chars().take(120).collect();
                                slot.updated_at_ms = now_ms();
                                let _ = app_out.emit("queue-updated", guard.clone());
                            }
                        }
                    }
                    if let Some(path_str) = line.strip_prefix("savewave-file:") {
                        let name = Path::new(path_str.trim())
                            .file_name()
                            .and_then(|n| n.to_str())
                            .unwrap_or("saved-media")
                            .to_string();
                        let mut guard = data_out.lock().await;
                        if let Some(slot) = guard.items.iter_mut().find(|i| i.id == id_out) {
                            slot.filename = Some(name);
                            slot.updated_at_ms = now_ms();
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
                    if acc.len() < 8_000 {
                        acc.push_str(&line);
                        acc.push('\n');
                    }
                }
            }
            acc
        });

        let _ = stdout_task.await;
        let stderr_text = stderr_task.await.unwrap_or_default();
        let status = {
            let mut slot = child_slot.lock().await;
            match slot.as_mut() {
                Some(c) => c.wait().await.ok(),
                None => None,
            }
        };
        self.controls.lock().await.remove(&item.id);

        if paused.load(Ordering::SeqCst) {
            self.schedule_dispatch(app);
            return;
        }
        if status.map(|s| s.success()).unwrap_or(false) {
            let _ = tokio::fs::remove_dir_all(&temp_dir).await;
            self.finish_done(&app, &item.id, None, None).await;
        } else {
            let code = classify_error_text(&stderr_text);
            self.finish_error(&app, &item.id, code.user_message().to_string())
                .await;
        }
        self.schedule_dispatch(app);
    }

    async fn run_aria2_item(self: Arc<Self>, app: AppHandle, item: QueueItem) {
        let downloads_dir = self.current_downloads_dir();
        let _ = tokio::fs::create_dir_all(&downloads_dir).await;
        self.aria2_idle_gen.fetch_add(1, Ordering::SeqCst);
        let gid = match item.aria2_gid.clone() {
            Some(existing) => match self.aria2.unpause(&existing).await {
                Ok(()) => existing,
                Err(_) => match self.aria2.add_uri(&item.url, Some(&downloads_dir)).await {
                    Ok(new_gid) => new_gid,
                    Err(err) => {
                        self.finish_error(&app, &item.id, err).await;
                        self.schedule_dispatch(app);
                        return;
                    }
                },
            },
            None => match self.aria2.add_uri(&item.url, Some(&downloads_dir)).await {
                Ok(new_gid) => new_gid,
                Err(err) => {
                    self.finish_error(&app, &item.id, err).await;
                    self.schedule_dispatch(app);
                    return;
                }
            },
        };

        {
            let mut guard = self.data.lock().await;
            if let Some(slot) = guard.items.iter_mut().find(|i| i.id == item.id) {
                slot.aria2_gid = Some(gid.clone());
                slot.updated_at_ms = now_ms();
            }
            let snap = guard.clone();
            drop(guard);
            self.persist_and_emit(&app, &snap).await;
        }

        let stop_poll = Arc::new(AtomicBool::new(false));
        self.controls.lock().await.insert(
            item.id.clone(),
            ActiveControl::Aria2 {
                stop_poll: Arc::clone(&stop_poll),
            },
        );

        loop {
            if stop_poll.load(Ordering::SeqCst) {
                break;
            }
            tokio::time::sleep(Duration::from_secs(1)).await;
            if stop_poll.load(Ordering::SeqCst) {
                break;
            }
            match self.aria2.tell_status(&gid).await {
                Ok(st) => {
                    let mut done_info: Option<(Option<String>, Option<u64>)> = None;
                    let mut err_msg: Option<String> = None;
                    {
                        let mut guard = self.data.lock().await;
                        if let Some(slot) = guard.items.iter_mut().find(|i| i.id == item.id) {
                            slot.percent = st.percent;
                            slot.downloaded_bytes = Some(st.completed_bytes);
                            slot.total_bytes = (st.total_bytes > 0).then_some(st.total_bytes);
                            slot.speed = (st.download_speed_bps > 0)
                                .then(|| format_speed(st.download_speed_bps));
                            slot.eta = st.eta_seconds.map(format_eta);
                            if let Some(name) = st.filename.clone() {
                                slot.filename = Some(name.clone());
                                slot.title = name;
                            }
                            slot.updated_at_ms = now_ms();
                            match st.status.as_str() {
                                "complete" => {
                                    done_info = Some((st.filename, (st.total_bytes > 0).then_some(st.total_bytes)));
                                }
                                "error" => {
                                    err_msg = Some(st.error_message.unwrap_or_else(|| "aria2 download failed.".to_string()));
                                }
                                "paused" => {
                                    stop_poll.store(true, Ordering::SeqCst);
                                }
                                _ => {
                                    let _ = app.emit("queue-updated", guard.clone());
                                }
                            }
                        }
                    }
                    if let Some((filename, bytes)) = done_info {
                        self.controls.lock().await.remove(&item.id);
                        self.finish_done(&app, &item.id, filename, bytes).await;
                        break;
                    }
                    if let Some(err) = err_msg {
                        self.controls.lock().await.remove(&item.id);
                        self.finish_error(&app, &item.id, err).await;
                        break;
                    }
                }
                Err(err) => {
                    self.controls.lock().await.remove(&item.id);
                    self.finish_error(&app, &item.id, err).await;
                    break;
                }
            }
        }
        self.controls.lock().await.remove(&item.id);
        self.schedule_dispatch(app);
        self.schedule_aria2_idle_shutdown();
    }

    async fn finish_done(
        &self,
        app: &AppHandle,
        id: &str,
        filename: Option<String>,
        bytes: Option<u64>,
    ) {
        let snap = {
            let mut guard = self.data.lock().await;
            if let Some(slot) = guard.items.iter_mut().find(|i| i.id == id) {
                if let Some(name) = filename {
                    slot.filename = Some(name.clone());
                    slot.title = name;
                }
                if let Some(b) = bytes {
                    slot.downloaded_bytes = Some(b);
                    slot.total_bytes = Some(b);
                }
                slot.transition_to(QueueItemState::Done, now_ms());
            }
            guard.clone()
        };
        self.persist_and_emit(app, &snap).await;
    }

    async fn finish_error(&self, app: &AppHandle, id: &str, message: String) {
        let snap = {
            let mut guard = self.data.lock().await;
            if let Some(slot) = guard.items.iter_mut().find(|i| i.id == id) {
                slot.error_message = Some(message);
                slot.transition_to(QueueItemState::Error, now_ms());
            }
            guard.clone()
        };
        self.persist_and_emit(app, &snap).await;
    }

    pub async fn shutdown_all(&self) {
        let active_controls: Vec<ActiveControl> = {
            let mut guard = self.controls.lock().await;
            guard.drain().map(|(_, v)| v).collect()
        };
        for ctrl in active_controls {
            match ctrl {
                ActiveControl::Direct { cancel } => cancel.store(true, Ordering::SeqCst),
                ActiveControl::YtDlp { paused, child } => {
                    paused.store(true, Ordering::SeqCst);
                    if let Some(mut c) = child.lock().await.take() {
                        kill_child_tree(&mut c).await;
                    }
                }
                ActiveControl::Aria2 { stop_poll } => stop_poll.store(true, Ordering::SeqCst),
            }
        }
        {
            let mut guard = self.data.lock().await;
            guard.recover_interrupted(now_ms());
            let _ = save_queue_atomic(&self.app_data_dir, &guard);
        }
        self.aria2.shutdown().await;
    }
}
