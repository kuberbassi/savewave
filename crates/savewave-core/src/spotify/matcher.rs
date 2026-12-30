use crate::spotify::{CandidateEvaluation, MatchCandidate, MatchEvidence, TrackIdentity};
use deunicode::deunicode;
use regex::Regex;
use std::collections::HashSet;
use std::sync::OnceLock;
use unicode_normalization::UnicodeNormalization;

const GENERIC_WORDS: &[&str] = &[
    "official",
    "audio",
    "video",
    "lyrics",
    "lyric",
    "lyrical",
    "visualizer",
    "hd",
    "hq",
    "4k",
    "full",
    "song",
    "music",
    "mv",
];

const KNOWN_MUSIC_LABELS: &[&str] = &[
    "t series",
    "sony music india",
    "sony music south",
    "sony music",
    "zee music company",
    "saregama",
    "yrf",
    "tips official",
    "tips music",
    "speed records",
    "desi melodies",
    "white hill music",
    "ultra records",
    "spinnin records",
    "monstercat",
    "ncs",
    "nocopyrightsounds",
    "colors",
    "lyrical lemonade",
    "hybe labels",
    "smtown",
    "jyp entertainment",
    "yg entertainment",
    "the first take",
    "vevo",
];

const ARTIST_JOIN_WORDS: &[&str] = &[
    "feat",
    "ft",
    "featuring",
    "with",
    "mit",
    "x",
    "and",
    "und",
    "vs",
];

fn version_patterns() -> &'static [(&'static str, Regex)] {
    static PATS: OnceLock<Vec<(&'static str, Regex)>> = OnceLock::new();
    PATS.get_or_init(|| {
        vec![
            ("remix", Regex::new(r"\bremix\b").unwrap()),
            ("refix", Regex::new(r"\brefix\b").unwrap()),
            ("live", Regex::new(r"\blive\b|\bconcert\b").unwrap()),
            ("acoustic", Regex::new(r"\bacoustic\b").unwrap()),
            ("remaster", Regex::new(r"\bremaster(?:ed)?\b").unwrap()),
            ("cover", Regex::new(r"\bcover\b").unwrap()),
            ("instrumental", Regex::new(r"\binstrumental\b").unwrap()),
            ("karaoke", Regex::new(r"\bkaraoke\b").unwrap()),
            ("slowed", Regex::new(r"\bslowed\b").unwrap()),
            ("sped-up", Regex::new(r"\bsped\s*up\b|\bspeed\s*up\b").unwrap()),
            ("reverb", Regex::new(r"\breverb\b").unwrap()),
            ("bassboost", Regex::new(r"\bbass\s*boost(?:ed)?\b").unwrap()),
            ("acapella", Regex::new(r"\ba\s*capp?ella\b").unwrap()),
            ("nightcore", Regex::new(r"\bnightcore\b").unwrap()),
            ("8d", Regex::new(r"\b8d(?:\s+audio)?\b").unwrap()),
            ("clean", Regex::new(r"\bclean(?:\s+version)?\b").unwrap()),
            ("demo", Regex::new(r"\bdemo\b").unwrap()),
            ("extended", Regex::new(r"\bextended\b").unwrap()),
            ("edit", Regex::new(r"\b(?:radio\s+)?edit\b").unwrap()),
            ("anniversary", Regex::new(r"\banniversary\b").unwrap()),
        ]
    })
}

fn parens_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"\s*[\[(][^\])]*[\])]").unwrap())
}

fn non_song_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"\b(reaction|tutorial|interview|documentary|review|behind the scenes)\b")
            .unwrap()
    })
}

fn catalog_qualifier_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r#"(?iu)\s*(?:-\s*from\s+(?:["“][^"”]+["”]|.+?)|[\[(]\s*from\s+(?:["“][^"”]+["”]|[^\])]+)\s*[\])]|\|\s*[^|]+$)"#).unwrap()
    })
}

fn feat_re() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?iu)\s*[\[(](?:feat(?:uring)?\.?|ft\.?|with)\s+([^\])]+)[\])]").unwrap()
    })
}

pub fn normalize(value: &str) -> String {
    let decomposed: String = value
        .nfkd()
        .filter(|c| !('\u{0300}'..='\u{036f}').contains(c))
        .collect();
    let lower = decomposed.to_lowercase();
    let mut cleaned = String::with_capacity(lower.len());
    for ch in lower.chars() {
        match ch {
            '\'' | '\u{2019}' => {}
            '-' | '\u{2013}' | '\u{2014}' | '_' | '/' | '|' | '&' => cleaned.push(' '),
            c if c.is_alphanumeric() || c == ' ' => cleaned.push(c),
            _ => cleaned.push(' '),
        }
    }
    cleaned.split_whitespace().collect::<Vec<_>>().join(" ")
}

/// Transliterate any script (Cyrillic, CJK, Devanagari, Korean, Arabic, Greek, etc.)
/// to normalized ASCII so cross-script artist/title pairs like "фрози" vs "Frozy"
/// or "飯卡" vs "饭卡" match cleanly!
pub fn transliterate_ascii(value: &str) -> String {
    normalize(&deunicode(value))
}

fn strip_catalog_qualifier(value: &str) -> String {
    catalog_qualifier_re().replace_all(value, " ").trim().to_string()
}

pub fn version_markers(value: &str) -> Vec<&'static str> {
    let text = normalize(value);
    version_patterns()
        .iter()
        .filter(|(_, re)| re.is_match(&text))
        .map(|(name, _)| *name)
        .collect()
}

fn canonical_title(value: &str, credited_artists: &[String]) -> String {
    let mut title = strip_catalog_qualifier(value);
    if let Some(caps) = feat_re().captures(&title.clone()) {
        let credit = normalize(&caps[1]);
        let known = credited_artists.iter().any(|a| {
            let na = normalize(a);
            !na.is_empty() && (credit.contains(&na) || na.contains(&credit))
        });
        if known {
            title = title.replace(&caps[0], " ");
        }
    }
    strip_catalog_qualifier(&title)
}

fn feature_agnostic_title(value: &str) -> String {
    let stripped = strip_catalog_qualifier(value);
    feat_re().replace_all(&stripped, " ").trim().to_string()
}

fn tokens(value: &str) -> Vec<String> {
    let generic: HashSet<&str> = GENERIC_WORDS.iter().copied().collect();
    let mut seen = HashSet::new();
    normalize(value)
        .split_whitespace()
        .filter(|t| !t.is_empty() && !generic.contains(*t))
        .filter_map(|t| {
            let s = t.to_string();
            if seen.insert(s.clone()) {
                Some(s)
            } else {
                None
            }
        })
        .collect()
}

