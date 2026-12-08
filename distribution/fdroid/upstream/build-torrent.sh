#!/usr/bin/env bash
set -euo pipefail

# The input directories are the upstream sources pinned in sources.lock.
sources=$(realpath "${1:?source directory}")
output=$(mkdir -p "${2:?output directory}" && realpath "$2")
abi=${3:?Android ABI}
case "$abi" in
    arm64-v8a) openssl_target=android-arm64 ;;
    armeabi-v7a) openssl_target=android-arm ;;
    x86) openssl_target=android-x86 ;;
    x86_64) openssl_target=android-x86_64 ;;
    *) echo "Unsupported ABI: $abi" >&2; exit 1 ;;
esac

script_dir=$(cd "$(dirname "$0")" && pwd)
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to the Android NDK directory}"
export ANDROID_NDK_ROOT="$ANDROID_NDK_HOME"
export PATH="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin:$PATH"
prefix="$output/work/$abi/ssl"
mkdir -p "$prefix" "$output/work/$abi/openssl" "$output/jni/$abi"
(
    cd "$output/work/$abi/openssl"
    "$sources/openssl/Configure" "$openssl_target" -D__ANDROID_API__=26 --prefix="$prefix" \
        --libdir=lib no-shared no-tests no-apps no-docs no-module
    make -j"${JOBS:-2}" build_libs
    make install_dev
)
cmake -S "$script_dir/torrent" -B "$output/work/$abi/torrent" -G Ninja \
    -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK_HOME/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-26 -DANDROID_STL=c++_shared \
    -DCMAKE_BUILD_TYPE=Release -DOPENSSL_ROOT_DIR="$prefix" \
    -DOPENSSL_INCLUDE_DIR="$prefix/include" -DOPENSSL_SSL_LIBRARY="$prefix/lib/libssl.a" \
    -DOPENSSL_CRYPTO_LIBRARY="$prefix/lib/libcrypto.a" -DBoost_INCLUDE_DIR="$sources/boost_1_88_0" \
    -DLIBTORRENT_SOURCE_DIR="$sources/libtorrent" -DJLIBTORRENT_SOURCE_DIR="$sources/jlibtorrent"
cmake --build "$output/work/$abi/torrent" --target jlibtorrent -j"${JOBS:-2}"
"$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip" --strip-unneeded \
    -o "$output/jni/$abi/libjlibtorrent-2.0.12.9.so" "$output/work/$abi/torrent/libjlibtorrent.so"
