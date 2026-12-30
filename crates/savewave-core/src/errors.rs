use serde::{Deserialize, Serialize};
use thiserror::Error;

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ErrorCode {
    InvalidUrl,
    UnsupportedSource,
    EngineUnavailable,
    AuthRequired,
    SourceForbidden,
    SourceRejected,
    SourceNotFound,
    RateLimited,
    NetworkError,
    Timeout,
    MatchConfidenceLow,
    NoMediaFound,
    DownloadNotFound,
    DownloadFailed,
    Cancelled,
    UnknownError,
}

impl ErrorCode {
    pub fn as_str(&self) -> &'static str {
        match self {
            ErrorCode::InvalidUrl => "INVALID_URL",
            ErrorCode::UnsupportedSource => "UNSUPPORTED_SOURCE",
            ErrorCode::EngineUnavailable => "ENGINE_UNAVAILABLE",
            ErrorCode::AuthRequired => "AUTH_REQUIRED",
            ErrorCode::SourceForbidden => "SOURCE_FORBIDDEN",
            ErrorCode::SourceRejected => "SOURCE_REJECTED",
            ErrorCode::SourceNotFound => "SOURCE_NOT_FOUND",
            ErrorCode::RateLimited => "RATE_LIMITED",
            ErrorCode::NetworkError => "NETWORK_ERROR",
            ErrorCode::Timeout => "TIMEOUT",
            ErrorCode::MatchConfidenceLow => "MATCH_CONFIDENCE_LOW",
            ErrorCode::NoMediaFound => "NO_MEDIA_FOUND",
            ErrorCode::DownloadNotFound => "DOWNLOAD_NOT_FOUND",
            ErrorCode::DownloadFailed => "DOWNLOAD_FAILED",
            ErrorCode::Cancelled => "CANCELLED",
            ErrorCode::UnknownError => "UNKNOWN_ERROR",
        }
    }

    pub fn user_message(&self) -> &'static str {
        match self {
            ErrorCode::InvalidUrl => "Please paste a valid public HTTP or HTTPS link.",
            ErrorCode::UnsupportedSource => "This source is not currently supported by Savewave.",
            ErrorCode::EngineUnavailable => "The local media engine is unavailable right now.",
            ErrorCode::AuthRequired => {
                "This site requires login or bot verification to access this link."
            }
            ErrorCode::SourceForbidden => {
                "This media is private, age-restricted, or blocked in your region."
            }
            ErrorCode::SourceRejected => {
                "The source rejected this request. Please retry in a moment."
            }
            ErrorCode::SourceNotFound => "This media link could not be found or was removed.",
            ErrorCode::RateLimited => "Too many requests to this platform. Wait a moment and retry.",
            ErrorCode::NetworkError => "Network connection failed. Check your internet and retry.",
            ErrorCode::Timeout => "The request timed out. Please retry in a moment.",
            ErrorCode::MatchConfidenceLow => {
                "Could not confidently match this Spotify track. Try a direct YouTube link instead."
            }
            ErrorCode::NoMediaFound => "No downloadable media was found at this link.",
            ErrorCode::DownloadNotFound => "That download job could not be found.",
            ErrorCode::DownloadFailed => "Download failed. Please retry in a moment.",
            ErrorCode::Cancelled => "Download was cancelled.",
            ErrorCode::UnknownError => "Something went wrong while processing this media link.",
        }
    }
}

#[derive(Debug, Error)]
pub enum SavewaveError {
    #[error("{code:?}: {message}")]
    Coded { code: ErrorCode, message: String },
}

impl SavewaveError {
    pub fn new(code: ErrorCode, message: impl Into<String>) -> Self {
        Self::Coded {
            code,
            message: message.into(),
        }
    }

    pub fn from_code(code: ErrorCode) -> Self {
        Self::Coded {
            code,
            message: code.user_message().to_string(),
        }
    }

    pub fn code(&self) -> ErrorCode {
        match self {
            SavewaveError::Coded { code, .. } => *code,
        }
    }

    pub fn message(&self) -> &str {
        match self {
            SavewaveError::Coded { message, .. } => message,
        }
    }
}

