# FFmpeg notice

This module ships unmodified FFmpeg 9.0.3 shared libraries (`libavutil`, `libavcodec`, `libavformat`, `libswscale`), used by the beatmap background video fallback player.

- License: LGPL version 2.1 or later (full text in `COPYING.LGPLv2.1`). No GPL or nonfree components are enabled.
- Source: https://ffmpeg.org/releases/ffmpeg-9.0.3.tar.xz
- SHA-256: `ca9648b3add91f598ae8fecdddc18d8e58adc210efff22fd14a3ed39664aa7da`
- FFmpeg is not modified; it is built straight from the tarball above.
- The libraries are dynamically linked (`.so`), so users can replace them with their own builds of FFmpeg built from the same source.

## Configure flags

Common to all ABIs:

```
--disable-all --disable-autodetect --disable-static --enable-shared --disable-debug
--disable-programs --disable-doc --enable-small --enable-pic
--enable-avcodec --enable-avformat --enable-swscale --enable-protocol=file
--enable-demuxer=avi,flv,asf,mov,matroska
--enable-parser=mpeg4video,h264,hevc,vp8,vp9
--enable-decoder=flv,msmpeg4v1,msmpeg4v2,msmpeg4v3,mpeg4,vp6,vp6f,wmv2,h264,hevc,vp8,vp9
--enable-cross-compile --target-os=android
--arch=<arch> --cpu=<cpu>
--sysroot=<NDK toolchain>/sysroot
--cc=<triple>-clang --cxx=<triple>-clang++ --ld=<triple>-clang
--ar=llvm-ar --nm=llvm-nm --ranlib=llvm-ranlib --strip=llvm-strip
--extra-ldflags="-Wl,-z,max-page-size=16384"
```

Per ABI (API level 24):

| ABI | `--arch` | `--cpu` | Target triple | Extra flags |
| --- | --- | --- | --- | --- |
| `armeabi-v7a` | `arm` | `armv7-a` | `armv7a-linux-androideabi24` | `--enable-neon`, `--extra-cflags="-fPIC -mfpu=neon -mfloat-abi=softfp"` |
| `arm64-v8a` | `aarch64` | `armv8-a` | `aarch64-linux-android24` | `--enable-neon`, `--extra-cflags="-fPIC"` |
| `x86` | `x86` | `i686` | `i686-linux-android24` | `--disable-asm` (assembly causes text relocations), `--extra-cflags="-fPIC"` |
| `x86_64` | `x86_64` | `x86-64` | `x86_64-linux-android24` | `--x86asmexe=nasm`, `--extra-cflags="-fPIC"` |

## Rebuilding

Run `FFmpeg/scripts/build-ffmpeg.sh <abi>` for each ABI, with `ANDROID_NDK_ROOT` pointing to NDK 30.0.16248370. The script downloads the tarball, verifies its checksum, builds, checks 16 KB page alignment and writes the result to `FFmpeg/prebuilt/`. `FFMPEG_JOBS` limits the number of parallel make jobs (defaults to the core count). The `FFmpeg` GitHub Actions workflow runs the same script for all ABIs.

The headers in `FFmpeg/prebuilt/include` come from the `arm64-v8a` build, which is the script's canonical header source. The other ABIs are only checked against it.
