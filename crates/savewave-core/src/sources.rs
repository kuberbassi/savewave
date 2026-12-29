use crate::errors::{ErrorCode, SavewaveError};
use crate::models::MediaSource;
use regex::Regex;
use std::net::IpAddr;
use std::sync::OnceLock;
use url::Url;

fn direct_ext_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(
            r"(?i)\.(mp4|webm|mkv|mov|avi|mp3|m4a|aac|ogg|opus|wav|flac|mid|midi|jpg|jpeg|png|webp|gif|svg|avif|heic|heif|tiff|tif|bmp|ico|psd|m3u8|mpd|srt|vtt|ass|otf|ttf|woff2|zip|7z|rar|tar|gz|tgz|xz|bz2|zst|iso|bin|cue|chd|img|dmg|nes|sfc|smc|gba|gb|gbc|nds|3ds|cia|n64|z64|rvz|wbfs|wua|wad|pbp|cso|nsp|xci|gen|sms|pce|ngp|ws|wsc|vpk|rom|ips|bps|sav|srm|pdf|doc|docx|xls|xlsx|ppt|pptx|csv|txt|epub|mobi|azw3|cbz|cbr|djvu|exe|msi|apk|aab|deb|rpm|appimage|pkg|jar|vsix|whl|wasm|blend|stl|glb|gltf)(?:$|[?#])",
        )
        .unwrap()
    })
}

fn href_attr_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r#"(?is)<a\b[^>]*?\bhref\s*=\s*(?:"([^"]+)"|'([^']+)'|([^\s"'=<>`]+))"#).unwrap()
    })
}

fn gdrive_file_id_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"^/file/d/([A-Za-z0-9_-]{10,})(?:/|$)").unwrap())
}

fn gdocs_id_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"^/(document|spreadsheets|presentation)/d/([A-Za-z0-9_-]{10,})(?:/|$)").unwrap()
    })
}

/// Converts public Google Drive, Google Docs/Sheets/Slides, Dropbox, and GitHub blob
/// share URLs into direct downloadable URLs. Only works for publicly accessible links.
pub fn resolve_cloud_direct_url(value: &str) -> Option<(String, &'static str)> {
    let url = normalize_url(value)?;
    let raw_host = url.host_str().unwrap_or_default().to_ascii_lowercase();
    let host = raw_host.strip_prefix("www.").unwrap_or(&raw_host);

    if host == "drive.google.com" {
        if let Some(caps) = gdrive_file_id_re().captures(url.path()) {
            let id = &caps[1];
            return Some((
                format!("https://drive.usercontent.google.com/download?id={id}&export=download&confirm=t"),
                "Google Drive file",
            ));
        }
        if matches!(url.path(), "/open" | "/uc") {
            if let Some((_, id)) = url.query_pairs().find(|(k, v)| k == "id" && v.len() >= 10) {
                return Some((
                    format!("https://drive.usercontent.google.com/download?id={id}&export=download&confirm=t"),
                    "Google Drive file",
                ));
            }
        }
    }

    if host == "drive.usercontent.google.com" && url.path() == "/download" {
        if url.query_pairs().any(|(k, v)| k == "id" && v.len() >= 10) {
            return Some((url.to_string(), "Google Drive file"));
        }
    }

    if host == "docs.google.com" {
        if let Some(caps) = gdocs_id_re().captures(url.path()) {
            let kind = &caps[1];
            let id = &caps[2];
            if url.path().ends_with("/export") {
                return Some((url.to_string(), match kind {
                    "spreadsheets" => "Google Sheet",
                    "presentation" => "Google Slides",
                    _ => "Google Doc",
                }));
            }
            let (fmt, label) = match kind {
                "spreadsheets" => ("xlsx", "Google Sheet"),
                "presentation" => ("pptx", "Google Slides"),
                _ => ("docx", "Google Doc"),
            };
            return Some((
                format!("https://docs.google.com/{kind}/d/{id}/export?format={fmt}"),
                label,
            ));
        }
    }

    // Public Dropbox share links (?dl=0 -> ?dl=1)
    if host == "dropbox.com"
        && (url.path().starts_with("/s/") || url.path().starts_with("/scl/fi/"))
    {
        let mut direct = url.clone();
        let pairs: Vec<(String, String)> = direct
            .query_pairs()
            .filter(|(k, _)| k != "dl")
            .map(|(k, v)| (k.into_owned(), v.into_owned()))
            .collect();
        direct.query_pairs_mut().clear().extend_pairs(pairs).append_pair("dl", "1");
        return Some((direct.to_string(), "Dropbox file"));
    }

    // GitHub file blob URLs -> raw.githubusercontent.com (when pointing to a downloadable extension)
    if host == "github.com" {
        let mut segs = url.path().trim_start_matches('/').splitn(5, '/');
        if let (Some(owner), Some(repo), Some("blob"), Some(branch), Some(path)) =
            (segs.next(), segs.next(), segs.next(), segs.next(), segs.next())
        {
            if !owner.is_empty() && !repo.is_empty() && !branch.is_empty() && direct_ext_re().is_match(path) {
                return Some((
                    format!("https://raw.githubusercontent.com/{owner}/{repo}/{branch}/{path}"),
                    "GitHub file",
                ));
            }
        }
    }

    None
}

