# FFmpeg Video Fallback Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Beatmap background videos that ExoPlayer can't show are played by an in-app FFmpeg player, on all four ABIs.
Videos that ExoPlayer plays today keep the same path.

**Architecture:** `VideoTexture` keeps ExoPlayer as the first backend. A pure decision function watches ExoPlayer's
errors, tracks and state. When it fires, `VideoTexture` releases ExoPlayer and hands the same `Surface` to an FFmpeg
backend. That backend lives in a new `:FFmpeg` module and runs its own decode thread, which demuxes with
libavformat, decodes with libavcodec, converts with swscale when needed, and copies YV12 into the `ANativeWindow`.
The app-side backend keeps time with the existing `StopwatchClock` and pushes a snapshot of it (position,
timestamp, speed, playing) to the native thread on every change. The native thread presents frames against that
snapshot. The FFmpeg binaries are prebuilt LGPL shared libraries,
made by an in-repo script that also runs in CI.

**Tech Stack:**
- Kotlin 2.1.10, AGP 8.13.2, compileSdk 36, minSdk 24, media3 1.11.1
- NDK 30.0.16248370, CMake 4.1.2, C++17 + JNI (matching `AndEngine/jni/frame_timestamps.cpp`)
- FFmpeg 9.0.3 (LGPL), GitHub Actions

**Spec:** `docs/superpowers/specs/2026-11-28-ffmpeg-video-fallback-design.md`

## Global Constraints

- ABIs: `x86`, `x86_64`, `armeabi-v7a`, `arm64-v8a`, all four, everywhere.
- NDK `30.0.16248370`, CMake `4.1.2`, Android API level `24` for the FFmpeg build.
- FFmpeg `9.0.3` from `https://ffmpeg.org/releases/ffmpeg-9.0.3.tar.xz`, sha256
  `ca9648b3add91f598ae8fecdddc18d8e58adc210efff22fd14a3ed39664aa7da` (signature-verified during the spike).
- LGPL only: never `--enable-gpl`, `--enable-nonfree` or `--enable-jni`. Never depend on or copy Jellyfin's
  media3-ffmpeg-decoder or NextLib.
- Every shipped `.so` has `LOAD` alignment of at least `0x4000`.
- FFmpeg is never compiled by Gradle. Gradle builds only the JNI wrapper.
- The `:FFmpeg` module's build file is Kotlin DSL (`build.gradle.kts`). The root, `settings.gradle`, `:AndEngine`
  and `:LibBASS` stay Groovy and are not converted.
- `GameScene.java` is not modified. `UIVideoSprite`'s public API (`setOnReady`, `play`, `pause`, `seekTo(Int)`,
  `setPlaybackSpeed(Float)`, `release`) is unchanged.
- Video is always muted, so all non-video streams are ignored.
- Logs and Crashlytics breadcrumbs name the reason, container and codec only, never a file path or beatmap name.
- Kotlin test names use backtick sentence case. Tests live in `tests/test/kotlin/`.
- **Never `git commit`.** Each task ends by stopping and handing off to the user with a suggested commit message.
- **Low RAM:** every Gradle command runs with `--max-workers=4` (e.g. `./gradlew --max-workers=4 assembleDebug`).
  Never run two Gradle invocations at once. The FFmpeg script's `make -j` is capped at 4 when run locally (`FFMPEG_JOBS=4`).

## Review Focus

1. **Teardown during the switch or during decoding.** Retrying or quitting while `FfmpegVideoPlayer.open` is still
   running, or while frames are decoding, must not crash. The decode thread must be joined, and a late-opened
   player must be released rather than attached (Task 6, device step).
2. **Sync after fallback with rate-changing mods** (DT/HT/custom speed): pause/resume, retry and replay seeks keep
   the video on the gameplay position. `StopwatchClockTest` already covers the clock arithmetic, so this is a
   Task 6 device step.
3. **Odd-dimension videos.** 853×480 is common for 16:9 at 480p. These must render without green or garbled edges
   and without a crash (Task 5, device step).
4. **A software decoder slower than real time** (1080p HEVC or 10-bit H.264 on a weak phone). The video may lag or
   skip, but memory stays bounded (no frame queue growth) and gameplay frame time is unaffected (Task 5, device
   step).
5. **End of stream, then seek back** (video shorter than the map, or retry after the video ended). Playback must
   resume from the seek target rather than stay frozen on the last frame (Task 5, device step).

---

### Task 1: media3 1.11.1 and decoder fallback

**Files:**
- Modify: `build.gradle` (the `androidx.media3:media3-exoplayer:1.4.1` line)
- Modify: `src/com/reco1l/andengine/texture/VideoTexture.kt` (`ExoPlayer.Builder` call in `init`)

