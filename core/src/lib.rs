use jni::{
    objects::{JClass, JString},
    sys::jstring,
    JNIEnv,
};

mod command;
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

#[no_mangle]
pub extern "system" fn Java_io_github_prodeveloperhue_voiceisland_Core_parse(
    mut env: JNIEnv,
    _class: JClass,
    text: JString,
) -> jstring {
    let said: String = env.get_string(&text).map(Into::into).unwrap_or_default();
    env.new_string(command::parse(&said))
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
