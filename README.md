# Voice Easy — Offline Speech Recognition for Android

Voice Easy (`com.voiceeasy.app`) is a lightweight, Arabic-first (RTL) and English (LTR) offline speech recognition Android application built with **Kotlin**, **Jetpack Compose**, **Room**, **DataStore**, **AudioRecord**, and the original **Telegram TinyASR** Rust engine (`dkaraush/tinyasr`, C API v10).

## Verified Upstream Pins
- **Engine repository:** `https://github.com/dkaraush/tinyasr`
- **Pinned commit:** `c2e03f26442ab2e4b9e14c3919a85eede2f86d84` (API v10, Apache-2.0)
- **Model repository:** `https://huggingface.co/TelegramMessenger/TinyASR`
- **Pinned HF revision:** `0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239` (Apache-2.0)
- **Audio contract:** Mono float PCM, **16,000 Hz**, normalized to `[-1.0, 1.0]`
- **English pack note:** Official `TelegramMessenger/TinyASR` does **not** publish a standalone `en.tzf.gz`; English is served via official multilingual packs (`en-es-it-pt.tzf.gz` and `en-ru-uk.tzf.gz`).

## Key Capabilities
- **Real TinyASR JNI Bridge (`native/jni/tinyasr_jni.c`):** Directly binds `include/tinyasr.h` & `include/tinylid.h` with `pin_to_big_cores()`, thread pinning, bounded streaming sessions, and zero mock/fake transcription.
- **Offline Model Manager:** Downloads official `.gz` archives from the pinned Hugging Face revision using OkHttp with HTTP Range pause/resume, cancellation, retry, available-storage checks, SHA-256 verification, gzip decompression integrity checks, and atomic installs inside app-private storage (no broad storage permissions).
- **Live Streaming & Editor:** AudioRecord 16 kHz capture with reusable bounded frame queue, AudioFocus pause handling, optional WAV recording to app-private storage, live waveform, separate Partial vs Final badges, and full native text editing with undo, select all, copy, paste, share, save, and clear confirmation.
- **Local Privacy:** No accounts, no analytics, no ads, no cloud speech APIs. Audio and transcripts stay strictly on the device.
- **Licensing:** See `docs/TINYASR_LICENSE.txt` and the in-app **Open-Source Licenses & TinyASR Attribution** dialog.

See [BUILD.md](BUILD.md) for GitHub Actions build and signing instructions.
