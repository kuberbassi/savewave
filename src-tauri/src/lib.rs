mod aria2;
mod auth;
mod commands;
mod queue_runtime;
mod settings;
mod sidecar;
mod updater;
mod webview_opt;

use aria2::Aria2Manager;
use commands::AppState;
use queue_runtime::QueueManager;
use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::Duration;
use tauri::{AppHandle, Emitter, Manager, RunEvent, WindowEvent};
use tokio::sync::RwLock;

static UPDATE_BUSY: AtomicBool = AtomicBool::new(false);
static IDLE_TRIM_GEN: AtomicU64 = AtomicU64::new(0);

struct UpdateBusyGuard;

impl UpdateBusyGuard {
    fn try_acquire() -> Option<Self> {
        UPDATE_BUSY
            .compare_exchange(false, true, Ordering::SeqCst, Ordering::Relaxed)
            .ok()
            .map(|_| Self)
    }
}

impl Drop for UpdateBusyGuard {
    fn drop(&mut self) {
        UPDATE_BUSY.store(false, Ordering::SeqCst);
    }
}

/// Best-effort cleanup of the legacy autostart Run key created by older versions.
#[cfg(windows)]
fn remove_stale_autostart_entry() {
    use winreg::enums::{HKEY_CURRENT_USER, KEY_SET_VALUE};
    use winreg::RegKey;

    let hkcu = RegKey::predef(HKEY_CURRENT_USER);
    if let Ok(key) =
        hkcu.open_subkey_with_flags(r"Software\Microsoft\Windows\CurrentVersion\Run", KEY_SET_VALUE)
    {
        let _ = key.delete_value("Savewave");
    }
}

#[cfg(not(windows))]
fn remove_stale_autostart_entry() {}

async fn apply_update_inner(app: &AppHandle, info: &updater::UpdateInfo) -> Result<(), String> {
    let st = app
        .try_state::<AppState>()
        .ok_or_else(|| "Application state is unavailable".to_string())?;
    let version = app.package_info().version.to_string();

    let _ = app.emit("update-installing", true);

    let installer_path =
        match updater::download_installer(app, &st.app_data_dir, info, &version).await {
            Ok(p) => p,
            Err(err) => {
                let _ = app.emit("update-installing", false);
                let _ = app.emit("update-error", err.clone());
                return Err(err);
            }
        };

    if let Err(err) = updater::spawn_installer(&installer_path) {
        let _ = app.emit("update-installing", false);
        let _ = app.emit("update-error", err.clone());
        return Err(err);
    }

    app.exit(0);
    Ok(())
}

pub(crate) async fn check_update_with_lock(app: &AppHandle) -> Result<updater::UpdateInfo, String> {
    let _guard = UpdateBusyGuard::try_acquire()
        .ok_or_else(|| "An update check or installation is already running".to_string())?;
    let st = app
        .try_state::<AppState>()
        .ok_or_else(|| "Application state is unavailable".to_string())?;
    let version = app.package_info().version.to_string();

    let _ = app.emit("update-checking", true);

    let res = updater::check_for_update(&st.http, &version).await;
    let _ = app.emit("update-checking", false);

    match res {
        Ok(info) => {
            if let Ok(mut guard) = st.latest_update.lock() {
                *guard = Some(info.clone());
            }
            let _ = app.emit("update-checked", info.clone());
            if info.update_available {
                let _ = app.emit("update-available", info.clone());
            }
            Ok(info)
        }
        Err(err) => Err(err),
    }
}

pub(crate) async fn install_update_with_lock(
    app: &AppHandle,
    info: &updater::UpdateInfo,
) -> Result<(), String> {
    let _guard = UpdateBusyGuard::try_acquire()
        .ok_or_else(|| "An update check or installation is already running".to_string())?;
    apply_update_inner(app, info).await
}

