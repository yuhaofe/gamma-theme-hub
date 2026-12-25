#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android-sdk}}"
NDK_DIR="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-$(ls -d "$SDK_ROOT"/ndk/* 2>/dev/null | sort -V | tail -n 1)}}"

if [[ -z "$NDK_DIR" || ! -d "$NDK_DIR" ]]; then
  echo "ERROR: Android NDK not found under $SDK_ROOT/ndk" >&2
  exit 1
fi

HOST_TAG="linux-x86_64"
if [[ "$(uname -s)" == "Darwin" ]]; then
  HOST_TAG="darwin-x86_64"
fi

TOOLCHAIN="$NDK_DIR/toolchains/llvm/prebuilt/$HOST_TAG/bin"
ABI="${1:-arm64-v8a}"

case "$ABI" in
  arm64-v8a)
    RUST_TARGET="aarch64-linux-android"
    CLANG_CC="$TOOLCHAIN/aarch64-linux-android26-clang"
    ;;
  armeabi-v7a)
    RUST_TARGET="armv7-linux-androideabi"
    CLANG_CC="$TOOLCHAIN/armv7a-linux-androideabi26-clang"
    ;;
  *)
    echo "Unsupported ABI: $ABI" >&2
    exit 1
    ;;
esac

export CC_aarch64_linux_android="$TOOLCHAIN/aarch64-linux-android26-clang"
export AR_aarch64_linux_android="$TOOLCHAIN/llvm-ar"
export CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TOOLCHAIN/aarch64-linux-android26-clang"

export CC_armv7_linux_androideabi="$TOOLCHAIN/armv7a-linux-androideabi26-clang"
export AR_armv7_linux_androideabi="$TOOLCHAIN/llvm-ar"
export CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER="$TOOLCHAIN/armv7a-linux-androideabi26-clang"

# Ensure Android 15/16 16KB ELF page-size alignment
export RUSTFLAGS="${RUSTFLAGS:-} -C link-arg=-Wl,-z,max-page-size=16384"

echo "Building gamma-android-jni for $ABI ($RUST_TARGET) using $CLANG_CC"
cargo build --manifest-path "$ROOT_DIR/Cargo.toml" \
  -p gamma-android-jni \
  --release \
  --target "$RUST_TARGET"

OUT_DIR="$ROOT_DIR/android-app/app/src/main/jniLibs/$ABI"
mkdir -p "$OUT_DIR"
cp "$ROOT_DIR/target/$RUST_TARGET/release/libgamma_theme_hub.so" "$OUT_DIR/libgamma_theme_hub.so"

if [[ -x "$TOOLCHAIN/llvm-strip" ]]; then
  "$TOOLCHAIN/llvm-strip" --strip-unneeded "$OUT_DIR/libgamma_theme_hub.so"
fi

ls -lh "$OUT_DIR/libgamma_theme_hub.so"
