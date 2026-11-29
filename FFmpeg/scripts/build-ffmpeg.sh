#!/usr/bin/env bash
# Builds the LGPL FFmpeg shared libraries used by the video fallback player for one Android ABI.
#
# Usage: build-ffmpeg.sh <armeabi-v7a|arm64-v8a|x86|x86_64>
#
# Environment:
#   ANDROID_NDK_ROOT  (required) NDK root directory.
#   FFMPEG_HOST_CC    (optional) Host C compiler, needed on MSYS2 where none is on PATH.
#   FFMPEG_OUT_DIR    (optional) Output directory, defaults to FFmpeg/prebuilt.
#   FFMPEG_JOBS       (optional) Parallel make jobs, defaults to the core count.
set -euo pipefail

FFMPEG_VERSION="9.0.3"
FFMPEG_SHA256="ca9648b3add91f598ae8fecdddc18d8e58adc210efff22fd14a3ed39664aa7da"
FFMPEG_URL="https://ffmpeg.org/releases/ffmpeg-${FFMPEG_VERSION}.tar.xz"
API_LEVEL=24

die() { echo "error: $*" >&2; exit 1; }

ABI="${1:-}"
[ -n "$ABI" ] || die "usage: $0 <armeabi-v7a|arm64-v8a|x86|x86_64>"
[ -n "${ANDROID_NDK_ROOT:-}" ] || die "ANDROID_NDK_ROOT is not set"
[ -d "$ANDROID_NDK_ROOT" ] || die "ANDROID_NDK_ROOT does not exist: $ANDROID_NDK_ROOT"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
FFMPEG_DIR="$(dirname "$SCRIPT_DIR")"
BUILD_ROOT="$FFMPEG_DIR/.ffmpeg-build"
OUT_DIR="${FFMPEG_OUT_DIR:-$FFMPEG_DIR/prebuilt}"

case "$(uname -s)" in
    MINGW*|MSYS*) HOST_TAG="windows-x86_64"; EXE=".exe" ;;
    *) HOST_TAG="linux-x86_64"; EXE="" ;;
esac

TOOLCHAIN="$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/$HOST_TAG"
BIN="$TOOLCHAIN/bin"
[ -d "$BIN" ] || die "NDK toolchain not found: $BIN"

ARCH_FLAGS=()
EXTRA_CFLAGS="-fPIC"
case "$ABI" in
    armeabi-v7a)
        ARCH=arm; CPU=armv7-a; TRIPLE="armv7a-linux-androideabi$API_LEVEL"
        ARCH_FLAGS+=(--enable-neon)
        EXTRA_CFLAGS+=" -mfpu=neon -mfloat-abi=softfp"
        ;;
    arm64-v8a)
        ARCH=aarch64; CPU=armv8-a; TRIPLE="aarch64-linux-android$API_LEVEL"
        ARCH_FLAGS+=(--enable-neon)
        ;;
    x86)
        ARCH=x86; CPU=i686; TRIPLE="i686-linux-android$API_LEVEL"
        # Assembly produces text relocations on x86, which Android does not allow.
        ARCH_FLAGS+=(--disable-asm)
        ;;
    x86_64)
        ARCH=x86_64; CPU=x86-64; TRIPLE="x86_64-linux-android$API_LEVEL"
        command -v nasm >/dev/null 2>&1 || die "nasm is required to build x86_64 but was not found on PATH"
        ARCH_FLAGS+=(--x86asmexe=nasm)
        ;;
    *) die "unknown ABI: $ABI" ;;
esac

HOST_FLAGS=()
if [ -n "${FFMPEG_HOST_CC:-}" ]; then
    HOST_FLAGS+=(--host-cc="$FFMPEG_HOST_CC")
fi

mkdir -p "$BUILD_ROOT"
TARBALL="$BUILD_ROOT/ffmpeg-${FFMPEG_VERSION}.tar.xz"
if [ ! -f "$TARBALL" ]; then
    echo "Downloading $FFMPEG_URL"
    if command -v curl >/dev/null 2>&1; then
        curl -fL --retry 3 -o "$TARBALL.part" "$FFMPEG_URL"
    else
        wget -O "$TARBALL.part" "$FFMPEG_URL"
    fi
    mv "$TARBALL.part" "$TARBALL"
fi
ACTUAL_SHA256="$(sha256sum "$TARBALL" | cut -d' ' -f1)"
[ "$ACTUAL_SHA256" = "$FFMPEG_SHA256" ] || die "sha256 mismatch for $TARBALL: expected $FFMPEG_SHA256, got $ACTUAL_SHA256"

