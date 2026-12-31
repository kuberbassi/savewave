use serde::{Deserialize, Serialize};
use std::fs;
use std::path::{Path, PathBuf};

fn default_true() -> bool {
    true
}

fn default_mode() -> String {
    "video".to_string()
}

fn default_concurrent_fragments() -> u8 {
    4
}

fn default_max_history_items() -> u16 {
    100
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AppSettings {
    #[serde(default = "default_true")]
    pub auto_update: bool,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    pub download_dir: Option<String>,
    #[serde(default = "default_mode")]
    pub default_mode: String,
    #[serde(default = "default_concurrent_fragments")]
    pub concurrent_fragments: u8,
    #[serde(default = "default_max_history_items")]
    pub max_history_items: u16,
    #[serde(default)]
    pub onboarding_completed: bool,
}

impl Default for AppSettings {
    fn default() -> Self {
        Self {
            auto_update: true,
            download_dir: None,
            default_mode: default_mode(),
            concurrent_fragments: default_concurrent_fragments(),
            max_history_items: default_max_history_items(),
            onboarding_completed: false,
        }
    }
}

impl AppSettings {
    pub fn sanitized(mut self) -> Self {
        self.default_mode = match self.default_mode.trim().to_ascii_lowercase().as_str() {
            "audio" => "audio".to_string(),
            _ => "video".to_string(),
        };
        self.concurrent_fragments = self.concurrent_fragments.clamp(1, 16);
        self.max_history_items = self.max_history_items.clamp(20, 500);
        self.download_dir = self
            .download_dir
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty());
        self
    }

    pub fn effective_download_dir(&self) -> PathBuf {
        if let Some(ref custom) = self.download_dir {
            let p = PathBuf::from(custom);
            if p.is_absolute() && (p.exists() || std::fs::create_dir_all(&p).is_ok()) {
                return p;
            }
        }
        dirs::download_dir().unwrap_or_else(std::env::temp_dir)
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
    serde_json::from_str::<AppSettings>(&raw)
        .map(AppSettings::sanitized)
        .unwrap_or_default()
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
    fn defaults_enable_auto_update() {
        let s = AppSettings::default();
        assert!(s.auto_update);
        assert_eq!(s.default_mode, "video");
        assert_eq!(s.concurrent_fragments, 4);
        assert_eq!(s.max_history_items, 100);
        assert!(!s.onboarding_completed);
    }

    #[test]
    fn sanitized_clamps_invalid_values() {
        let s = AppSettings {
            auto_update: true,
            download_dir: Some("   ".to_string()),
            default_mode: "invalid".to_string(),
            concurrent_fragments: 99,
            max_history_items: 5,
            onboarding_completed: true,
        }
        .sanitized();
        assert!(s.download_dir.is_none());
        assert_eq!(s.default_mode, "video");
        assert_eq!(s.concurrent_fragments, 16);
        assert_eq!(s.max_history_items, 20);
        assert!(s.onboarding_completed);
    }

    #[test]
    fn deserializing_legacy_json_ignores_removed_fields() {
        let s: AppSettings = serde_json::from_str(
            r#"{"autoUpdate":false,"launchAtStartup":true,"closeToTray":true,"startupInitialized":true}"#,
        )
        .unwrap();
        assert!(!s.auto_update);

        let partial: AppSettings = serde_json::from_str(r#"{"launchAtStartup":false}"#).unwrap();
        assert!(partial.auto_update);
    }
}