fn token_similarity(first: &str, second: &str) -> f64 {
    let left = tokens(first);
    let right = tokens(second);
    if left.is_empty() || right.is_empty() {
        return 0.0;
    }
    let right_set: HashSet<&str> = right.iter().map(|s| s.as_str()).collect();
    let overlap = left.iter().filter(|t| right_set.contains(t.as_str())).count() as f64;
    (overlap / left.len() as f64 + overlap / right.len() as f64) / 2.0
}

fn raw_text_similarity(left: &str, right: &str) -> f64 {
    if left.is_empty() || right.is_empty() {
        return 0.0;
    }
    if left == right {
        return 1.0;
    }
    let contained = left.chars().count() >= 3
        && right.chars().count() >= 3
        && (left.contains(right) || right.contains(left));
    let contain_score: f64 = if contained { 0.96 } else { 0.0 };
    let tok = token_similarity(left, right);
    let lev = strsim::normalized_levenshtein(left, right);
    let jw = if left.chars().count() >= 3 && right.chars().count() >= 3 {
        strsim::jaro_winkler(left, right) * 0.95
    } else {
        0.0
    };
    contain_score.max(tok).max(lev).max(jw)
}

pub fn text_similarity(first: &str, second: &str) -> f64 {
    let left = normalize(first);
    let right = normalize(second);
    let direct = raw_text_similarity(&left, &right);

    // Cross-script transliteration comparison (fixes Cyrillic/CJK/Devanagari/etc. vs Latin)
    let left_ascii = transliterate_ascii(first);
    let right_ascii = transliterate_ascii(second);
    let translit = if !left_ascii.is_empty() && !right_ascii.is_empty() {
        raw_text_similarity(&left_ascii, &right_ascii) * 0.98
    } else {
        0.0
    };

    direct.max(translit)
}

fn candidate_artists(candidate: &MatchCandidate) -> Vec<String> {
    let raw: Vec<&str> = if !candidate.artists.is_empty() {
        candidate.artists.iter().map(|s| s.as_str()).collect()
    } else {
        [
            candidate.artist.as_deref(),
            candidate.uploader.as_deref(),
            Some(candidate.title.as_str()),
        ]
        .into_iter()
        .flatten()
        .collect()
    };
    let mut seen = HashSet::new();
    raw.into_iter()
        .map(normalize)
        .filter(|s| !s.is_empty() && seen.insert(s.clone()))
        .collect()
}

fn is_known_music_label(uploader: &str) -> bool {
    let norm = normalize(uploader);
    KNOWN_MUSIC_LABELS
        .iter()
        .any(|label| norm == *label || norm.contains(label))
}

fn contains_whole_words(needle: &str, haystack: &str) -> bool {
    if needle.is_empty() || haystack.is_empty() {
        return false;
    }
    let padded_needle = format!(" {needle} ");
    let padded_hay = format!(" {haystack} ");
    padded_hay.contains(&padded_needle)
}

/// Checks if a single folded artist credit string (e.g. "Velmar und Misdemeanor" or
/// "Drake feat. Rihanna") contains all expected artists with only join words left over.
fn folded_multi_artist_score(expected: &[String], single_actual: &str) -> f64 {
    if expected.len() < 2 || single_actual.is_empty() {
        return 0.0;
    }
    if !contains_whole_words(&expected[0], single_actual) {
        return 0.0;
    }
    let mut by_len: Vec<&str> = expected.iter().map(|s| s.as_str()).collect();
    // Longest first prevents "alpha" from breaking up "alpha bravo"
    by_len.sort_by(|a, b| b.len().cmp(&a.len()));

    let mut leftover = format!(" {single_actual} ");
    let mut matched = 0usize;
    for artist in &by_len {
        let token = format!(" {artist} ");
        if leftover.contains(&token) {
            leftover = leftover.replacen(&token, " ", 1);
            matched += 1;
        }
    }
    if matched == 0 {
        return 0.0;
    }
    let join_set: HashSet<&str> = ARTIST_JOIN_WORDS.iter().copied().collect();
    let extra_words = leftover
        .split_whitespace()
        .filter(|w| !join_set.contains(*w))
        .count();
    let coverage = matched as f64 / expected.len() as f64;
    if extra_words == 0 {
        coverage
    } else {
        (coverage * 0.85).min(0.84)
    }
}

fn artist_similarity(track: &TrackIdentity, candidate: &MatchCandidate) -> f64 {
    let mut expected: Vec<String> = Vec::new();
    let mut seen = HashSet::new();
    for a in std::iter::once(&track.primary_artist).chain(track.artists.iter()) {
        let n = normalize(a);
        if !n.is_empty() && seen.insert(n.clone()) {
            expected.push(n);
        }
    }
    let actual = candidate_artists(candidate);
    if expected.is_empty() || actual.is_empty() {
        return 0.0;
    }

    // SpotDL-inspired folded multi-artist check: e.g. ["velmar", "misdemeanor"] vs ["velmar und misdemeanor"]
    if expected.len() > 1 && actual.len() == 1 {
        let folded = folded_multi_artist_score(&expected, &actual[0]);
        if folded >= 0.99 {
            return 1.0;
        }
    }

    // Also inspect candidate title when uploader is a label (e.g. T-Series / Sony Music)
    // or when featured artists are placed in the title ("Artist A - Song (feat. Artist B)").
    let title_norm = normalize(&candidate.title);
    let title_ascii = transliterate_ascii(&candidate.title);
    let is_label = candidate
        .uploader
        .as_deref()
        .map(is_known_music_label)
        .unwrap_or(false)
        || actual.iter().any(|a| is_known_music_label(a));

    let base_title_norm = normalize(&feature_agnostic_title(&track.title));
    let title_without_song = if !base_title_norm.is_empty() && contains_whole_words(&base_title_norm, &title_norm) {
        format!(" {title_norm} ").replacen(&format!(" {base_title_norm} "), " ", 1)
    } else {
        // Only scan after a join word when the base title isn't directly removable
        let words: Vec<&str> = title_norm.split_whitespace().collect();
        let join_set: HashSet<&str> = ARTIST_JOIN_WORDS.iter().copied().collect();
        match words.iter().position(|w| join_set.contains(*w)) {
            Some(idx) => format!(" {} ", words[idx + 1..].join(" ")),
            None => String::new(),
        }
    };
    let main_artist = &expected[0];
    let title_other_artists = format!(" {title_without_song} ")
        .replacen(&format!(" {main_artist} "), " ", 1);

    let best_for = |idx: usize, artist: &str| -> f64 {
        let artist_ascii = transliterate_ascii(artist);
        let mut best = actual
            .iter()
            .map(|val| {
                let target_val = if idx > 0
                    && !contains_whole_words(main_artist, artist)
                    && contains_whole_words(main_artist, val)
                    && val != artist
                {
                    let stripped = format!(" {val} ")
                        .replacen(&format!(" {main_artist} "), " ", 1);
                    stripped.trim().to_string()
                } else {
                    val.clone()
                };
                if target_val.is_empty() {
                    return 0.0;
                }
                if contains_whole_words(artist, &target_val) {
                    1.0
                } else {
                    text_similarity(artist, &target_val)
                }
            })
            .fold(0.0_f64, f64::max);

        // If candidate uploader is a major label and the artist appears in the video title,
        // recover strong artist evidence!
        if best < 0.85
            && is_label
            && (contains_whole_words(artist, &title_norm)
                || (!artist_ascii.is_empty()
                    && artist_ascii.len() >= 3
                    && contains_whole_words(&artist_ascii, &title_ascii)))
        {
            best = best.max(0.88);
        }

        // SpotDL fixup: for featured artists (idx > 0), accept whole-word match in title remainder
        // after removing both the song title and the main artist (guards "khalid" in "dj khalid").
        if idx > 0 && best < 0.85 && !title_other_artists.trim().is_empty() {
            let hay = if contains_whole_words(main_artist, artist) {
                title_without_song.trim()
            } else {
                title_other_artists.trim()
            };
            if contains_whole_words(artist, hay) {
                best = best.max(0.90);
            }
        }
        best
    };

    let primary = best_for(0, &expected[0]);
    let credited = expected
        .iter()
        .enumerate()
        .map(|(i, a)| best_for(i, a))
        .sum::<f64>()
        / expected.len() as f64;
    0.7 * primary + 0.3 * credited
}