**Interfaces:**
- Produces: nothing new. Behavior is unchanged except for MediaCodec decoder fallback.

- [ ] **Step 1: Bump the dependency** to `androidx.media3:media3-exoplayer:1.11.1`.
- [ ] **Step 2: Build ExoPlayer with decoder fallback**:
  `ExoPlayer.Builder(context, DefaultRenderersFactory(context).setEnableDecoderFallback(true))`, keeping
  `.setLooper(Looper.getMainLooper())`.
- [ ] **Step 3: Check the release notes.** Read the media3 release notes from 1.5.0 through 1.11.1 for changes to
  `ExoPlayer.Builder`, `setVideoSurface`, `Player.Listener.onVideoSizeChanged`, `PlaybackParameters` and
  `REPEAT_MODE_OFF`. Note anything relevant in the hand-off.
- [ ] **Step 4: Build and test.**
  Run: `./gradlew assembleDebug` then `./gradlew testDebugUnitTest`
  Expected: BUILD SUCCESSFUL, all tests pass.
- [ ] **Step 5: Stop and hand off.** The user checks that an H.264 MP4 beatmap video still plays, seeks and
  pauses. Suggested message: `Upgrade media3 to 1.11.1 and enable decoder fallback`

---

### Task 2: FFmpeg build script and CI workflow

**Files:**
- Create: `FFmpeg/scripts/build-ffmpeg.sh`
- Create: `.github/workflows/ffmpeg.yml`
- Modify: `.gitignore` (add `FFmpeg/.ffmpeg-build/`)

**Interfaces:**
- Produces: `FFmpeg/scripts/build-ffmpeg.sh <abi>` writes
  - `FFmpeg/prebuilt/lib/<abi>/{libavutil,libavcodec,libavformat,libswscale}.so`
  - `FFmpeg/prebuilt/include/` (public headers)

  Env: `ANDROID_NDK_ROOT` is required. `FFMPEG_HOST_CC` is optional, for MSYS2. `FFMPEG_OUT_DIR` is optional and
  defaults to `FFmpeg/prebuilt`.

- [ ] **Step 1: Write the script.** It runs with `set -euo pipefail` on Linux (CI) and on MSYS2 (local).
  - **Host detection:** take the host tag from `uname -s`. `MINGW*|MSYS*` gives `windows-x86_64` and a `.exe`
    suffix on llvm tools. Anything else gives `linux-x86_64`. Use the NDK's extensionless
    `<triple>24-clang` / `clang++` wrappers as `--cc` / `--cxx` / `--ld` on both hosts. Pass
    `--host-cc="$FFMPEG_HOST_CC"` when it is set.
  - **Download:** download into `FFmpeg/.ffmpeg-build/`, verify sha256 (fail on mismatch), and extract a fresh
    source tree per ABI.
  - **Configure, common flags** (verbatim from the spec):
    ```
    --disable-all --disable-autodetect --disable-static --enable-shared --disable-debug
    --disable-programs --disable-doc --enable-small --enable-pic
    --enable-avcodec --enable-avformat --enable-swscale --enable-protocol=file
    --enable-demuxer=avi,flv,asf,mov,matroska
    --enable-parser=mpeg4video,h264,hevc,vp8,vp9
    --enable-decoder=flv,msmpeg4v1,msmpeg4v2,msmpeg4v3,mpeg4,vp6,vp6f,wmv2,h264,hevc,vp8,vp9
    --enable-cross-compile --target-os=android --sysroot=<toolchain>/sysroot
    --ar/--nm/--ranlib/--strip=<llvm tools>
    --extra-cflags="-fPIC" --extra-ldflags="-Wl,-z,max-page-size=16384"
    ```
  - **Configure, per-ABI flags:**

    | ABI | `--arch` | `--cpu` | clang triple | extra |
    |---|---|---|---|---|
    | `armeabi-v7a` | `arm` | `armv7-a` | `armv7a-linux-androideabi24` | `--enable-neon`, cflags `-mfpu=neon -mfloat-abi=softfp` |
    | `arm64-v8a` | `aarch64` | `armv8-a` | `aarch64-linux-android24` | `--enable-neon` |
    | `x86` | `x86` | `i686` | `i686-linux-android24` | `--disable-asm` (text relocations) |
    | `x86_64` | `x86_64` | `x86-64` | `x86_64-linux-android24` | `--x86asmexe=nasm`; fail with a clear message if `nasm` is missing |

  - **License check:** fail unless the configure output contains `License: LGPL version 2.1 or later`.
  - **Build and install:** `make -j"${FFMPEG_JOBS:-$(nproc)}"` (CI uses all cores; local runs pass
    `FFMPEG_JOBS=4`), then `make install-libs install-headers` into a staging prefix.
    Run `llvm-strip --strip-unneeded` on each `.so`.
  - **Alignment check:** fail if any `LOAD` segment in `llvm-readelf -lW` has alignment below `0x4000`.
  - **Copy out:** copy the four `.so` files to `$FFMPEG_OUT_DIR/lib/<abi>/` and the headers to
    `$FFMPEG_OUT_DIR/include/`. If `include/libavutil/avconfig.h` already exists and differs from the new one,
    fail and name both ABIs.
  - **Report:** print each `.so` size and the per-ABI total.
