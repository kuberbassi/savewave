use crate::models::{PlatformType, ReleaseInfo};
use crate::APP_VERSION;
use base64::engine::general_purpose::STANDARD as BASE64_STANDARD;
use base64::Engine as _;
use ring::signature::{UnparsedPublicKey, ED25519};
use sha2::{Digest, Sha256};
use std::time::Duration;
use url::Url;

pub const UPDATE_SIGNING_PUBLIC_KEY_B64: &str = include_str!("../../../keys/update-signing.pub");
/// RFC 8410 DER SPKI prefix for a 32-byte raw Ed25519 public key.
pub const ED25519_SPKI_PREFIX: [u8; 12] = [
    0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
];

pub fn verify_ed25519_spki(message: &[u8], signature: &[u8], spki_der: &[u8]) -> bool {
    if spki_der.len() != 44 || spki_der[..12] != ED25519_SPKI_PREFIX || signature.len() != 64 {
        return false;
    }
    UnparsedPublicKey::new(&ED25519, &spki_der[12..])
        .verify(message, signature)
        .is_ok()
}

pub fn verify_ed25519_signature(
    manifest: &[u8],
    sig_b64: &str,
    spki_pub_b64: &str,
) -> Result<(), String> {
    let spki = BASE64_STANDARD
        .decode(spki_pub_b64.trim())
        .map_err(|_| "Embedded Ed25519 public key is invalid base64".to_string())?;
    if spki.len() != 44 || spki[..12] != ED25519_SPKI_PREFIX {
        return Err("Embedded Ed25519 public key has unexpected DER SPKI header".into());
    }
    let sig = BASE64_STANDARD
        .decode(sig_b64.trim())
        .map_err(|_| "Update manifest signature is invalid base64".to_string())?;
    if !verify_ed25519_spki(manifest, &sig, &spki) {
        return Err("Ed25519 signature verification failed for release checksums".into());
    }
    Ok(())
}

pub fn verify_embedded_manifest_signature(manifest: &[u8], sig_b64: &str) -> Result<(), String> {
    verify_ed25519_signature(manifest, sig_b64, UPDATE_SIGNING_PUBLIC_KEY_B64)
}

pub fn parse_checksum_for_asset(manifest: &str, asset_name: &str) -> Option<String> {
    for line in manifest.lines() {
        let mut parts = line.trim().split_whitespace();
        let hash = parts.next()?;
        let name = parts
            .next()?
            .trim_start_matches('*')
            .rsplit('/')
            .next()
            .unwrap_or_default();
        if name.eq_ignore_ascii_case(asset_name)
            && hash.len() == 64
            && hash.bytes().all(|b| b.is_ascii_hexdigit())
        {
            return Some(hash.to_ascii_lowercase());
        }
    }
    None
}

pub const RELEASE_MANIFEST_URL: &str =
    "https://raw.githubusercontent.com/kuberbassi/savewave/main/public/client-version.json";

const TRUSTED_HOSTS: &[&str] = &[
    "github.com",
    "savewave.kuberbassi.com",
    "kuberbassi.com",
    "www.kuberbassi.com",
];

pub fn is_trusted_external_url(raw: &str) -> bool {
    let trimmed = raw.trim();
    if trimmed.eq_ignore_ascii_case("mailto:me@kuberbassi.com") {
        return true;
    }
    let Ok(url) = Url::parse(trimmed) else {
        return false;
    };
    if url.scheme() != "https" || !url.username().is_empty() || url.password().is_some() {
        return false;
    }
    let Some(host) = url.host_str() else {
        return false;
    };
    let lower = host.to_ascii_lowercase();
    TRUSTED_HOSTS.iter().any(|h| *h == lower)
}

pub fn version_is_newer(candidate: &str, installed: &str) -> bool {
    let parse = |v: &str| -> Option<Vec<u64>> {
        v.trim_start_matches('v')
            .split('.')
            .map(|p| p.parse::<u64>().ok())
            .collect()
    };
    let (Some(next), Some(curr)) = (parse(candidate), parse(installed)) else {
        return false;
    };
    let len = next.len().max(curr.len());
    for i in 0..len {
        let a = *next.get(i).unwrap_or(&0);
        let b = *curr.get(i).unwrap_or(&0);
        if a != b {
            return a > b;
        }
    }
    false
}

pub fn verify_sha256(bytes: &[u8], expected_hex: &str) -> bool {
    let mut hasher = Sha256::new();
    hasher.update(bytes);
    let actual = hex::encode(hasher.finalize());
    actual.eq_ignore_ascii_case(expected_hex.trim())
}