pub fn duration_similarity(expected: Option<u64>, actual: Option<u64>) -> Option<f64> {
    let (e, a) = (expected?, actual?);
    if e == 0 || a == 0 {
        return None;
    }
    let diff = e.abs_diff(a) as f64;
    Some((-0.1 * diff).exp())
}

fn incompatible_versions(track: &TrackIdentity, candidate: &MatchCandidate) -> Vec<&'static str> {
    let expected: HashSet<&str> = version_markers(&track.title).into_iter().collect();
    let actual: HashSet<&str> = version_markers(&candidate.title).into_iter().collect();
    let required: HashSet<&str> = [
        "remix",
        "refix",
        "live",
        "acoustic",
        "cover",
        "instrumental",
        "karaoke",
        "slowed",
        "sped-up",
        "reverb",
        "bassboost",
        "acapella",
        "nightcore",
        "8d",
        "clean",
        "demo",
        "extended",
        "edit",
        "anniversary",
    ]
    .into_iter()
    .collect();

    let mut conflicts = Vec::new();
    for m in &actual {
        if !expected.contains(m) {
            conflicts.push(*m);
        }
    }
    for m in &expected {
        if required.contains(m) && !actual.contains(m) {
            conflicts.push(*m);
        }
    }
    conflicts
}

fn authoritative_owner(track: &TrackIdentity, candidate: &MatchCandidate) -> bool {
    let owner = normalize(
        candidate
            .uploader
            .as_deref()
            .or(candidate.artist.as_deref())
            .unwrap_or_default(),
    );
    if owner.is_empty() {
        return false;
    }
    std::iter::once(&track.primary_artist)
        .chain(track.artists.iter())
        .any(|a| {
            let na = normalize(a);
            if na.is_empty() {
                return false;
            }
            owner == na
                || owner == format!("{na} topic")
                || owner == format!("{na} vevo")
                || owner == format!("{na} official")
                || owner == format!("{na} official channel")
                || owner == format!("{na} music")
        })
}

