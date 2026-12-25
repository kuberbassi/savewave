use serde::{Deserialize, Serialize};
use std::fs;
use std::path::{Path, PathBuf};

fn default_true() -> bool {
    true
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AppSettings {
    #[serde(default = "default_true")]
    pub auto_update: bool,
    #[serde(default = "default_true")]
    pub launch_at_startup: bool,
    #[serde(default = "default_true")]
    pub close_to_tray: bool,
    #[serde(default)]
    pub startup_initialized: bool,
}

impl Default for AppSettings {
    fn default() -> Self {
        Self {
            auto_update: true,
            launch_at_startup: true,
            close_to_tray: true,
            startup_initialized: false,
        }
    }
}

fn settings_path(app_data_dir: &Path) -> PathBuf {
    app_data_dir.join("settings.json")
}

pub fn load_settings(app_data_dir: &Path) -> AppSettings {
    let path = settings_path(app_data_dir);
    let Ok(raw) = fs::read_to_string(path) else {
        return AppSettings::default();
    };
    serde_json::from_str::<AppSettings>(&raw).unwrap_or_default()
}

pub fn save_settings(app_data_dir: &Path, settings: &AppSettings) -> Result<(), String> {
    fs::create_dir_all(app_data_dir).map_err(|e| format!("Failed to create app data dir: {e}"))?;
    let json = serde_json::to_string_pretty(settings)
        .map_err(|e| format!("Failed to serialize settings: {e}"))?;
    let dest = settings_path(app_data_dir);
    let tmp = app_data_dir.join("settings.json.tmp");
    fs::write(&tmp, json).map_err(|e| format!("Failed to write settings: {e}"))?;
    if dest.exists() {
        let _ = fs::remove_file(&dest);
    }
    fs::rename(&tmp, &dest).map_err(|e| format!("Failed to finalize settings: {e}"))?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn defaults_enable_auto_update_and_autostart() {
        let s = AppSettings::default();
        assert!(s.auto_update);
        assert!(s.launch_at_startup);
        assert!(s.close_to_tray);
        assert!(!s.startup_initialized);
    }

    #[test]
    fn deserializing_partial_json_preserves_defaults() {
        let s: AppSettings = serde_json::from_str(r#"{"launchAtStartup":false}"#).unwrap();
        assert!(s.auto_update);
        assert!(!s.launch_at_startup);
        assert!(s.close_to_tray);
        assert!(!s.startup_initialized);
    }
}
