use serde::Serialize;
use serde_json::{json, Value};
use std::path::{Path, PathBuf};
use std::process::Stdio;
use std::time::Duration;
use tokio::process::Child;
use tokio::sync::Mutex;

#[cfg(target_os = "windows")]
const CREATE_NO_WINDOW: u32 = 0x08000000;

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Aria2Status {
    pub available: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub version: Option<String>,
    pub running: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub binary_path: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub message: Option<String>,
}

#[derive(Debug, Clone, PartialEq)]
pub struct Aria2TaskStatus {
    pub gid: String,
    pub status: String, // active | waiting | paused | error | complete | removed
    pub completed_bytes: u64,
    pub total_bytes: u64,
    pub download_speed_bps: u64,
    pub percent: Option<f64>,
    pub eta_seconds: Option<u64>,
    pub filename: Option<String>,
    pub error_message: Option<String>,
}

struct RunningDaemon {
    child: Child,
    port: u16,
    secret: String,
}

pub struct Aria2Manager {
    daemon: Mutex<Option<RunningDaemon>>,
    http: reqwest::Client,
    session_file: PathBuf,
    downloads_dir: PathBuf,
}

impl Aria2Manager {
    pub fn new(app_data_dir: PathBuf, downloads_dir: PathBuf, http: reqwest::Client) -> Self {
        Self {
            daemon: Mutex::new(None),
            http,
            session_file: app_data_dir.join("aria2.session"),
            downloads_dir,
        }
    }

    pub async fn is_running(&self) -> bool {
        self.daemon
            .lock()
            .await
            .as_mut()
            .map(|d| d.child.try_wait().ok().flatten().is_none())
            .unwrap_or(false)
    }

    pub async fn status(&self) -> Aria2Status {
        let Some(bin) = resolve_aria2_binary() else {
            return Aria2Status {
                available: false,
                version: None,
                running: false,
                binary_path: None,
                message: Some(
                    "Install aria2 (e.g. winget install aria2.aria2) or place aria2c.exe in %LOCALAPPDATA%\\Savewave\\bin\\ to enable magnet and torrent downloads."
                        .to_string(),
                ),
            };
        };

        let running = self.is_running().await;
        let version = probe_aria2_version_cached(&bin).await;
        Aria2Status {
            available: version.is_some() || bin.exists(),
            version,
            running,
            binary_path: Some(bin.to_string_lossy().into_owned()),
            message: None,
        }
    }

    async fn ensure_running(&self) -> Result<(u16, String), String> {
        let mut guard = self.daemon.lock().await;
        if let Some(d) = guard.as_mut() {
            if d.child.try_wait().ok().flatten().is_none() {
                return Ok((d.port, d.secret.clone()));
            }
            *guard = None;
        }

        let bin = resolve_aria2_binary().ok_or_else(|| {
            "aria2c is not installed. Run `winget install aria2.aria2` or place aria2c.exe in %LOCALAPPDATA%\\Savewave\\bin\\."
                .to_string()
        })?;

        let port = pick_free_loopback_port()?;
        let secret = uuid::Uuid::new_v4().to_string();
        if let Some(parent) = self.session_file.parent() {
            let _ = tokio::fs::create_dir_all(parent).await;
        }
        let _ = tokio::fs::create_dir_all(&self.downloads_dir).await;

        let mut cmd = tokio::process::Command::new(&bin);
        #[cfg(target_os = "windows")]
        cmd.creation_flags(CREATE_NO_WINDOW);

        cmd.arg("--enable-rpc=true")
            .arg("--rpc-listen-all=false")
            .arg(format!("--rpc-listen-port={port}"))
            .arg(format!("--rpc-secret={secret}"))
            .arg("--continue=true")
            .arg("--file-allocation=none")
            .arg("--max-connection-per-server=16")
            .arg("--split=16")
            .arg("--min-split-size=1M")
            .arg("--auto-file-renaming=true")
            .arg("--save-session-interval=30")
            .arg(format!("--dir={}", self.downloads_dir.to_string_lossy()))
            .arg(format!("--save-session={}", self.session_file.to_string_lossy()))
            .arg(format!("--stop-with-process={}", std::process::id()))
            .arg("--quiet=true")
            .arg("--summary-interval=0")
            .stdin(Stdio::null())
            .stdout(Stdio::null())
            .stderr(Stdio::null())
            .kill_on_drop(true);

        if self.session_file.exists() {
            cmd.arg(format!("--input-file={}", self.session_file.to_string_lossy()));
        }

        let child = cmd
            .spawn()
            .map_err(|e| format!("Failed to start aria2c sidecar: {e}"))?;

        // Wait briefly for loopback RPC to bind before returning.
        let mut ready = false;
        for _ in 0..20 {
            tokio::time::sleep(Duration::from_millis(100)).await;
            if rpc_call_raw(&self.http, port, &secret, "aria2.getVersion", json!([]))
                .await
                .is_ok()
            {
                ready = true;
                break;
            }
        }
        if !ready {
            let mut child = child;
            let _ = child.kill().await;
            return Err("aria2c RPC sidecar did not become ready in time.".to_string());
        }

        *guard = Some(RunningDaemon {
            child,
            port,
            secret: secret.clone(),
        });
        Ok((port, secret))
    }

