# Rust native core

The real `zephyrus-core` crate builds to libzephyrus_core.so for arm64-v8a and x86_64 using the NDK and typed Kotlin/JNI gateway. Cargo.lock pins dependencies; release uses size optimization, ThinLTO, one codegen unit, panic=abort and symbol stripping.

Modules cover session, intent/aliases, knowledge/response, game_state, vision/delta/elixir/spatial, validator/scheduler/verify/simulator and telemetry. The process-global JNI engine is serialized by OnceLock<Mutex<ZephyrusEngine>>.

Transcript source IDs and audio requirements are checked under that mutex before parsing/queueing. Frame IDs, capture times, dimensions and pixel counts are validated before processing. Lifecycle changes clear invalid queue/verifier/simulator/observation state synchronously. UI feedback preferences have a nonactivating native setter.

## Unsafe and FFI scope

The former zero-unsafe claim was incorrect. Actual unsafe sites include three C-shim calls in vision.rs (init/classify/release) and a borrowed i32-to-u32 pixel-slice reinterpretation in jni_bridge.rs. JNI uses the jni crate for JVM strings/arrays; the signed/unsigned slice conversion has identical size/alignment/bit-pattern requirements. Vision buffers outlive synchronous C calls; Android engine access is serialized by the JNI mutex.

C shim code dynamically resolves the shared ONNX Runtime API and manages its native handles. This boundary needs actual Android inference tests; host builds replace native classifier calls with test stubs and cannot establish ONNX behavior.

Mutex poison recovery is not panic prevention. The release panic=abort policy means an unexpected native panic can terminate the process; no claim of universal panic containment is made. Keep fallible validation at the boundary and test malformed input. Native inference can hold the mutex, so physical foreground-loss response under load must be measured.
