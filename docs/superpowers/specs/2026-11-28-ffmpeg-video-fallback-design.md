# FFmpeg Video Fallback — Design

Date: 2026-11-28
Branch: `ffmpeg-video-fallback` (off `upstream-master`)
Tracking issue: #165 (beatmap background video support; partial support is not considered complete)

## Intent

Beatmap background videos should play on every device, whatever the container or codec, as long as it is in
the codec set below. Today `VideoTexture` uses a plain `ExoPlayer`, which relies on the device's MediaCodec
decoders and media3's extractors. Supported formats therefore differ per device, and some formats common in old
osu! beatmaps fail on every device:

- **Container gaps (every device):** media3 has no WMV/ASF extractor, and `FlvExtractor` drops non-AVC video, so
  FLV files with VP6 or Sorenson H.263 play with no video.
- **Decoder gaps (per device):** MS-MPEG4 (MP42/MP43) has no MediaCodec decoder anywhere. MPEG-4 ASP, HEVC, VP9
  and some H.264 profiles are missing on some devices.

FFmpeg is added as a **fallback player**. ExoPlayer stays the first choice, so every video that plays today keeps
the hardware path it has now.

A previous attempt (the vendored `media3-decoder-ffmpeg` AAR, removed in #688) never decoded video: media3's
`ExperimentalFfmpegVideoRenderer` is a stub in every version, with `supportsFormat()` hard-returning
`FORMAT_UNSUPPORTED_TYPE`, a null `createDecoder()`, and no video JNI functions. It still added about 20 MB to the
APK.

## Goals

- Any video in the codec set below plays on any of the four shipped ABIs, regardless of the device's MediaCodec
  support.
- Videos that play under ExoPlayer today behave exactly as before.
- `GameScene` is unchanged: `UIVideoSprite`'s `play` / `pause` / `seekTo(ms)` / `setPlaybackSpeed(speed)` /
  `setOnReady` / `release` keep their current contracts.
- The APK grows by about 15 MB or less across all four ABIs (measured below). For comparison, the removed AAR
  added about 20 MB.
- Everything stays LGPL-compatible. osu!droid is Apache-2.0.

## Non-goals

- Hardware decoding through FFmpeg (`*_mediacodec` wrappers, `--enable-jni`). ExoPlayer already owns the hardware
  path.
- Per-ABI APK splits. They are a separate deferred plan that needs server changes.
- Video audio. Video is always muted (`player.volume = 0f`), so no audio decoders or demuxed audio handling.
- Higher-than-8-bit output. 10-bit and other non-`yuv420p` sources are converted down to 8-bit `yuv420p` (see
  "Frame output"), with no HDR or tone mapping.
- Codecs outside the list below, such as MPEG-1/2, WMV1/WMV3/VC-1 or AV1. Adding one later is a configure-flag
  change plus a size check.

## Anti-goals

These would make the work a failure even if it technically works:

- Any regression for videos that ExoPlayer plays today, whether in performance, sync, or the path they take.
- Depending on, or copying from, GPL code. That includes Jellyfin's `media3-ffmpeg-decoder`, NextLib, and an
  FFmpeg built with `--enable-gpl` / `--enable-nonfree`.
- Losing 16 KB page-size compliance, which #688 established. Every shipped `.so` must have 16 KB aligned `LOAD`
  segments.
- Compiling FFmpeg as part of the normal Gradle build. Contributors and CI must not need an FFmpeg toolchain to
  build the app.

## Constraints and established facts

- Toolchain: AGP 8.13.2, compileSdk 36, minSdk 24, NDK 30.0.16248370, CMake 4.1.2, Kotlin 2.1.10. ABIs:
  `x86`, `x86_64`, `armeabi-v7a`, `arm64-v8a` (all four, by decision).
- Native libraries are stored uncompressed in the APK (minSdk 24, modern packaging), so their size counts in full.
  The current release APK is 29.7 MB.
- The `:AndEngine` module already builds a small JNI library with CMake (`AndEngine/jni/`). The `:LibBASS` module
  ships prebuilt `.so` files under `src/main/jniLibs`. Both are patterns to follow.
- The video path today: `UIVideoSprite` creates a `VideoTexture`. `VideoTexture.bindTextureOnHardware` creates a
  `SurfaceTexture` on the GL thread and a `Surface` from it, and hands the `Surface` to ExoPlayer on the main
  looper. `bind()` calls `updateTexImage()`. The sprite draws it as `GL_TEXTURE_EXTERNAL_OES`. Size arrives
  asynchronously through `onVideoSizeChanged` and fires `onReady` once.
- A `Surface` accepts one producer at a time. ExoPlayer / MediaCodec must be fully detached
  (`setVideoSurface(null)`, or the player released) before the FFmpeg player connects to the same window.
- osu!framework (`~/Projects/osu-framework`) is the reference for the codec set. Its Android decoder runs
  everything through FFmpeg, and it forces software decoding for AVI because MediaCodec reports wrong timestamps
  there (video runs about 30% slow).

## Approaches considered

1. **An FFmpeg decoder inside ExoPlayer.** A media3 `DecoderVideoRenderer` + `SimpleDecoder`, modeled on media3's
   VP9/AV1 extensions, placed after the MediaCodec renderers. Rejected: the decoder only receives what media3's
   extractors produce, so WMV/ASF and VP6/Sorenson FLV would still fail on every device, and #165 would stay open.
2. **ExoPlayer first, an FFmpeg player as fallback (chosen).** FFmpeg demuxes and decodes itself, and is used only
   when ExoPlayer can't show video. It covers every format in the codec set, and the existing hardware path is
   untouched. The cost is a second playback path with its own clock, seeking and speed handling. This matches the
   setup the project had in mind before #688.
3. **FFmpeg only, as osu!framework does.** One path and consistent behavior, and the media3 dependency could go.
   Rejected: every video, including today's working H.264 files, would move to software decoding or FFmpeg's
   MediaCodec wrapper, which has fewer device quirk workarounds than ExoPlayer. Software-decoding 1080p during
   gameplay on low-end phones risks frame time.

## Design

### 1. media3 upgrade

Upgrade `androidx.media3:media3-exoplayer` from 1.4.1 to 1.11.1 in this branch (deferred from #688 so any
behavior change lands with the video work). compileSdk 36 is already in place. Check the release notes for
changes affecting `ExoPlayer.Builder`, `setVideoSurface`, `Player.Listener`, and `PlaybackParameters`. Verify that
videos which play today still do.

### 2. ExoPlayer configuration

Build ExoPlayer with a `DefaultRenderersFactory` that has `setEnableDecoderFallback(true)`. If the primary
MediaCodec decoder fails to initialise, ExoPlayer then tries the device's other MediaCodec decoders (including
platform software ones) before we give up on ExoPlayer.