    async fn call(&self, method: &str, params: Value) -> Result<Value, String> {
        let (port, secret) = self.ensure_running().await?;
        rpc_call_raw(&self.http, port, &secret, method, params).await
    }

    pub async fn add_uri(&self, uri: &str, out_dir: Option<&Path>) -> Result<String, String> {
        let mut opts = json!({});
        if let Some(dir) = out_dir {
            opts["dir"] = Value::String(dir.to_string_lossy().into_owned());
        }
        let result = self
            .call("aria2.addUri", json!([[uri], opts]))
            .await?;
        result
            .as_str()
            .map(str::to_string)
            .ok_or_else(|| "aria2c returned an invalid GID.".to_string())
    }

    pub async fn tell_status(&self, gid: &str) -> Result<Aria2TaskStatus, String> {
        let fields = json!([
            "gid",
            "status",
            "completedLength",
            "totalLength",
            "downloadSpeed",
            "files",
            "errorMessage"
        ]);
        let result = self
            .call("aria2.tellStatus", json!([gid, fields]))
            .await?;
        parse_aria2_status(&result)
            .ok_or_else(|| "Could not parse aria2c status response.".to_string())
    }

    pub async fn pause(&self, gid: &str) -> Result<(), String> {
        let _ = self.call("aria2.pause", json!([gid])).await?;
        Ok(())
    }

    pub async fn unpause(&self, gid: &str) -> Result<(), String> {
        let _ = self.call("aria2.unpause", json!([gid])).await?;
        Ok(())
    }

    pub async fn remove(&self, gid: &str) -> Result<(), String> {
        let _ = self.call("aria2.forceRemove", json!([gid])).await?;
        Ok(())
    }

    pub async fn shutdown(&self) {
        let taken = self.daemon.lock().await.take();
        if let Some(mut d) = taken {
            let _ = tokio::time::timeout(
                Duration::from_secs(2),
                rpc_call_raw(&self.http, d.port, &d.secret, "aria2.shutdown", json!([])),
            )
            .await;
            let _ = d.child.kill().await;
        }
    }
}

