#!/usr/bin/env bash
set -euo pipefail
out=app/src/main/jniLibs/arm64-v8a
mkdir -p "$out"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
base=https://buildbot.libretro.com/nightly/android/latest/arm64-v8a
for core in fuse puae nestopia snes9x genesis_plus_gx mgba pcsx_rearmed swanstation dosbox_pure; do
  name="${core}_libretro_android.so"
  curl --fail --location --retry 3 --max-time 180 "$base/$name.zip" -o "$tmp/$name.zip"
  unzip -p "$tmp/$name.zip" "$name" > "$out/lib$name"
  readelf -h "$out/lib$name" | grep -q AArch64
  readelf -Ws "$out/lib$name" | grep 'retro_init' > /dev/null
  sha256sum "$out/lib$name"
done