pub fn evaluate_candidate(track: &TrackIdentity, candidate: &MatchCandidate) -> CandidateEvaluation {
    let mut rejection_reasons: Vec<String> = Vec::new();
    let artists = candidate_artists(candidate);
    if candidate.title.trim().is_empty() || artists.is_empty() {
        rejection_reasons.push("MISSING_IDENTITY".into());
    }
    if let (Some(ti), Some(ci)) = (&track.isrc, &candidate.isrc) {
        if !ti.eq_ignore_ascii_case(ci) {
            rejection_reasons.push("ISRC_CONFLICT".into());
        }
    }
    let mut version_conflicts = incompatible_versions(track, candidate);
    if track.explicit == Some(true) && candidate.explicit == Some(false) {
        rejection_reasons.push("EXPLICIT_CONFLICT".into());
    }

    let duration_diff = match (track.duration, candidate.duration) {
        (Some(e), Some(a)) => Some(e.abs_diff(a)),
        _ => None,
    };

    let expected_title = canonical_title(&track.title, &track.artists);
    let actual_title = canonical_title(&candidate.title, &track.artists);
    let mut title = text_similarity(&expected_title, &actual_title)
        .max(text_similarity(
            &feature_agnostic_title(&track.title),
            &feature_agnostic_title(&candidate.title),
        ));
    // Handle `"Artist | Song Title (Official Music Video)"` titles where `|` precedes the song title
    // rather than trailing a catalog suffix (`"Song | Movie | Label"`).
    if candidate.title.contains('|') && title < 0.85 {
        for seg in candidate.title.split('|') {
            let trimmed = seg.trim();
            if trimmed.is_empty() {
                continue;
            }
            let cleaned_seg = canonical_title(trimmed, &track.artists);
            let seg_sim = text_similarity(&expected_title, &cleaned_seg)
                .max(text_similarity(&feature_agnostic_title(&track.title), &feature_agnostic_title(trimmed)));
            title = title.max(seg_sim);
        }
    }

    // Handle subtitle qualifiers like `"Why This Kolaveri Di? - The Soup of Love"` vs
    // `"3 - Why This Kolaveri Di Official Video | ..."` or `"Parish - Orenji Remix"` vs
    // `"Friday Night Funkin' - Parish (Mid-Fight Masses Mod) [Future Funk Remix]"`.
    // Version conflicts remain strictly evaluated on the FULL original titles below.
    if title < 0.85 && (track.title.contains(" - ") || candidate.title.contains(" - ") || candidate.title.contains('|')) {
        let is_owner_for_seg = authoritative_owner(track, candidate);
        let core_expected = track
            .title
            .split(" - ")
            .next()
            .map(|s| canonical_title(s.trim(), &track.artists))
            .unwrap_or_default();
        let expected_norm = normalize(&core_expected);
        let expected_ok = expected_norm.len() >= 5
            && (expected_norm.split_whitespace().count() >= 2
                || (is_owner_for_seg && duration_diff.map(|d| d <= 3).unwrap_or(false)));
        if expected_ok {
            let cand_parts: Vec<&str> = candidate
                .title
                .split('|')
                .flat_map(|s| s.split(" - "))
                .map(str::trim)
                .filter(|s| !s.is_empty())
                .collect();
            for part in cand_parts {
                let cleaned_part = canonical_title(part, &track.artists);
                let part_sim = text_similarity(&core_expected, &cleaned_part)
                    .max(text_similarity(&core_expected, &feature_agnostic_title(part)));
                // Also handle `"Parish (Mid-Fight Masses Mod) [Future Funk Remix]"` where
                // removing parenthetical/bracket tags reveals the exact base song title.
                let bare_part = parens_re().replace_all(&cleaned_part, " ").trim().to_string();
                let bare_sim = if bare_part.len() >= 5 {
                    text_similarity(&core_expected, &bare_part)
                } else {
                    0.0
                };
                let best_seg = part_sim.max(bare_sim);
                if best_seg >= 0.85 {
                    title = title.max(best_seg * 0.96);
                }
            }
        }
    }

    // Some artists (e.g. guitar/piano cover creators like Kfir Ochaion, Friedrich Habetler Music,
    // MattyyyM) publish their own recording to Spotify without "Cover" in the title while titling
    // their official YouTube upload "... Cover by <Artist>". Allow "cover" ONLY when the channel
    // is the authoritative Spotify artist itself, the title matches strongly, and duration is close.
    let is_owner = authoritative_owner(track, candidate);
    if is_owner
        && title >= 0.85
        && duration_diff.map(|d| d <= 15).unwrap_or(false)
        && version_conflicts.iter().all(|m| *m == "cover")
    {
        version_conflicts.retain(|m| *m != "cover");
    }

    // Similarly, when Spotify appends style descriptors ("- acoustic instrumental", "- A Cappella")
    // that the artist's OWN channel or Topic upload omits from its title, allow those omitted
    // expected markers ONLY when the channel is authoritative, title matches strongly, duration is
    // within 2s, and the candidate introduces ZERO conflicting markers of its own.
    if is_owner
        && title >= 0.90
        && duration_diff.map(|d| d <= 2).unwrap_or(false)
    {
        let actual_markers: HashSet<&str> = version_markers(&candidate.title).into_iter().collect();
        let expected_markers: HashSet<&str> = version_markers(&track.title).into_iter().collect();
        let only_omitted_style_descriptors = version_conflicts.iter().all(|m| {
            matches!(*m, "acoustic" | "instrumental" | "acapella")
                && expected_markers.contains(m)
                && !actual_markers.contains(m)
        });
        if only_omitted_style_descriptors {
            version_conflicts.clear();
        }
    }

    if !version_conflicts.is_empty() {
        rejection_reasons.push("VERSION_CONFLICT".into());
    }

    let measured_artist = artist_similarity(track, candidate);

    // Structured song cross-script / localized catalog recovery:
    // If YTM returns a structured song with exact/near-exact title (>= 0.90) and
    // duration within 3 seconds, or Odesli cross-platform catalog links it directly,
    // recover localized artist aliases (e.g. "фрози" vs "Frozy", "飯卡" vs "饭卡").
    let localized_catalog_recovery = candidate.result_type == "song"
        && title >= 0.85
        && duration_diff.map(|d| d <= 3).unwrap_or(false)
        && (measured_artist >= 0.35 || candidate.odesli_linked);

    // Regional / independent record label recovery (e.g. Punjabi/indie channels not in
    // KNOWN_MUSIC_LABELS): when title matches strongly (>= 0.90), duration matches tightly
    // (<= 5s), there is no version conflict, and the credited artist(s) appear as whole words
    // inside the video title (e.g. "Yeh Baby (AUDIO SONG) Garry Sandhu | Fresh Media Records").
    let label_title_artist_recovery = version_conflicts.is_empty()
        && title >= 0.90
        && duration_diff.map(|d| d <= 5).unwrap_or(false)
        && !non_song_re().is_match(&normalize(&candidate.title))
        && {
            let title_norm = normalize(&candidate.title);
            let title_ascii = transliterate_ascii(&candidate.title);
            let pa_norm = normalize(&track.primary_artist);
            let pa_ascii = transliterate_ascii(&track.primary_artist);
            let primary_in_title = (!pa_norm.is_empty() && contains_whole_words(&pa_norm, &title_norm))
                || (!pa_ascii.is_empty()
                    && pa_ascii.len() >= 3
                    && contains_whole_words(&pa_ascii, &title_ascii));
            primary_in_title
        };

    let artist = if is_owner {
        measured_artist.max(0.92)
    } else if localized_catalog_recovery {
        measured_artist.max(0.86)
    } else if label_title_artist_recovery {
        measured_artist.max(0.88)
    } else {
        measured_artist
    };

    // Tiered duration limit: strict for songs, slightly more generous for official videos
    // (especially major-label lyrical/music videos with intros/outros) when title + artist are strong.
    let base_duration_limit = track.duration.map(|d| (d as f64 * 0.08).max(12.0) as u64);
    let is_label_uploader = candidate
        .uploader
        .as_deref()
        .map(is_known_music_label)
        .unwrap_or(false);
    let duration_limit = match base_duration_limit {
        Some(limit) if candidate.result_type != "song" && title >= 0.90 && is_label_uploader && artist >= 0.78 => {
            Some(limit.max(30))
        }
        Some(limit) if candidate.result_type != "song" && title >= 0.90 && artist >= 0.85 => {
            Some(limit.max(25))
        }
        other => other,
    };
    if let (Some(diff), Some(limit)) = (duration_diff, duration_limit) {
        if diff > limit {
            rejection_reasons.push("DURATION_MISMATCH".into());
        }
    }

    if title < 0.60 {
        rejection_reasons.push("TITLE_MISMATCH".into());
    }
    if artist < 0.68 {
        rejection_reasons.push("ARTIST_MISMATCH".into());
    }
    if candidate.result_type == "generic-video" && non_song_re().is_match(&normalize(&candidate.title))
    {
        rejection_reasons.push("NON_SONG_CONTENT".into());
    }

    let measured_duration = duration_similarity(track.duration, candidate.duration);
    let duration = if candidate.result_type == "song"
        && title >= 0.92
        && artist >= 0.85
        && duration_diff
            .zip(duration_limit)
            .map(|(d, l)| d <= l)
            .unwrap_or(false)
    {
        Some(measured_duration.unwrap_or(0.0).max(0.78))
    } else if candidate.result_type != "song"
        && is_label_uploader
        && title >= 0.95
        && artist >= 0.78
        && duration_diff
            .zip(duration_limit)
            .map(|(d, l)| d <= l)
            .unwrap_or(false)
    {
        // Official label music/lyrical videos often include 15–30s intros or credits.
        Some(measured_duration.unwrap_or(0.0).max(0.65))
    } else {
        measured_duration
    };

    let album = match (&track.album, &candidate.album) {
        (Some(ta), Some(ca)) if !ta.is_empty() && !ca.is_empty() => Some(text_similarity(ta, ca)),
        _ => None,
    };

    let mut weighted: Vec<(f64, f64)> = vec![(title, 0.42), (artist, 0.33)];
    if let Some(d) = duration {
        weighted.push((d, 0.20));
    }
    if let Some(a) = album {
        weighted.push((a, 0.05));
    }
    let total_w: f64 = weighted.iter().map(|(_, w)| *w).sum();
    let identity = if total_w > 0.0 {
        weighted.iter().map(|(v, w)| v * w).sum::<f64>() / total_w
    } else {
        0.0
    };

    let isrc_match = match (&track.isrc, &candidate.isrc) {
        (Some(ti), Some(ci)) => ti.eq_ignore_ascii_case(ci),
        _ => false,
    };

    let source_tie_break = if candidate.odesli_linked && candidate.result_type == "song" {
        0.015
    } else if candidate.odesli_linked {
        0.010
    } else if candidate.result_type == "song" {
        0.006
    } else if candidate.verified {
        0.003
    } else {
        0.0
    };

    let raw_score = ((identity + source_tie_break).min(1.0) * 1000.0).round() / 10.0;
    let final_score = if isrc_match && rejection_reasons.is_empty() {
        100.0
    } else {
        raw_score
    };

    let confidence = if final_score >= 90.0 {
        "very-high"
    } else if final_score >= 82.0 {
        "high"
    } else {
        "low"
    }
    .to_string();

    CandidateEvaluation {
        candidate: candidate.clone(),
        score: final_score,
        confidence,
        accepted: rejection_reasons.is_empty(),
        rejection_reasons,
        evidence: MatchEvidence {
            title,
            artist,
            duration,
            album,
            isrc_match,
            odesli_linked: candidate.odesli_linked,
            duration_diff,
        },
    }
}