async fn rpc_call_raw(
    http: &reqwest::Client,
    port: u16,
    secret: &str,
    method: &str,
    mut params: Value,
) -> Result<Value, String> {
    let token = Value::String(format!("token:{secret}"));
    if let Some(arr) = params.as_array_mut() {
        arr.insert(0, token);
    } else {
        params = json!([token]);
    }
    let body = json!({
        "jsonrpc": "2.0",
        "id": "savewave",
        "method": method,
        "params": params,
    });
    let resp = http
        .post(format!("http://127.0.0.1:{port}/jsonrpc"))
        .timeout(Duration::from_secs(8))
        .json(&body)
        .send()
        .await
        .map_err(|e| format!("aria2c RPC request failed: {e}"))?;

    let payload: Value = resp
        .json()
        .await
        .map_err(|e| format!("Invalid aria2c RPC response: {e}"))?;

    if let Some(err) = payload.get("error") {
        let msg = err
            .get("message")
            .and_then(|v| v.as_str())
            .unwrap_or("aria2c RPC error");
        return Err(msg.to_string());
    }
    payload
        .get("result")
        .cloned()
        .ok_or_else(|| "aria2c RPC response missing result.".to_string())
}

fn pick_free_loopback_port() -> Result<u16, String> {
    let listener = std::net::TcpListener::bind("127.0.0.1:0")
        .map_err(|e| format!("Could not reserve loopback port for aria2c: {e}"))?;
    listener
        .local_addr()
        .map(|a| a.port())
        .map_err(|e| format!("Could not inspect loopback port: {e}"))
}

pub fn managed_aria2_path() -> PathBuf {
    dirs::data_local_dir()
        .unwrap_or_else(std::env::temp_dir)
        .join("Savewave")
        .join("bin")
        .join(if cfg!(target_os = "windows") {
            "aria2c.exe"
        } else {
            "aria2c"
        })
}

pub fn resolve_aria2_binary() -> Option<PathBuf> {
    let ext = if cfg!(target_os = "windows") { ".exe" } else { "" };
    let target_triple = if cfg!(all(target_os = "windows", target_arch = "x86_64")) {
        "x86_64-pc-windows-msvc"
    } else if cfg!(all(target_os = "windows", target_arch = "aarch64")) {
        "aarch64-pc-windows-msvc"
    } else {
        "x86_64-unknown-linux-gnu"
    };
    let exe_dir = std::env::current_exe()
        .ok()
        .and_then(|p| p.parent().map(|d| d.to_path_buf()))
        .unwrap_or_else(|| PathBuf::from("."));

    let candidates = [
        managed_aria2_path(),
        exe_dir.join(format!("aria2c{ext}")),
        exe_dir.join("binaries").join(format!("aria2c-{target_triple}{ext}")),
        exe_dir.join(format!("aria2c-{target_triple}{ext}")),
        PathBuf::from("src-tauri")
            .join("binaries")
            .join(format!("aria2c-{target_triple}{ext}")),
        PathBuf::from("assets")
            .join("binaries")
            .join(format!("aria2c-{target_triple}{ext}")),
    ];

    for cand in candidates {
        if cand.exists() {
            return Some(cand);
        }
    }

    if let Some(paths) = std::env::var_os("PATH") {
        for dir in std::env::split_paths(&paths) {
            let candidate = dir.join(format!("aria2c{ext}"));
            if candidate.exists() {
                return Some(candidate);
            }
        }
    }
    None
}

pub async fn probe_aria2_version_cached(bin: &Path) -> Option<String> {
    static CACHE: std::sync::Mutex<Option<(PathBuf, u64, String)>> = std::sync::Mutex::new(None);
    let len = std::fs::metadata(bin).ok().map(|m| m.len()).unwrap_or(0);
    if let Ok(guard) = CACHE.lock() {
        if let Some((cached_path, cached_len, cached_ver)) = guard.as_ref() {
            if cached_path == bin && *cached_len == len {
                return Some(cached_ver.clone());
            }
        }
    }
    let version = probe_aria2_version(bin).await?;
    if let Ok(mut guard) = CACHE.lock() {
        *guard = Some((bin.to_path_buf(), len, version.clone()));
    }
    Some(version)
}

