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
# Gradle publishes this wrapper digest for 9.4.1. The upstream wrapper
# properties also pin the distribution ZIP checksum.
echo "55243ef57851f12b070ad14f7f5bb8302daceeebc5bce5ece5fa6edb23e1145c  $sources/cloudstream/gradle/wrapper/gradle-wrapper.jar" | sha256sum -c -
CLOUDSTREAM_SOURCE_REPO="$sources/cloudstream" CLOUDSTREAM_OUTPUT_DIR="$output/cloudstream" \
    bash "$script_dir/../../../scripts/build_cloudstream_runtime.sh"
# FrostWire targets Java 17. Compile its Java API separately from the Android
# application's Java 11 sources, using the same revision as the native bindings.
classes=$(mktemp -d)
trap 'rm -rf "$classes"' EXIT
find "$sources/jlibtorrent/src/main/java" -name '*.java' -print0 |
    sort -z | xargs -0 javac -J-Xmx512m --release 17 -encoding UTF-8 -g -classpath "$classes" -sourcepath "$sources/jlibtorrent/src/main/java" -d "$classes"
mkdir -p "$output/torrent"
jar --create --file "$output/torrent/jlibtorrent-2.0.12.9.jar" --date=2000-01-01T00:00:00Z -C "$classes" .

notices="$output/assets/licenses"
mkdir -p "$notices"
for entry in cloudstream/LICENSE djl/LICENSE ncnn/LICENSE.txt ncnn/glslang/LICENSE.txt \
    jlibtorrent/LICENSE.md libtorrent/COPYING libtorrent/deps/try_signal/LICENSE \
    openssl/LICENSE.txt boost_1_88_0/LICENSE_1_0.txt; do
    install -m 0644 "$sources/$entry" "$notices/${entry//\//-}"
done
bash "$script_dir/build-tokenizer.sh" "$sources" "$output" "$abi"
bash "$script_dir/build-torrent.sh" "$sources" "$output" "$abi"