### 3. Fallback trigger

`VideoTexture` switches from ExoPlayer to the FFmpeg player when any of these happens:

- `onPlayerError`, for example an unrecognised container (WMV/ASF) or a decoder init/decode failure.
- The player reaches `STATE_READY` and the current `Tracks` contain no video track. This is FLV with VP6 or
  Sorenson, where `FlvExtractor` silently drops the video.
- The current `Tracks` contain a video track but `isTypeSupported(C.TRACK_TYPE_VIDEO)` is false, meaning no
  installed decoder supports it.

The decision ("given this error / these tracks / this state, fall back?") should be a pure function so it can be
unit-tested on the JVM. Each fallback logs its reason, plus the container and codec FFmpeg reports, at info level
under the existing `VideoTexture` tag. It also records a Crashlytics breadcrumb
(`FirebaseCrashlytics.getInstance().log(...)`) with the reason, container and codec only, never the file path or
beatmap name. Any later crash report then shows that the FFmpeg player was active.

**Native crash risk (accepted):** FFmpeg runs in-process, so a native crash while decoding a malformed file ends
the game, and Crashlytics does not capture native crashes (no `firebase-crashlytics-ndk`). This risk is accepted.
osu!framework ships FFmpeg the same way, and a player hitting it can turn off the existing `enableVideo` setting.
Neither crashlytics-ndk nor a new setting or remote switch is part of this branch.

