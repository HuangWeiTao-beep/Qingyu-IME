#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
out="$PWD/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$out" .cache
pkg=.cache/trime-arm64.apk
if [ ! -f "$pkg" ]; then
  curl -fL --retry 2 https://github.com/osfans/trime/releases/download/v3.3.13/com.osfans.trime-v3.3.13-0-gb5cad1a4-arm64-v8a-release.apk -o "$pkg.part"
  mv "$pkg.part" "$pkg"
fi
echo "e7535ea421a25962eb2ea37c46ff867838e69d33ba6d935876ab84d108de5020  $pkg" | sha256sum -c -
unzip -p "$pkg" lib/arm64-v8a/librime_jni.so > "$out/librime_jni.so"
echo "46d348441416a6cc51a7a3ed2f123d68af358d761df28d70ba9bbac407e015a2  $out/librime_jni.so" | sha256sum -c -
cc="${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME}/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android29-clang"
flags=(-shared -Wall -Werror -O2 -fPIC -Wl,-z,max-page-size=16384 -Wl,--no-undefined -Wl,--exclude-libs,ALL -Wl,-s)
"$cc" "${flags[@]}" app/src/main/cpp/bridge.c -L"$out" -lrime_jni -o "$out/libqingyu.so"
tiny=third_party/tinyasr
cargo build --manifest-path "$tiny/Cargo.toml" --release --offline --locked --target aarch64-linux-android --features c-api
"$cc" "${flags[@]}" -I"$tiny/include" app/src/main/cpp/voice.c "$tiny/target/aarch64-linux-android/release/libtinyasr.a" -ldl -llog -lm -o "$out/libdictate.so"
