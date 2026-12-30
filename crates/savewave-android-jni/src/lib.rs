use jni::objects::{JByteArray, JClass, JString};
use jni::sys::{jboolean, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use savewave_core::errors::format_classified_error;
use savewave_core::filename::sanitize_filename;
use savewave_core::models::PlatformType;
use savewave_core::sources::{
    canonical_media_url, detect_source, is_stream_manifest_url, is_unavailable_source,
    validate_public_url,
};
use savewave_core::spotify::{
    metadata::get_spotify_metadata, resolve_spotify_from_candidates, resolve_spotify_smart_match,
    MatchCandidate, TrackIdentity,
};
use savewave_core::updater::{fetch_release_info, verify_ed25519_spki};
use serde_json::json;
use std::sync::OnceLock;
use tokio::runtime::Runtime;

fn runtime() -> &'static Runtime {
    static RT: OnceLock<Runtime> = OnceLock::new();
    RT.get_or_init(|| {
        tokio::runtime::Builder::new_multi_thread()
            .worker_threads(2)
            .enable_all()
            .build()
            .expect("tokio runtime")
    })
}

fn read_jstring(env: &mut JNIEnv, input: JString) -> String {
    env.get_string(&input)
        .map(|s| s.into())
        .unwrap_or_default()
}

fn write_jstring(env: &JNIEnv, value: &str) -> jstring {
    env.new_string(value)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeDetectSource(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
) -> jstring {
    let raw = read_jstring(&mut env, url);
    let source = detect_source(&raw);
    let unavailable = is_unavailable_source(source, Some(&raw));
    let canonical = canonical_media_url(&raw);
    let is_stream_manifest = is_stream_manifest_url(&raw);
    let payload = json!({
        "source": source.as_str(),
        "unavailable": unavailable,
        "canonicalUrl": canonical,
        "isStreamManifest": is_stream_manifest,
    });
    write_jstring(&env, &payload.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeValidateUrl(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
) -> jstring {
    let raw = read_jstring(&mut env, url);
    let payload = match validate_public_url(&raw) {
        Ok(u) => json!({ "valid": true, "url": u.to_string() }),
        Err(e) => json!({ "valid": false, "code": e.code().as_str(), "message": e.message() }),
    };
    write_jstring(&env, &payload.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeResolveSpotify(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
) -> jstring {
    let raw = read_jstring(&mut env, url);
    let result = runtime().block_on(resolve_spotify_smart_match(&raw));
    let payload = match result {
        Ok(media) => json!({ "ok": true, "media": media }),
        Err(e) => json!({ "ok": false, "code": e.code().as_str(), "message": e.message() }),
    };
    write_jstring(&env, &payload.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeFetchSpotifyTrack(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
) -> jstring {
    let raw = read_jstring(&mut env, url);
    let result = runtime().block_on(get_spotify_metadata(&raw));
    let payload = match result {
        Ok(track) => json!({ "ok": true, "track": track }),
        Err(e) => json!({ "ok": false, "code": e.code().as_str(), "message": e.message() }),
    };
    write_jstring(&env, &payload.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeMatchSpotifyCandidates(
    mut env: JNIEnv,
    _class: JClass,
    track_json: JString,
    candidates_json: JString,
) -> jstring {
    let track_raw = read_jstring(&mut env, track_json);
    let cand_raw = read_jstring(&mut env, candidates_json);
    let payload = match (
        serde_json::from_str::<TrackIdentity>(&track_raw),
        serde_json::from_str::<Vec<MatchCandidate>>(&cand_raw),
    ) {
        (Ok(track), Ok(cands)) => match resolve_spotify_from_candidates(&track, cands) {
            Ok(media) => json!({ "ok": true, "media": media }),
            Err(e) => json!({ "ok": false, "code": e.code().as_str(), "message": e.message() }),
        },
        _ => json!({
            "ok": false,
            "code": "MATCH_CONFIDENCE_LOW",
            "message": "Could not confidently match this Spotify track. Try a direct YouTube link instead.",
        }),
    };
    write_jstring(&env, &payload.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeClassifyError(
    mut env: JNIEnv,
    _class: JClass,
    raw_error: JString,
) -> jstring {
    let raw = read_jstring(&mut env, raw_error);
    let (code, message) = format_classified_error(&raw);
    let payload = json!({
        "code": code.as_str(),
        "message": message,
    });
    write_jstring(&env, &payload.to_string())
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeSanitizeFilename(
    mut env: JNIEnv,
    _class: JClass,
    raw_name: JString,
) -> jstring {
    let raw = read_jstring(&mut env, raw_name);
    let safe = sanitize_filename(&raw, 100);
    write_jstring(&env, &safe)
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeFetchReleaseInfo(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    let info = runtime().block_on(fetch_release_info(PlatformType::Android));
    let payload = serde_json::to_string(&info).unwrap_or_else(|_| "null".to_string());
    write_jstring(&env, &payload)
}

#[no_mangle]
pub extern "system" fn Java_com_kuberbassi_savewave_bridge_SavewaveRustBridge_nativeVerifyEd25519Spki(
    env: JNIEnv,
    _class: JClass,
    message: JByteArray,
    signature: JByteArray,
    spki_der: JByteArray,
) -> jboolean {
    let Ok(msg) = env.convert_byte_array(message) else {
        return JNI_FALSE;
    };
    let Ok(sig) = env.convert_byte_array(signature) else {
        return JNI_FALSE;
    };
    let Ok(spki) = env.convert_byte_array(spki_der) else {
        return JNI_FALSE;
    };
    if verify_ed25519_spki(&msg, &sig, &spki) {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}
