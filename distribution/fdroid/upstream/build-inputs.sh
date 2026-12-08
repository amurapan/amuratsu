#!/usr/bin/env bash
set -euo pipefail
script_dir=$(cd "$(dirname "$0")" && pwd)
root=$(realpath "${1:?dependency working directory}")
abi=${2:?Android ABI}
: "${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}"
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to NDK 28.2.13676358}"
# JDK 21 changes the Kotlin bridge methods in AtomicList. JDK 17 reproduces
# the pinned upstream library byte-for-byte.
if ! java -version 2>&1 | grep -q 'version "17\.'; then
    echo "Use JDK 17 to build the Cloudstream runtime" >&2
    exit 1
fi
export PATH="$ANDROID_HOME/cmake/3.22.1/bin:$ANDROID_NDK_HOME/prebuilt/linux-x86_64/bin:$PATH"
sources="$root/sources"
output="$root/out"
CLOUDSTREAM_SOURCE_REPO="$sources/cloudstream" CLOUDSTREAM_OUTPUT_DIR="$output/cloudstream" \
    bash "$script_dir/../../../scripts/build_cloudstream_runtime.sh"
notices="$output/assets/licenses"
mkdir -p "$notices"
for entry in cloudstream/LICENSE djl/LICENSE ncnn/LICENSE.txt ncnn/glslang/LICENSE.txt \
    jlibtorrent/LICENSE.md libtorrent/COPYING libtorrent/deps/try_signal/LICENSE \
    openssl/LICENSE.txt boost_1_88_0/LICENSE_1_0.txt; do
    install -m 0644 "$sources/$entry" "$notices/${entry//\//-}"
done
bash "$script_dir/build-tokenizer.sh" "$sources" "$output" "$abi"
bash "$script_dir/build-torrent.sh" "$sources" "$output" "$abi"