pub fn same_recording(track: &TrackIdentity, first: &MatchCandidate, second: &MatchCandidate) -> bool {
    let first_eval = evaluate_candidate(track, first);
    let second_eval = evaluate_candidate(track, second);
    if !first_eval.accepted || !second_eval.accepted {
        return false;
    }
    if first_eval.evidence.title < 0.70 || second_eval.evidence.title < 0.70 {
        return false;
    }
    if version_markers(&first.title) != version_markers(&second.title) {
        return false;
    }
    if first_eval.evidence.artist < 0.78 || second_eval.evidence.artist < 0.78 {
        return false;
    }
    match (first.duration, second.duration) {
        (Some(a), Some(b)) => a.abs_diff(b) <= 4,
        _ => true,
    }
}

pub fn rank_candidates(track: &TrackIdentity, candidates: &[MatchCandidate]) -> Vec<CandidateEvaluation> {
    let mut evaluated: Vec<(usize, CandidateEvaluation)> = candidates
        .iter()
        .enumerate()
        .map(|(i, c)| (i, evaluate_candidate(track, c)))
        .filter(|(_, e)| e.accepted)
        .collect();
    evaluated.sort_by(|(ia, a), (ib, b)| {
        b.score
            .partial_cmp(&a.score)
            .unwrap_or(std::cmp::Ordering::Equal)
            .then_with(|| ia.cmp(ib))
    });
    evaluated.into_iter().map(|(_, e)| e).collect()
}

/// Safe final fallback that surfaces 1–3 high-relevance candidates for the user's
/// Choice Modal when strict auto-matching cannot verify artist metadata (e.g. kanji
/// vs. romaji artist names, indie OST reuploads, or alternate remix/instrumental tags).
/// Never auto-downloads — the user explicitly picks one.
pub fn user_choice_candidates(
    track: &TrackIdentity,
    candidates: &[MatchCandidate],
) -> Vec<CandidateEvaluation> {
    static BAD_AUDIO_RE: OnceLock<Regex> = OnceLock::new();
    let bad_audio_re = BAD_AUDIO_RE.get_or_init(|| {
        Regex::new(r"(?i)\b(slowed|sped\s*up|speed\s*up|reverb|nightcore|bass\s*boost(?:ed)?|8d|reaction|tutorial|interview|review|1\s*hour|loop|sings?\s+it)\b").unwrap()
    });
    let expected_lower = track.title.to_lowercase();
    let expect_karaoke_or_inst = expected_lower.contains("instrumental")
        || expected_lower.contains("karaoke")
        || track.title.contains("カラオケ")
        || track.title.contains("オフボーカル");

    let mut out: Vec<CandidateEvaluation> = candidates
        .iter()
        .filter(|c| !c.video_id.is_empty() && !c.title.trim().is_empty())
        .filter(|c| {
            let ct = c.title.to_lowercase();
            // Reject audio-alteration traps and fan "but X sings it" re-sings unless explicitly requested.
            if bad_audio_re.is_match(&ct) && !bad_audio_re.is_match(&expected_lower) {
                return false;
            }
            if !expect_karaoke_or_inst && (ct.contains("karaoke") || ct.contains("カラオケ")) {
                return false;
            }
            true
        })
        .filter_map(|c| {
            let ev = evaluate_candidate(track, c);
            if ev.rejection_reasons.iter().any(|r| {
                matches!(
                    r.as_str(),
                    "MISSING_IDENTITY" | "ISRC_CONFLICT" | "EXPLICIT_CONFLICT" | "NON_SONG_CONTENT" | "DURATION_MISMATCH"
                )
            }) {
                return None;
            }
            let dd = ev.evidence.duration_diff.unwrap_or(u64::MAX);
            let strict_dur_ok = match track.duration {
                Some(d) => dd <= ((d as f64 * 0.08).max(6.0).round() as u64).min(15),
                None => true,
            };
            if !strict_dur_ok {
                return None;
            }
            let is_owner = authoritative_owner(track, c);
            // Case 1: Strong title match + tight duration (cross-script artist or OST reupload).
            let title_match_ok = ev.evidence.title >= 0.80 && dd <= 10;
            // Case 2: Authoritative artist channel / Topic upload within 2s (e.g. JP kanji vs romaji title).
            let owner_exact_dur_ok = is_owner && dd <= 2 && ev.evidence.artist >= 0.90;
            if title_match_ok || owner_exact_dur_ok {
                Some(ev)
            } else {
                None
            }
        })
        .collect();

    // Sort best user choices first: exact/near-exact duration, authoritative/song type, title+score.
    out.sort_by(|a, b| {
        let rank_key = |ev: &CandidateEvaluation| {
            let owner = if authoritative_owner(track, &ev.candidate) { 1 } else { 0 };
            let song = if ev.candidate.result_type == "song" { 1 } else { 0 };
            let exact_t = if ev.evidence.title >= 0.90 { 1 } else { 0 };
            let inv_dd = 1000.0 - (ev.evidence.duration_diff.unwrap_or(999) as f64);
            (owner, exact_t, song, (inv_dd * 10.0) as i64, (ev.score * 10.0) as i64)
        };
        rank_key(b).cmp(&rank_key(a))
    });
    out.truncate(3);
    out
}