- [ ] **Step 2: Run the script locally for `arm64-v8a`** via MSYS2:
  `MSYSTEM=MSYS CHERE_INVOKING=1 /c/msys64/usr/bin/bash.exe -lc "FFMPEG_JOBS=4 ANDROID_NDK_ROOT=/c/Users/rezam/AppData/Local/Android/Sdk/ndk/30.0.16248370 FFMPEG_HOST_CC=/c/msys64/ucrt64/bin/gcc.exe FFmpeg/scripts/build-ffmpeg.sh arm64-v8a"`
  Expected: exit 0, total within ±5% of the spike's 3.98 MB, and the alignment and license checks pass.
- [ ] **Step 3: Run it for the other three ABIs.** `x86_64` needs `nasm` in MSYS2. If it's missing, ask the user
  before running `pacman -S nasm`.
  Expected: all four pass, and `avconfig.h` is identical across ABIs.
- [ ] **Step 4: Write the workflow.**
  - **Triggers:** match `android.yml`. `push` and `pull_request` both use `branches: [ master ]` and
    `paths: [ FFmpeg/scripts/**, .github/workflows/ffmpeg.yml ]`, so pushes to other branches never trigger it.
    Add `workflow_dispatch` for on-demand rebuilds once merged.
  - **Concurrency:** copy `android.yml`'s block (`group: ${{ github.workflow }}-${{ github.ref }}`,
    `cancel-in-progress: true`), so a newer push to the PR cancels the running build.
  - **`build` job:** a matrix over the four ABIs on `ubuntu-latest`. Install NDK `ndk;30.0.16248370` via
    `$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager` and `nasm` via apt, then run the script with
    `ANDROID_NDK_ROOT=$ANDROID_HOME/ndk/30.0.16248370`. Upload artifact `ffmpeg-<abi>`, containing that ABI's
    `prebuilt/lib/<abi>` and `prebuilt/include`.
  - **`combine` job:** needs `build`. Download all four artifacts and `cmp` the four `avconfig.h` files. Upload
    one `ffmpeg-prebuilt` artifact laid out as `prebuilt/lib/<abi>/…` + `prebuilt/include/…`, and write a
    per-ABI size table to `$GITHUB_STEP_SUMMARY`.
  - **No bot PR.** The workflow doesn't create PRs.
- [ ] **Step 5: Lint the workflow.** If `actionlint` is available, run it. Otherwise re-read the YAML against the
  triggers and jobs above.
- [ ] **Step 6: Stop and hand off.** The local `FFmpeg/prebuilt/` output is left uncommitted for Task 3.
  Suggested message: `Add LGPL FFmpeg build script and CI workflow`

---

### Task 3: `:FFmpeg` module with prebuilt libraries and notice

**Files:**
- Create: `FFmpeg/build.gradle.kts` (Kotlin DSL; the rest of the build stays Groovy),
  `FFmpeg/src/main/AndroidManifest.xml` (`<manifest />`, like `:LibBASS`)
- Create: `FFmpeg/NOTICE.md`, `FFmpeg/COPYING.LGPLv2.1` (copied from the FFmpeg 9.0.3 tarball)
- Add: `FFmpeg/prebuilt/lib/<abi>/*.so` (×4 ABIs) and `FFmpeg/prebuilt/include/**` from Task 2
- Modify: `settings.gradle` (`include ':AndEngine', ':LibBASS', ':FFmpeg'`)
- Modify: `build.gradle` (`implementation project(':FFmpeg')`)

**Interfaces:**
- Produces: the Gradle module `:FFmpeg`, namespace `com.osudroid.ffmpeg`, with Kotlin sources in
  `FFmpeg/src/main/java/com/osudroid/ffmpeg/`.

