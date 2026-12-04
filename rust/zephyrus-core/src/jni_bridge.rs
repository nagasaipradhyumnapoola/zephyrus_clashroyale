use crate::elixir::BattlePhase;
use crate::engine::ZephyrusEngine;
use crate::session::PermissionSnapshot;
use crate::spatial::{compute_calibrated_rois, resolve_zone_point, ScreenGeometry};
use jni::objects::{JClass, JIntArray, JString};
use jni::sys::{jboolean, jint, jlong, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use std::sync::{Mutex, OnceLock};

static ENGINE: OnceLock<Mutex<ZephyrusEngine>> = OnceLock::new();

fn with_engine<F, R>(now_ms: u64, f: F) -> R
where
    F: FnOnce(&mut ZephyrusEngine) -> R,
{
    let lock = ENGINE.get_or_init(|| Mutex::new(ZephyrusEngine::new(now_ms)));
    let mut guard = match lock.lock() {
        Ok(g) => g,
        Err(poisoned) => poisoned.into_inner(),
    };
    f(&mut guard)
}

fn to_jstring(env: &mut JNIEnv, value: &str) -> jstring {
    match env.new_string(value) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

fn read_jstring(env: &mut JNIEnv, input: JString) -> String {
    env.get_string(&input)
        .map(|s| s.to_string_lossy().into_owned())
        .unwrap_or_default()
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeSetFeedbackMode(
    mut env: JNIEnv,
    _class: JClass,
    mode: JString,
) -> jboolean {
    let mode = read_jstring(&mut env, mode);
    if env.exception_check().unwrap_or(true) { return JNI_FALSE; }
    if with_engine(0, |engine| engine.set_feedback_mode(&mode)) { JNI_TRUE } else { JNI_FALSE }
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeInit(
    mut env: JNIEnv,
    _class: JClass,
    now_ms: jlong,
) -> jstring {
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        serde_json::to_string(&engine.health()).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeVersion(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    to_jstring(&mut env, crate::CORE_VERSION)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeSetMasterToggle(
    mut env: JNIEnv,
    _class: JClass,
    enabled: jboolean,
    now_ms: jlong,
) -> jstring {
    let is_on = enabled == JNI_TRUE;
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.set_master_toggle(is_on, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeOnForegroundPackage(
    mut env: JNIEnv,
    _class: JClass,
    package_name: JString,
    now_ms: jlong,
) -> jstring {
    let pkg = read_jstring(&mut env, package_name);
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.on_foreground_package(&pkg, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeSetPermissions(
    mut env: JNIEnv,
    _class: JClass,
    microphone: jboolean,
    overlay: jboolean,
    accessibility: jboolean,
    projection_consent: jboolean,
    notifications: jboolean,
    now_ms: jlong,
) -> jstring {
    let perms = PermissionSnapshot {
        microphone: microphone == JNI_TRUE,
        overlay: overlay == JNI_TRUE,
        accessibility: accessibility == JNI_TRUE,
        projection_consent: projection_consent == JNI_TRUE,
        notifications: notifications == JNI_TRUE,
    };
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.set_permissions(perms, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeIsAudioAllowed(
    _env: JNIEnv,
    _class: JClass,
) -> jboolean {
    let allowed = with_engine(0, |engine| engine.session.is_audio_capture_allowed());
    if allowed {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeOnScreenLock(
    mut env: JNIEnv,
    _class: JClass,
    locked: jboolean,
    now_ms: jlong,
) -> jstring {
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.on_screen_lock(locked == JNI_TRUE, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeSetManualPause(
    mut env: JNIEnv,
    _class: JClass,
    paused: jboolean,
    now_ms: jlong,
) -> jstring {
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.set_manual_pause(paused == JNI_TRUE, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeSetPracticeMode(
    mut env: JNIEnv,
    _class: JClass,
    enabled: jboolean,
    now_ms: jlong,
) -> jstring {
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.set_practice_mode(enabled == JNI_TRUE, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeSetBattleActive(
    mut env: JNIEnv,
    _class: JClass,
    active: jboolean,
    now_ms: jlong,
) -> jstring {
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.set_battle_active(active == JNI_TRUE, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeReportSubsystemError(
    mut env: JNIEnv,
    _class: JClass,
    detail: JString,
    now_ms: jlong,
) -> jstring {
    let msg = read_jstring(&mut env, detail);
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.report_subsystem_error(&msg, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeClearError(
    mut env: JNIEnv,
    _class: JClass,
    now_ms: jlong,
) -> jstring {
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.clear_error(now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeCurrentSessionId(
    _env: JNIEnv,
    _class: JClass,
) -> jlong {
    with_engine(0, |engine| engine.session.current_session_id() as jlong)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeIsSessionEligible(
    _env: JNIEnv,
    _class: JClass,
    session_id: jlong,
) -> jboolean {
    let ok = if session_id <= 0 {
        false
    } else {
        with_engine(0, |engine| engine.session.is_session_eligible(session_id as u64))
    };
    if ok {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeLoadCardDataJson(
    mut env: JNIEnv,
    _class: JClass,
    card_data_json: JString,
) -> jlong {
    let json = read_jstring(&mut env, card_data_json);
    let count = with_engine(0, |engine| {
        engine.knowledge.load_card_data_json(&json).unwrap_or(0)
    });
    count as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeParseTranscript(
    mut env: JNIEnv,
    _class: JClass,
    transcript: JString,
    deck_json: JString,
    now_ms: jlong,
) -> jstring {
    let raw = read_jstring(&mut env, transcript);
    let deck_raw = read_jstring(&mut env, deck_json);
    let deck_cards: Vec<String> = serde_json::from_str(&deck_raw).unwrap_or_default();
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let env_out = engine.parse_transcript(&raw, &deck_cards, now_ms.max(0) as u64);
        serde_json::to_string(&env_out).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeExplainCard(
    mut env: JNIEnv,
    _class: JClass,
    card_name: JString,
) -> jstring {
    let name = read_jstring(&mut env, card_name);
    let resp = with_engine(0, |engine| {
        engine
            .knowledge
            .explain_card(&name)
            .unwrap_or_else(|| format!("I do not have local metadata for {name}."))
    });
    to_jstring(&mut env, &resp)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeExplainMechanic(
    mut env: JNIEnv,
    _class: JClass,
    topic: JString,
) -> jstring {
    let t = read_jstring(&mut env, topic);
    let resp = with_engine(0, |engine| {
        engine
            .knowledge
            .explain_mechanic(&t)
            .unwrap_or_else(|| format!("I do not have a glossary entry for {t}."))
    });
    to_jstring(&mut env, &resp)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeExplainZone(
    mut env: JNIEnv,
    _class: JClass,
    zone_id: JString,
) -> jstring {
    let z = read_jstring(&mut env, zone_id);
    let resp = with_engine(0, |engine| {
        engine
            .knowledge
            .explain_zone(&z)
            .unwrap_or_else(|| format!("Zone {z} is an arena deployment target."))
    });
    to_jstring(&mut env, &resp)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeInitVision(
    mut env: JNIEnv,
    _class: JClass,
    model_path: JString,
    classes_json: JString,
) -> jlong {
    let m_path = read_jstring(&mut env, model_path);
    let c_json = read_jstring(&mut env, classes_json);
    let res = with_engine(0, |engine| {
        engine.vision.init_classifier(&m_path, &c_json).unwrap_or(0)
    });
    res as jlong
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeSetGeometry(
    mut env: JNIEnv,
    _class: JClass,
    width: jint,
    height: jint,
    inset_top: jint,
    inset_bottom: jint,
) -> jstring {
    let geom = ScreenGeometry {
        width: width.max(0) as u32,
        height: height.max(0) as u32,
        inset_top: inset_top.max(0) as u32,
        inset_bottom: inset_bottom.max(0) as u32,
    };
    let json = with_engine(0, |engine| {
        engine.geometry = geom;
        let rois = compute_calibrated_rois(geom);
        serde_json::to_string(&rois).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeProcessFrame(
    mut env: JNIEnv,
    _class: JClass,
    argb_pixels: JIntArray,
    width: jint,
    height: jint,
    inset_top: jint,
    inset_bottom: jint,
    deck_json: JString,
    phase_str: JString,
    now_ms: jlong,
    source_session_id: jlong,
    received_at_ms: jlong,
) -> jstring {
    if width <= 0 || height <= 0 || width > 8192 || height > 8192
        || inset_top < 0 || inset_bottom < 0
        || i64::from(inset_top) + i64::from(inset_bottom) >= i64::from(height)
        || i64::from(width) * i64::from(height) > 16_777_216 {
        return to_jstring(&mut env, r#"{"error":"Invalid frame dimensions"}"#);
    }
    let len = match env.get_array_length(&argb_pixels) {
        Ok(len) if i64::from(len) == i64::from(width) * i64::from(height) => len as usize,
        Ok(_) => return to_jstring(&mut env, r#"{"error":"Frame pixel count does not match dimensions"}"#),
        Err(_) => return std::ptr::null_mut(),
    };
    let deck_raw = read_jstring(&mut env, deck_json);
    if env.exception_check().unwrap_or(true) { return std::ptr::null_mut(); }
    let phase_raw = read_jstring(&mut env, phase_str);
    if env.exception_check().unwrap_or(true) { return std::ptr::null_mut(); }
    let deck_cards: Vec<String> = serde_json::from_str(&deck_raw).unwrap_or_default();
    let phase = match phase_raw.as_str() {
        "DOUBLE" | "DOUBLE_2X" => BattlePhase::Double2x,
        "TRIPLE" | "TRIPLE_3X" => BattlePhase::Triple3x,
        "NORMAL" | "NORMAL_1X" => BattlePhase::Normal1x,
        _ => BattlePhase::Unknown,
    };

    let mut buf = vec![0i32; len];
    if env.get_int_array_region(&argb_pixels, 0, &mut buf).is_err() {
        return std::ptr::null_mut();
    }
    let u32_slice: &[u32] = bytemuck_cast_i32_to_u32(&buf);
    let geom = ScreenGeometry {
        width: width.max(0) as u32,
        height: height.max(0) as u32,
        inset_top: inset_top.max(0) as u32,
        inset_bottom: inset_bottom.max(0) as u32,
    };

    let json = with_engine(now_ms.max(0) as u64, |engine| {
        if source_session_id <= 0 || now_ms < 0 || received_at_ms < 0 {
            return serde_json::json!({"error": "Invalid frame session or timestamp"}).to_string();
        }
        if let Err(error) = engine.validate_screen_frame(source_session_id as u64, now_ms as u64, received_at_ms as u64) {
            return serde_json::json!({"error": error}).to_string();
        }
        engine.geometry = geom;
        let out = engine.vision.process_frame(
            source_session_id as u64,
            u32_slice,
            geom,
            &deck_cards,
            phase,
            now_ms.max(0) as u64,
            &engine.knowledge,
        );
        serde_json::to_string(&out).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeResolveZoneJson(
    mut env: JNIEnv,
    _class: JClass,
    zone_id: JString,
    card_name: JString,
) -> jstring {
    let zid = read_jstring(&mut env, zone_id);
    let cname = read_jstring(&mut env, card_name);
    let json = with_engine(0, |engine| {
        let anywhere = engine
            .knowledge
            .get_card(&cname)
            .map(|c| c.anywhere_deploy)
            .unwrap_or(false);
        match resolve_zone_point(&zid, engine.geometry, anywhere) {
            Ok(res) => serde_json::to_string(&res).unwrap_or_else(|_| "{}".to_string()),
            Err(err) => serde_json::json!({ "error": err }).to_string(),
        }
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeGetGameStateJson(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(0, |engine| {
        serde_json::to_string(engine.vision.current_state()).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

fn bytemuck_cast_i32_to_u32(slice: &[i32]) -> &[u32] {
    // SAFETY: i32 and u32 have identical 4-byte size, alignment, and valid bit patterns.
    unsafe { std::slice::from_raw_parts(slice.as_ptr() as *const u32, slice.len()) }
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeHandleTranscript(
    mut env: JNIEnv,
    _class: JClass,
    transcript: JString,
    deck_json: JString,
    speech_onset_ms: jlong,
    speech_endpoint_ms: jlong,
    recognition_ms: jlong,
    now_ms: jlong,
    source_session_id: jlong,
    require_audio: jboolean,
) -> jstring {
    let raw = read_jstring(&mut env, transcript);
    if env.exception_check().unwrap_or(true) { return std::ptr::null_mut(); }
    let deck_raw = read_jstring(&mut env, deck_json);
    if env.exception_check().unwrap_or(true) { return std::ptr::null_mut(); }
    let deck_cards: Vec<String> = serde_json::from_str(&deck_raw).unwrap_or_default();
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let out = engine.handle_transcript_for_session(
            source_session_id.max(0) as u64,
            require_audio != JNI_FALSE,
            &raw,
            &deck_cards,
            speech_onset_ms.max(0) as u64,
            speech_endpoint_ms.max(0) as u64,
            recognition_ms.max(0) as u64,
            now_ms.max(0) as u64,
        );
        match out {
            Ok(result) => serde_json::to_string(&result).unwrap_or_else(|_| "{}".to_string()),
            Err(reason) => serde_json::json!({"error": reason, "ui_status": reason}).to_string(),
        }
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeTickQueue(
    mut env: JNIEnv,
    _class: JClass,
    now_ms: jlong,
) -> jstring {
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let out = engine.tick_queue(now_ms.max(0) as u64);
        serde_json::to_string(&out).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeReportGestureResult(
    mut env: JNIEnv,
    _class: JClass,
    command_id: jlong,
    dispatched_ok: jboolean,
    now_ms: jlong,
) -> jstring {
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let out = engine.report_gesture_result(
            command_id.max(0) as u64,
            dispatched_ok == JNI_TRUE,
            now_ms.max(0) as u64,
        );
        serde_json::to_string(&out).unwrap_or_else(|_| "null".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeStartSimulator(
    mut env: JNIEnv,
    _class: JClass,
    deck_json: JString,
    initial_elixir: jint,
    phase_str: JString,
    now_ms: jlong,
) -> jstring {
    let deck_raw = read_jstring(&mut env, deck_json);
    let phase_raw = read_jstring(&mut env, phase_str);
    let deck: Vec<String> = serde_json::from_str(&deck_raw).unwrap_or_default();
    let phase = match phase_raw.as_str() {
        "DOUBLE" | "DOUBLE_2X" => BattlePhase::Double2x,
        "TRIPLE" | "TRIPLE_3X" => BattlePhase::Triple3x,
        _ => BattlePhase::Normal1x,
    };
    let json = with_engine(now_ms.max(0) as u64, |engine| {
        let snap = engine.start_simulator(&deck, initial_elixir as f32, phase, now_ms.max(0) as u64);
        serde_json::to_string(&snap).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeStopSimulator(
    _env: JNIEnv,
    _class: JClass,
) {
    with_engine(0, |engine| engine.stop_simulator());
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeGetSimulatorSnapshotJson(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(0, |engine| {
        serde_json::to_string(&engine.simulator.snapshot()).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeGetPendingQueueJson(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(0, |engine| {
        serde_json::to_string(&engine.scheduler.pending_list()).unwrap_or_else(|_| "[]".to_string())
    });
    to_jstring(&mut env, &json)
}

#[no_mangle]
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeGetHealthJson(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(0, |engine| {
        serde_json::to_string(&engine.health()).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}