/// Extracts public downloadable file, cloud-doc, archive/ROM, torrent, and magnet links
/// from a webpage's HTML (JDownloader-style LinkGrabber without bypassing auth or CAPTCHAs).
pub fn extract_download_links_from_html(html: &str, base_url: &str, max_links: usize) -> Vec<String> {
    let base = Url::parse(base_url).ok();
    let mut seen = std::collections::HashSet::new();
    let mut out = Vec::new();
    let cap = max_links.clamp(1, 200);

    for caps in href_attr_re().captures_iter(html) {
        let raw = caps
            .get(1)
            .or_else(|| caps.get(2))
            .or_else(|| caps.get(3))
            .map(|m| m.as_str().trim())
            .unwrap_or("");
        if raw.is_empty() || raw.starts_with('#') {
            continue;
        }
        let unescaped = raw.replace("&amp;", "&");
        if is_magnet_url(&unescaped) {
            if seen.insert(unescaped.clone()) {
                out.push(unescaped);
                if out.len() >= cap {
                    break;
                }
            }
            continue;
        }
        if unescaped.starts_with("javascript:") || unescaped.starts_with("mailto:") {
            continue;
        }
        let resolved = match base.as_ref().and_then(|b| b.join(&unescaped).ok()) {
            Some(u) => u,
            None => match Url::parse(&unescaped) {
                Ok(u) => u,
                Err(_) => continue,
            },
        };
        let resolved_str = resolved.to_string();
        if validate_public_url(&resolved_str).is_err() {
            continue;
        }
        let is_cloud = resolve_cloud_direct_url(&resolved_str).is_some();
        let is_download = is_cloud
            || is_torrent_url(&resolved_str)
            || direct_ext_re().is_match(resolved.path());
        if !is_download {
            continue;
        }
        let canonical = canonical_media_url(&resolved_str);
        if seen.insert(canonical.clone()) {
            out.push(canonical);
            if out.len() >= cap {
                break;
            }
        }
    }

    out
}

fn stream_manifest_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"(?i)\.(m3u8|mpd)(?:$|[?#])").unwrap())
}

pub fn is_stream_manifest_url(value: &str) -> bool {
    let Some(url) = normalize_url(value) else {
        return false;
    };
    stream_manifest_re().is_match(url.path())
}

pub fn is_magnet_url(value: &str) -> bool {
    let trimmed = value.trim();
    if trimmed.len() > 4096 {
        return false;
    }
    let lower = trimmed.to_ascii_lowercase();
    lower.starts_with("magnet:?")
        && (lower.contains("xt=urn:btih:") || lower.contains("xt=urn:btmh:"))
}

pub fn is_torrent_url(value: &str) -> bool {
    let Some(url) = normalize_url(value) else {
        return false;
    };
    url.path().to_ascii_lowercase().ends_with(".torrent")
}