- [ ] **Step 1: Create `FFmpeg/build.gradle.kts`.**
  - Plugins: `plugins { id("com.android.library"); id("org.jetbrains.kotlin.android") }`, with **no versions**.
    Both are already on the root `buildscript` classpath, and a version there makes Gradle fail.
  - `namespace = "com.osudroid.ffmpeg"`, `compileSdk = 36`, `ndkVersion = "30.0.16248370"`.
  - `minSdk = 24`, `targetSdk = 29` (`@Suppress("ExpiredTargetSdkVersion")` if lint flags it, matching the
    other modules' `//noinspection`). `ndk { abiFilters += listOf("x86", "x86_64", "armeabi-v7a", "arm64-v8a") }`.
  - Java 17 via `compileOptions`. For Kotlin, use `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }`
    (`org.jetbrains.kotlin.gradle.dsl.JvmTarget`), not the deprecated `kotlinOptions`.
  - Lint: `abortOnError = true`, `ignoreWarnings = true`, as in `:LibBASS`.
  - **Do not** put `prebuilt/` in `jniLibs`. Task 4's CMake imports it, and AGP packages imported prebuilt
    libraries itself.
- [ ] **Step 2: Write `NOTICE.md`.** It covers:
  - the FFmpeg version and the LGPL-2.1-or-later license
  - the tarball URL and sha256
  - the full configure flags (common + per-ABI), and that FFmpeg is unmodified
  - how to rebuild (`FFmpeg/scripts/build-ffmpeg.sh`)
  - that the libraries are dynamically linked and replaceable
- [ ] **Step 3: Build and test.**
  Run: `./gradlew assembleDebug` then `./gradlew testDebugUnitTest`
  Expected: BUILD SUCCESSFUL. The libraries aren't in the APK yet; Task 4 packages them.
- [ ] **Step 4: Stop and hand off.** Remind the user that the binaries are local MSYS2 builds, to be replaced by
  CI artifacts before merge (Task 7). Suggested message: `Add FFmpeg module with prebuilt LGPL libraries`

---

### Task 4: JNI wrapper and open/probe

**Files:**
- Create: `FFmpeg/src/main/java/com/osudroid/ffmpeg/FfmpegVideoPlayer.kt`
- Create: `FFmpeg/jni/CMakeLists.txt`, `FFmpeg/jni/ffmpeg.h`, `FFmpeg/jni/ffmpeg_video_player.cpp`
- Modify: `FFmpeg/build.gradle.kts`: add `externalNativeBuild { cmake { path = file("jni/CMakeLists.txt"); version = "4.1.2" } }`,
  plus a Kotlin DSL port of `AndEngine/build.gradle`'s `configureCMake*` hook that copies the arm64-v8a
  `compile_commands.json` into `jni/` for clangd
- Modify: `.gitignore` (add `FFmpeg/jni/compile_commands.json`)
- Test: `tests/test/kotlin/com/osudroid/ffmpeg/FfmpegVideoPlayerTest.kt`

**Interfaces:**
- Produces, `FfmpegVideoPlayer` (main-looper confined, except `open`). It has no clock of its own; its owner
  pushes clock snapshots:
  ```kotlin
  class FfmpegVideoPlayer private constructor(handle: Long) {
      companion object {
          val isAvailable: Boolean                       // lazily loads "osudroid_ffmpeg_video"; false on any Throwable
          @WorkerThread fun open(path: String): FfmpegVideoPlayer?   // null if unavailable or open fails
      }
      val videoWidth: Int
      val videoHeight: Int
      val containerName: String     // AVInputFormat name, e.g. "flv"
      val codecName: String         // AVCodec name, e.g. "vp6f"
      fun setSurface(surface: Surface?)
      // Position was positionUs at timeNs (System.nanoTime() domain, CLOCK_MONOTONIC on Android), and advances at
      // speed while isPlaying.
      fun setClock(positionUs: Long, timeNs: Long, speed: Float, isPlaying: Boolean)
      fun seekTo(positionUs: Long)  // decoder seek; the owner also pushes setClock with the new position
      fun release()                 // idempotent; blocks until the native thread has exited
  }
  ```
  These map one-to-one onto `nativeSetSurface`, `nativeSetClock` and `nativeSeek`.
- Produces, native lib `osudroid_ffmpeg_video`. This task implements `nativeOpen(path): Long` (0 on failure),
  `nativeGetWidth`, `nativeGetHeight`, `nativeGetContainerName`, `nativeGetCodecName` and `nativeRelease`.
  `nativeSetSurface`, `nativeSetClock` and `nativeSeek` are declared, and only store their arguments for now.

- [ ] **Step 1: Write the failing `FfmpegVideoPlayerTest`.** It follows `NativeFrameTimestampSourceTest`: the JVM has
  no native library.
  - `Player is unavailable when the native library cannot load`: `assertFalse(FfmpegVideoPlayer.isAvailable)`,
    twice.
  - `Open returns null when the native library cannot load`: `assertNull(FfmpegVideoPlayer.open("/nonexistent.flv"))`.
- [ ] **Step 2: Run it to verify it fails.**
  Run: `./gradlew testDebugUnitTest --tests "com.osudroid.ffmpeg.FfmpegVideoPlayerTest"`
  Expected: compilation failure, `FfmpegVideoPlayer` unresolved.
- [ ] **Step 3: Write `CMakeLists.txt`.** It is shaped like `AndEngine/jni/CMakeLists.txt`.
  - Use `project(osudroid_ffmpeg_video CXX)`, with `CXX_STANDARD 17` and
    `CXX_STANDARD_REQUIRED ON`. Keep the NDK's default STL (`c++_static`).
  - `avutil`, `avcodec`, `avformat` and `swscale` as `SHARED IMPORTED`, with `IMPORTED_LOCATION`
    `${CMAKE_CURRENT_SOURCE_DIR}/../prebuilt/lib/${ANDROID_ABI}/lib<name>.so`.
  - Include dir `../prebuilt/include`. `-fvisibility=hidden -Wall`.
  - Link `avformat avcodec swscale avutil android log`.
- [ ] **Step 4: Write `ffmpeg.h`.** It is the only place FFmpeg headers are included. It wraps
  `libavformat/avformat.h`, `libavcodec/avcodec.h`, `libswscale/swscale.h`, `libavutil/imgutils.h` and
  `libavutil/pixdesc.h` in `extern "C" { … }`, because FFmpeg's headers have no C++ guards of their own.
  It also defines `std::unique_ptr` aliases with custom deleters:
  - `FormatContextPtr` → `avformat_close_input`
  - `CodecContextPtr` → `avcodec_free_context`
  - `FramePtr` → `av_frame_free`
  - `PacketPtr` → `av_packet_free`
  - `SwsContextPtr` → `sws_freeContext`

  **C-only FFmpeg macros** use compound literals that don't compile as C++. Use `av_strerror` into a buffer
  instead of `av_err2str`, `av_get_time_base_q()` instead of `AV_TIME_BASE_Q`, and `av_make_q` instead of
  `(AVRational){…}`.
- [ ] **Step 5: Implement open/probe in C++** (`ffmpeg_video_player.cpp`).
  - `nativeOpen`:
    - Calls `avformat_open_input` and `avformat_find_stream_info`.
    - Calls `av_find_best_stream(AVMEDIA_TYPE_VIDEO)` to find the decoder.
    - Opens it with `avcodec_alloc_context3` + `avcodec_parameters_to_context` + `avcodec_open2`, with
      `thread_count = 2` and `thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE`.
    - Sets `discard = AVDISCARD_ALL` on every other stream.
    - Returns a `new`'d player object, holding the `ffmpeg.h` smart pointers, as a `jlong`.
  - **On failure:** log the `av_strerror` message under tag `FfmpegVideoPlayer` and return 0. The smart pointers
    free whatever was allocated, so there is no hand-written cleanup chain.
  - `nativeRelease` `delete`s it. Exceptions never cross the JNI boundary: nothing here throws, and any
    `std::bad_alloc` from `new` is caught and returns 0. Then implement `FfmpegVideoPlayer.kt` on top.
- [ ] **Step 6: Run the test to verify it passes.**
  Run: `./gradlew testDebugUnitTest --tests "com.osudroid.ffmpeg.FfmpegVideoPlayerTest"`
  Expected: 2 tests pass.
- [ ] **Step 7: Build and check packaging.**
  Run: `./gradlew assembleDebug`, then `unzip -l build/outputs/apk/debug/*.apk | grep -E "lib/.*/lib(av|sw|osudroid_ffmpeg)"`
  Expected: 5 libraries × 4 ABIs. If AGP did not package the imported FFmpeg libraries, add
  `sourceSets["main"].jniLibs.srcDirs("prebuilt/lib")` to `FFmpeg/build.gradle.kts` and rebuild. If AGP then reports
  duplicate files, revert that change and report it instead.
  Also run `zipalign -c -P 16 -v 4 <apk>` and confirm the APK size increase over 29.7 MB is about 15 MB or less.
- [ ] **Step 8: Stop and hand off.** Suggested message: `Add FFmpeg video player JNI wrapper with open and probe`

---

### Task 5: Native decoding, presentation and seeking

**Files:**
- Modify: `FFmpeg/jni/ffmpeg_video_player.cpp`
- Create: `FFmpeg/jni/yv12.cpp`, `FFmpeg/jni/yv12.h`
- Modify: `FFmpeg/jni/CMakeLists.txt` (add `yv12.cpp`)
- Modify: `FFmpeg/src/main/java/com/osudroid/ffmpeg/FfmpegVideoPlayer.kt` only if a JNI signature from Task 4
  must change

**Interfaces:**
- Consumes: Task 4's player object and `ffmpeg.h`, and `nativeSetSurface` / `nativeSetClock` / `nativeSeek` /
  `nativeRelease`.
- Produces, `yv12.h`: `bool copyFrameToYv12(const AVFrame& frame, ANativeWindow_Buffer& buffer)`, returning `true`
  on success. `frame` must be `AV_PIX_FMT_YUV420P` or `AV_PIX_FMT_YUVJ420P`.

- [ ] **Step 1: Write `copyFrameToYv12`.**
  - **Layout:** the Y stride is `buffer.stride` and the chroma stride is `ALIGN(buffer.stride / 2, 16)`.
    Chroma width is `(w + 1) / 2` and chroma height is `(h + 1) / 2`. The V plane starts at
    `stride * buffer.height`, and the U plane follows V at `chroma_stride * ((buffer.height + 1) / 2)`.
  - **Copy:** copy row by row with `memcpy` of `min(frame width, buffer width)` bytes. The reference is media3's
    Apache-2.0 `vpx_jni.cc` YV12 copy.
- [ ] **Step 2: Start the decode thread on `nativeOpen`.** It is a `std::thread`. The player object holds a
  `std::mutex` and a `std::condition_variable` for commands. Timed waits use `wait_until` on
  `std::chrono::steady_clock`, which is `CLOCK_MONOTONIC` on Android and so shares a time base with
  `System.nanoTime()`.
- [ ] **Step 3: Write the decode loop.** The algorithm:
  ```
  loop until released:
    wait (condvar) while no surface, or (paused and no pending seek and a frame is already shown)
    if pending seek: av_seek_frame(stream, target_ts, AVSEEK_FLAG_BACKWARD); avcodec_flush_buffers;
                     discard_before_us = target; clear EOF; show_next = true
    if EOF: wait for seek/release; continue
    av_read_frame; skip packets of other streams; avcodec_send_packet (on read EOF, send NULL to drain)
    for each avcodec_receive_frame:
      pts_us = best_effort_timestamp in stream time_base → µs (minus stream start_time if set)
      if pts_us < discard_before_us: drop
      if not show_next and clock_position(now) > pts_us + frame_duration_us
         and less than 250 ms (wall) since the last render: drop (late)
      timed-wait on the condvar until clock_position(now) >= pts_us
         (re-check on every wake; a pending seek or release abandons this frame and restarts the loop)
      render(frame); show_next = false
  ```
  The 250 ms rule keeps a decoder that is slower than real time showing at least about 4 fps, instead of dropping
  every frame.
  - `clock_position(now)` uses `steady_clock::now()` and the last `nativeSetClock(positionUs, timeNs, speed,
    isPlaying)` values: `positionUs + (isPlaying ? (now_ns - timeNs) / 1000 * speed : 0)`.
  - `frame_duration_us` comes from `av_guess_frame_rate`, falling back to 1/30 s.
  - The single in-flight frame is the bound, so there is never a queue.
- [ ] **Step 4: Implement `render`.**
  - The first time, call `ANativeWindow_setBuffersGeometry(window, w, h, 0x32315659 /* YV12 */)`, then
    `ANativeWindow_lock`.
  - If the frame is `yuv420p`/`yuvj420p`, call `copyFrameToYv12`. Otherwise `sws_getCachedContext` to
    `AV_PIX_FMT_YUV420P`, same size, `SWS_BILINEAR`, into a reusable frame, then `copyFrameToYv12`.
  - Then `ANativeWindow_unlockAndPost`.
  - If swscale can't convert the format, log it once and stop rendering. The thread waits for release.
- [ ] **Step 5: Implement `nativeSetSurface`.** Under the mutex, swap a `std::unique_ptr<ANativeWindow>`
  (deleter `ANativeWindow_release`) to `ANativeWindow_fromSurface` (or null), then notify. A new window gets `setBuffersGeometry` again on the next
  render.
- [ ] **Step 6: Make `nativeRelease` safe.**
  - Set the released flag under the mutex, `notify_all`, and `join()` the thread.
  - Then `delete` the player object. Its smart pointers free the window, the sws context, frames, codec and format
    contexts. Declare members so destruction order is window → sws → frames/packets → codec → format.
  - It must be safe whether the thread is waiting, decoding, or already exited.
- [ ] **Step 7: Build.**
  Run: `./gradlew assembleDebug` then `./gradlew testDebugUnitTest --tests "com.osudroid.ffmpeg.*"`
  Expected: BUILD SUCCESSFUL, tests pass, no new `-Wall` warnings in the CMake output.
- [ ] **Step 8: Write the device checklist** for the user. Task 6 makes this runnable in-game, so it lives in the
  hand-off notes:
  - an 853×480 file renders cleanly (Review Focus 3)
  - a 1080p HEVC or 10-bit H.264 file on the weakest available ARM phone keeps gameplay smooth, with memory flat
    in the profiler (Review Focus 4)
  - a video shorter than the map, then retry, plays from the start again (Review Focus 5)
- [ ] **Step 9: Stop and hand off.** Suggested message: `Decode and present FFmpeg video frames against the video clock`

---

### Task 6: Fallback switch in `VideoTexture`

**Files:**
- Create: `src/com/reco1l/andengine/texture/VideoFallback.kt`
- Create: `src/com/reco1l/andengine/texture/VideoBackend.kt`
- Create: `src/com/reco1l/andengine/texture/ExoPlayerVideoBackend.kt`
- Create: `src/com/reco1l/andengine/texture/FfmpegVideoBackend.kt`
- Modify: `src/com/reco1l/andengine/texture/VideoTexture.kt`
- Modify: `src/com/reco1l/andengine/sprite/UIVideoSprite.kt` (`texture.player.*` → `texture.*`; public API unchanged)
- Test: `tests/test/kotlin/com/reco1l/andengine/texture/VideoFallbackTest.kt`

**Interfaces:**
- Consumes: Task 4's `FfmpegVideoPlayer` (`isAvailable`, `open`, `videoWidth`/`videoHeight`, `containerName`,
  `codecName`, `setSurface`, `setClock`, `seekTo(positionUs)`, `release`).
