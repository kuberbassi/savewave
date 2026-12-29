"use strict";
var SavewaveCore = (() => {
  var __create = Object.create;
  var __defProp = Object.defineProperty;
  var __getOwnPropDesc = Object.getOwnPropertyDescriptor;
  var __getOwnPropNames = Object.getOwnPropertyNames;
  var __getProtoOf = Object.getPrototypeOf;
  var __hasOwnProp = Object.prototype.hasOwnProperty;
  var __commonJS = (cb, mod) => function __require() {
    try {
      return mod || (0, cb[__getOwnPropNames(cb)[0]])((mod = { exports: {} }).exports, mod), mod.exports;
    } catch (e) {
      throw mod = 0, e;
    }
  };
  var __export = (target, all) => {
    for (var name in all)
      __defProp(target, name, { get: all[name], enumerable: true });
  };
  var __copyProps = (to, from, except, desc) => {
    if (from && typeof from === "object" || typeof from === "function") {
      for (let key of __getOwnPropNames(from))
        if (!__hasOwnProp.call(to, key) && key !== except)
          __defProp(to, key, { get: () => from[key], enumerable: !(desc = __getOwnPropDesc(from, key)) || desc.enumerable });
    }
    return to;
  };
  var __toESM = (mod, isNodeMode, target) => (target = mod != null ? __create(__getProtoOf(mod)) : {}, __copyProps(
    // If the importer is in node compatibility mode or this is not an ESM
    // file that has been converted to a CommonJS file using a Babel-
    // compatible transform (i.e. "__esModule" has not been set), then set
    // "default" to the CommonJS "module.exports" for node compatibility.
    isNodeMode || !mod || !mod.__esModule ? __defProp(target, "default", { value: mod, enumerable: true }) : target,
    mod
  ));
  var __toCommonJS = (mod) => __copyProps(__defProp({}, "__esModule", { value: true }), mod);

  // src/core/spotify/matcher.js
  var require_matcher = __commonJS({
    "src/core/spotify/matcher.js"(exports, module) {
      "use strict";
      var VERSION_PATTERNS = Object.freeze({
        remix: /\bremix\b/u,
        live: /\blive\b|\bconcert\b/u,
        acoustic: /\bacoustic\b/u,
        remaster: /\bremaster(?:ed)?\b/u,
        cover: /\bcover\b/u,
        instrumental: /\binstrumental\b/u,
        karaoke: /\bkaraoke\b/u,
        slowed: /\bslowed\b/u,
        "sped-up": /\bsped\s*up\b|\bspeed\s*up\b/u,
        nightcore: /\bnightcore\b/u,
        "8d": /\b8d\b/u,
        clean: /\bclean(?:\s+version)?\b/u,
        demo: /\bdemo\b/u,
        extended: /\bextended\b/u,
        edit: /\b(?:radio\s+)?edit\b/u,
        anniversary: /\banniversary\b/u
      });
      var NON_SONG_PATTERNS = /\b(reaction|tutorial|interview|documentary|review|behind the scenes)\b/u;
      var GENERIC_WORDS = /* @__PURE__ */ new Set(["official", "audio", "video", "lyrics", "lyric", "visualizer", "hd", "hq"]);
      function normalize2(value) {
        return String(value || "").normalize("NFKD").toLowerCase().replace(/[\u0300-\u036f]/g, "").replace(/[’']/g, "").replace(/[-–—_/|]+/g, " ").replace(/[^\p{L}\p{N} ]/gu, " ").replace(/\s+/g, " ").trim();
      }
      function stripCatalogQualifier(value) {
        return String(value || "").replace(/\s*-\s*from\s+(?:["“][^"”]+["”]|.+?)\s*$/giu, " ").replace(/\s*[\[(]\s*from\s+(?:["“][^"”]+["”]|[^\])]+)\s*[\])]\s*$/giu, " ").trim();
      }
      function versionMarkers2(value) {
        const text = normalize2(value);
        return Object.entries(VERSION_PATTERNS).filter(([, pattern]) => pattern.test(text)).map(([marker]) => marker);
      }
      function versionBaseTitle(value) {
        let title = String(value || "");
        for (const pattern of Object.values(VERSION_PATTERNS)) {
          title = title.replace(new RegExp(`\\s*[\\[(][^\\])]${pattern.source}[^\\])]*[\\])]\\s*$`, "iu"), " ").replace(new RegExp(`\\s*-\\s*[^-]*${pattern.source}.*$`, "iu"), " ");
        }
        return title.trim();
      }
      function canonicalTitle2(value, creditedArtists = []) {
        let title = stripCatalogQualifier(value);
        const credits = title.match(/\s*[\[(](?:feat(?:uring)?\.?|ft\.?|with)\s+([^\])]+)[\])]/iu);
        if (credits) {
          const credit = normalize2(credits[1]);
          const known = creditedArtists.map(normalize2).some((artist) => artist && (credit.includes(artist) || artist.includes(credit)));
          if (known) title = title.replace(credits[0], " ");
        }
        return stripCatalogQualifier(title).trim();
      }
      function featureAgnosticTitle(value) {
        return stripCatalogQualifier(value).replace(/\s*[\[(](?:feat(?:uring)?\.?|ft\.?)\s+[^\])]+[\])]/giu, " ").trim();
      }
      function editSimilarity(first, second) {
        if (first === second) return 1;
        if (!first || !second) return 0;
        let row = Array.from({ length: second.length + 1 }, (_, index) => index);
        for (let i = 1; i <= first.length; i += 1) {
          const next = [i];
          for (let j = 1; j <= second.length; j += 1) {
            next[j] = Math.min(next[j - 1] + 1, row[j] + 1, row[j - 1] + (first[i - 1] === second[j - 1] ? 0 : 1));
          }
          row = next;
        }
        return 1 - row[second.length] / Math.max(first.length, second.length);
      }
      function tokens(value) {
        return [...new Set(normalize2(value).split(" ").filter((token) => token && !GENERIC_WORDS.has(token)))];
      }
      function tokenSimilarity(first, second) {
        const left = tokens(first);
        const right = tokens(second);
        if (!left.length || !right.length) return 0;
        const overlap = left.filter((token) => right.includes(token)).length;
        return (overlap / left.length + overlap / right.length) / 2;
      }
      function textSimilarity2(first, second) {
        const left = normalize2(first);
        const right = normalize2(second);
        const contained = left.length >= 3 && right.length >= 3 && (left.includes(right) || right.includes(left));
        return Math.max(contained ? 0.96 : 0, tokenSimilarity(left, right), editSimilarity(left, right));
      }
      function candidateArtists(candidate) {
        const values = Array.isArray(candidate.artists) && candidate.artists.length ? candidate.artists : [candidate.artist, candidate.author, candidate.uploader, candidate.title];
        return [...new Set(values.map(normalize2).filter(Boolean))];
      }
      function artistSimilarity(track, candidate) {
        const expected = [...new Set([track.primaryArtist, ...track.artists || []].map(normalize2).filter(Boolean))];
        const actual = candidateArtists(candidate);
        if (!expected.length || !actual.length) return 0;
        const bestFor = (artist) => Math.max(...actual.map((value) => value.includes(artist) || artist.includes(value) ? 1 : textSimilarity2(artist, value)), 0);
        const primary = bestFor(expected[0]);
        const credited = expected.reduce((sum, artist) => sum + bestFor(artist), 0) / expected.length;
        return 0.7 * primary + 0.3 * credited;
      }
      function durationSimilarity2(expected, actual) {
        if (!Number.isFinite(expected) || !Number.isFinite(actual) || expected <= 0 || actual <= 0) return null;
        return Math.exp(-0.1 * Math.abs(expected - actual));
      }
      function incompatibleVersions(track, candidate) {
        const expected = new Set(versionMarkers2(track.title));
        const actual = new Set(versionMarkers2(candidate.title));
        const unexpected = [...actual].filter((marker) => !expected.has(marker));
        const requiredMarkers = /* @__PURE__ */ new Set(["remix", "live", "acoustic", "cover", "instrumental", "karaoke", "slowed", "sped-up", "nightcore", "8d", "clean", "demo", "extended", "edit", "anniversary"]);
        const missing = [...expected].filter((marker) => requiredMarkers.has(marker) && !actual.has(marker));
        return [...unexpected, ...missing];
      }
      function authoritativeOwner(track, candidate) {
        const owner = normalize2(candidate.uploader || candidate.author || candidate.artist || "");
        return [...new Set([track.primaryArtist, ...track.artists || []].map(normalize2).filter(Boolean))].some((artist) => owner === artist || owner === `${artist} topic` || owner === `${artist} vevo` || owner === `${artist} official` || owner === `${artist} official channel`);
      }
      function evaluateCandidate2(track, candidate) {
        const rejectionReasons = [];
        const artists = candidateArtists(candidate);
        if (!candidate || !candidate.title || !artists.length) {
          rejectionReasons.push("MISSING_IDENTITY");
        }
        if (track.isrc && candidate.isrc && normalize2(track.isrc) !== normalize2(candidate.isrc)) rejectionReasons.push("ISRC_CONFLICT");
        if (incompatibleVersions(track, candidate).length) rejectionReasons.push("VERSION_CONFLICT");
        if (track.explicit === true && candidate.explicit === false) rejectionReasons.push("EXPLICIT_CONFLICT");
        const durationDiff = Number.isFinite(track.duration) && Number.isFinite(candidate.duration) ? Math.abs(track.duration - candidate.duration) : null;
        const durationLimit = Number.isFinite(track.duration) ? Math.max(12, track.duration * 0.08) : null;
        if (durationDiff !== null && durationLimit !== null && durationDiff > durationLimit) rejectionReasons.push("DURATION_MISMATCH");
        const expectedTitle = canonicalTitle2(track.title, track.artists || []);
        const actualTitle = canonicalTitle2(candidate.title, track.artists || []);
        const title = Math.max(
          textSimilarity2(expectedTitle, actualTitle),
          textSimilarity2(featureAgnosticTitle(track.title), featureAgnosticTitle(candidate.title)),
          ...versionMarkers2(track.title).some((marker) => versionMarkers2(candidate.title).includes(marker)) ? [textSimilarity2(versionBaseTitle(expectedTitle), versionBaseTitle(actualTitle))] : []
        );
        const measuredArtist = artistSimilarity(track, candidate);
        const localizedCatalogIdentity = candidate.resultType === "song" && title >= 0.82 && measuredArtist >= 0.45 && durationDiff !== null && durationDiff <= 3;
        const artist = authoritativeOwner(track, candidate) ? Math.max(measuredArtist, 0.9) : localizedCatalogIdentity ? Math.max(measuredArtist, 0.82) : measuredArtist;
        if (title < 0.6) rejectionReasons.push("TITLE_MISMATCH");
        if (artist < 0.7) rejectionReasons.push("ARTIST_MISMATCH");
        if (candidate.resultType === "generic-video" && NON_SONG_PATTERNS.test(normalize2(candidate.title))) rejectionReasons.push("NON_SONG_CONTENT");
        const measuredDuration = durationSimilarity2(track.duration, candidate.duration);
        const duration = candidate.resultType === "song" && title >= 0.95 && artist >= 0.9 && durationDiff !== null && durationLimit !== null && durationDiff <= durationLimit ? Math.max(measuredDuration || 0, 0.75) : measuredDuration;
        const album = track.album && candidate.album ? textSimilarity2(track.album, candidate.album) : null;
        const weighted = [
          [title, 0.42],
          [artist, 0.33],
          ...duration === null ? [] : [[duration, 0.2]],
          ...album === null ? [] : [[album, 0.05]]
        ];
        const weight = weighted.reduce((sum, item) => sum + item[1], 0);
        const identity = weight ? weighted.reduce((sum, item) => sum + item[0] * item[1], 0) / weight : 0;
        const isrcMatch = Boolean(track.isrc && candidate.isrc && normalize2(track.isrc) === normalize2(candidate.isrc));
        const sourceTieBreak = candidate.resultType === "song" ? 6e-3 : candidate.verified ? 3e-3 : 0;
        const score = Math.round(Math.min(1, identity + sourceTieBreak) * 1e3) / 10;
        return {
          candidate,
          score: isrcMatch && !rejectionReasons.length ? 100 : score,
          confidence: score >= 90 ? "very-high" : score >= 84 ? "high" : "low",
          accepted: rejectionReasons.length === 0,
          rejectionReasons,
          evidence: { title, artist, duration, album, isrcMatch, durationDiff }
        };
      }
      function sameRecording2(track, first, second) {
        if (!first || !second) return false;
        const firstOwner = normalize2(first.uploader || first.author || "");
        const secondOwner = normalize2(second.uploader || second.author || "");
        const structuredTypes = /* @__PURE__ */ new Set(["song", "video"]);
        const hasStructuredResult = structuredTypes.has(first.resultType) || structuredTypes.has(second.resultType);
        if (!hasStructuredResult && (!firstOwner || !secondOwner || firstOwner === secondOwner)) return false;
        const firstEval = evaluateCandidate2(track, first);
        const secondEval = evaluateCandidate2(track, second);
        if (!firstEval.accepted || !secondEval.accepted) return false;
        if (firstEval.evidence.title < 0.7 || secondEval.evidence.title < 0.7) return false;
        if (versionMarkers2(first.title).join("|") !== versionMarkers2(second.title).join("|")) return false;
        if (firstEval.evidence.artist < 0.8 || secondEval.evidence.artist < 0.8) return false;
        return !Number.isFinite(first.duration) || !Number.isFinite(second.duration) || Math.abs(first.duration - second.duration) <= 3;
      }
      function rankCandidates2(track, candidates) {
        return candidates.map((candidate, index) => ({ ...evaluateCandidate2(track, candidate), index })).filter((result) => result.accepted).sort((a, b) => b.score - a.score || a.index - b.index);
      }
      function confidentMatch2(track, candidates) {
        const ranked = rankCandidates2(track, candidates);
        const best = ranked[0];
        const runnerUp = ranked[1];
        if (!best || best.score < 84) return null;
        if (best.evidence.isrcMatch) return best;
        const structuredOrOwned = best.candidate.resultType === "song" || authoritativeOwner(track, best.candidate);
        if (!structuredOrOwned && !runnerUp) return null;
        if (!runnerUp || best.score - runnerUp.score >= 3 || sameRecording2(track, best.candidate, runnerUp.candidate)) return best;
        return null;
      }
      function scoreCandidate2(track, candidate) {
        const result = evaluateCandidate2(track, candidate);
        if (!result.accepted) return Math.min(result.score, 79.9);
        if (!candidate.resultType && !authoritativeOwner(track, candidate)) return Math.min(result.score, 79.9);
        return result.score;
      }
      module.exports = {
        canonicalTitle: canonicalTitle2,
        confidentMatch: confidentMatch2,
        durationSimilarity: durationSimilarity2,
        evaluateCandidate: evaluateCandidate2,
        normalize: normalize2,
        rankCandidates: rankCandidates2,
        sameRecording: sameRecording2,
        scoreCandidate: scoreCandidate2,
        textSimilarity: textSimilarity2,
        versionMarkers: versionMarkers2
      };
    }
  });

  // src/core/spotify/search-runtime.js
  var require_search_runtime = __commonJS({
    "src/core/spotify/search-runtime.js"(exports, module) {
      "use strict";
      var { confidentMatch: confidentMatch2, rankCandidates: rankCandidates2, sameRecording: sameRecording2 } = require_matcher();
      var MAX_STAGE_CANDIDATES = 50;
      var MAX_TOTAL_CANDIDATES = 120;
      function identityQuery2(track, primaryOnly = false) {
        const artists = primaryOnly ? [track.primaryArtist] : track.artists?.length ? track.artists : [track.primaryArtist];
        return `${artists.filter(Boolean).join(", ")} - ${track.title}`.trim();
      }
      function searchStages2(track) {
        const catalogEvidence = [track.album, track.releaseYear].filter(Boolean).join(" ");
        return [
          ...track.isrc ? [{ name: "isrc-song", query: track.isrc, filter: "songs" }] : [],
          { name: "all-artists-song", query: identityQuery2(track), filter: "songs" },
          ...(track.artists || []).filter(Boolean).length > 1 ? [{ name: "primary-artist-song", query: identityQuery2(track, true), filter: "songs" }] : [],
          ...catalogEvidence ? [{ name: "catalog-evidence-song", query: `${identityQuery2(track, true)} ${catalogEvidence}`.trim(), filter: "songs" }] : [],
          { name: "title-first-song", query: `${track.title} ${track.primaryArtist}`.trim(), filter: "songs" },
          { name: "title-only-song", query: track.title, filter: "songs" },
          { name: "music-video", query: identityQuery2(track), filter: "videos" },
          { name: "official-audio-generic", query: `${track.title} ${track.primaryArtist} official audio`.trim(), filter: "generic" },
          { name: "generic-video", query: identityQuery2(track), filter: "generic" },
          { name: "title-first-generic", query: `${track.title} ${track.primaryArtist}`.trim(), filter: "generic" }
        ];
      }
      function dedupeCandidates2(candidates) {
        const seen = /* @__PURE__ */ new Set();
        return candidates.filter((candidate) => {
          if (!candidate || typeof candidate !== "object" || typeof candidate.title !== "string" || !candidate.title.trim() || candidate.title.length > 300) return false;
          const key = candidate.videoId || candidate.id || candidate.url || candidate.sourceUrl;
          if (typeof key !== "string" || !key || key.length > 2048 || seen.has(key)) return false;
          if (candidate.duration !== void 0 && (!Number.isFinite(candidate.duration) || candidate.duration < 1 || candidate.duration > 7200)) return false;
          seen.add(key);
          return true;
        });
      }
      async function resolveSpotifyDecision2(track, adapter) {
        const pool = [];
        let confident = null;
        for (const stage of searchStages2(track)) {
          const response = await adapter.search(stage, track);
          const results = Array.isArray(response) ? response.slice(0, MAX_STAGE_CANDIDATES) : [];
          pool.push(...dedupeCandidates2(results).map((candidate) => ({ ...candidate, searchStage: stage.name })));
          if (pool.length > MAX_TOTAL_CANDIDATES) pool.splice(0, pool.length - MAX_TOTAL_CANDIDATES);
          const candidates = dedupeCandidates2(pool);
          const match = confidentMatch2(track, candidates);
          if (match) {
            confident = match;
            const alternatives = rankCandidates2(track, candidates).map((result) => result.candidate).filter((candidate) => candidate !== match.candidate && sameRecording2(track, match.candidate, candidate)).slice(0, 2);
            const enriched = { ...match, alternatives };
            if (match.evidence.isrcMatch || alternatives.length || stage.filter === "videos" || stage.filter === "generic") return { status: "matched", match: enriched };
          }
          if (confident && stage.filter === "videos") return { status: "matched", match: { ...confident, alternatives: [] } };
        }
        if (confident) return { status: "matched", match: { ...confident, alternatives: [] } };
        const finalCandidates = dedupeCandidates2(pool);
        const finalMatch = confidentMatch2(track, finalCandidates);
        if (finalMatch) return { status: "matched", match: finalMatch };
        const plausible = rankCandidates2(track, finalCandidates).filter((result) => result.score >= 80).slice(0, 2);
        if (plausible.length === 2 && plausible[0].score - plausible[1].score < 3) return { status: "ambiguous", candidates: plausible };
        return { status: "rejected", candidates: plausible };
      }
      async function resolveSpotifySource2(track, adapter) {
        const decision = await resolveSpotifyDecision2(track, adapter);
        return decision.status === "matched" ? decision.match : null;
      }
      module.exports = { dedupeCandidates: dedupeCandidates2, identityQuery: identityQuery2, resolveSpotifyDecision: resolveSpotifyDecision2, resolveSpotifySource: resolveSpotifySource2, searchStages: searchStages2, MAX_STAGE_CANDIDATES, MAX_TOTAL_CANDIDATES };
    }
  });

  // src/core/spotify/youtubeMusic-runtime.js
  var require_youtubeMusic_runtime = __commonJS({
    "src/core/spotify/youtubeMusic-runtime.js"(exports, module) {
      "use strict";
      function textOf(value) {
        if (!value) return "";
        if (typeof value.simpleText === "string") return value.simpleText;
        return (value.runs || []).map((run) => run.text || "").join("").trim();
      }
      function durationSeconds2(value) {
        const parts = String(value || "").trim().split(":").map(Number);
        if (!parts.length || parts.some((part) => !Number.isFinite(part))) return void 0;
        return parts.reduce((seconds, part) => seconds * 60 + part, 0);
      }
      function collectRenderers(value, output = []) {
        if (!value || typeof value !== "object") return output;
        if (value.musicResponsiveListItemRenderer) output.push(value.musicResponsiveListItemRenderer);
        for (const child of Object.values(value)) collectRenderers(child, output);
        return output;
      }
      function subtitleGroups(runs) {
        const groups = [[]];
        for (const run of runs) {
          const value = String(run?.text || "");
          if (value.trim() === "\u2022") groups.push([]);
          else if (value) groups[groups.length - 1].push(value);
        }
        return groups.map((group) => group.join("").trim()).filter(Boolean);
      }
      function parseRenderer(renderer, resultType) {
        const columns = (renderer?.flexColumns || []).map((column) => column?.musicResponsiveListItemFlexColumnRenderer?.text).filter(Boolean);
        const titleRuns = columns[0]?.runs || [];
        const videoId = renderer?.playlistItemData?.videoId || renderer?.navigationEndpoint?.watchEndpoint?.videoId || titleRuns.find((run) => run?.navigationEndpoint?.watchEndpoint?.videoId)?.navigationEndpoint?.watchEndpoint?.videoId;
        const title = textOf(columns[0]);
        const runs = columns.slice(1).flatMap((column) => column.runs || []);
        const artistRuns = runs.filter((run) => {
          const id = run?.navigationEndpoint?.browseEndpoint?.browseId || "";
          const type = run?.navigationEndpoint?.browseEndpoint?.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType || "";
          return id.startsWith("UC") || type.includes("ARTIST");
        });
        const albumRun = runs.find((run) => {
          const id = run?.navigationEndpoint?.browseEndpoint?.browseId || "";
          const type = run?.navigationEndpoint?.browseEndpoint?.browseEndpointContextSupportedConfigs?.browseEndpointContextMusicConfig?.pageType || "";
          return id.startsWith("MPRE") || type.includes("ALBUM");
        });
        const durationRun = runs.map((run) => run.text).find((text) => /^\d{1,2}:\d{2}(?::\d{2})?$/.test(text || ""));
        const groups = subtitleGroups(runs);
        const artists = artistRuns.map((run) => run.text?.trim()).filter(Boolean);
        if (!artists.length && groups[0] && !/^\d[\d,.]*\s*(?:plays|views)?$/iu.test(groups[0])) artists.push(groups[0]);
        if (!videoId || !title || !artists.length) return null;
        const badges = JSON.stringify(renderer.badges || []);
        const fallbackAlbum = resultType === "song" ? groups.find((group, index) => index > 0 && group !== durationRun) : void 0;
        return { videoId, url: `https://www.youtube.com/watch?v=${videoId}`, resultType, title, artists, artist: artists[0], album: albumRun?.text?.trim() || fallbackAlbum, duration: durationSeconds2(durationRun), explicit: badges.includes("MUSIC_EXPLICIT_BADGE") ? true : void 0, verified: resultType === "song" };
      }
      function parseYouTubeMusicResults2(payload, filter) {
        const type = filter === "songs" ? "song" : "video";
        const seen = /* @__PURE__ */ new Set();
        return collectRenderers(payload).map((renderer) => parseRenderer(renderer, type)).filter((candidate) => {
          if (!candidate || seen.has(candidate.videoId)) return false;
          seen.add(candidate.videoId);
          return true;
        }).slice(0, 20);
      }
      module.exports = { durationSeconds: durationSeconds2, parseYouTubeMusicResults: parseYouTubeMusicResults2 };
    }
  });

  // src/core/index.ts
  var index_exports = {};
  __export(index_exports, {
    ERROR_CODES: () => ERROR_CODES,
    MediaEngineError: () => MediaEngineError,
    addHistory: () => addHistory,
    automaticFormatArguments: () => automaticFormatArguments,
    canTransition: () => canTransition,
    canonicalMediaUrl: () => canonicalMediaUrl,
    canonicalTitle: () => canonicalTitle,
    capabilitiesFor: () => capabilitiesFor,
    classifyErrorText: () => classifyErrorText,
    clearHistory: () => clearHistory,
    confidentMatch: () => import_matcher.confidentMatch,
    createDownloadPolicy: () => createDownloadPolicy,
    createMediaEngine: () => createMediaEngine,
    dedupeCandidates: () => import_search_runtime.dedupeCandidates,
    detectRuntime: () => detectRuntime,
    detectSource: () => detectSource,
    durationSeconds: () => import_youtubeMusic_runtime.durationSeconds,
    durationSimilarity: () => import_matcher.durationSimilarity,
    equivalentToken: () => equivalentToken,
    evaluateCandidate: () => import_matcher.evaluateCandidate,
    identityQuery: () => import_search_runtime.identityQuery,
    isAria2Link: () => isAria2Link,
    isMagnetUrl: () => isMagnetUrl,
    isPublicGoogleCloudLink: () => isPublicGoogleCloudLink,
    isStreamManifestUrl: () => isStreamManifestUrl,
    isSupportedInstagramReelUrl: () => isSupportedInstagramReelUrl,
    isTorrentUrl: () => isTorrentUrl,
    isUnavailableSource: () => isUnavailableSource,
    listHistory: () => listHistory,
    mediaFilename: () => mediaFilename,
    messageForError: () => messageForError,
    normalize: () => normalize,
    normalizeError: () => normalizeError,
    normalizeUrl: () => normalizeUrl,
    openExternal: () => openExternal,
    parseCapabilities: () => parseCapabilities,
    parseDownloadJob: () => parseDownloadJob,
    parseDownloadProgress: () => parseDownloadProgress,
    parseDownloadRequest: () => parseDownloadRequest,
    parseEngineStatus: () => parseEngineStatus,
    parseJobId: () => parseJobId,
    parseMediaMode: () => parseMediaMode,
    parseReleaseInfo: () => parseReleaseInfo,
    parseRemoteUrl: () => parseRemoteUrl,
    parseResolvedMedia: () => parseResolvedMedia,
    parseYouTubeMusicResults: () => import_youtubeMusic_runtime.parseYouTubeMusicResults,
    rankCandidates: () => import_matcher.rankCandidates,
    recallSpotifyChoice: () => recallSpotifyChoice,
    rememberSpotifyChoice: () => rememberSpotifyChoice,
    removeHistory: () => removeHistory,
    resolveSpotifyDecision: () => import_search_runtime.resolveSpotifyDecision,
    resolveSpotifySource: () => import_search_runtime.resolveSpotifySource,
    runDownload: () => runDownload,
    sameRecording: () => import_matcher.sameRecording,
    sanitizeFilename: () => sanitizeFilename,
    scoreCandidate: () => import_matcher.scoreCandidate,
    searchStages: () => import_search_runtime.searchStages,
    spotifyResolvedMedia: () => spotifyResolvedMedia,
    spotifyTrackId: () => spotifyTrackId,
    supports: () => supports,
    textSimilarity: () => import_matcher.textSimilarity,
    transition: () => transition,
    versionMarkers: () => versionMarkers,
    withAbort: () => withAbort
  });

  // src/core/media/errors.ts
  var ERROR_CODES = [
    "UNSUPPORTED_PLATFORM",
    "UNSUPPORTED_SOURCE",
    "INVALID_URL",
    "SOURCE_UNAVAILABLE",
    "SOURCE_REJECTED",
    "SOURCE_FORBIDDEN",
    "AUTH_REQUIRED",
    "SOURCE_NOT_FOUND",
    "RATE_LIMITED",
    "NETWORK_FAILED",
    "TIMEOUT",
    "NO_MEDIA_FOUND",
    "POST_IMAGES_UNSUPPORTED",
    "MATCH_CONFIDENCE_LOW",
    "DOWNLOAD_FAILED",
    "EXTRACTOR_FAILED",
    "FFMPEG_FAILED",
    "PROCESSING_FAILED",
    "PERMISSION_DENIED",
    "SAVE_FAILED",
    "STORAGE_FAILED",
    "ENGINE_UNAVAILABLE",
    "ENGINE_OUTDATED",
    "CANCELLED"
  ];
  var messages = {
    UNSUPPORTED_PLATFORM: "This platform is unsupported.",
    UNSUPPORTED_SOURCE: "This source is not currently supported by Savewave.",
    INVALID_URL: "Unsupported media link.",
    SOURCE_UNAVAILABLE: "This media is unavailable.",
    SOURCE_REJECTED: "The source temporarily rejected this request.",
    SOURCE_FORBIDDEN: "This source requires access Savewave does not have.",
    AUTH_REQUIRED: "Instagram requires a login to access this media.",
    SOURCE_NOT_FOUND: "This media no longer exists or is unavailable.",
    RATE_LIMITED: "The source is busy. Please wait and try again.",
    NETWORK_FAILED: "Could not reach the source. Check your connection.",
    TIMEOUT: "The source took too long to respond.",
    NO_MEDIA_FOUND: "No downloadable media was found.",
    POST_IMAGES_UNSUPPORTED: "This photo post cannot be extracted by the current local engine.",
    MATCH_CONFIDENCE_LOW: "Could not confidently match this Spotify track.",
    DOWNLOAD_FAILED: "Download failed.",
    EXTRACTOR_FAILED: "The media source changed and needs an engine update.",
    FFMPEG_FAILED: "Media processing could not be completed.",
    PROCESSING_FAILED: "Media processing failed.",
    PERMISSION_DENIED: "Storage permission was denied.",
    SAVE_FAILED: "The file could not be saved.",
    STORAGE_FAILED: "The file could not be added to Downloads.",
    ENGINE_UNAVAILABLE: "The local media engine is unavailable.",
    ENGINE_OUTDATED: "A Savewave update is required.",
    CANCELLED: "Download cancelled."
  };
  var MediaEngineError = class extends Error {
    constructor(code, message = messages[code]) {
      super(message);
      this.code = code;
      this.name = "MediaEngineError";
    }
    code;
  };
  function messageForError(code) {
    return messages[code];
  }
  function classifyErrorText(value) {
    const text = value.toLowerCase();
    if (/cancel(?:led|ed|ation)/.test(text)) return "CANCELLED";
    if (/instagram/.test(text) && /no video formats found/.test(text)) return "POST_IMAGES_UNSUPPORTED";
    if (/\b429\b|too many requests|rate.?limit/.test(text)) return "RATE_LIMITED";
    if (/instagram sent an empty media response/.test(text)) return "SOURCE_REJECTED";
    if (/\b403\b|forbidden|login required|log in|sign in|private (?:post|video|media|account)/.test(text)) return "SOURCE_FORBIDDEN";
    if (/\b404\b|not found|removed|unavailable video/.test(text)) return "SOURCE_NOT_FOUND";
    if (/no video formats found|requested format is not available/.test(text)) return "NO_MEDIA_FOUND";
    if (/timed? out|timeout/.test(text)) return "TIMEOUT";
    if (/ffmpeg|postprocess|merge.*fail/.test(text)) return "FFMPEG_FAILED";
    if (/no space|disk full|mediastore|permission denied|access denied/.test(text)) return "STORAGE_FAILED";
    if (/dns|name resolution|network is unreachable|connection (?:failed|refused|reset)|offline/.test(text)) return "NETWORK_FAILED";
    if (/unsupported url|no suitable extractor|extractor error/.test(text)) return "EXTRACTOR_FAILED";
    return "DOWNLOAD_FAILED";
  }
  function normalizeError(error) {
    if (error instanceof MediaEngineError) return error;
    const candidate = error;
    const parts = typeof error === "string" ? [error] : [candidate?.code, candidate?.error, candidate?.message, (() => {
      try {
        return JSON.stringify(error);
      } catch {
        return "";
      }
    })()];
    const raw = parts.filter((value) => typeof value === "string").join(" ");
    const code = ERROR_CODES.find((value) => raw.includes(value)) || "DOWNLOAD_FAILED";
    return new MediaEngineError(code, messages[code]);
  }

  // src/core/media/contracts.ts
  var MODES = /* @__PURE__ */ new Set(["video", "audio"]);
  var SOURCES = /* @__PURE__ */ new Set(["youtube", "instagram", "facebook", "threads", "twitter", "soundcloud", "spotify", "direct", "unknown"]);
  var STATES = /* @__PURE__ */ new Set(["idle", "detecting", "resolving", "resolved", "downloading", "processing", "completed", "cancelled", "error"]);
  var JOB_ID = /^[a-zA-Z0-9][a-zA-Z0-9_-]{0,127}$/;
  function record(value) {
    if (!value || typeof value !== "object" || Array.isArray(value)) throw new MediaEngineError("PROCESSING_FAILED");
    return value;
  }
  function boundedString(value, maximum, required = true) {
    if (value === void 0 || value === null) {
      if (required) throw new MediaEngineError("PROCESSING_FAILED");
      return void 0;
    }
    if (typeof value !== "string" || value.length > maximum || required && !value.trim()) throw new MediaEngineError("PROCESSING_FAILED");
    return value;
  }
  function parseRemoteUrl(value, required = true) {
    const text = boundedString(value, 4096, required);
    if (!text) return text;
    try {
      const parsed = new URL(text);
      if (!["http:", "https:"].includes(parsed.protocol)) throw new Error("protocol");
      return parsed.toString();
    } catch {
      throw new MediaEngineError("INVALID_URL");
    }
  }
  function parseMediaMode(value, fallback) {
    if (value === void 0 && fallback) return fallback;
    if (!MODES.has(value)) throw new MediaEngineError("PROCESSING_FAILED");
    return value;
  }
  function parseJobId(value) {
    const jobId = boundedString(value, 128);
    if (!JOB_ID.test(jobId)) throw new MediaEngineError("PROCESSING_FAILED");
    return jobId;
  }
  function parseDownloadRequest(value) {
    const input = record(value);
    return {
      url: parseRemoteUrl(input.url),
      mode: parseMediaMode(input.mode),
      title: boundedString(input.title, 240, false),
      source: input.source === void 0 ? void 0 : (() => {
        if (!SOURCES.has(input.source)) throw new MediaEngineError("PROCESSING_FAILED");
        return input.source;
      })()
    };
  }
  function parseDownloadJob(value) {
    const input = record(value);
    const state = input.state;
    if (!STATES.has(state)) throw new MediaEngineError("PROCESSING_FAILED");
    return { jobId: parseJobId(input.jobId), state };
  }
  function parseDownloadProgress(value) {
    const input = record(value);
    const base = parseDownloadJob(input);
    const number = (field, minimum = 0, maximum = Number.MAX_SAFE_INTEGER) => {
      const candidate = input[field];
      if (candidate === void 0 || candidate === null) return void 0;
      if (typeof candidate !== "number" || !Number.isFinite(candidate) || candidate < minimum || candidate > maximum) {
        throw new MediaEngineError("PROCESSING_FAILED");
      }
      return candidate;
    };
    const numberOrString = (field) => {
      const candidate = input[field];
      if (candidate === void 0 || candidate === null) return void 0;
      if (typeof candidate === "number" && Number.isFinite(candidate) && candidate >= 0) return candidate;
      if (typeof candidate === "string" && candidate.length <= 64) return candidate;
      throw new MediaEngineError("PROCESSING_FAILED");
    };
    return {
      ...base,
      percent: number("percent", 0, 100),
      downloadedBytes: number("downloadedBytes"),
      totalBytes: number("totalBytes"),
      speed: numberOrString("speed"),
      eta: numberOrString("eta"),
      filename: boundedString(input.filename, 260, false),
      filenames: input.filenames === void 0 ? void 0 : (() => {
        if (!Array.isArray(input.filenames) || input.filenames.length < 1 || input.filenames.length > 20) throw new MediaEngineError("PROCESSING_FAILED");
        return input.filenames.map((filename) => boundedString(filename, 260));
      })(),
      errorCode: boundedString(input.errorCode, 64, false),
      errorMessage: boundedString(input.errorMessage, 500, false)
    };
  }
  function parseEngineStatus(value) {
    const input = record(value);
    if (typeof input.available !== "boolean") throw new MediaEngineError("PROCESSING_FAILED");
    for (const flag of ["initializing", "aria2Available", "updateAvailable"]) {
      if (input[flag] !== void 0 && typeof input[flag] !== "boolean") throw new MediaEngineError("PROCESSING_FAILED");
    }
    return {
      available: input.available,
      initializing: input.initializing,
      version: boundedString(input.version, 64),
      engineVersion: boundedString(input.engineVersion, 128, false),
      ffmpegVersion: boundedString(input.ffmpegVersion, 256, false),
      aria2Available: input.aria2Available,
      aria2Version: boundedString(input.aria2Version, 64, false),
      updateAvailable: input.updateAvailable,
      error: boundedString(input.error, 256, false)
    };
  }
  function parseCapabilities(value) {
    const input = record(value);
    if (!["web", "desktop", "android"].includes(String(input.platform))) throw new MediaEngineError("PROCESSING_FAILED");
    const rawSources = record(input.sources);
    const sources = {};
    for (const source of SOURCES) {
      const raw = record(rawSources[source]);
      const capability = {};
      for (const field of ["video", "audio", "media", "smartMatch"]) {
        if (raw[field] !== void 0 && typeof raw[field] !== "boolean") throw new MediaEngineError("PROCESSING_FAILED");
        if (raw[field] === true) capability[field] = true;
      }
      sources[source] = capability;
    }
    return { platform: input.platform, sources };
  }
  function parseReleaseInfo(value) {
    if (value === null || value === void 0) return null;
    const input = record(value);
    if (Object.keys(input).length === 0) return null;
    if (typeof input.updateAvailable !== "boolean") throw new MediaEngineError("PROCESSING_FAILED");
    return {
      version: boundedString(input.version, 64),
      downloadUrl: parseRemoteUrl(input.downloadUrl),
      windowsDownloadUrl: parseRemoteUrl(input.windowsDownloadUrl, false),
      androidDownloadUrl: parseRemoteUrl(input.androidDownloadUrl, false),
      releaseUrl: parseRemoteUrl(input.releaseUrl),
      changelogUrl: parseRemoteUrl(input.changelogUrl),
      summary: boundedString(input.summary, 2e3),
      updateAvailable: input.updateAvailable
    };
  }
  function parseResolvedMedia(value) {
    const input = record(value);
    if (input.success !== true || !SOURCES.has(input.platform)) throw new MediaEngineError("PROCESSING_FAILED");
    const type = input.type;
    if (type !== "image" && !MODES.has(type)) throw new MediaEngineError("PROCESSING_FAILED");
    const selectionRequired = input.selectionRequired === true;
    const options = input.matchOptions === void 0 || Array.isArray(input.matchOptions) && input.matchOptions.length === 0 && !selectionRequired ? void 0 : (() => {
      if (!Array.isArray(input.matchOptions) || input.matchOptions.length < 1 || input.matchOptions.length > 2) throw new MediaEngineError("PROCESSING_FAILED");
      return input.matchOptions.map((raw) => {
        const option = record(raw);
        const score = option.score;
        if (typeof score !== "number" || !Number.isFinite(score) || score < 0 || score > 100) throw new MediaEngineError("PROCESSING_FAILED");
        const duration2 = option.duration;
        if (duration2 !== void 0 && (typeof duration2 !== "number" || !Number.isFinite(duration2) || duration2 < 0)) throw new MediaEngineError("PROCESSING_FAILED");
        return {
          sourceUrl: parseRemoteUrl(option.sourceUrl),
          title: boundedString(option.title, 500),
          creator: boundedString(option.creator, 500),
          duration: duration2,
          score
        };
      });
    })();
    if (selectionRequired && !options) throw new MediaEngineError("PROCESSING_FAILED");
    const sourceUrl = selectionRequired && !input.sourceUrl ? "" : parseRemoteUrl(input.sourceUrl);
    const fallbackSourceUrls = input.fallbackSourceUrls === void 0 ? void 0 : (() => {
      if (!Array.isArray(input.fallbackSourceUrls) || input.fallbackSourceUrls.length > 5) throw new MediaEngineError("PROCESSING_FAILED");
      return input.fallbackSourceUrls.map((url) => parseRemoteUrl(url));
    })();
    const duration = input.duration;
    if (duration !== void 0 && duration !== null && (typeof duration !== "number" || !Number.isFinite(duration) || duration < 0)) throw new MediaEngineError("PROCESSING_FAILED");
    return {
      success: true,
      platform: input.platform,
      title: boundedString(input.title, 500),
      creator: boundedString(input.creator, 500),
      thumbnail: input.thumbnail === null ? null : parseRemoteUrl(input.thumbnail, false),
      duration,
      type,
      qualityLabel: boundedString(input.qualityLabel, 200),
      sourceUrl,
      fallbackSourceUrls,
      selectionRequired: selectionRequired || void 0,
      matchOptions: options
    };
  }

  // src/core/media/download.ts
  var TERMINAL_STATES = /* @__PURE__ */ new Set(["completed", "cancelled", "error"]);
  var RETRYABLE_CODES = /* @__PURE__ */ new Set(["SOURCE_UNAVAILABLE", "SOURCE_REJECTED", "DOWNLOAD_FAILED"]);
  function wait(milliseconds, signal) {
    return new Promise((resolve, reject) => {
      if (signal?.aborted) {
        reject(new MediaEngineError("CANCELLED"));
        return;
      }
      const timer = setTimeout(done, milliseconds);
      function done() {
        signal?.removeEventListener("abort", abort);
        resolve();
      }
      function abort() {
        clearTimeout(timer);
        signal?.removeEventListener("abort", abort);
        reject(new MediaEngineError("CANCELLED"));
      }
      signal?.addEventListener("abort", abort, { once: true });
    });
  }
  function withAbort(operation, signal) {
    if (signal.aborted) return Promise.reject(new MediaEngineError("CANCELLED"));
    return new Promise((resolve, reject) => {
      const abort = () => reject(new MediaEngineError("CANCELLED"));
      signal.addEventListener("abort", abort, { once: true });
      operation.then(resolve, reject).finally(() => signal.removeEventListener("abort", abort));
    });
  }
  function terminalError(progress) {
    if (progress.state === "cancelled") return new MediaEngineError("CANCELLED");
    const code = ERROR_CODES.includes(progress.errorCode) ? progress.errorCode : "DOWNLOAD_FAILED";
    return new MediaEngineError(code);
  }
  async function runDownload(options) {
    const urls = [.../* @__PURE__ */ new Set([options.media.sourceUrl || options.originalUrl, ...options.media.fallbackSourceUrls || []])].filter(Boolean).slice(0, 3);
    if (!urls.length) throw new MediaEngineError("NO_MEDIA_FOUND");
    const pollInterval = Math.max(50, Math.min(options.pollIntervalMs ?? 750, 1e4));
    const maximumPolls = Math.max(1, Math.min(options.maximumPolls ?? 19200, 2e4));
    let lastError = null;
    for (let index = 0; index < urls.length; index += 1) {
      let jobId = null;
      try {
        if (options.signal?.aborted) throw new MediaEngineError("CANCELLED");
        const job = await options.engine.downloadMedia({
          url: urls[index],
          mode: options.mode,
          title: options.media.title,
          source: options.media.platform
        });
        jobId = job.jobId;
        options.onJobChange?.(jobId);
        for (let poll = 0; poll < maximumPolls; poll += 1) {
          if (options.signal?.aborted) throw new MediaEngineError("CANCELLED");
          const progress = await options.engine.getDownloadProgress(jobId);
          options.onProgress?.(progress);
          if (TERMINAL_STATES.has(progress.state)) {
            if (progress.state === "completed") return progress;
            throw terminalError(progress);
          }
          await wait(pollInterval, options.signal);
        }
        throw new MediaEngineError("TIMEOUT");
      } catch (error) {
        const normalized = normalizeError(error);
        lastError = normalized;
        if (normalized.code === "CANCELLED" && jobId) {
          try {
            await options.engine.cancelDownload(jobId);
          } catch {
          }
        }
        if (!RETRYABLE_CODES.has(normalized.code) || index === urls.length - 1) throw normalized;
      } finally {
        options.onJobChange?.(null);
      }
    }
    throw lastError || new MediaEngineError("DOWNLOAD_FAILED");
  }

  // src/core/media/filename.ts
  var RESERVED = /[<>:"/\\|?*\u0000-\u001f]/g;
  var WINDOWS_DEVICE = /^(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\.|$)/i;
  function sanitizeFilename(value, fallback = "media") {
    const clean = String(value || "").normalize("NFC").replace(RESERVED, "").replace(/\s+/g, " ").trim().replace(/[. ]+$/g, "").slice(0, 140);
    if (!clean) return fallback;
    return WINDOWS_DEVICE.test(clean) ? `_${clean}` : clean;
  }
  function mediaFilename(creator, title, extension) {
    return `${sanitizeFilename(`${creator} - ${title}`)}.${extension.replace(/[^a-z0-9]/gi, "").toLowerCase()}`;
  }

  // src/core/media/quality.ts
  function createDownloadPolicy(mode, source) {
    const socialSource = source === "instagram" || source === "facebook" || source === "threads" || source === "twitter";
    const multiItemSource = socialSource && source !== "instagram";
    const reliability = {
      socketTimeoutSeconds: 20,
      retries: 5,
      fragmentRetries: 5,
      extractorRetries: 3,
      maxItems: multiItemSource ? 20 : 1
    };
    return mode === "audio" ? { ...reliability, formatSelector: "bestaudio/best", extractAudio: true, audioFormat: "best" } : socialSource ? { ...reliability, formatSelector: "best", extractAudio: false } : { ...reliability, formatSelector: "bestvideo+bestaudio/best", extractAudio: false, mergeOutputFormat: "mp4/mkv" };
  }
  function automaticFormatArguments(mode, source) {
    const policy = createDownloadPolicy(mode, source);
    return policy.extractAudio ? ["-f", policy.formatSelector, "--extract-audio", "--audio-format", policy.audioFormat || "best"] : ["-f", policy.formatSelector, ...policy.mergeOutputFormat ? ["--merge-output-format", policy.mergeOutputFormat] : []];
  }

  // src/core/media/state.ts
  var transitions = {
    idle: ["detecting", "resolving"],
    detecting: ["idle", "resolving", "error"],
    resolving: ["resolved", "error", "cancelled"],
    resolved: ["downloading", "idle", "error"],
    downloading: ["processing", "completed", "cancelled", "error"],
    processing: ["completed", "cancelled", "error"],
    completed: ["idle", "resolving"],
    cancelled: ["idle", "resolving"],
    error: ["idle", "resolving"]
  };
  function canTransition(from, to) {
    return transitions[from].includes(to);
  }
  function transition(from, to) {
    if (!canTransition(from, to)) throw new Error(`Invalid download transition: ${from} -> ${to}`);
    return to;
  }

  // src/core/sources/detectSource.ts
  var directExtensions = /\.(mp4|webm|mkv|mov|avi|mp3|m4a|aac|ogg|opus|wav|flac|mid|midi|jpg|jpeg|png|webp|gif|svg|avif|heic|heif|tiff|tif|bmp|ico|psd|m3u8|mpd|srt|vtt|ass|otf|ttf|woff2|zip|7z|rar|tar|gz|tgz|xz|bz2|zst|iso|bin|cue|chd|img|dmg|nes|sfc|smc|gba|gb|gbc|nds|3ds|cia|n64|z64|rvz|wbfs|wua|wad|pbp|cso|nsp|xci|gen|sms|pce|ngp|ws|wsc|vpk|rom|ips|bps|sav|srm|pdf|doc|docx|xls|xlsx|ppt|pptx|csv|txt|epub|mobi|azw3|cbz|cbr|djvu|exe|msi|apk|aab|deb|rpm|appimage|pkg|jar|vsix|whl|wasm|blend|stl|glb|gltf)(?:$|[?#])/i;
  var streamManifestExtensions = /\.(m3u8|mpd)(?:$|[?#])/i;
  var isDomain = (host, domain) => host === domain || host.endsWith(`.${domain}`);
  function isPublicGoogleCloudLink(value) {
    const url = normalizeUrl(value);
    if (!url) return false;
    const host = url.hostname.toLowerCase().replace(/^www\./, "");
    if (host === "drive.google.com") {
      return /^\/file\/d\/[A-Za-z0-9_-]{10,}(?:\/|$)/.test(url.pathname) || (url.pathname === "/open" || url.pathname === "/uc") && (url.searchParams.get("id") || "").length >= 10;
    }
    if (host === "drive.usercontent.google.com" && url.pathname === "/download") {
      return (url.searchParams.get("id") || "").length >= 10;
    }
    if (host === "docs.google.com") {
      return /^\/(document|spreadsheets|presentation)\/d\/[A-Za-z0-9_-]{10,}(?:\/|$)/.test(url.pathname);
    }
    if (host === "dropbox.com") {
      return url.pathname.startsWith("/s/") || url.pathname.startsWith("/scl/fi/");
    }
    if (host === "github.com" && /^\/[^/]+\/[^/]+\/blob\/[^/]+\/.+/.test(url.pathname)) {
      return directExtensions.test(url.pathname);
    }
    return false;
  }
  function isStreamManifestUrl(value) {
    const url = normalizeUrl(value);
    return url ? streamManifestExtensions.test(url.pathname) : false;
  }
  function isMagnetUrl(value) {
    const trimmed = String(value || "").trim();
    if (!trimmed || trimmed.length > 4096) return false;
    const lower = trimmed.toLowerCase();
    return lower.startsWith("magnet:?") && (lower.includes("xt=urn:btih:") || lower.includes("xt=urn:btmh:"));
  }
  function isTorrentUrl(value) {
    const url = normalizeUrl(value);
    return url ? url.pathname.toLowerCase().endsWith(".torrent") : false;
  }
  function isAria2Link(value) {
    return isMagnetUrl(value) || isTorrentUrl(value);
  }
  function normalizeUrl(value) {
    try {
      const parsed = new URL(String(value || "").trim());
      return ["http:", "https:"].includes(parsed.protocol) ? parsed : null;
    } catch {
      return null;
    }
  }
  function canonicalMediaUrl(value) {
    const url = normalizeUrl(value);
    if (!url || !isDomain(url.hostname.toLowerCase(), "youtube.com")) return value;
    const short = /^\/shorts\/([A-Za-z0-9_-]{11})\/?$/.exec(url.pathname);
    return short ? `https://www.youtube.com/watch?v=${short[1]}` : value;
  }
  function detectSource(value) {
    const url = normalizeUrl(value);
    if (!url) return "unknown";
    const host = url.hostname.toLowerCase().replace(/^www\./, "");
    if (host === "youtu.be" || isDomain(host, "youtube.com")) return "youtube";
    if (isDomain(host, "instagram.com")) return "instagram";
    if (isDomain(host, "facebook.com") || host === "fb.watch") return "facebook";
    if (isDomain(host, "threads.net")) return "threads";
    if (isDomain(host, "twitter.com") || host === "x.com") return "twitter";
    if (isDomain(host, "soundcloud.com")) return "soundcloud";
    if (host === "open.spotify.com" || host === "spotify.link" || host === "spoti.fi") return "spotify";
    if (isPublicGoogleCloudLink(value)) return "direct";
    return directExtensions.test(url.pathname) ? "direct" : "unknown";
  }
  function isSupportedInstagramReelUrl(value) {
    const url = normalizeUrl(value);
    if (!url) return false;
    const host = url.hostname.toLowerCase();
    return isDomain(host, "instagram.com") && /^\/reels?\/[A-Za-z0-9_-]{5,}\/?$/.test(url.pathname);
  }
  function isUnavailableSource(source, url) {
    if (source === "instagram") return !url || !isSupportedInstagramReelUrl(url);
    return false;
  }

  // src/core/platform/capabilities.ts
  var none = {};
  var full = { video: true, audio: true, media: true };
  function capabilitiesFor(platform) {
    const native = platform !== "web";
    return { platform, sources: {
      youtube: native ? full : none,
      instagram: native ? { video: true, audio: true } : none,
      facebook: native ? full : none,
      threads: native ? { media: true } : none,
      twitter: native ? full : none,
      soundcloud: native ? { audio: true } : none,
      spotify: native ? { audio: true, smartMatch: true } : none,
      direct: { video: true, audio: true, media: true },
      unknown: none
    } };
  }
  function supports(capabilities, source, mode) {
    const value = capabilities.sources[source];
    return Boolean(value && (value.media || value[mode] || mode === "audio" && value.smartMatch));
  }

  // src/core/platform/tauri.ts
  function hasTauriRuntime() {
    return typeof window !== "undefined" && typeof window.__TAURI__?.core?.invoke === "function";
  }
  function invokeTauri(cmd, args) {
    const invoke = window.__TAURI__?.core?.invoke;
    if (!invoke) throw new Error("TAURI_BRIDGE_UNAVAILABLE");
    return invoke(cmd, args);
  }
  function rethrowTauriError(err) {
    const raw = typeof err === "string" ? err : err instanceof Error ? err.message : String(err);
    const sep = raw.indexOf(":");
    if (sep > 0) {
      const code = raw.slice(0, sep).trim();
      const msg = raw.slice(sep + 1).trim();
      if (/^[A-Z0-9_]+$/.test(code)) {
        throw new MediaEngineError(code, msg || void 0);
      }
    }
    throw err instanceof Error ? err : new Error(raw);
  }
  var TauriMediaEngine = class {
    getPlatform() {
      return "desktop";
    }
    async getCapabilities() {
      return parseCapabilities(await invokeTauri("get_capabilities"));
    }
    async getEngineStatus() {
      return parseEngineStatus(await invokeTauri("get_engine_status"));
    }
    async updateYtDlp() {
      return invokeTauri("update_ytdlp");
    }
    async getReleaseInfo() {
      return parseReleaseInfo(await invokeTauri("get_release_info"));
    }
    async resolveMedia(url, mode = "video") {
      if (isUnavailableSource(detectSource(url), url)) {
        throw new MediaEngineError("UNSUPPORTED_SOURCE");
      }
      try {
        return parseResolvedMedia(await invokeTauri("resolve_media", { url, mode }));
      } catch (err) {
        rethrowTauriError(err);
      }
    }
    async downloadMedia(request) {
      const input = parseDownloadRequest(request);
      if (isUnavailableSource(detectSource(input.url), input.url)) {
        throw new MediaEngineError("UNSUPPORTED_SOURCE");
      }
      try {
        return parseDownloadJob(await invokeTauri("download_media", { request: input }));
      } catch (err) {
        rethrowTauriError(err);
      }
    }
    async cancelDownload(jobId) {
      await invokeTauri("cancel_download", { jobId });
    }
    async getDownloadProgress(jobId) {
      return parseDownloadProgress(await invokeTauri("get_download_progress", { jobId }));
    }
    async authenticateInstagram() {
      return Boolean(await invokeTauri("authenticate_instagram"));
    }
    async authenticateSite(site) {
      return Boolean(await invokeTauri("authenticate_site", { site }));
    }
    async openDownloadsFolder() {
      await invokeTauri("open_downloads_folder");
    }
    async installWindowsUpdate() {
      return Boolean(await invokeTauri("install_windows_update"));
    }
    async getAppVersion() {
      return invokeTauri("get_app_version");
    }
    async getSettings() {
      return invokeTauri("get_settings");
    }
    async saveSettings(next) {
      return invokeTauri("save_settings", { next });
    }
    async getCachedUpdate() {
      return invokeTauri("get_cached_update");
    }
    async checkForUpdate() {
      return invokeTauri("check_for_update");
    }
    async downloadAndInstallUpdate(info) {
      await invokeTauri("download_and_install_update", { info });
    }
    async listenEvent(eventName, handler) {
      const listen = window.__TAURI__?.event?.listen;
      if (!listen) return () => {
      };
      return listen(eventName, (ev) => handler(ev.payload));
    }
    async queueList() {
      return invokeTauri("queue_list");
    }
    async queueAddBatch(rawUrls, mode = "video") {
      return invokeTauri("queue_add_batch", { rawUrls, mode });
    }
    async queuePause(id) {
      return invokeTauri("queue_pause", { id });
    }
    async queueResume(id) {
      return invokeTauri("queue_resume", { id });
    }
    async queueRetry(id) {
      return invokeTauri("queue_retry", { id });
    }
    async queueRemove(id) {
      return invokeTauri("queue_remove", { id });
    }
    async queueClearCompleted() {
      return invokeTauri("queue_clear_completed");
    }
    async queueGetAria2Status() {
      return invokeTauri("queue_get_aria2_status");
    }
    async queueScanPageLinks(url) {
      return invokeTauri("queue_scan_page_links", { url });
    }
  };

  // src/core/platform/web.ts
  var WebMediaEngine = class {
    jobs = /* @__PURE__ */ new Map();
    getPlatform() {
      return "web";
    }
    async getCapabilities() {
      return capabilitiesFor("web");
    }
    async getEngineStatus() {
      return { available: true, version: "1.0.17" };
    }
    async getReleaseInfo() {
      return null;
    }
    async resolveMedia(value, mode = "video") {
      const url = normalizeUrl(value);
      if (!url) throw new MediaEngineError("INVALID_URL");
      if (detectSource(value) !== "direct") throw new MediaEngineError("UNSUPPORTED_SOURCE");
      const title = decodeURIComponent(url.pathname.split("/").pop() || "media").replace(/\.[^.]+$/, "");
      return { success: true, platform: "direct", title: sanitizeFilename(title), creator: url.hostname, type: mode, qualityLabel: "Original media", sourceUrl: url.href };
    }
    async downloadMedia(request) {
      await this.resolveMedia(request.url, request.mode);
      const jobId = crypto.randomUUID();
      const anchor = document.createElement("a");
      anchor.href = request.url;
      anchor.download = "";
      anchor.rel = "noopener";
      document.body.appendChild(anchor);
      anchor.click();
      anchor.remove();
      this.jobs.set(jobId, { jobId, state: "completed", percent: 100 });
      return { jobId, state: "completed" };
    }
    async cancelDownload(jobId) {
      if (!this.jobs.has(jobId)) throw new MediaEngineError("DOWNLOAD_FAILED");
      this.jobs.set(jobId, { jobId, state: "cancelled" });
    }
    async getDownloadProgress(jobId) {
      const job = this.jobs.get(jobId);
      if (!job) throw new MediaEngineError("DOWNLOAD_FAILED");
      return job;
    }
  };

  // src/core/platform/index.ts
  function detectRuntime() {
    if (hasTauriRuntime()) return "desktop";
    return "web";
  }
  function createMediaEngine() {
    if (hasTauriRuntime()) return new TauriMediaEngine();
    return new WebMediaEngine();
  }

  // src/core/platform/external.ts
  var allowedExternalHosts = /* @__PURE__ */ new Set(["github.com", "kuberbassi.com", "www.kuberbassi.com", "savewave.kuberbassi.com"]);
  async function openExternal(value) {
    const trimmed = value.trim();
    if (trimmed.toLowerCase() === "mailto:me@kuberbassi.com") {
      if (hasTauriRuntime()) {
        await window.__TAURI__.core.invoke("open_external", { url: trimmed });
        return;
      }
      window.open(trimmed, "_blank", "noopener,noreferrer");
      return;
    }
    const url = new URL(trimmed);
    if (url.protocol !== "https:" || !allowedExternalHosts.has(url.hostname.toLowerCase())) {
      throw new Error("External link is not allowed.");
    }
    if (hasTauriRuntime()) {
      await window.__TAURI__.core.invoke("open_external", { url: url.toString() });
      return;
    }
    window.open(url.toString(), "_blank", "noopener,noreferrer");
  }

  // src/core/spotify/normalize.ts
  var versionWords = ["remix", "live", "slowed", "sped up", "nightcore", "cover", "karaoke", "instrumental", "reaction", "tutorial", "acoustic", "remastered", "lyrics", "lyric video", "8d", "acapella"];
  function canonicalTitle(value) {
    return String(value || "").replace(/\s*-\s*from\s+["“][^"”]+["”]\s*$/gi, " ").replace(/\s*[\[(]\s*from\s+["“][^"”]+["”]\s*[\])]\s*$/gi, " ").replace(/\s*\(\s*with\s+[^)]+\)\s*$/gi, " ").trim();
  }
  function equivalentToken(first, second) {
    if (first === second) return true;
    const longest = Math.max(first.length, second.length);
    if (longest < 4) return false;
    let row = Array.from({ length: second.length + 1 }, (_, index) => index);
    for (let i = 1; i <= first.length; i += 1) {
      const next = [i];
      for (let j = 1; j <= second.length; j += 1) next[j] = Math.min(next[j - 1] + 1, row[j] + 1, row[j - 1] + (first[i - 1] === second[j - 1] ? 0 : 1));
      row = next;
    }
    return row[second.length] <= (longest >= 9 ? 2 : 1);
  }
  function normalize(value) {
    return String(value || "").normalize("NFKD").toLowerCase().replace(/[’']/g, "").replace(/[-–—_/|]+/g, " ").replace(/\b(feat(?:uring)?|ft)\.?\b/g, " ").replace(/[^\p{L}\p{N} ]/gu, " ").replace(/\s+/g, " ").trim();
  }
  function versionMarkers(value) {
    const text = normalize(value);
    return versionWords.filter((word) => text.includes(word));
  }

  // src/core/spotify/score.ts
  var import_matcher = __toESM(require_matcher());

  // src/core/spotify/search.ts
  var import_search_runtime = __toESM(require_search_runtime());

  // src/core/spotify/youtubeMusic.ts
  var import_youtubeMusic_runtime = __toESM(require_youtubeMusic_runtime());

  // src/core/spotify/resolvedMedia.ts
  var candidateUrl = (candidate) => candidate.sourceUrl || candidate.url;
  var candidateCreator = (candidate) => candidate.artists?.filter(Boolean).join(", ") || candidate.artist || candidate.uploader || "YouTube source";
  function spotifyResolvedMedia(track, decision) {
    const base = {
      success: true,
      platform: "spotify",
      title: track.title,
      creator: track.artists.join(", "),
      thumbnail: track.thumbnail,
      duration: track.duration,
      type: "audio"
    };
    if (decision.status === "matched") {
      const sourceUrl = candidateUrl(decision.match.candidate);
      if (!sourceUrl) throw { code: "MATCH_CONFIDENCE_LOW" };
      const fallbackSourceUrls = (decision.match.alternatives || []).map(candidateUrl).filter((value) => Boolean(value) && value !== sourceUrl);
      return { ...base, qualityLabel: "Verified high-confidence match", sourceUrl, fallbackSourceUrls };
    }
    if (decision.status === "ambiguous") {
      const matchOptions = decision.candidates.map(({ candidate, score }) => ({
        sourceUrl: candidateUrl(candidate),
        title: candidate.title,
        creator: candidateCreator(candidate),
        duration: candidate.duration,
        score
      })).filter((option) => Boolean(option.sourceUrl));
      if (matchOptions.length === 2) {
        return { ...base, qualityLabel: "Your choice required", sourceUrl: "", selectionRequired: true, matchOptions };
      }
    }
    throw { code: "MATCH_CONFIDENCE_LOW" };
  }

  // src/core/spotify/choices.ts
  var STORAGE_KEY = "savewave:spotify-choices:v1";
  var TRACK_ID = /open\.spotify\.com\/track\/([A-Za-z0-9]{22})/;
  function spotifyTrackId(url) {
    return String(url || "").match(TRACK_ID)?.[1] || null;
  }
  function readChoices() {
    try {
      const parsed = JSON.parse(localStorage.getItem(STORAGE_KEY) || "{}");
      return parsed && typeof parsed === "object" && !Array.isArray(parsed) ? parsed : {};
    } catch {
      return {};
    }
  }
  function rememberSpotifyChoice(url, sourceUrl) {
    const trackId = spotifyTrackId(url);
    if (!trackId || !/^https:\/\/(?:www\.)?youtube\.com\/watch\?v=[A-Za-z0-9_-]+/.test(sourceUrl)) return;
    try {
      const choices = readChoices();
      const bounded = Object.fromEntries([...Object.entries(choices), [trackId, sourceUrl]].slice(-50));
      localStorage.setItem(STORAGE_KEY, JSON.stringify(bounded));
    } catch {
    }
  }
  function recallSpotifyChoice(url, options) {
    const trackId = spotifyTrackId(url);
    if (!trackId) return null;
    const remembered = readChoices()[trackId];
    return options.find((option) => option.sourceUrl === remembered) || null;
  }

  // src/core/history/webHistory.ts
  var DATABASE = "savewave";
  var STORE = "history";
  var LIMIT = 50;
  function openDatabase() {
    return new Promise((resolve, reject) => {
      const request = indexedDB.open(DATABASE, 1);
      request.onupgradeneeded = () => request.result.createObjectStore(STORE, { keyPath: "id" });
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }
  async function addHistory(entry) {
    const db = await openDatabase();
    const transaction = db.transaction(STORE, "readwrite");
    transaction.objectStore(STORE).put(entry);
    await new Promise((resolve, reject) => {
      transaction.oncomplete = () => resolve();
      transaction.onerror = () => reject(transaction.error);
    });
    db.close();
    const entries = await listHistory();
    if (entries.length > LIMIT) await removeHistory(entries.slice(LIMIT).map((item) => item.id));
  }
  async function listHistory() {
    const db = await openDatabase();
    const request = db.transaction(STORE).objectStore(STORE).getAll();
    const result = await new Promise((resolve, reject) => {
      request.onsuccess = () => resolve(request.result.sort((a, b) => b.timestamp - a.timestamp));
      request.onerror = () => reject(request.error);
    });
    db.close();
    return result;
  }
  async function removeHistory(ids) {
    const db = await openDatabase();
    const transaction = db.transaction(STORE, "readwrite");
    ids.forEach((id) => transaction.objectStore(STORE).delete(id));
    await new Promise((resolve, reject) => {
      transaction.oncomplete = () => resolve();
      transaction.onerror = () => reject(transaction.error);
    });
    db.close();
  }
  async function clearHistory() {
    const db = await openDatabase();
    const transaction = db.transaction(STORE, "readwrite");
    transaction.objectStore(STORE).clear();
    await new Promise((resolve, reject) => {
      transaction.oncomplete = () => resolve();
      transaction.onerror = () => reject(transaction.error);
    });
    db.close();
  }
  return __toCommonJS(index_exports);
})();
