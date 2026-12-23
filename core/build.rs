fn main() {
    println!("cargo:rerun-if-env-changed=VOSK_LIB_DIR");
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() != Ok("android") {
        return; // host tests don't link Vosk
    }
    let abi = match std::env::var("CARGO_CFG_TARGET_ARCH").as_deref() {
        Ok("aarch64") => "arm64-v8a",
        _ => "armeabi-v7a",
    };
    let dir = std::env::var("VOSK_LIB_DIR").expect("set VOSK_LIB_DIR");
    println!("cargo:rustc-link-search=native={dir}/{abi}");
    println!("cargo:rustc-link-lib=dylib=vosk");
}