- Consumes: the existing `com.rian.andengine.timing.StopwatchClock`. It works in `Float` seconds:
  `start()`, `stop()`, `seek(position)`, `rate`, `currentTime`, `isRunning`.
- Produces:
  ```kotlin
  enum class VideoFallbackReason { PlayerError, NoVideoTrack, UnsupportedVideoTrack }

  // Pure. playbackState is a Player.STATE_* constant.
  fun decideVideoFallback(playbackState: Int, hasVideoTrack: Boolean, isVideoTrackSupported: Boolean): VideoFallbackReason?

  interface VideoBackend {        // all calls on the main looper
      val currentPositionMs: Long
      fun setSurface(surface: Surface?)
      fun play(); fun pause(); fun seekTo(positionMs: Long); fun setSpeed(speed: Float)
      fun release()
  }

  interface VideoBackendListener {
      fun onVideoSizeKnown(width: Int, height: Int)
      fun onFallbackNeeded(reason: VideoFallbackReason, detail: String)  // detail: error code name or track MIME/codecs
  }
  ```
  `VideoTexture` gains main-looper methods `play()`, `pause()`, `seekTo(positionMs: Long)` and
  `setPlaybackSpeed(speed: Float)`. The public `player: ExoPlayer` property is removed.

- [ ] **Step 1: Write the failing `VideoFallbackTest`.**

  | Test | Input | Expected |
  |---|---|---|
  | `No fallback before tracks are known` | `STATE_BUFFERING`, no video, unsupported | `null` |
  | `No fallback while idle` | `STATE_IDLE`, no video, unsupported | `null` |
  | `Falls back when ready without a video track` | `STATE_READY`, no video | `NoVideoTrack` |
  | `Falls back when the video track is unsupported` | `STATE_BUFFERING`, video, unsupported | `UnsupportedVideoTrack` |
  | `Unsupported video track wins over state` | `STATE_READY`, video, unsupported | `UnsupportedVideoTrack` |
  | `No fallback when the video track is supported` | `STATE_READY`, video, supported | `null` |