#[derive(serde::Deserialize)]
#[serde(rename_all = "camelCase")]
struct RawManifest {
    version: String,
    download_url: String,
    windows_download_url: Option<String>,
    android_download_url: Option<String>,
    release_url: String,
    changelog_url: String,
    summary: String,
}

pub async fn fetch_release_info(platform: PlatformType) -> Option<ReleaseInfo> {
    let client = reqwest::Client::builder()
        .timeout(Duration::from_secs(8))
        .build()
        .ok()?;
    let resp = client
        .get(RELEASE_MANIFEST_URL)
        .header("Cache-Control", "no-cache")
        .send()
        .await
        .ok()?;
    if !resp.status().is_success() {
        return None;
    }
    let raw: RawManifest = resp.json().await.ok()?;
    let download_url = match platform {
        PlatformType::Android => raw
            .android_download_url
            .clone()
            .unwrap_or_else(|| raw.download_url.clone()),
        _ => raw
            .windows_download_url
            .clone()
            .unwrap_or_else(|| raw.download_url.clone()),
    };
    if !is_trusted_external_url(&download_url)
        || !is_trusted_external_url(&raw.release_url)
        || !is_trusted_external_url(&raw.changelog_url)
    {
        return None;
    }
    let update_available = version_is_newer(&raw.version, APP_VERSION);
    Some(ReleaseInfo {
        version: raw.version,
        download_url,
        windows_download_url: raw.windows_download_url,
        android_download_url: raw.android_download_url,
        release_url: raw.release_url,
        changelog_url: raw.changelog_url,
        summary: raw.summary,
        update_available,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn compares_semver_versions() {
        assert!(version_is_newer("2.0.1", "2.0.0"));
        assert!(version_is_newer("2.1.0", "2.0.9"));
        assert!(!version_is_newer("2.0.0", "2.0.0"));
        assert!(!version_is_newer("1.0.17", "2.0.0"));
    }

    #[test]
    fn embedded_ed25519_public_key_has_valid_spki_header() {
        let spki = BASE64_STANDARD
            .decode(UPDATE_SIGNING_PUBLIC_KEY_B64.trim())
            .unwrap();
        assert_eq!(spki.len(), 44);
        assert_eq!(&spki[..12], &ED25519_SPKI_PREFIX);
    }

    #[test]
    fn ed25519_manifest_verification_accepts_valid_and_rejects_tampered() {
        use ring::rand::SystemRandom;
        use ring::signature::{Ed25519KeyPair, KeyPair};

        let rng = SystemRandom::new();
        let pkcs8 = Ed25519KeyPair::generate_pkcs8(&rng).unwrap();
        let kp = Ed25519KeyPair::from_pkcs8(pkcs8.as_ref()).unwrap();
        let mut spki = Vec::with_capacity(44);
        spki.extend_from_slice(&ED25519_SPKI_PREFIX);
        spki.extend_from_slice(kp.public_key().as_ref());
        let pub_b64 = BASE64_STANDARD.encode(&spki);

        let manifest = b"0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef  Savewave-2.0.12-windows-x64-setup.exe\n";
        let sig_bytes = kp.sign(manifest);
        let sig_b64 = BASE64_STANDARD.encode(sig_bytes.as_ref());

        assert!(verify_ed25519_spki(manifest, sig_bytes.as_ref(), &spki));
        assert!(!verify_ed25519_spki(b"tampered", sig_bytes.as_ref(), &spki));
        assert!(!verify_ed25519_spki(manifest, &[0u8; 63], &spki));
        assert!(!verify_ed25519_spki(manifest, sig_bytes.as_ref(), &[0u8; 44]));

        assert!(verify_ed25519_signature(manifest, &sig_b64, &pub_b64).is_ok());
        assert!(verify_ed25519_signature(b"tampered", &sig_b64, &pub_b64).is_err());
        assert!(verify_ed25519_signature(manifest, "not-base64!!!", &pub_b64).is_err());
        assert!(verify_embedded_manifest_signature(manifest, &sig_b64).is_err());
    }

    #[test]
    fn parse_checksum_for_asset_matches_standard_and_binary_mode() {
        let hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        let manifest = format!("{hash} *release/Savewave-2.0.12-windows-x64-setup.exe\n");
        assert_eq!(
            parse_checksum_for_asset(&manifest, "Savewave-2.0.12-windows-x64-setup.exe").as_deref(),
            Some(hash)
        );
        assert!(parse_checksum_for_asset(&manifest, "Other.exe").is_none());
    }
}
