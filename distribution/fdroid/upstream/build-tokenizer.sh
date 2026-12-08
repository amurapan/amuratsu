#!/usr/bin/env bash
set -euo pipefail

sources=$(realpath "${1:?source directory}")
output=$(mkdir -p "${2:?output directory}" && realpath "$2")
abi=${3:?Android ABI}
case "$abi" in
    arm64-v8a) target=aarch64-linux-android; triple=$target ;;
    armeabi-v7a) target=armv7-linux-androideabi; triple=armv7a-linux-androideabi ;;
    x86) target=i686-linux-android; triple=$target ;;
    x86_64) target=x86_64-linux-android; triple=$target ;;
    *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
esac
ndk_bin="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin"
script_dir=$(cd "$(dirname "$0")" && pwd)
crate="$output/work/$abi/tokenizer"
mkdir -p "$crate/src" "$output/jni/$abi"
cp "$script_dir/tokenizer/"{Cargo.toml,Cargo.lock} "$crate/"
# This app uses DJL's TokenizersLibrary JNI. The four unrelated Candle inference
# modules have their own JNI entry points and are not used by the ONNX backend.
sed -e '/^mod ndarray;$/d' -e '/^mod layers;$/d' -e '/^mod models;$/d' -e '/^mod utils;$/d' \
    "$sources/djl/extensions/tokenizers/rust/src/lib.rs" > "$crate/src/lib.rs"
env "CC_${target//-/_}=$ndk_bin/${triple}26-clang" \
    "CXX_${target//-/_}=$ndk_bin/${triple}26-clang++" "AR_${target//-/_}=$ndk_bin/llvm-ar" \
    "RUSTFLAGS=-C linker=$ndk_bin/${triple}26-clang -C link-arg=-Wl,-z,max-page-size=16384 -C link-arg=-lc++_shared" \
    cargo build --manifest-path "$crate/Cargo.toml" --target-dir "$crate/target" \
    --target "$target" --locked --release --jobs "${JOBS:-2}"
"$ndk_bin/llvm-strip" -o "$output/jni/$abi/libdjl_tokenizer.so" "$crate/target/$target/release/libdjl_tokenizer.so"
