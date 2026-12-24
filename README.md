# Gamma Theme Hub

A native Android 3DS theme downloader and unpacker for **GammaOS** (3DS Menu Theme), built with **[Native Shell (`nsh.dev`)](https://nsh.dev/)** in **TSX + Rust mixed mode**.

## Features

- **hShop Official 3DS Theme Catalog**:
  - Browse North America (`USA`), Europe (`EUR`), and Japan (`JPN`) themes with sorting (`Downloads`, `Added Date`, `Name`, `Size`) and pagination.
  - Full-text keyword search scoped to the `themes` category.
  - Native 48×48 icons and full 3DS top/bottom screen theme previews (`theme-preview`).
- **Compliant Interactive Download Flow**:
  - Opens an embedded Native Shell `WebView` to the official `hshop.erista.me/t/{id}` page so the user completes Cloudflare Turnstile directly.
  - Automatically hands the authorized direct download link (or WebView download file) to the native Rust streaming downloader and unpacker.
- **Pure-Rust 3-Stage CIA Unpacking Engine (`crates/ctr-unpacker`)**:
  - **Stage 1 (`CIA → NCCH0`)**: Parses CIA headers, TMD chunk records, and Content 0.
  - **Stage 2 (`NCCH0 → IVFC/RomFS`)**: Supports unencrypted (`NoCrypto`) and zero-key `FixedCryptoKey` partitions; traverses UTF-16LE RomFS tables and parses hShop File Forwarder `/config.ini`.
  - **Stage 3 (`ZIP → GammaOS Theme`)**: Safely extracts `body_LZ.bin`, `bgm.bcstm`, `info.smdh`, and `preview.png` with Zip-Slip protection and parses 3DS `info.smdh` localized titles.
  - Does **not** bundle any proprietary Nintendo keys or private third-party credentials.
- **GammaOS Dual-Screen & Top/Bottom Swap (`com.yuhaofe.gammathemehub`)**:
  - **DualStack Split Mode** (Anbernic RG DS / RG DS Plus): Automatically splits tall DualStack windows 50/50 into a 3DS-style **Display Screen** (live large theme artwork, metadata & download progress) and **Control Screen** (search, lists, actions & inline WebView Turnstile), with configurable hinge gap (`0 / 8 / 16 / 24 px`).
  - **Hardware Multi-Display Mode** (Retroid Pocket Duo / Duo Lite, AYN Thor, etc.): Automatically drives the secondary physical Android `Display` with a non-focus-stealing native `Presentation` preview synced in real time with cached artwork.
  - **One-Tap Top/Bottom Screen Swap (`⇄ 交换上下屏`)**: Instantly flips Display/Control screens in DualStack mode or moves the main Activity & secondary `Presentation` across physical displays on 2-display devices.
- **GammaOS Storage & Naming (`crates/gamma-storage`)**:
  - Preserves CJK Unicode theme names (Chinese / Japanese / Korean) with FAT32/exFAT-safe sanitization and optional `[USA]` / `[EUR]` / `[JPN]` region tags.
  - Atomic staged installation into `<StorageRoot>/Themes/<name>/` (internal storage `/storage/emulated/0/Themes` or removable microSD `/storage/<UUID>/Themes`).
  - Interactive conflict prompt when a theme directory already exists (**Overwrite**, **Keep Both**, or **Cancel**).
  - Manage installed themes (view SMDH metadata & BGM/SMDH badges, rename, delete) and import local `.cia` / `.zip` packages.

## Project Structure

```text
gamma-theme-hub/
├── App.tsx                             # Native Shell TSX entry (single + DualStack + dual-display layouts)
├── App.test.tsx                        # Headless UI tests (`nsh test`)
├── nsh.json                            # App manifest (`com.yuhaofe.gammathemehub`), capabilities, Android libraries
├── assets/icon.svg                     # 3DS-inspired vector launcher icon
├── android/java/.../DualScreenHelper.java  # Zero-dep Android Presentation & display swap helper
├── scripts/build-android-helper.sh     # Compiles dual-screen.jar against android.jar
├── src/                                # TSX UI pages, DualPreviewPane, components, reactive signals
├── ext/gamma-theme-hub-native/         # Native Shell Rust `nshm` bridge (`ThemeHub`)
└── crates/
    ├── ctr-unpacker/                   # Pure-Rust CIA / NCCH / RomFS / ZIP / SMDH unpacker
    ├── theme-sources/                  # hShop public web parser, downloader, Unicode naming
    └── gamma-storage/                  # GammaOS Themes/ scanner, atomic installer, Android JNI bridge
```

## Development & Testing

```bash
# Run pure-Rust unit tests (CIA/NCCH/RomFS/ZIP/SMDH, hShop HTML parser, atomic installer)
cargo test --workspace

# Type-check Rust extension + TSX UI
nsh check

# Run headless TSX + Rust UI tests
nsh test

# Package Android APK (requires Android SDK + NDK + nsh android component)
nsh package --target android
```

## Applying Themes on GammaOS

After installing a theme with Gamma Theme Hub, open **Settings › Theme Settings › 3DS Theme** on your GammaOS handheld to select and apply it immediately.

## Documentation

- [开发进展、实战经验与避坑指南 (Dev Log & Lessons Learned)](docs/dev-log-and-lessons.md)

