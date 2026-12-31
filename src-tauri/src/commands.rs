use crate::aria2::{Aria2Manager, Aria2Status};
use crate::auth;
use crate::queue_runtime::QueueManager;
use crate::settings::{self, AppSettings};
use crate::sidecar::{
    check_engine_status, kill_child_tree, resolve_media_with_sidecar,
    start_download_job, JobStore,
};
use crate::updater::{self, UpdateInfo};
use savewave_core::models::{
    DownloadProgress, DownloadRequest, DownloadState, EngineStatus, MediaMode, MediaSource,
    PlatformCapabilities, PlatformType, ReleaseInfo, ResolvedMedia,
};
use savewave_core::queue::QueueStoreData;
use savewave_core::updater::is_trusted_external_url;
use serde::Serialize;
use std::path::PathBuf;
use std::sync::{Arc, Mutex};
use tauri::{AppHandle, Emitter, Manager, State};
use tauri_plugin_opener::OpenerExt;

pub struct AppState {
    pub jobs: JobStore,
    pub queue: Arc<QueueManager>,
    pub aria2: Arc<Aria2Manager>,
    pub app_data_dir: PathBuf,
    pub http: reqwest::Client,
    pub settings: Mutex<AppSettings>,
    pub latest_update: Mutex<Option<UpdateInfo>>,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct QueueBatchResult {
    pub queue: QueueStoreData,
    pub added: usize,
    pub rejected: Vec<String>,
}

#[tauri::command]
pub fn get_capabilities() -> PlatformCapabilities {
    PlatformCapabilities::default_native(PlatformType::Desktop)
}

#[tauri::command]
pub fn get_app_version(app: AppHandle) -> String {
    app.package_info().version.to_string()
}

#[tauri::command]
pub fn get_settings(state: State<'_, AppState>) -> AppSettings {
    state
        .settings
        .lock()
        .map(|g| g.clone())
        .unwrap_or_default()
}

#[tauri::command]
pub fn save_settings(
    app: AppHandle,
    state: State<'_, AppState>,
    next: AppSettings,
) -> Result<AppSettings, String> {
    let mut current = state
        .settings
        .lock()
        .map_err(|_| "Settings lock unavailable".to_string())?;

    let to_save = next.sanitized();
    if let Some(ref custom) = to_save.download_dir {
        let p = PathBuf::from(custom);
        if !p.is_absolute() {
            return Err("Download folder must be an absolute path.".to_string());
        }
        std::fs::create_dir_all(&p)
            .map_err(|e| format!("Cannot use that download folder: {e}"))?;
    }
    settings::save_settings(&state.app_data_dir, &to_save)?;
    state
        .queue
        .set_runtime_prefs(to_save.effective_download_dir(), to_save.concurrent_fragments);
    *current = to_save.clone();
    drop(current);

    let _ = app.emit("settings-changed", to_save.clone());

    if to_save.auto_update {
        let app_c = app.clone();
        tauri::async_runtime::spawn(async move {
            crate::run_update_cycle(app_c, Some(true), false).await;
        });
    }

    Ok(to_save)
}

#[tauri::command]
pub async fn get_engine_status() -> EngineStatus {
    check_engine_status().await
}

#[tauri::command]
pub async fn update_ytdlp() -> Result<String, String> {
    crate::sidecar::update_ytdlp(true).await
}

#[tauri::command]
pub fn get_cached_update(state: State<'_, AppState>) -> Option<UpdateInfo> {
    state.latest_update.lock().ok().and_then(|g| g.clone())
}

#[tauri::command]
pub async fn check_for_update(app: AppHandle) -> Result<UpdateInfo, String> {
    crate::check_update_with_lock(&app).await
}

#[tauri::command]
pub async fn download_and_install_update(app: AppHandle, info: UpdateInfo) -> Result<(), String> {
    crate::install_update_with_lock(&app, &info).await
}

#[tauri::command]
pub async fn get_release_info(app: AppHandle) -> Option<ReleaseInfo> {
    let info = crate::check_update_with_lock(&app).await.ok()?;
    let download_url = info
        .download_url
        .clone()
        .unwrap_or_else(|| info.release_url.clone());
    Some(ReleaseInfo {
        version: info.latest_version,
        download_url: download_url.clone(),
        windows_download_url: info.download_url,
        android_download_url: None,
        release_url: info.release_url.clone(),
        changelog_url: info.release_url,
        summary: info.notes,
        update_available: info.update_available,
    })
}

#[tauri::command]
pub async fn resolve_media(url: String, mode: Option<MediaMode>) -> Result<ResolvedMedia, String> {
    resolve_media_with_sidecar(&url, mode.unwrap_or(MediaMode::Video))
        .await
        .map_err(|e| format!("{}:{}", e.code().as_str(), e.message()))
}

#[tauri::command]
pub async fn download_media(
    state: State<'_, AppState>,
    request: DownloadRequest,
) -> Result<DownloadProgress, String> {
    let (downloads_dir, concurrent_fragments) = state
        .settings
        .lock()
        .map(|s| (s.effective_download_dir(), s.concurrent_fragments))
        .unwrap_or_else(|_| (dirs::download_dir().unwrap_or_else(std::env::temp_dir), 4));
    start_download_job(state.jobs.clone(), request, downloads_dir, concurrent_fragments)
        .await
        .map_err(|e| format!("{}:{}", e.code().as_str(), e.message()))
}

#[tauri::command]
pub async fn get_download_progress(
    state: State<'_, AppState>,
    job_id: String,
) -> Result<DownloadProgress, String> {
    let guard = state.jobs.read().await;
    guard
        .get(&job_id)
        .map(|j| j.progress.clone())
        .ok_or_else(|| "DOWNLOAD_NOT_FOUND".to_string())
}

#[tauri::command]
pub async fn cancel_download(
    state: State<'_, AppState>,
    job_id: String,
) -> Result<(), String> {
    let mut guard = state.jobs.write().await;
    let job = guard
        .get_mut(&job_id)
        .ok_or_else(|| "DOWNLOAD_NOT_FOUND".to_string())?;
    job.progress.state = DownloadState::Cancelled;
    job.cancel.store(true, std::sync::atomic::Ordering::SeqCst);
    if let Some(mut child) = job.child.take() {
        kill_child_tree(&mut child).await;
    }
    let temp_dir = job.temp_dir.clone();
    drop(guard);
    let _ = tokio::fs::remove_dir_all(temp_dir).await;
    Ok(())
}

#[tauri::command]
pub fn open_external(app: AppHandle, url: String) -> Result<(), String> {
    if !is_trusted_external_url(&url) {
        return Err("EXTERNAL_URL_REJECTED".to_string());
    }
    app.opener()
        .open_url(&url, None::<&str>)
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub fn open_downloads_folder(app: AppHandle, state: State<'_, AppState>) -> Result<(), String> {
    let dir = state
        .settings
        .lock()
        .map(|s| s.effective_download_dir())
        .unwrap_or_else(|_| dirs::download_dir().unwrap_or_else(std::env::temp_dir));
    let _ = std::fs::create_dir_all(&dir);
    app.opener()
        .open_path(dir.to_string_lossy().as_ref(), None::<&str>)
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn authenticate_instagram(app: AppHandle) -> Result<bool, String> {
    auth::authenticate_site_cookies(app, MediaSource::Instagram).await
}

#[tauri::command]
pub async fn authenticate_site(app: AppHandle, site: String) -> Result<bool, String> {
    let source = auth::parse_site_source(&site)
        .ok_or_else(|| "This site does not support login.".to_string())?;
    auth::authenticate_site_cookies(app, source).await
}

#[tauri::command]
pub async fn queue_list(state: State<'_, AppState>) -> Result<QueueStoreData, String> {
    Ok(state.queue.snapshot().await)
}

#[tauri::command]
pub async fn queue_add_batch(
    app: AppHandle,
    state: State<'_, AppState>,
    raw_urls: String,
    mode: Option<MediaMode>,
) -> Result<QueueBatchResult, String> {
    let (queue, added, rejected) = state
        .queue
        .add_batch(&app, &raw_urls, mode.unwrap_or(MediaMode::Video))
        .await?;
    Ok(QueueBatchResult {
        queue,
        added,
        rejected,
    })
}

#[tauri::command]
pub async fn queue_pause(
    app: AppHandle,
    state: State<'_, AppState>,
    id: String,
) -> Result<QueueStoreData, String> {
    state.queue.pause(&app, &id).await
}

#[tauri::command]
pub async fn queue_resume(
    app: AppHandle,
    state: State<'_, AppState>,
    id: String,
) -> Result<QueueStoreData, String> {
    state.queue.resume(&app, &id).await
}

#[tauri::command]
pub async fn queue_retry(
    app: AppHandle,
    state: State<'_, AppState>,
    id: String,
) -> Result<QueueStoreData, String> {
    state.queue.retry(&app, &id).await
}

#[tauri::command]
pub async fn queue_remove(
    app: AppHandle,
    state: State<'_, AppState>,
    id: String,
) -> Result<QueueStoreData, String> {
    state.queue.remove(&app, &id).await
}

#[tauri::command]
pub async fn queue_clear_completed(
    app: AppHandle,
    state: State<'_, AppState>,
) -> Result<QueueStoreData, String> {
    Ok(state.queue.clear_completed(&app).await)
}

#[tauri::command]
pub async fn queue_get_aria2_status(state: State<'_, AppState>) -> Result<Aria2Status, String> {
    Ok(state.aria2.status().await)
}

#[tauri::command]
pub async fn queue_scan_page_links(url: String) -> Result<Vec<String>, String> {
    let parsed = savewave_core::sources::validate_public_url(&url)
        .map_err(|e| e.message().to_string())?;
    let client = savewave_core::direct::build_safe_client(15, "Savewave/2.0")
        .map_err(|e| e.message().to_string())?;
    let mut resp = client
        .get(parsed)
        .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.1")
        .send()
        .await
        .map_err(|e| format!("Failed to fetch webpage: {e}"))?;
    if !resp.status().is_success() {
        return Err(format!("Webpage returned HTTP {}", resp.status().as_u16()));
    }
    let content_type = resp
        .headers()
        .get(reqwest::header::CONTENT_TYPE)
        .and_then(|v| v.to_str().ok())
        .unwrap_or("")
        .to_ascii_lowercase();
    if !content_type.contains("text/html") && !content_type.contains("application/xhtml+xml") {
        return Err("URL is not an HTML webpage; paste it directly to download.".to_string());
    }
    let final_url = resp.url().as_str().to_string();
    const MAX_HTML_BYTES: usize = 2 * 1024 * 1024;
    let mut buf = Vec::new();
    while let Some(chunk) = resp
        .chunk()
        .await
        .map_err(|e| format!("Failed reading webpage: {e}"))?
    {
        if buf.len().saturating_add(chunk.len()) > MAX_HTML_BYTES {
            let remaining = MAX_HTML_BYTES - buf.len();
            buf.extend_from_slice(&chunk[..remaining]);
            break;
        }
        buf.extend_from_slice(&chunk);
    }
    let html = String::from_utf8_lossy(&buf);
    let links = savewave_core::sources::extract_download_links_from_html(
        &html,
        &final_url,
        savewave_core::queue::MAX_BATCH_URLS,
    );
    Ok(links)
}

#[tauri::command]
pub async fn install_windows_update(app: AppHandle) -> Result<bool, String> {
    let info = {
        let cached = app
            .try_state::<AppState>()
            .and_then(|st| st.latest_update.lock().ok().and_then(|g| g.clone()));
        match cached {
            Some(i) if i.update_available && i.download_url.is_some() => i,
            _ => crate::check_update_with_lock(&app).await?,
        }
    };
    if !info.update_available {
        return Ok(false);
    }
    if info.download_url.is_none() {
        return Err("No Windows installer asset found in the latest release.".to_string());
    }
    if !updater::is_allowed_release_download_url(info.download_url.as_deref().unwrap_or_default()) {
        return Err("Untrusted update download URL.".to_string());
    }
    crate::install_update_with_lock(&app, &info).await?;
    Ok(true)
}