- [ ] **Step 2: Run it to verify it fails.**
  Run: `./gradlew testDebugUnitTest --tests "com.reco1l.andengine.texture.VideoFallbackTest"`
  Expected: compilation failure.
- [ ] **Step 3: Implement `decideVideoFallback`** in `VideoFallback.kt`, then run the test. Expected: 6 pass.
- [ ] **Step 4: Implement `ExoPlayerVideoBackend`.**
  - It carries today's player setup from `VideoTexture.init` (builder from Task 1, volume 0,
    `REPEAT_MODE_OFF`, media item, prepare), built on the main looper.
  - `onVideoSizeChanged` calls `onVideoSizeKnown`, skipping zero sizes as today.
  - `onPlayerError` calls `onFallbackNeeded(PlayerError, error.errorCodeName)`.
  - `onTracksChanged` and `onPlaybackStateChanged` both evaluate `decideVideoFallback(player.playbackState,
    tracks.containsType(C.TRACK_TYPE_VIDEO), tracks.isTypeSupported(C.TRACK_TYPE_VIDEO))`.
  - Report at most once.
- [ ] **Step 5: Implement `FfmpegVideoBackend`.** It wraps an opened `FfmpegVideoPlayer` and owns a
  `StopwatchClock()`, which starts stopped.
  - `play`/`pause`/`setSpeed` call `start()`, `stop()` or set `rate` on the clock.
  - `seekTo(ms)` calls `clock.seek(ms / 1000f)`, then `player.seekTo(ms * 1000)`.
  - After every one of those, it pushes a snapshot: `player.setClock((clock.currentTime * 1e6).toLong(),
    System.nanoTime(), clock.rate, clock.isRunning)`.
  - `currentPositionMs` is `(clock.currentTime * 1000).toLong()`.
  - `setSurface` and `release` delegate to the player.
