use savewave_core::spotify::{
    matcher, metadata, resolve_spotify_decision, resolve_spotify_from_candidates, MatchCandidate,
    MatchDecision, TrackIdentity,
};
use serde_json::Value;
use std::process::Command;
use std::time::{Duration, Instant};

const PLAYLIST_ID: &str = "7AQKdFWAEiQ6BFuQ6w7hx8";

fn find_ytdlp() -> String {
    if let Ok(p) = std::env::var("YTDLP_BIN") {
        if std::path::Path::new(&p).exists() {
            return p;
        }
    }
    let bundled = "src-tauri/binaries/yt-dlp-x86_64-pc-windows-msvc.exe";
    if std::path::Path::new(bundled).exists() {
        return bundled.to_string();
    }
    "yt-dlp".to_string()
}

fn run_ytsearch(ytdlp: &str, query: &str) -> Vec<MatchCandidate> {
    let out = Command::new(ytdlp)
        .args([
            "--flat-playlist",
            "--dump-single-json",
            "--no-warnings",
            "--socket-timeout",
            "12",
            query,
        ])
        .output();
    let Ok(resp) = out else { return Vec::new() };
    if !resp.status.success() {
        return Vec::new();
    }
    let stdout_text = String::from_utf8_lossy(&resp.stdout);
    let Some(json_line) = stdout_text.lines().rev().find(|l| l.trim_start().starts_with('{')) else {
        return Vec::new();
    };
    let Ok(payload) = serde_json::from_str::<Value>(json_line) else {
        return Vec::new();
    };
    let Some(entries) = payload.get("entries").and_then(|v| v.as_array()) else {
        return Vec::new();
    };
    let mut out_cands = Vec::new();
    for entry in entries {
        let Some(video_id) = entry.get("id").and_then(|v| v.as_str()).filter(|s| s.len() == 11) else {
            continue;
        };
        let title = entry.get("title").and_then(|v| v.as_str()).unwrap_or_default().trim();
        if title.is_empty() {
            continue;
        }
        let owner = entry
            .get("channel")
            .or_else(|| entry.get("uploader"))
            .and_then(|v| v.as_str())
            .unwrap_or_default()
            .trim();
        if owner.is_empty() {
            continue;
        }
        let duration = entry
            .get("duration")
            .and_then(|v| v.as_f64())
            .map(|d| d.round() as u64)
            .filter(|&d| d > 0);
        let is_topic = owner.to_ascii_lowercase().ends_with(" - topic");
        let clean_artist = if is_topic {
            owner[..owner.len() - " - topic".len()].trim().to_string()
        } else {
            owner.to_string()
        };
        out_cands.push(MatchCandidate {
            video_id: video_id.to_string(),
            url: format!("https://www.youtube.com/watch?v={video_id}"),
            result_type: if is_topic { "song" } else { "video" }.to_string(),
            title: title.to_string(),
            artists: vec![clean_artist.clone()],
            artist: Some(clean_artist),
            uploader: Some(owner.to_string()),
            album: None,
            duration,
            explicit: None,
            isrc: None,
            verified: is_topic,
            odesli_linked: false,
            search_stage: Some("ytdlp-ytsearch".into()),
        });
    }
    out_cands
}

fn try_stage3(ytdlp: &str, track: &TrackIdentity) -> (Result<savewave_core::models::ResolvedMedia, savewave_core::errors::SavewaveError>, Vec<MatchCandidate>) {
    let queries = [
        format!("ytsearch5:{} {} official audio", track.primary_artist, track.title),
        format!("ytsearch5:{} {}", track.primary_artist, track.title),
    ];
    let mut extra = Vec::new();
    let mut best_choice = None;
    for q in queries {
        let batch = run_ytsearch(ytdlp, &q);
        extra.extend(batch);
        let res = resolve_spotify_from_candidates(track, extra.clone());
        if let Ok(ref media) = res {
            if !media.selection_required {
                return (res, extra);
            }
            best_choice = Some(res);
        }
    }
    if let Some(choice) = best_choice {
        return (choice, extra);
    }
    (resolve_spotify_from_candidates(track, extra.clone()), extra)
}