pub fn classify_error_text(raw: &str) -> ErrorCode {
    let lower = raw.to_lowercase();
    if lower.contains("login required")
        || lower.contains("rate-limit reached or login required")
        || lower.contains("instagram sent an empty media response")
        || lower.contains("auth_required")
        || lower.contains("cookies are needed")
        || lower.contains("sign in to confirm")
    {
        return ErrorCode::AuthRequired;
    }
    if lower.contains("http error 429") || lower.contains("too many requests") {
        return ErrorCode::RateLimited;
    }
    if lower.contains("http error 403")
        || lower.contains("private video")
        || lower.contains("members-only")
        || lower.contains("geo-restricted")
        || lower.contains("drm")
    {
        return ErrorCode::SourceForbidden;
    }
    if lower.contains("http error 404")
        || lower.contains("video unavailable")
        || lower.contains("this video is unavailable")
    {
        return ErrorCode::SourceNotFound;
    }
    if lower.contains("no video could be found")
        || lower.contains("no video formats found")
        || lower.contains("no media found")
        || lower.contains("there is no video")
        || lower.contains("does not contain a video")
    {
        return ErrorCode::NoMediaFound;
    }
    if lower.contains("requested format is not available")
        || lower.contains("failed to extract any player response")
        || lower.contains("unable to extract")
        || lower.contains("http error 400")
        || lower.contains("http error 500")
        || lower.contains("http error 502")
        || lower.contains("http error 503")
        || lower.contains("http error 504")
    {
        return ErrorCode::SourceRejected;
    }
    if lower.contains("timed out") || lower.contains("timeout") {
        return ErrorCode::Timeout;
    }
    if lower.contains("unable to download webpage")
        || lower.contains("name or service not known")
        || lower.contains("connection reset")
        || lower.contains("getaddrinfo")
        || lower.contains("ssl:")
        || lower.contains("certificate verify failed")
        || lower.contains("handshake failure")
    {
        return ErrorCode::NetworkError;
    }
    if lower.contains("unsupported url") || lower.contains("unsupported_source") {
        return ErrorCode::UnsupportedSource;
    }
    if lower.contains("could not confidently match") || lower.contains("match_confidence_low") {
        return ErrorCode::MatchConfidenceLow;
    }
    ErrorCode::DownloadFailed
}

/// Extracts a concise, human-readable error reason from yt-dlp stderr/exception text,
/// stripping extractor IDs and CLI instructions (e.g. `--cookies`, `yt-dlp -U`).
pub fn extract_error_detail(raw: &str) -> Option<String> {
    let error_line = raw
        .lines()
        .rev()
        .map(str::trim)
        .find(|line| line.starts_with("ERROR:") || line.contains("ERROR:"))?;
    let after_prefix = error_line
        .split_once("ERROR:")
        .map(|(_, rest)| rest.trim())
        .unwrap_or(error_line);
    // Strip `[youtube] abc123: ` prefix when present.
    let without_tag = if after_prefix.starts_with('[') {
        if let Some((_, rest)) = after_prefix.split_once("] ") {
            if let Some((maybe_id, body)) = rest.split_once(": ") {
                if maybe_id.len() <= 40 && !maybe_id.contains(' ') {
                    body.trim()
                } else {
                    rest.trim()
                }
            } else {
                rest.trim()
            }
        } else {
            after_prefix
        }
    } else {
        after_prefix
    };
    // Drop verbose CLI recovery sentences.
    let cleaned = without_tag
        .split(" See ")
        .next()
        .unwrap_or(without_tag)
        .split(" Use --cookies")
        .next()
        .unwrap_or(without_tag)
        .split(" Confirm you are on the latest version")
        .next()
        .unwrap_or(without_tag)
        .trim();
    if cleaned.is_empty() {
        return None;
    }
    if cleaned.chars().count() > 160 {
        let short: String = cleaned.chars().take(157).collect();
        Some(format!("{}...", short.trim_end()))
    } else {
        Some(cleaned.to_string())
    }
}

/// Classifies raw engine output and preserves a concise reason for generic/rejected failures.
pub fn format_classified_error(raw: &str) -> (ErrorCode, String) {
    let code = classify_error_text(raw);
    if matches!(code, ErrorCode::DownloadFailed | ErrorCode::SourceRejected) {
        if let Some(detail) = extract_error_detail(raw) {
            return (code, detail);
        }
    }
    (code, code.user_message().to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn classifies_common_ytdlp_errors_accurately() {
        assert_eq!(
            classify_error_text("ERROR: [twitter] 1845873823751618824: No video could be found in this tweet"),
            ErrorCode::NoMediaFound
        );
        let (yt_code, yt_msg) = format_classified_error(
            "ERROR: [youtube] abc123: Sign in to confirm you're not a bot. Use --cookies-from-browser",
        );
        assert_eq!(yt_code, ErrorCode::AuthRequired);
        assert!(!yt_msg.to_lowercase().contains("instagram"));

        let (ex_code, ex_msg) = format_classified_error(
            "ERROR: [youtube] xyz999: Failed to extract any player response; please report this issue. See https://github.com/yt-dlp/yt-dlp/issues",
        );
        assert_eq!(ex_code, ErrorCode::SourceRejected);
        assert!(ex_msg.contains("Failed to extract any player response"));
        assert!(!ex_msg.contains("https://github.com/yt-dlp"));

        assert_eq!(classify_error_text("ERROR: HTTP Error 503: Service Unavailable"), ErrorCode::SourceRejected);
        assert_eq!(classify_error_text("SSL: CERTIFICATE_VERIFY_FAILED"), ErrorCode::NetworkError);
    }
}