The switch happens at most once per `VideoTexture`. If FFmpeg also fails (open error, unsupported codec or pixel
format, native library failed to load), the video stays blank, as today when ExoPlayer fails. Gameplay must not be
affected, and the error is logged.

The switch is ordered: detach ExoPlayer from the `Surface` and release it on the main looper, then hand the same
`Surface` to the FFmpeg player. If the switch happens while playback has already started, the FFmpeg player
starts at the position and play/pause/speed state `VideoTexture` last received.

### 4. Player abstraction

`UIVideoSprite` and `VideoTexture` currently call `ExoPlayer` directly. Introduce a small player interface in the
app covering the operations used: attach surface, play, pause, seek (ms), set speed, release, and a size-known
callback. It gets two implementations: an ExoPlayer-backed one (today's behavior moved behind the interface) and
the FFmpeg-backed one. `VideoTexture` owns the active implementation and the fallback switch. `UIVideoSprite`'s
public API does not change.

### 5. The `:FFmpeg` module

A new Android library module, `:FFmpeg`, alongside `:LibBASS`. Its build file uses the Kotlin DSL
(`build.gradle.kts`), and the existing Groovy build files stay as they are. It contains:

- Prebuilt FFmpeg shared libraries for the four ABIs (`libavutil.so`, `libavcodec.so`, `libavformat.so`, `libswscale.so`) under
  `src/main/jniLibs/<abi>/`, plus the matching FFmpeg headers, for the JNI build only.
- A small C++17 JNI wrapper, matching `AndEngine/jni/frame_timestamps.cpp`, built with CMake through
  `externalNativeBuild`. It links the prebuilt libraries and
  `android` / `log`. AGP's CMake defaults give it 16 KB alignment, and it gets `-fvisibility=hidden` like the
  AndEngine JNI library.
- The Kotlin class wrapping the native player. Loading the wrapper library is guarded: a load failure disables the
  fallback rather than crashing.
- A `LICENSE`/`NOTICE` for FFmpeg (LGPL-2.1): its version, the exact configure flags, a link to the exact
  ffmpeg.org source tarball, and a pointer to the in-repo build script. The release that first ships this also
  mentions the FFmpeg/LGPL notice in its GitHub release notes. There is no in-app licenses UI in this branch.

### 6. Native player

One native player per video, with its own decode thread:

- **Open:** `avformat_open_input` on the file path (`file` protocol), `avformat_find_stream_info`, and
  `av_find_best_stream` for video. Report width/height to Kotlin, which feeds `onReady` the same way
  `onVideoSizeChanged` does today. Ignore every non-video stream.
- **Clock:** the app-side FFmpeg backend keeps the media clock with the existing `StopwatchClock`, with the same
  semantics as ExoPlayer: position advances only while playing, scaled by the current speed. `seekTo` sets it, and
  `pause`/`play`/`setSpeed` re-base it without jumps. After every change, the backend pushes a snapshot (position,
  `System.nanoTime()` timestamp, speed, playing) to the native thread, which extrapolates the position from it
  using `CLOCK_MONOTONIC`.
  Each frame is shown when the clock reaches its presentation time, using `best_effort_timestamp` in the stream
  time base. Late frames are dropped, not queued. Decoding runs a small, bounded number of frames ahead.
- **Seek:** `av_seek_frame(..., AVSEEK_FLAG_BACKWARD)` to the keyframe at or before the target, `avcodec_flush_buffers`,
  then decode and discard frames before the target. This matches ExoPlayer's default exact seeking.
- **End of stream:** hold the last frame and stop, the same as `REPEAT_MODE_OFF` today.
- **Threading:** commands (play/pause/seek/speed/release) arrive from the main looper and must be safe against
  the decode thread. `release` stops the thread and releases the `ANativeWindow` before returning, so
  `VideoTexture`'s existing teardown order (stop producer, release `Surface`, release `SurfaceTexture`) holds.
- **Decoder threads:** use FFmpeg's frame/slice threading with a modest thread count, so software decoding doesn't
  starve the game's own threads.

### 7. Frame output

The window is configured with `ANativeWindow_setBuffersGeometry(width, height, YV12)`, and each frame is copied
plane by plane into the locked buffer. Y, V, U is YV12's plane order, and YV12 uses 16-aligned strides. media3's
Apache-2.0 VP9/AV1 extensions do exactly this and are the reference. The `SurfaceTexture` consumer converts YUV to
RGB for the existing `GL_TEXTURE_EXTERNAL_OES` draw, so nothing on the GL side changes.

- **Fast path:** `yuv420p` / `yuvj420p` frames are copied directly, with no conversion. All the legacy codecs in
  the set and nearly all H.264/HEVC/VP9 beatmap videos take this path.
- **Conversion path:** any other decoded format goes through swscale (`sws_getCachedContext`, same dimensions) to
  8-bit `yuv420p` first, then the same copy. Examples are 10-bit "Hi10P" H.264, 10-bit HEVC/VP9, 4:2:2, 4:4:4 and
  paletted. These are likely the videos MediaCodec rejects most often, which is why swscale is kept despite its
  0.67 MB per ABI.

Odd dimensions and the chroma rounding they imply must be handled. A format swscale can't convert is logged and
treated as an FFmpeg failure.

### 8. FFmpeg build and the CI workflow

Everything lands in **one PR**. The build script (in the repo, for example under `:FFmpeg`) and a GitHub Actions
workflow are part of this branch.

- **The workflow:** it runs a four-ABI matrix on `ubuntu-latest`. Like `android.yml`, it triggers on `pull_request` and
  `push` for `master` only, and only when the build script or the workflow itself changes. It also triggers on
  `workflow_dispatch` once merged. It uploads the stripped
  libraries and headers as artifacts. It does not open a bot PR, so no "allow Actions to create PRs" setting is
  needed on either repo.
- **During development:** the same script is run locally to produce the libraries committed into
  `:FFmpeg/src/main/jniLibs`, so the JNI wrapper compiles and device testing can start. MSYS2 works on the dev
  machine: `C:/msys64/usr/bin/bash.exe`, NDK's extensionless `<triple><api>-clang` as `--cc`, and
  `--host-cc=/c/msys64/ucrt64/bin/gcc.exe`.
- **Before merge:** the CI-built artifacts are committed over the locally built ones, so the shipped binaries come
  from CI.

This mirrors how `:LibBASS` already ships prebuilt `.so` files, and how osu!framework's `build-ffmpeg.yml` builds
them. Shipping shared libraries, with the build script in the repo, meets the LGPL relinking obligation.

- FFmpeg version: pinned 9.0.x release tarball, verified against its `.asc` signature. 9.0.3 was used for the size
  spike.
- NDK: 30.0.16248370, matching the app. API level 24.
- Configure, as measured in the spike: `--disable-all --disable-autodetect --disable-static --enable-shared
  --disable-debug --disable-programs --disable-doc --enable-small --enable-avcodec --enable-avformat
  --enable-swscale --enable-protocol=file`, and:
  - `--enable-demuxer=avi,flv,asf,mov,matroska`
  - `--enable-parser=mpeg4video,h264,hevc,vp8,vp9`
  - `--enable-decoder=flv,msmpeg4v1,msmpeg4v2,msmpeg4v3,mpeg4,vp6,vp6f,wmv2,h264,hevc,vp8,vp9`

  `h263` is pulled in automatically. No `--enable-gpl`, `--enable-nonfree` or `--enable-jni`.
- Per-ABI flags follow osu!framework's `build-android.sh`: NEON and asm on ARM and x86_64, and `--disable-asm` on
  x86 because of text relocations. Add `-Wl,-z,max-page-size=16384` to the link flags, and strip with
  `llvm-strip --strip-unneeded`.
- The workflow fails if any `.so` has a `LOAD` alignment below `0x4000`, or if `configure` reports GPL/nonfree.

**Measured size (arm64-v8a, FFmpeg 9.0.3, NDK r30, stripped):**

| Build | avcodec | avformat | avutil | swscale | Total |
|---|---|---|---|---|---|
| Full list, default optimisation | 3.74 | 0.58 | 0.73 | 1.24 | 6.29 MB |
| Full list, `--enable-small` | 2.24 | 0.50 | 0.56 | 0.67 | 3.98 MB |
| Legacy codecs only, `--enable-small` | 0.57 | 0.50 | 0.56 | 0.67 | 2.31 MB |

The chosen build (full list, `--enable-small`, with swscale) is the middle row: 3.98 MB for arm64, and an
estimated ~15 MB across all four ABIs. armv7 and x86 were not measured. The workflow's first run should report the real per-ABI
totals in the PR description.

## Testing

- **Unit tests (JVM, `tests/test/kotlin/`):** the fallback decision function, plus any clock or seek arithmetic
  kept in Kotlin. Native code cannot load under Robolectric, and the module must not break the existing test run.
  `NativeFrameTimestampSourceTest` shows the "library absent on JVM" pattern.
- **Device testing (manual):** one beatmap video per format: FLV/VP6, FLV/Sorenson, WMV2 (ASF), AVI with Xvid,
  AVI with MS-MPEG4v3, MP4/H.264, MKV and WebM VP8/VP9, and HEVC on a device without an HEVC decoder.
  osu!framework's `osu.Framework.Tests/Resources/Videos/` has the modern ones. The legacy ones can be produced
  with a desktop FFmpeg. For each, check:
  - it plays
  - it stays in sync through pause/resume, seek, and variable-rate mods
  - teardown on retry and quit is clean, with no leaked threads and no Surface errors
- **AVI timing under ExoPlayer:** osu!framework saw AVI run about 30% slow through FFmpeg's MediaCodec wrapper. It
  is unknown whether media3's `AviExtractor` has a similar problem. Play an AVI (Xvid) that ExoPlayer accepts, and
  check that it stays in sync over a full map. If it drifts, report it to the user before changing anything.
  Routing AVI straight to FFmpeg would change the path of a video that plays today, which the anti-goals forbid
  without explicit approval.
- **Regression:** an H.264 MP4 that works today must still take the ExoPlayer path. Confirm in the logs that no
  fallback fires.
- **Performance:** software H.264/HEVC 1080p on a low-end ARM device during gameplay, because `--enable-small`
  trades speed for size. This includes one 10-bit H.264 file, which is the heaviest case: 10-bit decoding plus a
  swscale conversion per frame. If it is too slow, the options are dropping `--enable-small` for `libavcodec` (about +1.5
  MB per ABI) or a resolution cap for the fallback. That's a decision for the user.
- **Size and alignment:** compare the APK size before and after, and run `zipalign -c -P 16` plus `llvm-readelf -l`
  on every new `.so`.

## Left to the builder

- Package and class names, and where the player interface and the ExoPlayer adapter live within existing package
  conventions (`com/osudroid/`, `com/reco1l/andengine/`).
- Frame queue depth and decoder thread count.
- How the workflow names its artifacts, and whether headers are committed per ABI or once. The
  installed headers include the generated `libavutil/avconfig.h`, so commit them once only if it is identical
  across the four ABIs.
- The exact JNI surface.
