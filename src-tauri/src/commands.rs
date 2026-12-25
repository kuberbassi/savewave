use crate::settings::{self, AppSettings};
use crate::sidecar::{
    check_engine_status, instagram_cookie_path, resolve_media_with_sidecar, start_download_job,
    JobStore,
};
use crate::startup;
use crate::updater::{self, UpdateInfo};
use savewave_core::models::{
    DownloadProgress, DownloadRequest, DownloadState, EngineStatus, MediaMode,
    PlatformCapabilities, PlatformType, ReleaseInfo, ResolvedMedia,
};
use savewave_core::updater::is_trusted_external_url;
use std::path::PathBuf;
use std::sync::Mutex;
use std::time::Duration;
use tauri::menu::{CheckMenuItem, MenuItem};
use tauri::{AppHandle, Emitter, Manager, State, WebviewUrl, WebviewWindowBuilder};
use tauri_plugin_opener::OpenerExt;

pub struct AppState {
    pub jobs: JobStore,
    pub app_data_dir: PathBuf,
    pub http: reqwest::Client,
    pub settings: Mutex<AppSettings>,
    pub latest_update: Mutex<Option<UpdateInfo>>,
    pub tray_startup_item: Mutex<Option<CheckMenuItem<tauri::Wry>>>,
    pub tray_auto_update_item: Mutex<Option<CheckMenuItem<tauri::Wry>>>,
    pub tray_check_update_item: Mutex<Option<MenuItem<tauri::Wry>>>,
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

    if current.launch_at_startup != next.launch_at_startup {
        startup::set_enabled(next.launch_at_startup)?;
    }

    let mut to_save = next;
    to_save.startup_initialized = current.startup_initialized;
    settings::save_settings(&state.app_data_dir, &to_save)?;
    *current = to_save.clone();
    drop(current);

    crate::update_tray_startup(&app, to_save.launch_at_startup);
    crate::update_tray_auto_update(&app, to_save.auto_update);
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
    start_download_job(state.jobs.clone(), request)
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
    if let Some(mut child) = job.child.take() {
        let _ = child.kill().await;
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
pub fn open_downloads_folder(app: AppHandle) -> Result<(), String> {
    let dir = dirs::download_dir().ok_or_else(|| "Downloads folder unavailable".to_string())?;
    app.opener()
        .open_path(dir.to_string_lossy().as_ref(), None::<&str>)
        .map_err(|e| e.to_string())
}

#[tauri::command]
pub async fn authenticate_instagram(app: AppHandle) -> Result<bool, String> {
    let login_url: url::Url = "https://www.instagram.com/accounts/login/"
        .parse()
        .map_err(|e: url::ParseError| e.to_string())?;
    let ig_origin: url::Url = "https://www.instagram.com/"
        .parse()
        .map_err(|e: url::ParseError| e.to_string())?;

    if let Some(existing) = app.get_webview_window("instagram-auth") {
        let _ = existing.close();
    }

    let window = WebviewWindowBuilder::new(&app, "instagram-auth", WebviewUrl::External(login_url))
        .title("Log in to Instagram | Savewave")
        .inner_size(480.0, 700.0)
        .build()
        .map_err(|e| e.to_string())?;

    // Poll cookies until Instagram sets `sessionid` or the user closes the window
    for _ in 0..375 {
        tokio::time::sleep(Duration::from_millis(800)).await;
        if app.get_webview_window("instagram-auth").is_none() {
            return Ok(false);
        }
        if let Ok(cookies) = window.cookies_for_url(ig_origin.clone()) {
            let has_session = cookies
                .iter()
                .any(|c| c.name() == "sessionid" && !c.value().is_empty());
            if has_session {
                let mut lines = vec![
                    "# Netscape HTTP Cookie File".to_string(),
                    "# Generated by Savewave. Do not edit.".to_string(),
                    String::new(),
                ];
                let fallback_exp = std::time::SystemTime::now()
                    .duration_since(std::time::UNIX_EPOCH)
                    .map(|d| d.as_secs() + 86400 * 365)
                    .unwrap_or(2_000_000_000);

                for c in &cookies {
                    let raw_domain = c.domain().unwrap_or("instagram.com");
                    let domain = if raw_domain.starts_with('.') {
                        raw_domain.to_string()
                    } else {
                        format!(".{raw_domain}")
                    };
                    let flag = if domain.starts_with('.') { "TRUE" } else { "FALSE" };
                    let path = c.path().unwrap_or("/");
                    let secure = if c.secure().unwrap_or(true) { "TRUE" } else { "FALSE" };
                    lines.push(format!(
                        "{domain}\t{flag}\t{path}\t{secure}\t{fallback_exp}\t{}\t{}",
                        c.name(),
                        c.value()
                    ));
                }

                let cookie_file = instagram_cookie_path();
                if let Some(parent) = cookie_file.parent() {
                    let _ = tokio::fs::create_dir_all(parent).await;
                }
                tokio::fs::write(&cookie_file, format!("{}\n", lines.join("\n")))
                    .await
                    .map_err(|e| e.to_string())?;
                let _ = window.close();
                return Ok(true);
            }
        }
    }

    let _ = window.close();
    Ok(false)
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