pub fn is_aria2_link(value: &str) -> bool {
    is_magnet_url(value) || is_torrent_url(value)
}

fn yt_shorts_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"^/shorts/([A-Za-z0-9_-]{11})/?$").unwrap())
}

fn ig_reel_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"^/reels?/[A-Za-z0-9_-]{5,}/?$").unwrap())
}

fn is_domain(host: &str, domain: &str) -> bool {
    host == domain || host.ends_with(&format!(".{domain}"))
}

pub fn normalize_url(value: &str) -> Option<Url> {
    let trimmed = value.trim();
    if trimmed.is_empty() || trimmed.len() > 2048 {
        return None;
    }
    // Support spotify:track:<id> URIs directly
    if let Some(rest) = trimmed.strip_prefix("spotify:track:") {
        let id: String = rest.chars().take_while(|c| c.is_ascii_alphanumeric()).collect();
        if id.len() == 22 {
            return Url::parse(&format!("https://open.spotify.com/track/{id}")).ok();
        }
    }
    let parsed = Url::parse(trimmed).ok()?;
    match parsed.scheme() {
        "http" | "https" => Some(parsed),
        _ => None,
    }
}

pub fn canonical_media_url(value: &str) -> String {
    if let Some((direct_url, _)) = resolve_cloud_direct_url(value) {
        return direct_url;
    }
    let Some(url) = normalize_url(value) else {
        return value.trim().to_string();
    };
    let host = url.host_str().unwrap_or_default().to_ascii_lowercase();
    if is_domain(&host, "youtube.com") {
        if let Some(caps) = yt_shorts_re().captures(url.path()) {
            return format!("https://www.youtube.com/watch?v={}", &caps[1]);
        }
    }
    url.to_string()
}

pub fn detect_source(value: &str) -> MediaSource {
    if resolve_cloud_direct_url(value).is_some() {
        return MediaSource::Direct;
    }
    let Some(url) = normalize_url(value) else {
        return MediaSource::Unknown;
    };
    let raw_host = url.host_str().unwrap_or_default().to_ascii_lowercase();
    let host = raw_host.strip_prefix("www.").unwrap_or(&raw_host);

    if host == "youtu.be" || is_domain(host, "youtube.com") {
        return MediaSource::Youtube;
    }
    if is_domain(host, "instagram.com") {
        return MediaSource::Instagram;
    }
    if is_domain(host, "facebook.com") || host == "fb.watch" {
        return MediaSource::Facebook;
    }
    if is_domain(host, "threads.net") || is_domain(host, "threads.com") {
        return MediaSource::Threads;
    }
    if is_domain(host, "twitter.com") || host == "x.com" {
        return MediaSource::Twitter;
    }
    if is_domain(host, "soundcloud.com") || host == "on.soundcloud.com" {
        return MediaSource::Soundcloud;
    }
    if host == "open.spotify.com" || host == "spotify.link" || host == "spoti.fi" {
        return MediaSource::Spotify;
    }
    if direct_ext_re().is_match(url.path()) {
        return MediaSource::Direct;
    }
    MediaSource::Unknown
}

pub fn is_supported_instagram_reel_url(value: &str) -> bool {
    let Some(url) = normalize_url(value) else {
        return false;
    };
    let host = url.host_str().unwrap_or_default().to_ascii_lowercase();
    is_domain(&host, "instagram.com") && ig_reel_re().is_match(url.path())
}

pub fn is_unavailable_source(source: MediaSource, url: Option<&str>) -> bool {
    match source {
        MediaSource::Instagram => !url.map(is_supported_instagram_reel_url).unwrap_or(false),
        _ => false,
    }
}

pub fn is_private_ip(ip: IpAddr) -> bool {
    match ip {
        IpAddr::V4(v4) => {
            v4.is_private()
                || v4.is_loopback()
                || v4.is_link_local()
                || v4.is_broadcast()
                || v4.is_unspecified()
                || v4.is_multicast()
                || (v4.octets()[0] == 100 && (v4.octets()[1] & 0b1100_0000) == 64)
        }
        IpAddr::V6(v6) => {
            if let Some(mapped) = v6.to_ipv4_mapped() {
                return is_private_ip(IpAddr::V4(mapped));
            }
            v6.is_loopback()
                || v6.is_unspecified()
                || v6.is_multicast()
                || (v6.segments()[0] & 0xfe00) == 0xfc00
                || (v6.segments()[0] & 0xffc0) == 0xfe80
        }
    }
}

