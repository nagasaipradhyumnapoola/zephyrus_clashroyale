fn main() {
    let target_os = std::env::var("CARGO_CFG_TARGET_OS").unwrap_or_default();
    if target_os == "android" {
        println!("cargo:rerun-if-changed=c_shim/ort_bridge.c");
        println!("cargo:rerun-if-changed=c_shim/onnxruntime_c_api.h");
        cc::Build::new()
            .file("c_shim/ort_bridge.c")
            .include("c_shim")
            .flag_if_supported("-O2")
            .flag_if_supported("-fvisibility=hidden")
            .compile("zephyrus_ort_bridge");
        println!("cargo:rustc-link-lib=dl");
    }
}