WORK_DIR="$BUILD_ROOT/$ABI"
SRC_DIR="$WORK_DIR/src"
PREFIX="$WORK_DIR/install"
rm -rf "$WORK_DIR"
mkdir -p "$SRC_DIR" "$PREFIX"
tar -xf "$TARBALL" -C "$SRC_DIR" --strip-components=1

cd "$SRC_DIR"
CONFIGURE_LOG="$WORK_DIR/configure.out"
./configure \
    --prefix="$PREFIX" \
    --disable-all --disable-autodetect --disable-static --enable-shared --disable-debug \
    --disable-programs --disable-doc --enable-small --enable-pic \
    --enable-avcodec --enable-avformat --enable-swscale --enable-protocol=file \
    --enable-demuxer=avi,flv,asf,mov,matroska \
    --enable-parser=mpeg4video,h264,hevc,vp8,vp9 \
    --enable-decoder=flv,msmpeg4v1,msmpeg4v2,msmpeg4v3,mpeg4,vp6,vp6f,wmv2,h264,hevc,vp8,vp9 \
    --enable-cross-compile --target-os=android \
    --arch="$ARCH" --cpu="$CPU" \
    --sysroot="$TOOLCHAIN/sysroot" \
    --cc="$BIN/$TRIPLE-clang" --cxx="$BIN/$TRIPLE-clang++" --ld="$BIN/$TRIPLE-clang" \
    --ar="$BIN/llvm-ar$EXE" --nm="$BIN/llvm-nm$EXE" \
    --ranlib="$BIN/llvm-ranlib$EXE" --strip="$BIN/llvm-strip$EXE" \
    --extra-cflags="$EXTRA_CFLAGS" --extra-ldflags="-Wl,-z,max-page-size=16384" \
    "${ARCH_FLAGS[@]}" "${HOST_FLAGS[@]}" 2>&1 | tee "$CONFIGURE_LOG"

grep -q "License: LGPL version 2.1 or later" "$CONFIGURE_LOG" \
    || die "configure did not report an LGPL version 2.1 or later license"

make -j"${FFMPEG_JOBS:-$(nproc)}"
make install-libs install-headers

LIBS=(libavutil libavcodec libavformat libswscale)
TOTAL=0
echo "Library sizes for $ABI:"
for lib in "${LIBS[@]}"; do
    so="$PREFIX/lib/$lib.so"
    [ -f "$so" ] || die "missing $so"
    "$BIN/llvm-strip$EXE" --strip-unneeded "$so"

    # Every LOAD segment must be aligned to at least 16 KB.
    while read -r align; do
        [ "$((align))" -ge $((0x4000)) ] || die "$lib.so has LOAD alignment $align, below 0x4000"
    done < <("$BIN/llvm-readelf$EXE" -lW "$so" | awk '$1 == "LOAD" { print $NF }')

    size="$(wc -c < "$so" | tr -d ' ')"
    TOTAL=$((TOTAL + size))
    printf '  %-16s %10d bytes\n' "$lib.so" "$size"
done
printf '  %-16s %10d bytes\n' "total" "$TOTAL"

NEW_CONFIG="$PREFIX/include/libavutil/avconfig.h"
OLD_CONFIG="$OUT_DIR/include/libavutil/avconfig.h"
# arm64-v8a is the canonical source of the shared headers, so the result does not depend on build order.
# Other ABIs are only checked against them. AV_HAVE_FAST_UNALIGNED is ignored because x86 is built
# with --disable-asm, which legitimately flips it.
if [ "$ABI" != "arm64-v8a" ]; then
    if [ -f "$OLD_CONFIG" ]; then
        cmp -s <(grep -v AV_HAVE_FAST_UNALIGNED "$OLD_CONFIG") <(grep -v AV_HAVE_FAST_UNALIGNED "$NEW_CONFIG") \
            || die "avconfig.h for $ABI differs from the one in $OUT_DIR/include (from arm64-v8a)"
    else
        echo "Note: no headers in $OUT_DIR/include yet, skipped avconfig.h check; build arm64-v8a to produce them"
    fi
fi

mkdir -p "$OUT_DIR/lib/$ABI"
for lib in "${LIBS[@]}"; do
    cp "$PREFIX/lib/$lib.so" "$OUT_DIR/lib/$ABI/$lib.so"
done
if [ "$ABI" = "arm64-v8a" ]; then
    mkdir -p "$OUT_DIR/include"
    cp -r "$PREFIX/include/." "$OUT_DIR/include/"
fi
echo "Done: $OUT_DIR/lib/$ABI"