pub fn validate_public_url(value: &str) -> Result<Url, SavewaveError> {
    let url = normalize_url(value).ok_or_else(|| SavewaveError::from_code(ErrorCode::InvalidUrl))?;
    if !url.username().is_empty() || url.password().is_some() {
        return Err(SavewaveError::from_code(ErrorCode::InvalidUrl));
    }
    let host = url
        .host_str()
        .ok_or_else(|| SavewaveError::from_code(ErrorCode::InvalidUrl))?
        .trim_matches(['[', ']'])
        .to_ascii_lowercase();
    if host == "localhost" || host.ends_with(".local") || host.ends_with(".internal") {
        return Err(SavewaveError::from_code(ErrorCode::InvalidUrl));
    }
    if let Ok(ip) = host.parse::<IpAddr>() {
        if is_private_ip(ip) {
            return Err(SavewaveError::from_code(ErrorCode::InvalidUrl));
        }
    }
    Ok(url)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_all_supported_sources() {
        assert_eq!(detect_source("https://youtu.be/dQw4w9WgXcQ"), MediaSource::Youtube);
        assert_eq!(detect_source("https://www.youtube.com/shorts/dQw4w9WgXcQ"), MediaSource::Youtube);
        assert_eq!(detect_source("https://open.spotify.com/intl-hi/track/1EwIdgeVfiXTIDfFHpgqfI"), MediaSource::Spotify);
        assert_eq!(detect_source("https://spotify.link/abc123"), MediaSource::Spotify);
        assert_eq!(detect_source("spotify:track:1EwIdgeVfiXTIDfFHpgqfI"), MediaSource::Spotify);
        assert_eq!(detect_source("https://www.instagram.com/reel/Cx1234567/"), MediaSource::Instagram);
        assert!(!is_unavailable_source(MediaSource::Instagram, Some("https://www.instagram.com/reel/Cx1234567/")));
        assert!(is_unavailable_source(MediaSource::Instagram, Some("https://www.instagram.com/p/Cx1234567/")));
        assert!(!is_unavailable_source(MediaSource::Facebook, Some("https://facebook.com/watch?v=1")));
        assert!(!is_unavailable_source(MediaSource::Twitter, Some("https://x.com/user/status/1")));
        assert_eq!(detect_source("https://cdn.example.com/clip.mp4"), MediaSource::Direct);
    }

    #[test]
    fn detects_hls_and_dash_stream_manifests() {
        let hls = "https://cdn.example.com/live/playlist.m3u8?token=abc";
        let dash = "https://cdn.example.com/video/manifest.MPD#track=1";
        let mp4 = "https://cdn.example.com/clip.mp4";
        assert_eq!(detect_source(hls), MediaSource::Direct);
        assert_eq!(detect_source(dash), MediaSource::Direct);
        assert!(is_stream_manifest_url(hls));
        assert!(is_stream_manifest_url(dash));
        assert!(!is_stream_manifest_url(mp4));
        assert!(!is_stream_manifest_url("file:///etc/passwd.m3u8"));
    }

    #[test]
    fn blocks_ssrf_private_hosts() {
        assert!(validate_public_url("http://127.0.0.1/test.mp4").is_err());
        assert!(validate_public_url("http://localhost:8080/a.mp4").is_err());
        assert!(validate_public_url("http://192.168.1.5/a.mp4").is_err());
        assert!(validate_public_url("http://169.254.169.254/latest/meta-data/").is_err());
        assert!(validate_public_url("http://[::1]/a.mp4").is_err());
        assert!(validate_public_url("http://[::ffff:127.0.0.1]/a.mp4").is_err());
        assert!(validate_public_url("file:///C:/Windows/win.ini").is_err());
        assert!(validate_public_url("https://open.spotify.com/track/1EwIdgeVfiXTIDfFHpgqfI").is_ok());
    }

    #[test]
    fn detects_magnet_and_torrent_links() {
        assert!(is_magnet_url("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&dn=Sample"));
        assert!(is_magnet_url("MAGNET:?dn=Test&xt=urn:btmh:1220abcdef"));
        assert!(!is_magnet_url("magnet:?dn=NoHash"));
        assert!(!is_magnet_url("https://example.com/magnet"));
        assert!(is_torrent_url("https://releases.ubuntu.com/ubuntu-24.04.torrent?mirror=1"));
        assert!(!is_torrent_url("file:///C:/temp/sample.torrent"));
        assert!(is_aria2_link("magnet:?xt=urn:btih:abcdef"));
        assert!(is_aria2_link("https://example.com/archive.torrent"));
        assert!(!is_aria2_link("https://example.com/video.mp4"));
    }

    #[test]
    fn resolves_public_google_drive_and_docs_links() {
        assert_eq!(
            resolve_cloud_direct_url("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQr/view?usp=sharing").unwrap().0,
            "https://drive.usercontent.google.com/download?id=1AbCdEfGhIjKlMnOpQr&export=download&confirm=t"
        );
        assert_eq!(
            resolve_cloud_direct_url("https://drive.google.com/open?id=1AbCdEfGhIjKlMnOpQr").unwrap().0,
            "https://drive.usercontent.google.com/download?id=1AbCdEfGhIjKlMnOpQr&export=download&confirm=t"
        );
        assert_eq!(
            resolve_cloud_direct_url("https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQr/edit").unwrap().0,
            "https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQr/export?format=docx"
        );
        assert_eq!(
            resolve_cloud_direct_url("https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQr/edit#gid=0").unwrap().0,
            "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQr/export?format=xlsx"
        );
        assert_eq!(
            resolve_cloud_direct_url("https://docs.google.com/presentation/d/1AbCdEfGhIjKlMnOpQr/edit").unwrap().0,
            "https://docs.google.com/presentation/d/1AbCdEfGhIjKlMnOpQr/export?format=pptx"
        );
        assert_eq!(detect_source("https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQr/view"), MediaSource::Direct);
        assert_eq!(detect_source("https://archive.org/download/homebrew/demo.gba"), MediaSource::Direct);
        assert_eq!(detect_source("https://example.com/builds/game.zip"), MediaSource::Direct);
        assert_eq!(detect_source("https://example.com/docs/manual.pdf"), MediaSource::Direct);
    }

    #[test]
    fn extracts_download_links_from_public_html() {
        let html = r#"
          <a href="/files/demo.zip">ZIP</a>
          <a href="https://example.org/roms/homebrew.nds">ROM</a>
          <a href="https://drive.google.com/file/d/1AbCdEfGhIjKlMnOpQr/view">Drive</a>
          <a href="https://127.0.0.1/secret.zip">Local</a>
          <a href="magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&amp;dn=ISO">Magnet</a>
          <a href="/files/demo.zip">Duplicate</a>
          <a href="/about">Page</a>
        "#;
        let links = extract_download_links_from_html(html, "https://archive.example.com/list/", 50);
        assert_eq!(links.len(), 4);
        assert!(links.contains(&"https://archive.example.com/files/demo.zip".to_string()));
        assert!(links.contains(&"https://example.org/roms/homebrew.nds".to_string()));
        assert!(links.contains(&"https://drive.usercontent.google.com/download?id=1AbCdEfGhIjKlMnOpQr&export=download&confirm=t".to_string()));
        assert!(links.contains(&"magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567&dn=ISO".to_string()));
    }

    #[test]
    fn recognizes_every_supported_file_format_family() {
        let cases = [
            // Video & audio
            "clip.mp4", "movie.mkv", "reel.mov", "old.avi", "vid.webm",
            "song.mp3", "voice.m4a", "stream.aac", "track.ogg", "chat.opus", "lossless.flac", "sfx.wav", "tune.mid",
            // Images, design & subtitles
            "pic.jpg", "pic.jpeg", "art.png", "web.webp", "anim.gif", "logo.svg", "modern.avif", "phone.heic", "scan.tiff", "raw.psd", "subs.srt", "cap.vtt", "anime.ass",
            // Fonts & 3D
            "ui.ttf", "ui.otf", "ui.woff2", "scene.blend", "print.stl", "mesh.glb", "mesh.gltf",
            // Archives
            "pack.zip", "pack.7z", "pack.rar", "src.tar", "src.gz", "src.tgz", "src.xz", "src.bz2", "src.zst",
            // Disk images & retro ROMs
            "linux.iso", "disc.bin", "disc.cue", "arcade.chd", "card.img", "mac.dmg",
            "game.nes", "game.sfc", "game.smc", "game.gba", "game.gb", "game.gbc", "game.nds", "game.3ds", "game.cia",
            "game.n64", "game.z64", "game.rvz", "game.wbfs", "game.wua", "game.wad", "game.pbp", "game.cso",
            "game.nsp", "game.xci", "game.gen", "game.sms", "game.pce", "game.ngp", "game.ws", "game.wsc", "game.vpk",
            "game.rom", "patch.ips", "patch.bps", "slot.sav", "slot.srm",
            // Docs, eBooks & comics
            "report.pdf", "paper.doc", "paper.docx", "sheet.xls", "sheet.xlsx", "deck.ppt", "deck.pptx",
            "data.csv", "notes.txt", "book.epub", "book.mobi", "book.azw3", "comic.cbz", "comic.cbr", "scan.djvu",
            // Installers & dev packages
            "app.exe", "setup.msi", "phone.apk", "bundle.aab", "pkg.deb", "pkg.rpm", "tool.appimage", "mac.pkg",
            "mod.jar", "ext.vsix", "lib.whl", "core.wasm",
            // Streams
            "live.m3u8", "dash.mpd",
        ];
        for file in cases {
            let url = format!("https://cdn.example.com/files/{file}?dl=1#top");
            assert_eq!(
                detect_source(&url),
                MediaSource::Direct,
                "Expected Direct detection for {file}"
            );
        }
        // Regular web pages must NOT falsely match as Direct files.
        assert_eq!(detect_source("https://example.com/articles/top-10-games"), MediaSource::Unknown);
        assert_eq!(detect_source("https://example.com/about.html"), MediaSource::Unknown);
    }

    #[test]
    fn resolves_dropbox_github_blob_and_existing_cloud_exports() {
        assert_eq!(
            resolve_cloud_direct_url("https://www.dropbox.com/s/abc123/archive.zip?dl=0").unwrap().0,
            "https://www.dropbox.com/s/abc123/archive.zip?dl=1"
        );
        assert_eq!(
            resolve_cloud_direct_url("https://www.dropbox.com/scl/fi/xyz789/notes.pdf?rlkey=tok&dl=0").unwrap().0,
            "https://www.dropbox.com/scl/fi/xyz789/notes.pdf?rlkey=tok&dl=1"
        );
        assert_eq!(
            resolve_cloud_direct_url("https://github.com/kuberbassi/plico/blob/main/docs/guide.pdf").unwrap().0,
            "https://raw.githubusercontent.com/kuberbassi/plico/main/docs/guide.pdf"
        );
        // Non-downloadable GitHub source code page should not convert automatically
        assert!(resolve_cloud_direct_url("https://github.com/kuberbassi/plico/blob/main/README.md").is_none());
        // Already-exported Google Docs URL preserves requested format (e.g. pdf)
        assert_eq!(
            resolve_cloud_direct_url("https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQr/export?format=pdf").unwrap().0,
            "https://docs.google.com/document/d/1AbCdEfGhIjKlMnOpQr/export?format=pdf"
        );
        assert_eq!(
            detect_source("https://www.dropbox.com/s/abc123/demo.gba?dl=0"),
            MediaSource::Direct
        );
        assert_eq!(
            detect_source("https://github.com/kuberbassi/plico/blob/main/release.zip"),
            MediaSource::Direct
        );
    }
}