async fn fetch_playlist_track_ids(limit: usize) -> Vec<String> {
    let url = format!("https://open.spotify.com/embed/playlist/{PLAYLIST_ID}");
    let html = reqwest::get(&url)
        .await
        .expect("fetch playlist")
        .text()
        .await
        .expect("read playlist html");
    let re = regex::Regex::new(r"spotify:track:([A-Za-z0-9]{22})").unwrap();
    let mut seen = std::collections::HashSet::new();
    let mut ids = Vec::new();
    for caps in re.captures_iter(&html) {
        let id = caps[1].to_string();
        if seen.insert(id.clone()) {
            ids.push(id);
            if ids.len() >= limit {
                break;
            }
        }
    }
    ids
}

#[tokio::main]
async fn main() {
    let arg = std::env::args().nth(1);
    let delay_ms: u64 = std::env::var("SPOTIFY_DELAY_MS").ok().and_then(|s| s.parse().ok()).unwrap_or(0);
    let skip_n: usize = std::env::var("SPOTIFY_SKIP").ok().and_then(|s| s.parse().ok()).unwrap_or(0);
    let use_stage3 = std::env::var("SPOTIFY_NO_STAGE3").is_err();
    let debug_fails = std::env::var("SPOTIFY_DEBUG_FAILS").is_ok();
    let ytdlp = find_ytdlp();

    let ids = if let Ok(file_path) = std::env::var("SPOTIFY_IDS_FILE") {
        let raw = std::fs::read_to_string(&file_path).expect("read SPOTIFY_IDS_FILE");
        let list: Vec<String> = raw
            .lines()
            .map(|l| l.trim().trim_start_matches('\u{feff}'))
            .filter(|l| l.len() == 22 && l.chars().all(|c| c.is_ascii_alphanumeric()))
            .map(|l| l.to_string())
            .collect();
        let max_n = arg.and_then(|s| s.parse::<usize>().ok()).unwrap_or(list.len());
        list.into_iter().skip(skip_n).take(max_n).collect()
    } else if let Some(raw) = arg.as_deref().filter(|s| s.contains(',') || (s.len() == 22 && s.chars().all(|c| c.is_ascii_alphanumeric()))) {
        raw.split(',')
            .map(|s| s.trim().to_string())
            .filter(|s| s.len() == 22 && s.chars().all(|c| c.is_ascii_alphanumeric()))
            .collect()
    } else {
        let limit = arg.and_then(|s| s.parse::<usize>().ok()).unwrap_or(15);
        fetch_playlist_track_ids(limit).await
    };
    println!(
        "Benchmarking {} Spotify tracks (stage3={}, ytdlp={})...",
        ids.len(),
        use_stage3,
        ytdlp
    );

    let mut matched = 0usize;
    let mut matched_stage3 = 0usize;
    let mut ambiguous = 0usize;
    let mut failed = 0usize;
    let mut failed_ids: Vec<String> = Vec::new();
    let mut timings_ms: Vec<u128> = Vec::new();

    for (idx, id) in ids.iter().enumerate() {
        if delay_ms > 0 && idx > 0 {
            tokio::time::sleep(Duration::from_millis(delay_ms)).await;
        }
        let start = Instant::now();
        let url = format!("https://open.spotify.com/track/{id}");
        match metadata::get_spotify_metadata(&url).await {
            Ok(track) => {
                let decision = resolve_spotify_decision(&track).await;
                let elapsed_12 = start.elapsed().as_millis();
                match decision {
                    MatchDecision::Matched { best, .. } => {
                        matched += 1;
                        timings_ms.push(elapsed_12);
                        println!(
                            "[{:>3}/{}] MATCHED ({}ms, score {:.1}, odesli={}) {} - {} -> {}",
                            idx + 1,
                            ids.len(),
                            elapsed_12,
                            best.score,
                            best.evidence.odesli_linked,
                            track.title,
                            track.artist,
                            best.candidate.video_id
                        );
                    }
                    MatchDecision::Ambiguous { options } => {
                        ambiguous += 1;
                        timings_ms.push(elapsed_12);
                        println!(
                            "[{:>3}/{}] CHOICE  ({}ms) {} - {} ({} options)",
                            idx + 1,
                            ids.len(),
                            elapsed_12,
                            track.title,
                            track.artist,
                            options.len()
                        );
                    }
                    MatchDecision::Rejected { best_plausible } => {
                        if use_stage3 {
                            let (s3_res, s3_cands) = try_stage3(&ytdlp, &track);
                            let elapsed = start.elapsed().as_millis();
                            timings_ms.push(elapsed);
                            match s3_res {
                                Ok(media) if media.selection_required => {
                                    ambiguous += 1;
                                    println!(
                                        "[{:>3}/{}] CHOICE3 ({}ms, ytm_blocked={}) {} - {} ({} options)",
                                        idx + 1,
                                        ids.len(),
                                        elapsed,
                                        savewave_core::spotify::ytm::is_ytm_search_blocked(),
                                        track.title,
                                        track.artist,
                                        media.match_options.len()
                                    );
                                    for opt in &media.match_options {
                                        println!("         opt: {} | dur={:?} | '{}' by {}", opt.source_url, opt.duration, opt.title, opt.creator);
                                    }
                                }
                                Ok(media) => {
                                    matched += 1;
                                    matched_stage3 += 1;
                                    println!(
                                        "[{:>3}/{}] MATCHS3 ({}ms, ytm_blocked={}) {} - {} -> {}",
                                        idx + 1,
                                        ids.len(),
                                        elapsed,
                                        savewave_core::spotify::ytm::is_ytm_search_blocked(),
                                        track.title,
                                        track.artist,
                                        media.source_url
                                    );
                                }
                                Err(_) => {
                                    failed += 1;
                                    failed_ids.push(id.clone());
                                    println!(
                                        "[{:>3}/{}] FAILED  ({}ms, ytm_blocked={}) {} | {} - {} (artists={:?}, dur={:?}, plausible12={}, s3_cands={})",
                                        idx + 1,
                                        ids.len(),
                                        elapsed,
                                        savewave_core::spotify::ytm::is_ytm_search_blocked(),
                                        id,
                                        track.title,
                                        track.artist,
                                        track.artists,
                                        track.duration,
                                        best_plausible.len(),
                                        s3_cands.len()
                                    );
                                    if debug_fails {
                                        for c in s3_cands.iter().take(10) {
                                            let ev = matcher::evaluate_candidate(&track, c);
                                            println!(
                                                "         [s3:{}] {} dur={:?} score={:.1} ok={} reasons={:?} t={:.2} a={:.2} dd={:?} | '{}' by {:?}",
                                                c.result_type, c.video_id, c.duration, ev.score, ev.accepted, ev.rejection_reasons, ev.evidence.title, ev.evidence.artist, ev.evidence.duration_diff, c.title, c.artists
                                            );
                                        }
                                    }
                                }
                            }
                        } else {
                            failed += 1;
                            failed_ids.push(id.clone());
                            timings_ms.push(elapsed_12);
                            println!(
                                "[{:>3}/{}] FAILED  ({}ms) {} | {} - {} (dur={:?}, plausible={})",
                                idx + 1,
                                ids.len(),
                                elapsed_12,
                                id,
                                track.title,
                                track.artist,
                                track.duration,
                                best_plausible.len()
                            );
                        }
                    }
                }
            }
            Err(e) => {
                failed += 1;
                failed_ids.push(id.clone());
                let elapsed = start.elapsed().as_millis();
                timings_ms.push(elapsed);
                println!("[{:>3}/{}] METAERR ({}ms) {} -> {}", idx + 1, ids.len(), elapsed, id, e);
            }
        }
    }

    timings_ms.sort_unstable();
    let total = ids.len().max(1);
    let avg = timings_ms.iter().sum::<u128>() / timings_ms.len().max(1) as u128;
    let p95 = timings_ms
        .get(((timings_ms.len() as f64) * 0.95).floor() as usize)
        .or_else(|| timings_ms.last())
        .copied()
        .unwrap_or(0);

    println!("\n=== RUST SPOTIFY MATCHER BENCHMARK SUMMARY ===");
    println!("Tested:       {}", ids.len());
    println!("Auto-Matched: {} ({:.1}%, stage3={})", matched, matched as f64 / total as f64 * 100.0, matched_stage3);
    println!("Choice Modal: {}", ambiguous);
    println!("Failed:       {}", failed);
    println!("Covered Rate: {:.1}%", (matched + ambiguous) as f64 / total as f64 * 100.0);
    println!("Avg Latency:  {} ms", avg);
    println!("P95 Latency:  {} ms", p95);
    if !failed_ids.is_empty() {
        println!("Failed IDs:   {}", failed_ids.join(","));
    }
}
