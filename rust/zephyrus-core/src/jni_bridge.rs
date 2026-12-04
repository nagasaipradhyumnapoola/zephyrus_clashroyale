use crate::engine::ZephyrusEngine;
use crate::session::PermissionSnapshot;
use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jlong, jstring, JNI_FALSE, JNI_TRUE};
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
        let snap = engine.session.on_screen_lock(locked == JNI_TRUE, now_ms.max(0) as u64);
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
        let snap = engine.session.set_manual_pause(paused == JNI_TRUE, now_ms.max(0) as u64);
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
        let snap = engine.session.set_practice_mode(enabled == JNI_TRUE, now_ms.max(0) as u64);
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
        let snap = engine.session.set_battle_active(active == JNI_TRUE, now_ms.max(0) as u64);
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
        let snap = engine.session.report_subsystem_error(&msg, now_ms.max(0) as u64);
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
        let snap = engine.session.clear_error(now_ms.max(0) as u64);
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
pub extern "system" fn Java_com_zephyrus_controller_nativecore_ZephyrusNative_nativeGetHealthJson(
    mut env: JNIEnv,
    _class: JClass,
) -> jstring {
    let json = with_engine(0, |engine| {
        serde_json::to_string(&engine.health()).unwrap_or_else(|_| "{}".to_string())
    });
    to_jstring(&mut env, &json)
}
