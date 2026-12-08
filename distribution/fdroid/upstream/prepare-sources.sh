#!/usr/bin/env bash
set -euo pipefail
script_dir=$(cd "$(dirname "$0")" && pwd)
mkdir -p "${1:?dependency working directory}/sources"
sources=$(cd "$1/sources" && pwd)
while read -r name url revision; do
    dir="$sources/$name"
    if [[ ! -d "$dir/.git" ]]; then
        git init -q "$dir"
        git -C "$dir" fetch --depth=1 "$url" "$revision"
        git -C "$dir" checkout -q --detach FETCH_HEAD
    fi
    test "$(git -C "$dir" rev-parse HEAD)" = "$revision"
    git -C "$dir" diff --quiet HEAD --
done < "$script_dir/sources.lock"
git -C "$sources/ncnn" submodule update --init --depth=1 glslang
git -C "$sources/libtorrent" submodule update --init --depth=1 deps/try_signal

# Boost headers from the source release (the upstream tag is 199ef13d6034c85232431130142159af3adfce22).
archive=$(mktemp)
trap 'rm -f "$archive"' EXIT
curl --fail --location --retry 3 --output "$archive" \
    https://archives.boost.io/release/1.88.0/source/boost_1_88_0.tar.bz2
echo "46d9d2c06637b219270877c9e16155cbd015b6dc84349af064c088e9b5b12f7b  $archive" | sha256sum -c -
tar -xjf "$archive" -C "$sources" boost_1_88_0/boost boost_1_88_0/LICENSE_1_0.txt
