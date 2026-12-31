# Third-Party Notices

Dakhl itself is licensed under the [MIT License](LICENSE) (`Copyright (c) 2026 Erfan Sadeghinezhad`).

It also bundles the following third-party components and models:

## 1. tinyasr / TelegramMessenger/TinyASR

- **License:** [Apache License 2.0](LICENSES/Apache-2.0.txt)
- **Sources:**
  - Runtime library: https://github.com/dkaraush/tinyasr
  - Model weights: https://huggingface.co/TelegramMessenger/TinyASR
- **Bundled files in this repository:**
  - `app/src/main/jniLibs/arm64-v8a/libtinyasr_jni.so` (compiled from `dkaraush/tinyasr` with the JNI bridge in `native/tinyasr_jni.c`)
  - `app/src/main/assets/tinyasr/en-fa.tzf.gz` (Persian/English quantized INT4 speech recognition model)

Note: The changes made for Dakhl are contained in the JNI wrapper (`native/tinyasr_jni.c`) and the Kotlin integration layer (`app/src/main/kotlin/com/hesab/app/stt/`); the `tinyasr` Rust library source itself was compiled unmodified.

## 2. Silero VAD

- **License:** [MIT License](LICENSES/MIT-Silero-VAD.txt) (`Copyright (c) 2020-present Silero Team`)
- **Source:** https://github.com/snakers4/silero-vad
- **Bundled file in this repository:**
  - `app/src/main/assets/tinyasr/silero_vad.onnx.gz` (voice activity detection model distributed alongside TinyASR)