async fn probe_aria2_version(bin: &Path) -> Option<String> {
    let mut cmd = tokio::process::Command::new(bin);
    #[cfg(target_os = "windows")]
    cmd.creation_flags(CREATE_NO_WINDOW);
    let out = tokio::time::timeout(
        Duration::from_secs(4),
        cmd.arg("--version").kill_on_drop(true).output(),
    )
    .await
    .ok()?
    .ok()?;
    if !out.status.success() {
        return None;
    }
    let first_line = String::from_utf8_lossy(&out.stdout)
        .lines()
        .next()?
        .trim()
        .to_string();
    first_line
        .strip_prefix("aria2 version ")
        .map(str::to_string)
        .or(Some(first_line))
}

pub fn parse_aria2_status(value: &Value) -> Option<Aria2TaskStatus> {
    let gid = value.get("gid")?.as_str()?.to_string();
    let status = value.get("status")?.as_str()?.to_string();
    let completed_bytes = parse_u64_field(value, "completedLength").unwrap_or(0);
    let total_bytes = parse_u64_field(value, "totalLength").unwrap_or(0);
    let download_speed_bps = parse_u64_field(value, "downloadSpeed").unwrap_or(0);
    let percent = if total_bytes > 0 {
        Some(((completed_bytes as f64 / total_bytes as f64) * 100.0).clamp(0.0, 100.0))
    } else {
        None
    };
    let eta_seconds = if download_speed_bps > 0 && total_bytes > completed_bytes {
        Some((total_bytes - completed_bytes) / download_speed_bps)
    } else {
        None
    };
    let filename = value
        .get("files")
        .and_then(|v| v.as_array())
        .and_then(|arr| arr.first())
        .and_then(|f| f.get("path"))
        .and_then(|p| p.as_str())
        .and_then(|p| {
            let trimmed = p.trim();
            if trimmed.is_empty() {
                None
            } else {
                Path::new(trimmed)
                    .file_name()
                    .and_then(|n| n.to_str())
                    .map(str::to_string)
            }
        });
    let error_message = value
        .get("errorMessage")
        .and_then(|v| v.as_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string);

    Some(Aria2TaskStatus {
        gid,
        status,
        completed_bytes,
        total_bytes,
        download_speed_bps,
        percent,
        eta_seconds,
        filename,
        error_message,
    })
}

fn parse_u64_field(value: &Value, key: &str) -> Option<u64> {
    let field = value.get(key)?;
    if let Some(n) = field.as_u64() {
        return Some(n);
    }
    field.as_str()?.trim().parse::<u64>().ok()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_aria2_tell_status_payload() {
        let payload = json!({
            "gid": "2089b05ecca3d829",
            "status": "active",
            "completedLength": "5242880",
            "totalLength": "10485760",
            "downloadSpeed": "1048576",
            "files": [{ "path": "C:/Users/me/Downloads/ubuntu-24.04.iso" }],
            "errorMessage": ""
        });
        let parsed = parse_aria2_status(&payload).unwrap();
        assert_eq!(parsed.gid, "2089b05ecca3d829");
        assert_eq!(parsed.status, "active");
        assert_eq!(parsed.completed_bytes, 5_242_880);
        assert_eq!(parsed.total_bytes, 10_485_760);
        assert_eq!(parsed.percent, Some(50.0));
        assert_eq!(parsed.eta_seconds, Some(5));
        assert_eq!(parsed.filename.as_deref(), Some("ubuntu-24.04.iso"));
        assert_eq!(parsed.error_message, None);
    }

    #[test]
    fn handles_zero_length_aria2_metadata_phase() {
        let payload = json!({
            "gid": "abc",
            "status": "active",
            "completedLength": "0",
            "totalLength": "0",
            "downloadSpeed": "0",
            "files": [{ "path": "" }]
        });
        let parsed = parse_aria2_status(&payload).unwrap();
        assert_eq!(parsed.percent, None);
        assert_eq!(parsed.eta_seconds, None);
        assert_eq!(parsed.filename, None);
    }
}
