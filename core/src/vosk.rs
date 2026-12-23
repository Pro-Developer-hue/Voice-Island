//! Vosk C API plus its JNI surface. All calls for one handle come from one thread.
use crate::transcript::{field, join};
use jni::objects::{JClass, JShortArray, JString};
use jni::sys::{jint, jlong, jstring};
use jni::JNIEnv;
use std::ffi::{c_char, c_float, c_int, c_void, CStr, CString};

extern "C" {
    fn vosk_model_new(path: *const c_char) -> *mut c_void;
    fn vosk_model_free(model: *mut c_void);
    fn vosk_recognizer_new(model: *mut c_void, sample_rate: c_float) -> *mut c_void;
    fn vosk_recognizer_free(rec: *mut c_void);
    fn vosk_recognizer_accept_waveform_s(rec: *mut c_void, data: *const i16, len: c_int) -> c_int;
    fn vosk_recognizer_result(rec: *mut c_void) -> *const c_char;
    fn vosk_recognizer_partial_result(rec: *mut c_void) -> *const c_char;
    fn vosk_recognizer_final_result(rec: *mut c_void) -> *const c_char;
}

struct Session {
    model: *mut c_void,
    rec: *mut c_void,
    done: String,
}

unsafe fn value(json: *const c_char, key: &str) -> String {
    if json.is_null() {
        return String::new();
    }
    field(&CStr::from_ptr(json).to_string_lossy(), key).to_string()
}

fn java_string(env: &JNIEnv, s: &str) -> jstring {
    env.new_string(s)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

/// Returns 0 if the model cannot be loaded.
#[no_mangle]
pub extern "system" fn Java_io_github_prodeveloperhue_voiceisland_Core_open(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jlong {
    let Ok(path) = env.get_string(&path) else { return 0 };
    let Ok(path) = CString::new(String::from(path)) else { return 0 };
    unsafe {
        let model = vosk_model_new(path.as_ptr());
        if model.is_null() {
            return 0;
        }
        let rec = vosk_recognizer_new(model, 16000.0);
        if rec.is_null() {
            vosk_model_free(model);
            return 0;
        }
        Box::into_raw(Box::new(Session { model, rec, done: String::new() })) as jlong
    }
}

/// Feeds 16 kHz mono audio and returns everything heard so far.
#[no_mangle]
pub extern "system" fn Java_io_github_prodeveloperhue_voiceisland_Core_feed(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
    audio: JShortArray,
    len: jint,
) -> jstring {
    let session = unsafe { &mut *(handle as *mut Session) };
    let mut samples = vec![0i16; len.max(0) as usize];
    if env.get_short_array_region(&audio, 0, &mut samples).is_err() {
        return java_string(&env, &session.done);
    }
    let text = unsafe {
        let n = samples.len() as c_int;
        if vosk_recognizer_accept_waveform_s(session.rec, samples.as_ptr(), n) == 1 {
            let part = value(vosk_recognizer_result(session.rec), "text");
            session.done = join(&session.done, &part);
            session.done.clone()
        } else {
            let part = value(vosk_recognizer_partial_result(session.rec), "partial");
            join(&session.done, &part)
        }
    };
    java_string(&env, &text)
}

/// Returns the final text and resets the recognizer for the next dictation.
#[no_mangle]
pub extern "system" fn Java_io_github_prodeveloperhue_voiceisland_Core_finish(
    env: JNIEnv,
    _class: JClass,
    handle: jlong,
) -> jstring {
    let session = unsafe { &mut *(handle as *mut Session) };
    let tail = unsafe { value(vosk_recognizer_final_result(session.rec), "text") };
    let text = join(&session.done, &tail);
    session.done.clear();
    java_string(&env, &text)
}

#[no_mangle]
pub extern "system" fn Java_io_github_prodeveloperhue_voiceisland_Core_close(
    _env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    if handle == 0 {
        return;
    }
    unsafe {
        let session = Box::from_raw(handle as *mut Session);
        vosk_recognizer_free(session.rec);
        vosk_model_free(session.model);
    }
}