- [ ] **Step 6: Rework `VideoTexture`.**
  - It owns `activeBackend: VideoBackend?` (main looper) and the last commanded `isPlaying` and `speed`.
  - `bindTextureOnHardware` posts `activeBackend?.setSurface(surface)`. `deleteTextureOnHardware` keeps today's
    order, with `activeBackend` in place of the player. It sets an `isReleased` flag first.
  - **On `onFallbackNeeded`, at most once:**
    1. Log at info level: `"Falling back to FFmpeg: reason=$reason, detail=$detail"`.
    2. Capture `currentPositionMs`, call `setSurface(null)` and `release()` on the Exo backend, and set it to null.
    3. If `!FfmpegVideoPlayer.isAvailable`, log and stop.
    4. Otherwise open on a background thread (`Execution.async` or a plain thread).
    5. Post back to the main looper. If `isReleased` or open returned null, release and log. Otherwise:
       - wrap the player in a backend
       - `setSpeed(speed)`, `seekTo(position)`, and `setSurface(surface)` if bound
       - `play()` if `isPlaying`
       - call `onVideoSizeKnown(videoWidth, videoHeight)`
       - `FirebaseCrashlytics.getInstance().log("Video fallback to FFmpeg: reason=$reason, container=$containerName, codec=$codecName")`
  - The existing `onReadyRef.getAndSet(null)` guarantees `onReady` fires once even if both backends report a size.
