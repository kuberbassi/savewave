//! Windows startup (HKCU Run registry) helpers for silent tray autostart.

use std::path::Path;

pub const AUTOSTART_ARG: &str = "--autostart";
#[cfg(windows)]
const RUN_SUBKEY: &str = r"Software\Microsoft\Windows\CurrentVersion\Run";
#[cfg(windows)]
const VALUE_NAME: &str = "Savewave";

/// Builds the quoted Windows Run command string for silent tray startup.
pub fn build_run_command(exe_path: &Path) -> String {
    format!("\"{}\" {AUTOSTART_ARG}", exe_path.display())
}

/// Returns true if process argv includes `--autostart`.
pub fn has_autostart_arg<I, S>(args: I) -> bool
where
    I: IntoIterator<Item = S>,
    S: AsRef<str>,
{
    args.into_iter().any(|arg| arg.as_ref() == AUTOSTART_ARG)
}

#[cfg(windows)]
mod imp {
    use super::{build_run_command, RUN_SUBKEY, VALUE_NAME};
    use winreg::enums::{HKEY_CURRENT_USER, KEY_READ, KEY_SET_VALUE};
    use winreg::RegKey;

    pub fn set_enabled(enable: bool) -> Result<(), String> {
        let hkcu = RegKey::predef(HKEY_CURRENT_USER);
        if enable {
            let exe = std::env::current_exe()
                .map_err(|e| format!("Failed to locate app executable: {e}"))?;
            let command = build_run_command(&exe);
            let (key, _) = hkcu
                .create_subkey(RUN_SUBKEY)
                .map_err(|e| format!("Failed to open Windows startup key: {e}"))?;
            key.set_value(VALUE_NAME, &command)
                .map_err(|e| format!("Failed to write Windows startup entry: {e}"))?;
            Ok(())
        } else {
            let key = match hkcu.open_subkey_with_flags(RUN_SUBKEY, KEY_SET_VALUE) {
                Ok(k) => k,
                Err(e) if e.kind() == std::io::ErrorKind::NotFound => return Ok(()),
                Err(e) => return Err(format!("Failed to open Windows startup key: {e}")),
            };
            match key.delete_value(VALUE_NAME) {
                Ok(()) => Ok(()),
                Err(e) if e.kind() == std::io::ErrorKind::NotFound => Ok(()),
                Err(e) => Err(format!("Failed to remove Windows startup entry: {e}")),
            }
        }
    }

    #[allow(dead_code)]
    pub fn is_enabled() -> bool {
        let hkcu = RegKey::predef(HKEY_CURRENT_USER);
        let Ok(key) = hkcu.open_subkey_with_flags(RUN_SUBKEY, KEY_READ) else {
            return false;
        };
        key.get_value::<String, _>(VALUE_NAME)
            .map(|v| !v.trim().is_empty())
            .unwrap_or(false)
    }
}

#[cfg(not(windows))]
mod imp {
    pub fn set_enabled(_enable: bool) -> Result<(), String> {
        Ok(())
    }

    #[allow(dead_code)]
    pub fn is_enabled() -> bool {
        false
    }
}

pub use imp::set_enabled;

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;

    #[test]
    fn formats_quoted_autostart_command() {
        let cmd = build_run_command(&PathBuf::from(
            r"C:\Users\me\AppData\Local\Savewave\savewave-desktop.exe",
        ));
        assert_eq!(
            cmd,
            "\"C:\\Users\\me\\AppData\\Local\\Savewave\\savewave-desktop.exe\" --autostart"
        );
    }

    #[test]
    fn detects_autostart_flag_exact_match() {
        assert!(has_autostart_arg(["savewave-desktop.exe", "--autostart"]));
        assert!(!has_autostart_arg(["savewave-desktop.exe"]));
        assert!(!has_autostart_arg(["savewave-desktop.exe", "--autostart-foo"]));
    }
}