pub(crate) async fn run_update_cycle(
    app: AppHandle,
    auto_install_override: Option<bool>,
    surface_errors: bool,
) {
    let Some(_guard) = UpdateBusyGuard::try_acquire() else {
        return;
    };
    let Some(st) = app.try_state::<AppState>() else {
        return;
    };
    let version = app.package_info().version.to_string();

    let _ = app.emit("update-checking", true);

    let res = updater::check_for_update(&st.http, &version).await;
    let _ = app.emit("update-checking", false);

    let info = match res {
        Ok(i) => i,
        Err(err) => {
            if surface_errors {
                let _ = app.emit("update-error", err);
            }
            return;
        }
    };

    if let Ok(mut guard) = st.latest_update.lock() {
        *guard = Some(info.clone());
    }
    let _ = app.emit("update-checked", info.clone());

    if !info.update_available {
        return;
    }

    let auto_install = auto_install_override.unwrap_or_else(|| {
        st.settings
            .lock()
            .map(|s| s.auto_update)
            .unwrap_or(true)
    });

    let _ = app.emit("update-available", info.clone());

    if auto_install && info.download_url.is_some() {
        let _ = apply_update_inner(&app, &info).await;
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_opener::init())
        .setup(|app| {
            let data_dir = app.path().app_data_dir().unwrap_or_else(|_| {
                dirs::data_local_dir()
                    .unwrap_or_else(std::env::temp_dir)
                    .join("Savewave")
            });
            updater::cleanup_updates_dir(&data_dir);
            remove_stale_autostart_entry();

            let loaded_settings = settings::load_settings(&data_dir);
            let http = reqwest::Client::builder()
                .build()
                .unwrap_or_else(|_| reqwest::Client::new());
            let downloads_dir = loaded_settings.effective_download_dir();
            let aria2 = Arc::new(Aria2Manager::new(
                data_dir.clone(),
                downloads_dir.clone(),
                http.clone(),
            ));
            let queue = Arc::new(QueueManager::new(
                data_dir.clone(),
                downloads_dir,
                loaded_settings.concurrent_fragments,
                Arc::clone(&aria2),
            ));

            app.manage(AppState {
                jobs: Arc::new(RwLock::new(HashMap::new())),
                queue,
                aria2,
                app_data_dir: data_dir,
                http,
                settings: Mutex::new(loaded_settings),
                latest_update: Mutex::new(None),
            });

            // One-shot working-set trim once the initial window load settles.
            tauri::async_runtime::spawn(async {
                tokio::time::sleep(Duration::from_secs(5)).await;
                let _ = tauri::async_runtime::spawn_blocking(webview_opt::trim_process_tree).await;
            });

            // Background yt-dlp updater: delayed startup check, then every 6h while app is open.
            tauri::async_runtime::spawn(async {
                tokio::time::sleep(Duration::from_secs(30)).await;
                loop {
                    sidecar::auto_update_ytdlp_background().await;
                    tokio::time::sleep(Duration::from_secs(6 * 60 * 60)).await;
                }
            });

            // Background Savewave desktop auto-updater: 10s after start, then every 6h while open.
            {
                let app_u = app.handle().clone();
                tauri::async_runtime::spawn(async move {
                    tokio::time::sleep(Duration::from_secs(10)).await;
                    loop {
                        let enabled = app_u
                            .try_state::<AppState>()
                            .and_then(|st| st.settings.lock().ok().map(|s| s.auto_update))
                            .unwrap_or(true);
                        if enabled {
                            run_update_cycle(app_u.clone(), Some(true), false).await;
                        }
                        tokio::time::sleep(Duration::from_secs(6 * 60 * 60)).await;
                    }
                });
            }

            if let Some(win) = app.get_webview_window("main") {
                let _ = win.show();
                let _ = win.set_focus();
            }
            Ok(())
        })
        .on_window_event(|window, event| {
            if window.label() != "main" {
                return;
            }
            match event {
                WindowEvent::Focused(true) => {
                    IDLE_TRIM_GEN.fetch_add(1, Ordering::SeqCst);
                    if let Some(win) = window.app_handle().get_webview_window("main") {
                        webview_opt::resume_for_active(&win);
                    }
                }
                WindowEvent::Focused(false) => {
                    let gen_id = IDLE_TRIM_GEN.fetch_add(1, Ordering::SeqCst) + 1;
                    let app_h = window.app_handle().clone();
                    tauri::async_runtime::spawn(async move {
                        tokio::time::sleep(Duration::from_secs(2)).await;
                        if IDLE_TRIM_GEN.load(Ordering::SeqCst) != gen_id {
                            return;
                        }
                        if let Some(st) = app_h.try_state::<AppState>() {
                            st.queue.shutdown_aria2_if_idle().await;
                        }
                        if let Some(win) = app_h.get_webview_window("main") {
                            webview_opt::suspend_for_idle(&win);
                        }
                        let _ = tauri::async_runtime::spawn_blocking(
                            webview_opt::trim_process_tree,
                        )
                        .await;
                    });
                }
                _ => {}
            }
        })
        .invoke_handler(tauri::generate_handler![
            commands::get_capabilities,
            commands::get_app_version,
            commands::get_settings,
            commands::save_settings,
            commands::get_engine_status,
            commands::update_ytdlp,
            commands::get_cached_update,
            commands::check_for_update,
            commands::download_and_install_update,
            commands::get_release_info,
            commands::resolve_media,
            commands::download_media,
            commands::get_download_progress,
            commands::cancel_download,
            commands::open_external,
            commands::open_downloads_folder,
            commands::authenticate_instagram,
            commands::authenticate_site,
            commands::install_windows_update,
            commands::queue_list,
            commands::queue_add_batch,
            commands::queue_pause,
            commands::queue_resume,
            commands::queue_retry,
            commands::queue_remove,
            commands::queue_clear_completed,
            commands::queue_get_aria2_status,
            commands::queue_scan_page_links,
        ])
        .build(tauri::generate_context!())
        .expect("error while building Savewave desktop")
        .run(|app_handle, event| {
            if let RunEvent::Exit = event {
                if let Some(st) = app_handle.try_state::<AppState>() {
                    let jobs = Arc::clone(&st.jobs);
                    let queue = Arc::clone(&st.queue);
                    let _ = tauri::async_runtime::block_on(async move {
                        let mut children = Vec::new();
                        {
                            let mut guard = jobs.write().await;
                            for job in guard.values_mut() {
                                job.cancel.store(true, Ordering::SeqCst);
                                if let Some(c) = job.child.take() {
                                    children.push(c);
                                }
                            }
                        }
                        for mut child in children {
                            sidecar::kill_child_tree(&mut child).await;
                        }
                        queue.shutdown_all().await;
                    });
                }
            }
        });
}
