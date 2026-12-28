use savewave_core::updater::{parse_checksum_for_asset, verify_embedded_manifest_signature};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::fs::{self, File};
use std::io::Write;
use std::path::{Path, PathBuf};
use std::process::Command;
use std::time::{Duration, Instant};
use tauri::{AppHandle, Emitter};

pub const REPO_URL: &str = "https://github.com/kuberbassi/savewave";
const LATEST_RELEASE_API: &str = "https://api.github.com/repos/kuberbassi/savewave/releases/latest";
const MAX_MANIFEST_BYTES: usize = 1024 * 1024;
const MAX_SIGNATURE_BYTES: usize = 4096;

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateInfo {
    pub current_version: String,
    pub latest_version: String,
    pub update_available: bool,
    pub release_url: String,
    pub download_url: Option<String>,
    pub asset_name: Option<String>,
    pub asset_size: u64,
    pub sha256_digest: Option<String>,
    #[serde(default)]
    pub checksums_url: Option<String>,
    #[serde(default)]
    pub checksums_sig_url: Option<String>,
    pub notes: String,
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateProgress {
    pub stage: String,
    pub downloaded_bytes: u64,
    pub total_bytes: u64,
    pub percent: u8,
}

fn parse_semver_tuple(raw: &str) -> Option<(u64, u64, u64)> {
    let cleaned = raw.trim().trim_start_matches(['v', 'V']);
    let core = cleaned.split(['-', '+']).next()?;
    let mut parts = core.split('.');
    let major = parts.next()?.parse::<u64>().ok()?;
    let minor = parts.next().unwrap_or("0").parse::<u64>().ok()?;
    let patch = parts.next().unwrap_or("0").parse::<u64>().ok()?;
    Some((major, minor, patch))
}

pub fn is_newer_version(current: &str, latest: &str) -> bool {
    match (parse_semver_tuple(current), parse_semver_tuple(latest)) {
        (Some(cur), Some(lat)) => lat > cur,
        _ => false,
    }
}

fn select_installer_asset(
    assets: &[serde_json::Value],
) -> Option<(String, String, u64, Option<String>)> {
    let pick = |predicate: &dyn Fn(&str) -> bool| -> Option<(String, String, u64, Option<String>)> {
        for asset in assets {
            let name = asset.get("name").and_then(|v| v.as_str()).unwrap_or("");
            let lower = name.to_lowercase();
            if predicate(&lower) {
                let url = asset
                    .get("browser_download_url")
                    .and_then(|v| v.as_str())?
                    .to_string();
                let size = asset.get("size").and_then(|v| v.as_u64()).unwrap_or(0);
                let digest = asset
                    .get("digest")
                    .and_then(|v| v.as_str())
                    .and_then(|d| d.strip_prefix("sha256:"))
                    .map(|s| s.to_lowercase());
                return Some((name.to_string(), url, size, digest));
            }
        }
        None
    };

    // Standard name: Savewave-<version>-windows-x64-setup.exe; fall back to legacy names.
    pick(&|n| n.ends_with("-windows-x64-setup.exe"))
        .or_else(|| pick(&|n| n.ends_with("-setup.exe")))
        .or_else(|| pick(&|n| n.ends_with(".exe")))
        .or_else(|| pick(&|n| n.ends_with(".msi")))
}

async fn fetch_verified_manifest_hash(
    client: &reqwest::Client,
    checksums_url: &str,
    sig_url: &str,
    asset_name: &str,
) -> Result<String, String> {
    if !is_allowed_release_download_url(checksums_url)
        || !is_allowed_release_download_url(sig_url)
    {
        return Err("Checksums URL points outside the official Savewave repository".into());
    }

    let sums_res = client
        .get(checksums_url)
        .timeout(Duration::from_secs(20))
        .send()
        .await
        .map_err(|e| format!("Failed to fetch release checksums: {e}"))?;
    if !is_allowed_release_download_url(sums_res.url().as_str()) {
        return Err("Checksums download redirected to an untrusted host".into());
    }
    if !sums_res.status().is_success() {
        return Err(format!("Checksums fetch returned HTTP {}", sums_res.status()));
    }
    let manifest_bytes = sums_res
        .bytes()
        .await
        .map_err(|e| format!("Failed to read release checksums: {e}"))?;
    if manifest_bytes.len() > MAX_MANIFEST_BYTES {
        return Err("Checksums manifest exceeded size limit".into());
    }

    let sig_res = client
        .get(sig_url)
        .timeout(Duration::from_secs(20))
        .send()
        .await
        .map_err(|e| format!("Failed to fetch checksum signature: {e}"))?;
    if !is_allowed_release_download_url(sig_res.url().as_str()) {
        return Err("Signature download redirected to an untrusted host".into());
    }
    if !sig_res.status().is_success() {
        return Err(format!("Signature fetch returned HTTP {}", sig_res.status()));
    }
    let sig_bytes = sig_res
        .bytes()
        .await
        .map_err(|e| format!("Failed to read checksum signature: {e}"))?;
    if sig_bytes.len() > MAX_SIGNATURE_BYTES {
        return Err("Checksum signature exceeded size limit".into());
    }
    let sig_text = std::str::from_utf8(&sig_bytes)
        .map_err(|_| "Checksum signature is not valid UTF-8".to_string())?;

    // Verify Ed25519 signature FIRST before trusting any hash from the manifest.
    verify_embedded_manifest_signature(&manifest_bytes, sig_text)?;

    let manifest_text = std::str::from_utf8(&manifest_bytes)
        .map_err(|_| "Release checksums manifest is not valid UTF-8".to_string())?;
    parse_checksum_for_asset(manifest_text, asset_name)
        .ok_or_else(|| format!("Signed manifest does not contain a checksum for {asset_name}"))
}

pub async fn check_for_update(
    http: &reqwest::Client,
    current_version: &str,
) -> Result<UpdateInfo, String> {
    let res = http
        .get(LATEST_RELEASE_API)
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", format!("Savewave/{current_version}"))
        .timeout(Duration::from_secs(20))
        .send()
        .await
        .map_err(|e| format!("Update check failed: {e}"))?;

    if res.status() == reqwest::StatusCode::NOT_FOUND {
        return Err("No public release found on GitHub yet".into());
    }
    if res.status() == reqwest::StatusCode::FORBIDDEN
        || res.status() == reqwest::StatusCode::TOO_MANY_REQUESTS
    {
        return Err("GitHub API rate limit reached; try again shortly".into());
    }
    if !res.status().is_success() {
        return Err(format!("GitHub returned HTTP {}", res.status()));
    }

    let body: serde_json::Value = res
        .json()
        .await
        .map_err(|e| format!("Invalid GitHub release payload: {e}"))?;

    let raw_tag = body
        .get("tag_name")
        .and_then(|v| v.as_str())
        .unwrap_or(current_version);
    let latest_version = raw_tag.trim().trim_start_matches(['v', 'V']).to_string();
    let release_url = body
        .get("html_url")
        .and_then(|v| v.as_str())
        .map(|s| s.to_string())
        .unwrap_or_else(|| format!("{REPO_URL}/releases/latest"));
    let notes = body
        .get("body")
        .and_then(|v| v.as_str())
        .unwrap_or("")
        .to_string();

    let assets = body
        .get("assets")
        .and_then(|v| v.as_array())
        .map(Vec::as_slice)
        .unwrap_or(&[]);

    let chosen = select_installer_asset(assets);
    let (asset_name, download_url, asset_size, sha256_digest) = match chosen {
        Some((name, url, sz, dig)) => (Some(name), Some(url), sz, dig),
        None => (None, None, 0, None),
    };

    let find_asset_url = |target_name: &str| -> Option<String> {
        assets.iter().find_map(|asset| {
            let name = asset.get("name").and_then(|v| v.as_str())?;
            if name.eq_ignore_ascii_case(target_name) {
                let url = asset.get("browser_download_url").and_then(|v| v.as_str())?;
                is_allowed_release_download_url(url).then(|| url.to_string())
            } else {
                None
            }
        })
    };

    Ok(UpdateInfo {
        current_version: current_version.to_string(),
        latest_version: latest_version.clone(),
        update_available: is_newer_version(current_version, &latest_version),
        release_url,
        download_url,
        asset_name,
        asset_size,
        sha256_digest,
        checksums_url: find_asset_url("checksums-sha256.txt"),
        checksums_sig_url: find_asset_url("checksums-sha256.txt.sig"),
        notes,
    })
}

pub fn is_allowed_release_download_url(url: &str) -> bool {
    let trimmed = url.trim();
    trimmed.starts_with("https://github.com/kuberbassi/savewave/releases/download/")
        || trimmed.starts_with("https://objects.githubusercontent.com/")
        || trimmed.starts_with("https://release-assets.githubusercontent.com/")
}

pub async fn download_installer(
    app: &AppHandle,
    app_data_dir: &Path,
    info: &UpdateInfo,
    current_version: &str,
) -> Result<PathBuf, String> {
    let url = info
        .download_url
        .as_deref()
        .filter(|u| is_allowed_release_download_url(u))
        .ok_or_else(|| {
            "Release download URL is missing or points outside the official Savewave GitHub repository"
                .to_string()
        })?;

    let asset_name = info
        .asset_name
        .as_deref()
        .unwrap_or("Savewave-update-setup.exe");
    let safe_name: String = asset_name
        .chars()
        .map(|c| {
            if c.is_ascii_alphanumeric() || matches!(c, '.' | '-' | '_') {
                c
            } else {
                '_'
            }
        })
        .collect();

    let updates_dir = app_data_dir.join("updates");
    fs::create_dir_all(&updates_dir).map_err(|e| e.to_string())?;
    let dest = updates_dir.join(&safe_name);
    let part = updates_dir.join(format!("{safe_name}.part"));

    let client = reqwest::Client::builder()
        .user_agent(format!("Savewave/{current_version}"))
        .connect_timeout(Duration::from_secs(20))
        .timeout(Duration::from_secs(300))
        .build()
        .map_err(|e| e.to_string())?;

    let expected_sha256 = match (info.checksums_url.as_deref(), info.checksums_sig_url.as_deref()) {
        (Some(sums_url), Some(sig_url)) => {
            Some(fetch_verified_manifest_hash(&client, sums_url, sig_url, asset_name).await?)
        }
        _ => info.sha256_digest.clone(),
    };
    let expected_sha256 = expected_sha256.ok_or_else(|| {
        "Release is missing both a signed checksum manifest and SHA-256 digest; refusing unverified install".to_string()
    })?;

    let mut res = client
        .get(url)
        .send()
        .await
        .map_err(|e| format!("Installer download failed: {e}"))?;
    if !is_allowed_release_download_url(res.url().as_str()) {
        return Err("Installer download redirected to an untrusted host".into());
    }
    if !res.status().is_success() {
        return Err(format!("Installer download returned HTTP {}", res.status()));
    }

    let total_bytes = res.content_length().unwrap_or(info.asset_size);
    let mut out = File::create(&part).map_err(|e| e.to_string())?;
    let mut hasher = Sha256::new();
    let mut downloaded: u64 = 0;
    let mut first_two = [0u8; 2];
    let mut header_seen: usize = 0;
    let mut last_emit = Instant::now();

    let _ = app.emit(
        "update-progress",
        UpdateProgress {
            stage: "downloading".into(),
            downloaded_bytes: 0,
            total_bytes,
            percent: 0,
        },
    );

    while let Some(chunk) = res
        .chunk()
        .await
        .map_err(|e| format!("Installer download interrupted: {e}"))?
    {
        for &b in chunk.iter() {
            if header_seen < 2 {
                first_two[header_seen] = b;
                header_seen += 1;
            } else {
                break;
            }
        }
        out.write_all(&chunk).map_err(|e| e.to_string())?;
        hasher.update(&chunk);
        downloaded += chunk.len() as u64;

        if last_emit.elapsed() >= Duration::from_millis(100) {
            last_emit = Instant::now();
            let pct = if total_bytes > 0 {
                ((downloaded as f64 / total_bytes as f64) * 96.0).min(96.0) as u8
            } else {
                0
            };
            let _ = app.emit(
                "update-progress",
                UpdateProgress {
                    stage: "downloading".into(),
                    downloaded_bytes: downloaded,
                    total_bytes,
                    percent: pct,
                },
            );
        }
    }
    out.flush().map_err(|e| e.to_string())?;
    drop(out);

    let _ = app.emit(
        "update-progress",
        UpdateProgress {
            stage: "verifying".into(),
            downloaded_bytes: downloaded,
            total_bytes: total_bytes.max(downloaded),
            percent: 98,
        },
    );

    if downloaded == 0 || (safe_name.to_lowercase().ends_with(".exe") && &first_two != b"MZ") {
        let _ = fs::remove_file(&part);
        return Err("Downloaded file is not a valid Windows installer".into());
    }

    let actual = hex::encode(hasher.finalize());
    if !actual.eq_ignore_ascii_case(&expected_sha256) {
        let _ = fs::remove_file(&part);
        return Err("Installer SHA-256 verification failed".into());
    }

    if dest.exists() {
        let _ = fs::remove_file(&dest);
    }
    fs::rename(&part, &dest).map_err(|e| e.to_string())?;

    let _ = app.emit(
        "update-progress",
        UpdateProgress {
            stage: "launching".into(),
            downloaded_bytes: downloaded,
            total_bytes: downloaded,
            percent: 100,
        },
    );
    Ok(dest)
}

const INSTALLER_ARGS: [&str; 3] = ["/S", "/UPDATE", "/R"];

pub fn spawn_installer(installer_path: &Path) -> Result<(), String> {
    let lower = installer_path.to_string_lossy().to_lowercase();
    if lower.ends_with(".msi") {
        Command::new("msiexec")
            .args(["/i", &installer_path.to_string_lossy(), "/passive"])
            .spawn()
            .map_err(|e| format!("Failed to launch MSI installer: {e}"))?;
    } else {
        // Tauri's NSIS script: /S silent (per-user install, no UAC), /UPDATE preserves data, /R relaunches.
        Command::new(installer_path)
            .args(INSTALLER_ARGS)
            .spawn()
            .map_err(|e| format!("Failed to launch setup installer: {e}"))?;
    }
    Ok(())
}

pub fn cleanup_updates_dir(app_data_dir: &Path) {
    let dir = app_data_dir.join("updates");
    if dir.exists() {
        let _ = fs::remove_dir_all(dir);
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn semver_comparison_handles_multi_digit_and_tags() {
        assert!(is_newer_version("2.0.4", "v2.0.5"));
        assert!(is_newer_version("2.0.9", "v2.0.10"));
        assert!(is_newer_version("2.0.4", "v2.1.0-beta.1"));
        assert!(!is_newer_version("2.0.4", "v2.0.4"));
        assert!(!is_newer_version("2.1.0", "v2.0.9"));
        assert!(!is_newer_version("2.0.4", "invalid"));
    }

    #[test]
    fn installer_selection_prefers_standard_windows_x64_name() {
        let assets = vec![
            json!({
                "name": "Savewave-2.0.5-windows-x64.msi",
                "browser_download_url": "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave-2.0.5-windows-x64.msi",
                "size": 1
            }),
            json!({
                "name": "Savewave_2.0.5_x64-setup.exe",
                "browser_download_url": "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave_2.0.5_x64-setup.exe",
                "size": 2
            }),
            json!({
                "name": "Savewave-2.0.5-windows-x64-setup.exe",
                "browser_download_url": "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave-2.0.5-windows-x64-setup.exe",
                "size": 3,
                "digest": "sha256:ABCDEF123456"
            }),
        ];
        let picked = select_installer_asset(&assets).unwrap();
        assert_eq!(picked.0, "Savewave-2.0.5-windows-x64-setup.exe");
        assert_eq!(picked.2, 3);
        assert_eq!(picked.3.as_deref(), Some("abcdef123456"));
    }

    #[test]
    fn installer_selection_falls_back_to_legacy_and_msi() {
        let legacy = vec![json!({
            "name": "Savewave_2.0.5_x64-setup.exe",
            "browser_download_url": "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave_2.0.5_x64-setup.exe",
            "size": 2
        })];
        assert_eq!(
            select_installer_asset(&legacy).unwrap().0,
            "Savewave_2.0.5_x64-setup.exe"
        );

        let msi = vec![json!({
            "name": "Savewave-2.0.5-windows-x64.msi",
            "browser_download_url": "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave-2.0.5-windows-x64.msi",
            "size": 1
        })];
        assert_eq!(
            select_installer_asset(&msi).unwrap().0,
            "Savewave-2.0.5-windows-x64.msi"
        );
    }

    #[test]
    fn installer_runs_silently_and_relaunches() {
        assert_eq!(INSTALLER_ARGS, ["/S", "/UPDATE", "/R"]);
    }

    #[test]
    fn release_download_url_policy_rejects_untrusted_origins() {
        assert!(is_allowed_release_download_url(
            "https://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave-2.0.5-windows-x64-setup.exe"
        ));
        assert!(is_allowed_release_download_url(
            "https://objects.githubusercontent.com/github-production-release-asset/123"
        ));
        assert!(is_allowed_release_download_url(
            "https://release-assets.githubusercontent.com/github-production-release-asset/456"
        ));
        assert!(!is_allowed_release_download_url(
            "https://github.com/other/repo/releases/download/v2.0.5/Savewave.exe"
        ));
        assert!(!is_allowed_release_download_url(
            "https://evil.example.com/setup.exe"
        ));
        assert!(!is_allowed_release_download_url(
            "http://github.com/kuberbassi/savewave/releases/download/v2.0.5/Savewave.exe"
        ));
    }

    #[test]
    fn checksum_manifest_lookup_matches_asset_name() {
        let hash = "a".repeat(64);
        let manifest = format!(
            "{}  Savewave-2.0.5-android-universal.apk\n{} *Savewave-2.0.5-windows-x64-setup.exe\n",
            "b".repeat(64),
            hash
        );
        assert_eq!(
            parse_checksum_for_asset(&manifest, "Savewave-2.0.5-windows-x64-setup.exe"),
            Some(hash)
        );
        assert_eq!(
            parse_checksum_for_asset(&manifest, "Savewave-9.9.9-windows-x64-setup.exe"),
            None
        );
    }
}
