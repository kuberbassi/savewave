mod commands;
mod settings;
mod sidecar;
mod startup;
mod updater;

use commands::AppState;
use std::collections::HashMap;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Mutex};
use tauri::{
    menu::{CheckMenuItem, Menu, MenuItem, PredefinedMenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    AppHandle, Emitter, Manager, RunEvent, WindowEvent,
};
use tauri_plugin_opener::OpenerExt;
use tokio::sync::RwLock;

const TRAY_ID: &str = "savewave-tray";

static ALLOW_EXIT: AtomicBool = AtomicBool::new(false);
static UPDATE_BUSY: AtomicBool = AtomicBool::new(false);
static TRAY_STATUS_GEN: AtomicU64 = AtomicU64::new(0);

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

pub(crate) fn exit_app_cleanly(app: &AppHandle) {
    ALLOW_EXIT.store(true, Ordering::Relaxed);
    app.exit(0);
}

pub(crate) fn open_main_window(app: &AppHandle) {
    let app_c = app.clone();
    let _ = app.run_on_main_thread(move || {
        if let Some(win) = app_c.get_webview_window("main") {
            let _ = win.unminimize();
            let _ = win.show();
            let _ = win.set_focus();
        }
    });
}

pub(crate) fn update_tray_startup(app: &AppHandle, enabled: bool) {
    if let Some(st) = app.try_state::<AppState>() {
        if let Ok(guard) = st.tray_startup_item.lock() {
            if let Some(item) = guard.as_ref() {
                let item_c = item.clone();
                tauri::async_runtime::spawn_blocking(move || {
                    let _ = item_c.set_checked(enabled);
                });
            }
        }
    }
}

pub(crate) fn update_tray_auto_update(app: &AppHandle, enabled: bool) {
    if let Some(st) = app.try_state::<AppState>() {
        if let Ok(guard) = st.tray_auto_update_item.lock() {
            if let Some(item) = guard.as_ref() {
                let item_c = item.clone();
                tauri::async_runtime::spawn_blocking(move || {
                    let _ = item_c.set_checked(enabled);
                });
            }
        }
    }
}

pub(crate) fn update_tray_check_status(app: &AppHandle, label: &str, enabled: bool) {
    if let Some(st) = app.try_state::<AppState>() {
        if let Ok(guard) = st.tray_check_update_item.lock() {
            if let Some(item) = guard.as_ref() {
                let item_c = item.clone();
                let label_s = label.to_string();
                tauri::async_runtime::spawn_blocking(move || {
                    let _ = item_c.set_text(label_s);
                    let _ = item_c.set_enabled(enabled);
                });
            }
        }
    }
}

pub(crate) fn update_tray_download_progress(
    app: &AppHandle,
    version: &str,
    stage: &str,
    percent: u8,
) {
    let label = match stage {
        "verifying" => format!("Verifying Update v{version}..."),
        "launching" => format!("Applying Update v{version}..."),
        _ => format!("Downloading v{version} ({percent}%)..."),
    };
    update_tray_check_status(app, &label, false);
}

fn idle_check_label(latest: Option<&updater::UpdateInfo>) -> String {
    match latest {
        Some(info) if info.update_available && info.download_url.is_some() => {
            format!("Install Update v{}", info.latest_version)
        }
        _ => "Check for Updates".to_string(),
    }
}

fn schedule_tray_status_reset(app: AppHandle) {
    let gen_id = TRAY_STATUS_GEN.fetch_add(1, Ordering::SeqCst) + 1;
    tauri::async_runtime::spawn(async move {
        tokio::time::sleep(std::time::Duration::from_secs(4)).await;
        if TRAY_STATUS_GEN.load(Ordering::SeqCst) != gen_id || UPDATE_BUSY.load(Ordering::Relaxed) {
            return;
        }
        let cached = app
            .try_state::<AppState>()
            .and_then(|st| st.latest_update.lock().ok().and_then(|g| g.clone()));
        let label = idle_check_label(cached.as_ref());
        update_tray_check_status(&app, &label, true);
    });
}

async fn apply_update_inner(app: &AppHandle, info: &updater::UpdateInfo) -> Result<(), String> {
    let st = app
        .try_state::<AppState>()
        .ok_or_else(|| "Application state is unavailable".to_string())?;
    let version = app.package_info().version.to_string();

    TRAY_STATUS_GEN.fetch_add(1, Ordering::SeqCst);
    let _ = app.emit("update-installing", true);
    update_tray_download_progress(app, &info.latest_version, "downloading", 0);

    let installer_path =
        match updater::download_installer(app, &st.app_data_dir, info, &version).await {
            Ok(p) => p,
            Err(err) => {
                let _ = app.emit("update-installing", false);
                let _ = app.emit("update-error", err.clone());
                let fallback = idle_check_label(Some(info));
                update_tray_check_status(app, &fallback, true);
                return Err(err);
            }
        };

    if let Err(err) = updater::spawn_installer(&installer_path) {
        let _ = app.emit("update-installing", false);
        let _ = app.emit("update-error", err.clone());
        let fallback = idle_check_label(Some(info));
        update_tray_check_status(app, &fallback, true);
        return Err(err);
    }

    exit_app_cleanly(app);
    Ok(())
}

pub(crate) async fn check_update_with_lock(app: &AppHandle) -> Result<updater::UpdateInfo, String> {
    let _guard = UpdateBusyGuard::try_acquire()
        .ok_or_else(|| "An update check or installation is already running".to_string())?;
    let st = app
        .try_state::<AppState>()
        .ok_or_else(|| "Application state is unavailable".to_string())?;
    let version = app.package_info().version.to_string();

    TRAY_STATUS_GEN.fetch_add(1, Ordering::SeqCst);
    let _ = app.emit("update-checking", true);
    update_tray_check_status(app, "Checking for Updates...", false);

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
                let label = idle_check_label(Some(&info));
                update_tray_check_status(app, &label, true);
            } else {
                update_tray_check_status(app, &format!("Up to date (v{version})"), true);
                schedule_tray_status_reset(app.clone());
            }
            Ok(info)
        }
        Err(err) => {
            update_tray_check_status(app, "Update Check Failed", true);
            schedule_tray_status_reset(app.clone());
            Err(err)
        }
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

    TRAY_STATUS_GEN.fetch_add(1, Ordering::SeqCst);
    let _ = app.emit("update-checking", true);
    update_tray_check_status(&app, "Checking for Updates...", false);

    let res = updater::check_for_update(&st.http, &version).await;
    let _ = app.emit("update-checking", false);

    let info = match res {
        Ok(i) => i,
        Err(err) => {
            if surface_errors {
                let _ = app.emit("update-error", err);
                update_tray_check_status(&app, "Update Check Failed", true);
                schedule_tray_status_reset(app);
            } else {
                let cached = st.latest_update.lock().ok().and_then(|g| g.clone());
                let label = idle_check_label(cached.as_ref());
                update_tray_check_status(&app, &label, true);
            }
            return;
        }
    };

    if let Ok(mut guard) = st.latest_update.lock() {
        *guard = Some(info.clone());
    }
    let _ = app.emit("update-checked", info.clone());

    if !info.update_available {
        if surface_errors {
            update_tray_check_status(&app, &format!("Up to date (v{version})"), true);
            schedule_tray_status_reset(app);
        } else {
            update_tray_check_status(&app, "Check for Updates", true);
        }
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
    } else {
        let label = idle_check_label(Some(&info));
        update_tray_check_status(&app, &label, true);
    }
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let app = tauri::Builder::default()
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_opener::init())
        .setup(|app| {
            let data_dir = app
                .path()
                .app_data_dir()
                .unwrap_or_else(|_| {
                    dirs::data_local_dir()
                        .unwrap_or_else(std::env::temp_dir)
                        .join("Savewave")
                });
            updater::cleanup_updates_dir(&data_dir);

            let mut loaded_settings = settings::load_settings(&data_dir);
            if !cfg!(debug_assertions) {
                if !loaded_settings.startup_initialized {
                    if startup::set_enabled(loaded_settings.launch_at_startup).is_ok() {
                        loaded_settings.startup_initialized = true;
                        let _ = settings::save_settings(&data_dir, &loaded_settings);
                    }
                } else if loaded_settings.launch_at_startup {
                    let _ = startup::set_enabled(true);
                }
            }

            let http = reqwest::Client::builder()
                .build()
                .unwrap_or_else(|_| reqwest::Client::new());

            let version = app.package_info().version.to_string();
            let open_main = MenuItem::with_id(app, "open_main", "Open Savewave", true, None::<&str>)?;
            let sep1 = PredefinedMenuItem::separator(app)?;
            let startup_item = CheckMenuItem::with_id(
                app,
                "toggle_startup",
                "Start with Windows",
                true,
                loaded_settings.launch_at_startup,
                None::<&str>,
            )?;
            let auto_update_item = CheckMenuItem::with_id(
                app,
                "toggle_auto_update",
                "Automatic Updates",
                true,
                loaded_settings.auto_update,
                None::<&str>,
            )?;
            let check_update_item = MenuItem::with_id(
                app,
                "check_updates",
                "Check for Updates",
                true,
                None::<&str>,
            )?;
            let sep2 = PredefinedMenuItem::separator(app)?;
            let version_item = MenuItem::with_id(
                app,
                "version_info",
                format!("Savewave v{version}"),
                false,
                None::<&str>,
            )?;
            let github_item =
                MenuItem::with_id(app, "open_github", "GitHub Repository", true, None::<&str>)?;
            let sep3 = PredefinedMenuItem::separator(app)?;
            let quit = MenuItem::with_id(app, "quit", "Quit Savewave", true, None::<&str>)?;
            let menu = Menu::with_items(
                app,
                &[
                    &open_main,
                    &sep1,
                    &startup_item,
                    &auto_update_item,
                    &check_update_item,
                    &sep2,
                    &version_item,
                    &github_item,
                    &sep3,
                    &quit,
                ],
            )?;

            let startup_menu_handle = Some(startup_item.clone());
            let auto_update_menu_handle = Some(auto_update_item.clone());
            let check_update_menu_handle = Some(check_update_item.clone());
            if let Some(icon) = app.default_window_icon().cloned() {
                let _ = TrayIconBuilder::with_id(TRAY_ID)
                    .icon(icon)
                    .menu(&menu)
                    .show_menu_on_left_click(false)
                    .tooltip(format!("Savewave v{version}"))
                    .on_tray_icon_event(|tray, event| {
                        if let TrayIconEvent::Click {
                            button: MouseButton::Left,
                            button_state: MouseButtonState::Up,
                            ..
                        }
                        | TrayIconEvent::DoubleClick {
                            button: MouseButton::Left,
                            ..
                        } = event
                        {
                            open_main_window(tray.app_handle());
                        }
                    })
                    .on_menu_event(|app, event| match event.id.as_ref() {
                        "open_main" => open_main_window(app),
                        "toggle_startup" => {
                            let app_c = app.clone();
                            tauri::async_runtime::spawn(async move {
                                if let Some(st) = app_c.try_state::<AppState>() {
                                    let mut next = match st.settings.lock() {
                                        Ok(g) => g.clone(),
                                        Err(_) => return,
                                    };
                                    next.launch_at_startup = !next.launch_at_startup;
                                    if startup::set_enabled(next.launch_at_startup).is_err() {
                                        update_tray_startup(&app_c, !next.launch_at_startup);
                                        return;
                                    }
                                    if settings::save_settings(&st.app_data_dir, &next).is_err() {
                                        let _ = startup::set_enabled(!next.launch_at_startup);
                                        update_tray_startup(&app_c, !next.launch_at_startup);
                                        return;
                                    }
                                    if let Ok(mut g) = st.settings.lock() {
                                        *g = next.clone();
                                    }
                                    update_tray_startup(&app_c, next.launch_at_startup);
                                    let _ = app_c.emit("settings-changed", next);
                                }
                            });
                        }
                        "toggle_auto_update" => {
                            let app_c = app.clone();
                            tauri::async_runtime::spawn(async move {
                                if let Some(st) = app_c.try_state::<AppState>() {
                                    let mut next = match st.settings.lock() {
                                        Ok(g) => g.clone(),
                                        Err(_) => return,
                                    };
                                    next.auto_update = !next.auto_update;
                                    if settings::save_settings(&st.app_data_dir, &next).is_err() {
                                        update_tray_auto_update(&app_c, !next.auto_update);
                                        return;
                                    }
                                    let enabled = next.auto_update;
                                    if let Ok(mut g) = st.settings.lock() {
                                        *g = next.clone();
                                    }
                                    update_tray_auto_update(&app_c, enabled);
                                    let _ = app_c.emit("settings-changed", next);
                                    if enabled {
                                        run_update_cycle(app_c, Some(true), false).await;
                                    }
                                }
                            });
                        }
                        "check_updates" => {
                            let app_c = app.clone();
                            tauri::async_runtime::spawn(async move {
                                let cached_ready = app_c
                                    .try_state::<AppState>()
                                    .and_then(|st| st.latest_update.lock().ok().and_then(|g| g.clone()))
                                    .filter(|info| info.update_available && info.download_url.is_some());
                                if let Some(info) = cached_ready {
                                    let _ = install_update_with_lock(&app_c, &info).await;
                                    return;
                                }
                                run_update_cycle(app_c, None, true).await;
                            });
                        }
                        "open_github" => {
                            let _ = app.opener().open_url(updater::REPO_URL, None::<&str>);
                        }
                        "quit" => exit_app_cleanly(app),
                        _ => {}
                    })
                    .build(app);
            }

            app.manage(AppState {
                jobs: Arc::new(RwLock::new(HashMap::new())),
                app_data_dir: data_dir,
                http,
                settings: Mutex::new(loaded_settings),
                latest_update: Mutex::new(None),
                tray_startup_item: Mutex::new(startup_menu_handle),
                tray_auto_update_item: Mutex::new(auto_update_menu_handle),
                tray_check_update_item: Mutex::new(check_update_menu_handle),
            });

            // Background yt-dlp updater
            tauri::async_runtime::spawn(async {
                loop {
                    sidecar::auto_update_ytdlp_background().await;
                    tokio::time::sleep(std::time::Duration::from_secs(3600)).await;
                }
            });

            // Background Savewave desktop auto-updater: 10s after start, then every 6h
            {
                let app_u = app.handle().clone();
                tauri::async_runtime::spawn(async move {
                    tokio::time::sleep(std::time::Duration::from_secs(10)).await;
                    loop {
                        let enabled = app_u
                            .try_state::<AppState>()
                            .and_then(|st| st.settings.lock().ok().map(|s| s.auto_update))
                            .unwrap_or(true);
                        if enabled {
                            run_update_cycle(app_u.clone(), Some(true), false).await;
                        }
                        tokio::time::sleep(std::time::Duration::from_secs(6 * 60 * 60)).await;
                    }
                });
            }

            let is_autostart = startup::has_autostart_arg(std::env::args());
            if !is_autostart {
                open_main_window(app.handle());
            }
            Ok(())
        })
        .on_window_event(|window, event| {
            if window.label() == "main" {
                if let WindowEvent::CloseRequested { api, .. } = event {
                    let close_to_tray = window
                        .app_handle()
                        .try_state::<AppState>()
                        .and_then(|st| st.settings.lock().ok().map(|s| s.close_to_tray))
                        .unwrap_or(true);
                    if close_to_tray && !ALLOW_EXIT.load(Ordering::Relaxed) {
                        api.prevent_close();
                        let _ = window.hide();
                    }
                }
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
            commands::install_windows_update,
        ])
        .build(tauri::generate_context!())
        .expect("error while building Savewave desktop");

    app.run(|app_handle, event| {
        if let RunEvent::ExitRequested { api, code, .. } = event {
            if code.is_none() && !ALLOW_EXIT.load(Ordering::Relaxed) {
                let keep_tray = app_handle
                    .try_state::<AppState>()
                    .and_then(|st| st.settings.lock().ok().map(|s| s.close_to_tray))
                    .unwrap_or(true);
                if keep_tray {
                    api.prevent_exit();
                }
            }
        }
    });
}