- [ ] **Step 7: Point `UIVideoSprite` at `texture.play()`, `pause()`, `seekTo(ms.toLong())` and
  `setPlaybackSpeed(speed)`.** It keeps posting to `mainHandler`.
- [ ] **Step 8: Build and run all tests.**
  Run: `./gradlew assembleDebug` then `./gradlew testDebugUnitTest`
  Expected: BUILD SUCCESSFUL, all tests pass.
- [ ] **Step 9: Write the device checklist** for the user (hand-off notes):
  - Retry and quit while an FLV/VP6 video is opening, and again mid-play: no crash, and no
    `FfmpegVideoPlayer`/Surface errors in logcat (Review Focus 1).
  - With DT, HT and a custom speed: pause/resume, retry, and a replay seek keep the fallback video in sync
    (Review Focus 2).
  - Plus Task 5's checklist.
- [ ] **Step 10: Stop and hand off.** Suggested message: `Fall back to FFmpeg when ExoPlayer cannot show a video`

---

### Task 7: Device verification and CI binaries

**Files:**
- Replace: `FFmpeg/prebuilt/**` with the CI `ffmpeg-prebuilt` artifact (after the user pushes)
- Modify: `FFmpeg/NOTICE.md` only if the CI build's details differ from the local ones

**Interfaces:**
- Consumes: everything above.

- [ ] **Step 1: Write the full device test matrix** in the hand-off for the user to run. Each format is one
  beatmap video:
  - FLV/VP6, FLV/Sorenson (`flv`), WMV2 (ASF)
  - AVI/Xvid, AVI/MS-MPEG4v3
  - MP4/H.264, MKV/VP8, WebM/VP9
  - HEVC on a device without an HEVC decoder, and 10-bit H.264

  osu!framework's `osu.Framework.Tests/Resources/Videos/` has the modern files. For each, the user checks: it
  plays, it stays in sync through pause/resume/seek/rate mods, and teardown on retry and quit is clean. Also:
  - **AVI timing:** an AVI that ExoPlayer accepts stays in sync over a full map. If it drifts, report it and
    change nothing.
  - **Regression:** for an H.264 MP4 that works today, logcat shows no `Falling back to FFmpeg`.
- [ ] **Step 2: Hand off for the push.** Ask the user to push the branch so `ffmpeg.yml` runs. Then download
  `ffmpeg-prebuilt` with `gh run download <run-id> -n ffmpeg-prebuilt`, after the user confirms the run.
- [ ] **Step 3: Replace and verify.** Replace `FFmpeg/prebuilt/` with the artifact, then run `./gradlew
  assembleRelease`.
  - Re-check `zipalign -c -P 16 -v 4` and `llvm-readelf -lW` alignment on every new `.so`.
  - Report the per-ABI sizes from the CI summary and the final APK size against 29.7 MB.
- [ ] **Step 4: Draft the release-notes line** mentioning FFmpeg (LGPL-2.1) and `FFmpeg/NOTICE.md`, for the user
  to use.
- [ ] **Step 5: Stop and hand off.** Suggested message: `Use CI-built FFmpeg libraries`