pub fn confident_match(track: &TrackIdentity, candidates: &[MatchCandidate]) -> Option<CandidateEvaluation> {
    let ranked = rank_candidates(track, candidates);
    let best = ranked.first()?;
    let runner_up = ranked.get(1);

    let min_score = if best.candidate.odesli_linked && best.candidate.result_type == "song" {
        80.0
    } else if best.candidate.result_type == "song" {
        82.0
    } else {
        84.0
    };

    if best.score < min_score {
        return None;
    }
    if best.evidence.isrc_match || best.evidence.odesli_linked {
        return Some(best.clone());
    }
    let structured_or_owned = best.candidate.result_type == "song"
        || authoritative_owner(track, &best.candidate)
        || (best.candidate.result_type == "video"
            && best
                .candidate
                .uploader
                .as_deref()
                .map(is_known_music_label)
                .unwrap_or(false)
            && (best.evidence.artist >= 0.85
                || (best.evidence.title >= 0.95 && best.evidence.artist >= 0.78)))
        || (best.evidence.title >= 0.90
            && best.evidence.artist >= 0.88
            && best.evidence.duration_diff.map(|d| d <= 5).unwrap_or(false));
    if !structured_or_owned && runner_up.is_none() {
        return None;
    }
    match runner_up {
        None => Some(best.clone()),
        Some(second) => {
            if best.score - second.score >= 2.5
                || same_recording(track, &best.candidate, &second.candidate)
                || (best.candidate.result_type == "song" && second.candidate.result_type != "song")
            {
                Some(best.clone())
            } else {
                None
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_candidate(
        id: &str,
        result_type: &str,
        title: &str,
        artists: &[&str],
        duration: Option<u64>,
    ) -> MatchCandidate {
        MatchCandidate {
            video_id: id.into(),
            url: format!("https://www.youtube.com/watch?v={id}"),
            result_type: result_type.into(),
            title: title.into(),
            artists: artists.iter().map(|s| s.to_string()).collect(),
            artist: artists.first().map(|s| s.to_string()),
            uploader: artists.first().map(|s| s.to_string()),
            album: None,
            duration,
            explicit: None,
            isrc: None,
            verified: result_type == "song",
            odesli_linked: false,
            search_stage: None,
        }
    }

    #[test]
    fn matches_cyrillic_to_latin_transliterated_artist() {
        // Real track #15 from baseline that previously FAILED with ARTIST_MISMATCH!
        let track = TrackIdentity {
            track_id: "1EwIdgeVfiXTIDfFHpgqfI".into(),
            title: "kompa pasión".into(),
            artist: "фрози".into(),
            artists: vec!["фрози".into()],
            primary_artist: "фрози".into(),
            album: None,
            duration: Some(148),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let candidates = vec![
            sample_candidate("KXTyCbyAdUo", "generic-video", "kompa pasión (sped up)", &["фрози"], Some(128)),
            sample_candidate("gNYepazLmAI", "generic-video", "kompa pasión (slowed)", &["фрози"], Some(174)),
            sample_candidate("KM1LU0qbb9U", "song", "kompa pasión", &["Frozy"], Some(148)),
        ];
        let matched = confident_match(&track, &candidates).expect("should match Frozy song");
        assert_eq!(matched.candidate.video_id, "KM1LU0qbb9U");
        assert!(matched.score >= 85.0);
    }

    #[test]
    fn matches_artist_pipe_title_format() {
        let track = TrackIdentity {
            track_id: "0O45fw2L5vsWpdsOdXwNAR".into(),
            title: "G.O.A.T.".into(),
            artist: "Polyphia".into(),
            artists: vec!["Polyphia".into()],
            primary_artist: "Polyphia".into(),
            album: Some("New Levels New Devils".into()),
            duration: Some(216),
            release_year: Some(2018),
            explicit: Some(false),
            isrc: None,
            thumbnail: None,
        };
        let candidates = vec![
            sample_candidate("9_gkpYORQLU", "video", "Polyphia | G.O.A.T. (Official Music Video)", &["Polyphia"], Some(216)),
        ];
        let matched = confident_match(&track, &candidates).expect("should match Polyphia | G.O.A.T.");
        assert_eq!(matched.candidate.video_id, "9_gkpYORQLU");
        assert!(matched.score >= 90.0);
    }

    #[test]
    fn rejects_slowed_and_sped_up_traps() {
        let track = TrackIdentity {
            track_id: "abc".into(),
            title: "Blinding Lights".into(),
            artist: "The Weeknd".into(),
            artists: vec!["The Weeknd".into()],
            primary_artist: "The Weeknd".into(),
            album: Some("After Hours".into()),
            duration: Some(200),
            release_year: Some(2020),
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let trap = sample_candidate("trap1", "song", "Blinding Lights (Slowed + Reverb)", &["The Weeknd"], Some(200));
        let eval = evaluate_candidate(&track, &trap);
        assert!(!eval.accepted);
        assert!(eval.rejection_reasons.contains(&"VERSION_CONFLICT".to_string()));
    }

    #[test]
    fn matches_bollywood_label_upload() {
        let track = TrackIdentity {
            track_id: "bolly".into(),
            title: "Kesariya (From \"Brahmāstra\")".into(),
            artist: "Pritam, Arijit Singh".into(),
            artists: vec!["Pritam".into(), "Arijit Singh".into()],
            primary_artist: "Pritam".into(),
            album: Some("Brahmāstra".into()),
            duration: Some(268),
            release_year: Some(2022),
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let label_vid = sample_candidate(
            "BddP6PYo2gs",
            "video",
            "Kesariya - Brahmāstra | Ranbir Kapoor | Alia Bhatt | Pritam | Arijit Singh | Amitabh Bhattacharya",
            &["Sony Music India"],
            Some(270),
        );
        let matched = confident_match(&track, &[label_vid]).expect("should match label upload");
        assert_eq!(matched.candidate.video_id, "BddP6PYo2gs");
    }

    #[test]
    fn rejects_bassboosted_reverb_and_acapella_traps() {
        let track = TrackIdentity {
            track_id: "traptest".into(),
            title: "Starboy".into(),
            artist: "The Weeknd".into(),
            artists: vec!["The Weeknd".into()],
            primary_artist: "The Weeknd".into(),
            album: None,
            duration: Some(230),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        for bad_title in [
            "Starboy (Bass Boosted)",
            "Starboy (Reverb)",
            "Starboy (Acapella)",
            "Starboy (8D Audio)",
        ] {
            let trap = sample_candidate("bad1", "song", bad_title, &["The Weeknd"], Some(230));
            let eval = evaluate_candidate(&track, &trap);
            assert!(!eval.accepted, "expected rejection for {bad_title}");
            assert!(eval.rejection_reasons.contains(&"VERSION_CONFLICT".to_string()));
        }
    }

    #[test]
    fn matches_folded_multi_artist_credits_and_title_features() {
        let track = TrackIdentity {
            track_id: "fold".into(),
            title: "Midnight Run".into(),
            artist: "Velmar, Misdemeanor".into(),
            artists: vec!["Velmar".into(), "Misdemeanor".into()],
            primary_artist: "Velmar".into(),
            album: None,
            duration: Some(190),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let folded = sample_candidate("f1", "song", "Midnight Run", &["Velmar und Misdemeanor"], Some(190));
        let eval_folded = evaluate_candidate(&track, &folded);
        assert!(eval_folded.accepted);
        assert!(eval_folded.evidence.artist >= 0.99);

        let title_feat = sample_candidate("f2", "song", "Midnight Run (feat. Misdemeanor)", &["Velmar"], Some(190));
        let eval_feat = evaluate_candidate(&track, &title_feat);
        assert!(eval_feat.accepted);
        assert!(eval_feat.evidence.artist >= 0.95);
    }

    #[test]
    fn guards_against_partial_artist_name_substring_collisions() {
        assert!(!contains_whole_words("drake", "drakebell"));
        assert!(contains_whole_words("drake", "drake bell"));

        // Ensure a featured artist whose name is contained in the main artist
        // isn't falsely double-credited from the title remainder alone.
        let track = TrackIdentity {
            track_id: "coltest".into(),
            title: "Good Vibes".into(),
            artist: "DJ Khalid, Khalid".into(),
            artists: vec!["DJ Khalid".into(), "Khalid".into()],
            primary_artist: "DJ Khalid".into(),
            album: None,
            duration: Some(180),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let cand_without_feat = sample_candidate("c1", "song", "Good Vibes", &["DJ Khalid"], Some(180));
        let eval_without = evaluate_candidate(&track, &cand_without_feat);
        assert!(eval_without.evidence.artist < 0.99);

        let cand_with_feat = sample_candidate(
            "c2",
            "song",
            "Good Vibes (feat. Khalid)",
            &["DJ Khalid"],
            Some(180),
        );
        let eval_with = evaluate_candidate(&track, &cand_with_feat);
        assert!(eval_with.evidence.artist >= eval_without.evidence.artist);
    }

    #[test]
    fn matches_independent_label_audio_upload_and_rejects_refix() {
        let track = TrackIdentity {
            track_id: "4bAimZUcP0JK806hdCuAjt".into(),
            title: "Yeh Baby".into(),
            artist: "Garry Sandhu".into(),
            artists: vec!["Garry Sandhu".into()],
            primary_artist: "Garry Sandhu".into(),
            album: None,
            duration: Some(185),
            release_year: Some(2018),
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let label_audio = sample_candidate(
            "-qRIGtz7Svo",
            "video",
            "Yeh Baby (AUDIO SONG) Garry Sandhu | 👍 2018",
            &["Fresh Media Records"],
            Some(186),
        );
        let refix_cand = sample_candidate(
            "G7RW-KVDeEo",
            "video",
            "Yeah Baby Refix | GarrySandhu | Ft. Shehnaaz Gill | Full Video Song",
            &["Fresh Media Records"],
            Some(193),
        );
        let remix_cand = sample_candidate(
            "aQpSrM-BUvc",
            "video",
            "Yeh Baby (Remix)",
            &["Garry Sandhu"],
            Some(196),
        );
        assert!(!evaluate_candidate(&track, &refix_cand).accepted);
        assert!(!evaluate_candidate(&track, &remix_cand).accepted);
        let matched = confident_match(&track, &[refix_cand, remix_cand, label_audio])
            .expect("should match independent label audio upload");
        assert_eq!(matched.candidate.video_id, "-qRIGtz7Svo");
    }

    #[test]
    fn allows_cover_marker_only_for_authoritative_owner_within_duration() {
        let track = TrackIdentity {
            track_id: "1GD6Sga8h8o799Rl3U6TxE".into(),
            title: "The House of the Rising Sun (Acoustic)".into(),
            artist: "Kfir Ochaion".into(),
            artists: vec!["Kfir Ochaion".into()],
            primary_artist: "Kfir Ochaion".into(),
            album: None,
            duration: Some(200),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let own_cover = sample_candidate(
            "QZQcGxATa9g",
            "video",
            "The Animals - The House of the Rising Sun - Acoustic Guitar Cover by Kfir Ochaion - Furch Guitars",
            &["Kfir Ochaion"],
            Some(203),
        );
        let stranger_cover = sample_candidate(
            "STRANGER111",
            "video",
            "The House of the Rising Sun - Acoustic Guitar Cover by Random Guy",
            &["Random Guy"],
            Some(203),
        );
        assert!(!evaluate_candidate(&track, &stranger_cover).accepted);
        let matched = confident_match(&track, &[stranger_cover, own_cover])
            .expect("should match artist's own cover upload");
        assert_eq!(matched.candidate.video_id, "QZQcGxATa9g");
    }

    #[test]
    fn matches_artist_music_channel_cover_and_omitted_style_descriptors() {
        // Case 1: "Friedrich Habetler Music" channel suffix + own cover
        let giorno = TrackIdentity {
            track_id: "5apwWx6q7SOsHYdCtjNpNE".into(),
            title: "Giorno's Theme - Giorno Approved".into(),
            artist: "Friedrich Habetler".into(),
            artists: vec!["Friedrich Habetler".into()],
            primary_artist: "Friedrich Habetler".into(),
            album: None,
            duration: Some(306),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let giorno_vid = sample_candidate(
            "fOn2uKkcnX8",
            "video",
            "Jojo's Bizarre Adventure - Giorno's Theme (Giorno Approved) | The Ultimate Jojo Cover",
            &["Friedrich Habetler Music"],
            Some(309),
        );
        let matched_g = confident_match(&giorno, &[giorno_vid]).expect("should match Giorno cover");
        assert_eq!(matched_g.candidate.video_id, "fOn2uKkcnX8");

        // Case 2: Authoritative Topic/artist omitting "- A Cappella" / "- acoustic instrumental"
        let dooves = TrackIdentity {
            track_id: "3bEH6tNdI5gvpgK0BpeVgC".into(),
            title: "Kick Buttowski! (From \"Kick Buttowski: Suburban Daredevil\") - A Cappella".into(),
            artist: "Mr Dooves".into(),
            artists: vec!["Mr Dooves".into()],
            primary_artist: "Mr Dooves".into(),
            album: None,
            duration: Some(52),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let dooves_song = sample_candidate(
            "RlLwdm7LVuw",
            "song",
            "Kick Buttowski! (From \"Kick Buttowski: Suburban Daredevil\")",
            &["Mr Dooves"],
            Some(52),
        );
        let matched_d = confident_match(&dooves, &[dooves_song]).expect("should match Mr Dooves Topic song");
        assert_eq!(matched_d.candidate.video_id, "RlLwdm7LVuw");

        // Case 3: Safety check — if Spotify does NOT say "Instrumental", still REJECT instrumental!
        let normal = TrackIdentity {
            track_id: "norm".into(),
            title: "Kick Buttowski!".into(),
            artist: "Mr Dooves".into(),
            artists: vec!["Mr Dooves".into()],
            primary_artist: "Mr Dooves".into(),
            album: None,
            duration: Some(52),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let inst_trap = sample_candidate("inst1", "song", "Kick Buttowski! (Instrumental)", &["Mr Dooves"], Some(52));
        assert!(!evaluate_candidate(&normal, &inst_trap).accepted);
    }

    #[test]
    fn matches_dash_subtitle_and_owner_remix_titles() {
        let parish = TrackIdentity {
            track_id: "2IoGyf5wkcR7ifgiLwcBsb".into(),
            title: "Parish - Orenji Remix".into(),
            artist: "Orenji Music".into(),
            artists: vec!["Orenji Music".into()],
            primary_artist: "Orenji Music".into(),
            album: None,
            duration: Some(257),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let parish_vid = sample_candidate(
            "ex2KvN3C73s",
            "video",
            "Friday Night Funkin' - Parish (Mid-Fight Masses Mod) [Future Funk Remix]",
            &["Orenji Music"],
            Some(257),
        );
        let orig_trap = sample_candidate(
            "orig1",
            "video",
            "Friday Night Funkin' - Parish",
            &["Orenji Music"],
            Some(257),
        );
        assert!(!evaluate_candidate(&parish, &orig_trap).accepted);
        let matched = confident_match(&parish, &[orig_trap, parish_vid])
            .expect("should match Parish remix");
        assert_eq!(matched.candidate.video_id, "ex2KvN3C73s");
    }

    #[test]
    fn matches_major_label_lyrical_video_with_intro_outro() {
        let race = TrackIdentity {
            track_id: "79F3Cm8rSKxKs5l3RxXHIW".into(),
            title: "Race Saanson Ki".into(),
            artist: "Pritam, Sunidhi Chauhan, Neeraj Shridhar, Sameer Anjaan".into(),
            artists: vec![
                "Pritam".into(),
                "Sunidhi Chauhan".into(),
                "Neeraj Shridhar".into(),
                "Sameer Anjaan".into(),
            ],
            primary_artist: "Pritam".into(),
            album: None,
            duration: Some(286),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let lyrical = sample_candidate(
            "t0BYh5stK44",
            "video",
            "Race Saanson Ki Lyrical - Race | Saif Ali Khan, Bipasha Basu, Katrina Kaif & Akshaye Khanna | Pritam",
            &["Tips Official"],
            Some(314),
        );
        let matched = confident_match(&race, &[lyrical]).expect("should match Tips Official lyrical video");
        assert_eq!(matched.candidate.video_id, "t0BYh5stK44");
        assert!(matched.score >= 82.0);
    }

    #[test]
    fn user_choice_candidates_surfaces_cross_script_and_blocks_fan_resings() {
        let nerves = TrackIdentity {
            track_id: "2Jq3am6NfYepg0ndZzIauP".into(),
            title: "Nerves - Anniversary Mix".into(),
            artist: "atsuover, Rageminer".into(),
            artists: vec!["atsuover".into(), "Rageminer".into()],
            primary_artist: "atsuover".into(),
            album: None,
            duration: Some(115),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let fan_resing = sample_candidate(
            "OY6aep8Vz-M",
            "video",
            "FNF: Hazy River | Nerves (Anniversary Mix) but DrukyLight Sings It",
            &["The Smoker"],
            Some(117),
        );
        let ost_upload = sample_candidate(
            "xOS9RS5SAsA",
            "video",
            "Nerves (New/Anniversary Mix) - Hazy River OST",
            &["Yummerッ"],
            Some(120),
        );
        let choices = user_choice_candidates(&nerves, &[fan_resing, ost_upload]);
        assert_eq!(choices.len(), 1);
        assert_eq!(choices[0].candidate.video_id, "xOS9RS5SAsA");

        // Cross-script Japanese artist kanji vs romaji
        let kyun = TrackIdentity {
            track_id: "4we9UnvDfQXOBUZsc9wz8d".into(),
            title: "キュンリアス".into(),
            artist: "Kaede Higuchi".into(),
            artists: vec!["Kaede Higuchi".into()],
            primary_artist: "Kaede Higuchi".into(),
            album: None,
            duration: Some(228),
            release_year: None,
            explicit: None,
            isrc: None,
            thumbnail: None,
        };
        let mv = sample_candidate(
            "wKrb1q5hWWI",
            "video",
            "樋口楓 「キュンリアス」Music Video【TVアニメOP主題歌】",
            &["樋口楓【にじさんじ所属】"],
            Some(229),
        );
        let kyun_choices = user_choice_candidates(&kyun, &[mv]);
        assert_eq!(kyun_choices.len(), 1);
        assert_eq!(kyun_choices[0].candidate.video_id, "wKrb1q5hWWI");
    }
}
