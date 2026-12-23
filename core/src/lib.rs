use jni::{objects::JClass, sys::jstring, JNIEnv};

mod transcript;
#[cfg(target_os = "android")]
mod vosk;

pub fn status() -> String {
    format!("Rust core {} ready", env!("CARGO_PKG_VERSION"))
}

#[no_mangle]
pub extern "system" fn Java_io_github_prodeveloperhue_voiceisland_Core_status(
    env: JNIEnv,
    _class: JClass,
) -> jstring {
    env.new_string(status())
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    #[test]
    fn reports_ready() {
        assert!(super::status().ends_with("ready"));
    }
}
