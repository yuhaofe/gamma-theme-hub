# Gamma Theme Hub

A native Android 3DS theme downloader and unpacker for **GammaOS** (3DS Menu Theme), powered by **Kotlin + Jetpack Compose** (true dual-physical-screen interactive dual-Activity architecture) and a **pure-Rust core engine** (`crates/ctr-unpacker`, `crates/theme-sources`, `crates/gamma-storage`).

## Features

- **True Dual-Screen Bidirectional Touch & Zero-Restart Screen Swap (`com.yuhaofe.gammathemehub`)**:
  - **Dual Physical Displays** (Retroid Pocket Duo / Duo Lite, AYN Thor, AYANEO Pocket DS, Anbernic RG DS without DualStack): launches `MainActivity` and `SecondaryActivity` on each physical display sharing a single in-process `StateFlow` (`ThemeHubStore`). **Both screens are 100% interactive and touchable** (Prev/Next preview, Download CTA, Search, WebView, Settings), and tapping **⇄ 交换上下屏** swaps the two screens instantaneously in one Compose frame with zero Activity restart.
  - **GammaOS DualStack Mode** (Anbernic RG DS / RG DS Plus tall stacked display `640×960` / `1024×1536`): automatically splits 50/50 into Display Screen + Control Screen with configurable hinge gap (`0 / 8 / 16 / 24 dp`).
  - **Handheld Gamepad Shortcuts**: `D-Pad Up/Down` previews themes live on the Display Screen, `A` opens download, `X` swaps top/bottom screens, `L1/R1` switches regions, `B` goes back.
- **hShop Official 3DS Theme Catalog**:
  - Browse North America (`USA`), Europe (`EUR`), and Japan (`JPN`) themes with sorting (`Downloads`, `Added Date`, `Name`, `Size`) and pagination.
  - Full-text keyword search scoped to the `themes` category.
  - Coil-cached 48×48 icons and full 3DS top/bottom screen theme previews (`theme-preview`).
- **Compliant Interactive Download Flow**:
  - Opens an embedded Android `WebView` to the official `hshop.erista.me/t/{id}` page so the user completes Cloudflare Turnstile directly.
  - Automatically hands the authorized direct download link to the native Rust streaming downloader and unpacker.
- **Pure-Rust 3-Stage CIA Unpacking Engine (`crates/ctr-unpacker`)**:
  - **Stage 1 (`CIA → NCCH0`)**: Parses CIA headers, TMD chunk records, and Content 0.
  - **Stage 2 (`NCCH0 → IVFC/RomFS`)**: Supports unencrypted (`NoCrypto`) and zero-key `FixedCryptoKey` partitions; traverses UTF-16LE RomFS tables and parses hShop File Forwarder `/config.ini`.
  - **Stage 3 (`ZIP → GammaOS Theme`)**: Safely extracts `body_LZ.bin`, `bgm.bcstm`, `info.smdh`, and `preview.png` with Zip-Slip protection and parses 3DS `info.smdh` localized titles.
  - Does **not** bundle any proprietary Nintendo keys or private third-party credentials.
- **GammaOS Storage & Naming (`crates/gamma-storage`)**:
  - Preserves CJK Unicode theme names (Chinese / Japanese / Korean) with FAT32/exFAT-safe sanitization and optional `[USA]` / `[EUR]` / `[JPN]` region tags.
  - Atomic staged installation into `<StorageRoot>/Themes/<name>/` (internal storage `/storage/emulated/0/Themes` or removable microSD `/storage/<UUID>/Themes`).
  - Interactive conflict prompt when a theme directory already exists (**Overwrite**, **Keep Both**, or **Cancel**).

## Project Structure

```text
gamma-theme-hub/
├── android-app/                        # Kotlin + Jetpack Compose Android app (`com.yuhaofe.gammathemehub`)
│   └── app/src/main/java/com/yuhaofe/gammathemehub/
│       ├── MainActivity.kt             # Primary display Activity (Dual-Hardware / DualStack / Single)
│       ├── SecondaryActivity.kt        # Secondary physical display Activity (full touch + shared StateFlow)
│       ├── state/ThemeHubStore.kt      # Process-wide StateFlow store shared across both screens
│       ├── nativebridge/RustBridge.kt  # JNI bridge to libgamma_theme_hub.so
│       └── ui/                         # Compose PreviewPane, ControlPane, Browse, Installed, Settings, WebView
├── scripts/build-rust-android.sh       # Cross-compiles libgamma_theme_hub.so (16KB page-aligned)
└── crates/
    ├── ctr-unpacker/                   # Pure-Rust CIA / NCCH / RomFS / ZIP / SMDH unpacker
    ├── theme-sources/                  # hShop public web parser, downloader, Unicode naming
    ├── gamma-storage/                  # GammaOS Themes/ scanner, atomic installer
    └── gamma-android-jni/              # Thin JNI cdylib bridge (`libgamma_theme_hub.so`)
```

## Branching & Build

- Feature development takes place on `feat/*` / `develop` branches; `main` is reserved for verified releases.
- Build commands:

```bash
# 1. Run pure-Rust unit tests
cargo test --workspace

# 2. Cross-compile Rust JNI library for arm64-v8a
bash scripts/build-rust-android.sh arm64-v8a

# 3. Build Android Release APK
cd android-app && ./gradlew assembleRelease
```

## Documentation

- [开发进展、实战经验与避坑指南 (Dev Log & Lessons Learned)](docs/dev-log-and-lessons.md)
