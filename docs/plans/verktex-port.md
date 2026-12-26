# Porting osu!droid to Verktex

This plan moves the game from AndEngine (the `:AndEngine` module) and the engine layers built over it
(`com.reco1l.andengine`, `com.rian.andengine`, `com.edlplan.andengine`) to
[Verktex](https://github.com/Reco1I/verktex). It's a change of engine only: the game keeps its
classes, scenes, Java files, singletons and behaviour, and each engine call is replaced by the
Verktex call that does the same thing.

## Principles

1. **A refactor, not a redesign.** Every use of AndEngine or of the engine layers is replaced in
   place by its Verktex equivalent (see [Mappings](#mappings)). Scene flow, class names, files,
   packages and the Java/Kotlin split stay as they are. Legacy Java stays in Java and calls Verktex
   through its Kotlin API (extension functions through their `…Kt` classes, all default arguments
   given).
2. **The game's own facades keep their API; only their insides change.** `GlobalManager`,
   `ResourceManager`, `Config`, `SongService`, `GameHelper`, `ToastLogger` and `StringTable` stay.
   `ResourceManager.getTexture(name)` still exists and is still called from its 160+ call sites; it
   returns a Verktex texture instead of an AndEngine one, so callers change their types, not their
   logic.
3. **Old code stays on disk.** `AndEngine/`, `LibBASS/`, `FFmpeg/`, `com/reco1l/andengine/`,
   `com/rian/andengine/`, the GL parts of `com/edlplan/andengine/` and their tests are excluded from
   the build, not deleted. Deleting them is the next phase, once the port has shipped.
4. **Only the engine changes.** These stay as they are:
   - The Android view UI: fragments (`com/edlplan/ui/fragment/`, `com/osudroid/ui/v1/`), dialogs
     (`com/reco1l/osu/ui/`), preferences, the beatmap downloader and `ActivityOverlay`. They stay
     Android views shown over the Verktex surface.
   - Audio: `SongService`, `BassSoundProvider` and the `com/reco1l/framework/bass/` wrappers stay on
     BASS (see [Audio](#110-audio)).
   - `Config` (SharedPreferences), `StringTable` and the Android string resources, Room, online,
     multiplayer, Firebase and the storyboard parser (EdlOsbSupport).
   - No Kotlin Multiplatform, desktop or web targets: the game stays an Android application module.
   - No changes to how anything looks or plays. A difference found while porting is a bug in the port.
     The one exception is the camera's 180° rotation from the accelerometer, which isn't ported (1.4).

### Why the old modules can't stay linked

The two engines can't share the activity or its surface, and the old modules collide with Verktex
when packaged together:

- `:LibBASS` and Verktex both ship `com.un4seen.bass.BASS`/`BASS_FX` and `libbass*.so`. The two
  `BASS.java` and `BASS_FX.java` have the same `native` API, so the game's audio code can call
  Verktex's copy unchanged.
- `:FFmpeg` and Verktex's `natives/android/ffmpeg/` both ship `libavcodec.so`, `libavformat.so`,
  `libavutil.so` and `libswscale.so`, built differently. Video moves to Verktex's `Video`, which
  already has the ExoPlayer and FFmpeg fallback upstream's video backends implement.
- `com.reco1l.andengine` is built over AndEngine's `Entity`, `GL10` and `Camera` throughout, so it
  can't be compiled without `:AndEngine`.

So the switch happens at once (Phase 1), on its own branch, and it's merged when the game runs.

## Phase 0: Build and toolchain

Runs on AndEngine. It's checked by building and playing as today, then merged on its own.

**Status: done**, except playing on a device. The debug, pre-release and release builds, lint and
the game's 854 unit tests pass on the new toolchain, with Verktex included.

1. Raise the toolchain to what Verktex needs (`verktex/gradle/libs.versions.toml`):
   - Kotlin 2.1.10 → 2.4.10, with KSP 2.3.14 (KSP2, versioned on its own), and Room 2.7.2 → 2.8.5.
   - Gradle 8.14 → 9.9.2, which AGP 9 needs.
   - AGP 8.13.2 → 9.5.3. AGP 9 compiles Kotlin itself: drop the `kotlin-android` plugin and move
     `kotlinOptions` (`jvmTarget`, `-Xjvm-default=all`) to `kotlin { compilerOptions { … } }`. Raise
     `google-services` and `firebase-crashlytics-gradle` to versions that support AGP 9.
     `applicationVariants`, used to name the APK, is removed in AGP 9: use the `androidComponents`
     variant API instead. Its built-in Kotlin only compiles the Kotlin of `kotlin.srcDirs`, so `src/`
     is listed there too. Resource values (`resValue`) need `buildFeatures.resValues`, and library
     modules can't set a `targetSdk` anymore (it never applied to the app).
   - `compileSdk` to the android-36.1 platform. `targetSdk` stays 29 and `minSdk` 24, which is
     Verktex's `minSdk` too.
   - Install NDK 22.1.7171670 for Verktex's natives next to the game's NDK 30.
2. Add Verktex as a git submodule in `verktex/` (`https://github.com/Reco1I/verktex`), with
   `includeBuild('verktex')` in `settings.gradle`. Verktex needs its own `verktex/local.properties`,
   which `settings.gradle` copies from the game's when it's missing. Nothing depends on it yet.
3. Update `CLAUDE.md`'s build section (NDKs, submodule, `git submodule update --init`).
4. Add to Verktex what the port needs from it and doesn't exist yet. These are engine features, not
   the game's, committed and pushed in `verktex/` with their tests, before the game uses them.
   They're unit tests (`ResolutionPolicyTest`, `TransformsTest`) rather than UI tests: the UI test
   browser shows a test's scenes embedded in its stage, where the engine's resolution policy doesn't
   apply.
   - **A resolution policy** for the whole engine, as AndEngine's camera with its
     `RatioResolutionPolicy`: `Verktex.resolutionPolicy` (`ResolutionPolicy.Window` by default), which a
     host can also start with through `VerktexOptions.resolutionPolicy`. The root scenes
     (`Scene.onPerformLayout` of a scene that isn't embedded), the overlays and the diagnostics (the
     debug tools and the performance overlay) are measured and laid out in the resolution it gives, then
     drawn scaled to the window (`RootSpace`). Changing it lays them out again. The game uses `Fit`. A
     scene can stay in window pixels with `followsResolutionPolicy = false`.
     - Input needs nothing: pointer events stay in window pixels, and components take them into
       their own space through their transformations, which then include the root's scale. Hover
       likewise.
     - The window's safe area is taken into the space: scaled, a cutout in the bars beside it not
       reaching it.
     - The engine's background (`Verktex.background`) stays in window pixels, covering the whole window.
     - The policy says what a density independent pixel is worth, 1.75 pixels of the resolution in the
       game (a 40 dip button is 70 pixels tall, as upstream's), whatever the display's density and the
       resolution scale.
   - **`finishTransforms()`** in `Transforms.kt`, AndEngine's `finishModifiers`: brings the running
     transforms to their end in the order they end, calling their callbacks and finishing the
     transforms those add (see 1.6). Kept transforms are left to the time.

## Phase 1: The switch

Commits go area by area in the order below. The game doesn't compile between step 1.1 and the end
of 1.12. Each step ends with its area free of `org.anddev`, `com.reco1l.andengine`,
`com.rian.andengine` and `com.edlplan.andengine` imports, which `grep` checks.

### 1.1 Build

- Depend on `com.reco1l.verktex:shared`. Drop `project(':AndEngine')`, `project(':LibBASS')` and
  `project(':FFmpeg')` from the dependencies and their `include` from `settings.gradle`; the folders
  stay.
- Exclude the old engine sources from the main source set (`java.exclude`/`kotlin.exclude`):
  `com/reco1l/andengine/**`, `com/rian/andengine/**`, and `com/edlplan/andengine/TextureHelper.java`
  and `TriangleRenderer.java`. `TriangleBuilder` is plain geometry the slider body still uses, so it
  stays compiled.
- Exclude the engine tests from the test source set: `tests/test/kotlin/org/anddev/**` and
  `tests/test/kotlin/com/reco1l/andengine/**`.
- `media3-exoplayer` stays: Verktex brings its own, so align the version with Verktex's.

### 1.2 Foundations

These have no scene of their own, so everything after builds on them.

- **Clocks** (`com.rian.andengine.timing` → `com.reco1l.verktex.time`): `IClock` → `Clock`,
  `IFrameBasedClock` → `FrameClock`, `FramedClock` → `FramedClock`, `IAdjustableClock` →
  `IAdjustableClock`, `ISourceChangeableClock` → `ISourceChangeableClock`, `DecouplingFramedClock`
  → `DecouplingFrameClock`, `InterpolatingFramedClock` → `InterpolatingFrameClock`,
  `OffsetClock`/`FramedOffsetClock` → `OffsetFrameClock`, `OffsetCorrectionClock` →
  `OffsetCorrectionFrameClock`, `ManualClock`/`ManualFramedClock` → `ManualClock`, `Stopwatch` and
  `StopwatchClock` → the same names, `ThrottledFrameClock` (the engine's clock) →
  `Verktex.clock`. Both measure time in seconds. A component's custom clock
  (`UIComponent.clock`, `IClockReceiver.updateClock`) → its `timing.source`.
- **Easing**: `com.reco1l.framework.Easing` and AndEngine's `Ease*` → Verktex's `Easing`.
- **Colors**: where a color goes into a component, the game's `com.reco1l.framework.Color4` →
  Verktex's `Color3` (`Component.color`) plus `alpha`, or `Color4` for backgrounds and borders. The
  game's `Color4` stays for what isn't drawn (skin data, settings).
- **Utilities**: `org.anddev.andengine.util.Debug` → Android's `Log`; `MathUtils` →
  `kotlin.math` and Verktex's `FloatMath`; `StreamUtils`/`FileUtils` → `java.io` and commons-io
  (already a dependency); `HorizontalAlign` → `TextAlign`; `@UpdateThread`/`@GLThread` → removed.
- **Threads**: AndEngine's update thread → Verktex's update worker, its GL thread → the draw worker.
  `runOnUpdateThread` → `Verktex.scheduleOnUpdate`. Work that ran on the GL thread to upload
  textures needs nothing: Verktex uploads them itself. A background thread that changes the tree
  does it through `Verktex.scheduleOnUpdate`, as Verktex requires.

### 1.3 Resources: textures and fonts

`ResourceManager` keeps its methods and its skin fallback logic.

- `BitmapTextureAtlas`, `TextureRegionFactory`, `QualityFileBitmapSource` and
  `QualityAssetBitmapSource` → `Textures.store(name).load(key, path)`, a store for the skin and one
  for the beatmap's files, so a skin change unloads the skin's store (`unloadAll()`) where upstream
  unloads its atlases. The two bitmap sources are then unused and join the excluded sources.
- `TextureRegion` → Verktex's `TextureReference`. `ResourceManager.getTexture(name)` returns one reference
  per name for good, which draws the skin's or the beatmap skin's texture of that name, so a component
  keeping it follows a skin change by itself.
- `ResourceManager.getTextureIfLoaded`, `loadCustomSkin` and the frame lists of animations keep
  their logic. Animations take `ResourceManager.getFrames(name, withHyphen)`, which follow the skin too.
- `com/edlplan/framework/support/graphics/texture/TexturePool` → a Verktex texture store.
- Fonts: AndEngine's `Font`/`StrokeFont` (a family, size and color baked into a texture) → a
  `FontFamily` loaded with `Fonts.load`, and a size. `ResourceManager.getFont(name)` returns both,
  which a `Text` is given (`font`, `fontSize`). A stroke → the text's `TextEffect` outline.
  Texture fonts (`ScoreNumber`, `SpriteFont`, the skin's score and combo fonts) keep their sprite
  layout, or use `TextureText` where they're a plain row of glyphs.

### 1.4 Scenes, the camera and overlays

- AndEngine's `Scene` and `UIScene` → Verktex's `Scene`. `registerUpdateHandler`/`onUpdate(dt)` →
  `onUpdate(clock)`, with `clock.elapsedFrameTime` as the delta in seconds.
- **The camera's space.** Upstream draws in `Config.getRES_WIDTH()` × `Config.getRES_HEIGHT()`
  scaled to the screen (`RatioResolutionPolicy`). `MainActivity` gives that size as
  `VerktexOptions.resolutionPolicy` (Phase 0, step 4): `Config` computes it before Verktex is
  initialized, as it does before AndEngine's camera is made today. Scenes and their entities then
  keep the positions and sizes they have, in the same pixels, with no wrapper in each scene.
  `Config`'s computation of the resolution stays.
- `engine.setScene(scene)` (20+ call sites, through `GlobalManager.getInstance().getEngine()`) →
  `Scenes.setScene`, which is `Verktex.resetScenes(scene)` unless it's the current one already, so
  only menus are ever stacked over a scene.
- **Child scenes** (`setChildScene`: the mod menu, the calibration scene, the beatmap attribute
  display) → scenes with `showsSceneBelow`, shown with `Verktex.pushScene` and closed with
  `Verktex.popScene`: the scene below is drawn but gets no input (AndEngine's modal touch). The
  pause menu is an overlay.
- **The camera's HUD** (`com.rian.andengine.HUD`, `UIEngine.overlay`) → `Verktex.addOverlay`, in the
  same reference space as the scenes.
- `SpriteBackground`/`ColorBackground` → the scene's `background`, or a `Sprite`/`Box` filling it.
- **The camera's rotation.** Upstream turns the camera 180° from the accelerometer (`MainActivity`).
  It isn't ported: the code that turns it is left out, and the accelerometer listener with it.

### 1.5 Components

The AndEngine entities and the pseudo-engine's components map to Verktex components one to one (see
[Mappings](#mappings)). For all of them:

- `attachChild`/`detachChild`/`detachSelf` → `+=`/`-=`/`removeSelf()`.
- Positions, sizes, `setScale`, `setRotation`, scale and rotation centers → `x`/`y`
  (`setPosition`), `width`/`height` (`setSize`), `scaleX`/`scaleY`, `rotationZ`,
  `scaleOrigin`/`rotationOrigin` (an `Anchor`, where AndEngine took pixels: divide by the size).
- `setColor(r, g, b)`/`setAlpha` → `setColor`/`alpha`. Verktex multiplies a parent's color and
  alpha into its children as `UIComponent.inheritAncestorsColor` did. Plain AndEngine entities
  didn't, so check each place where a parent is tinted or faded.
- `setBlendFunction(GL_SRC_ALPHA, GL_ONE)` (additive) → `blendMode = BlendMode.Additive`. Textures
  are premultiplied in Verktex, so nothing else changes.
- `clipToBounds`/`ScissorStack` → `clipping`. `CullingMode` → nothing, Verktex skips what's off
  screen.
- `setVisible` → `isVisible`. `setZIndex`/`sortChildren` → the order of children (or Verktex's
  depth ordering where it's used).
- A component overriding `onManagedUpdate`/`onManagedDraw` → `onUpdate`/`onDraw(renderer)`.
- `UIBufferedComponent`/`VertexBuffer`/`CompoundBuffer` subclasses that only draw shapes → the
  Verktex shape. Others → a `Canvas` drawing through the `Renderer` (`Buffer.addVertex`,
  `drawVertices`).
- `ISkinnable.onSkinChanged` and `Theme` changes are propagated by the game's own walk over the
  scene's children, as `UIEngine.onSkinChange` does today. Theme colors → Verktex's `Theme`.

### 1.6 Animations

- AndEngine modifiers (`registerEntityModifier` with `Sequence`, `Parallel`, `Scale`, `Fade*`,
  `Move*`, `Rotation`, `Delay`, `Loop`, `Color` modifiers and their `IEntityModifierListener`s) →
  `transformSequence { … }` with `scaleTo`, `fadeTo`, `moveTo`, `rotateTo`, `colorTo`, `delay`,
  `loop`, `then()` for what follows and `after { … }` for the finished callbacks. Durations are seconds in both.
- `UniversalModifier` (both copies) → Verktex transforms, by name: `beginSequence` →
  `transformSequence`, `beginDelayedSequence` → `transformSequence(delay)`, `beginAbsoluteSequence`
  → `transformsAt(time)` (the gameplay objects place their animations at absolute times on the
  gameplay clock: these become kept transforms, on a component whose `timing.source` is that
  clock), `clearModifiers` → `clearTransforms`, `finishModifiers` (three uses) → `finishTransforms()`,
  added to Verktex in Phase 0, step 4. `UniversalModifier.GlobalPool` → nothing.
- `clearEntityModifiers()` → `clearTransforms()`.

### 1.7 Input

- `TouchEvent`, `ITouchArea.onAreaTouched`, `IOnSceneTouchListener.onSceneTouchEvent` and
  `IOnAreaTouchListener` → `onInputEvent(event)` with a `PointerEvent`: `ACTION_DOWN`/`MOVE`/`UP`
  → `Action.Down`/`Move`/`Up`, `getPointerID()` → `pointerId`, `getX()`/`getY()` → `x`/`y` in scene
  pixels, taken into the component's space with `toLocalSpaceFromScene` (the scaled
  `RES_WIDTH` space included), `getMotionEvent().getEventTime()` → `time` (milliseconds on the
  same uptime clock).
- `registerTouchArea` → removed: Verktex hits the topmost component under the pointer. AndEngine
  dispatched to touch areas in registration order instead, so check each scene that registers
  overlapping areas.
- Gameplay (`GameScene.onSceneTouchEvent`) → `GameScene.onInputEvent`. Its timing of a touch,
  from the event's time and the last frame's, stays as is.
- `ScrollDetector`/`SurfaceScrollDetector` (song select, scoreboard) → the same scroll maths from
  `PointerEvent.deltaX`/`deltaY`. `MultiTouchController` → nothing, Verktex is multitouch.
- Keys: `MainActivity.onKeyDown`, `UIEngine.onKeyPress` and `UIComponent.onKeyPress` →
  `onInputEvent` with a `KeyboardEvent` (`isBackPress` for back). What `onKeyDown` does with keys no
  scene consumes → `unconsumedKeyAction` of the host.
- Focus and text input: `IFocusable`/`UIEngine.focusedEntity` → Verktex's `IFocusable` and
  `focus()`. Verktex moves the scene above the keyboard itself (`Verktex.imeShift`), which replaces
  `UIEngine.onDrawScene`'s offset.

### 1.8 Rendering beyond components

- **Slider body** (`SliderBody`, `AbstractSliderBody`, built on `UITriangleMesh` with a depth
  buffer through `DepthInfo`/`ClearInfo`): its triangle building stays. A `TriangleMesh` `Canvas`
  (`com/osudroid/ui/`) draws the vertices through `Renderer.drawVertices` under a `DepthState`,
  clearing the depth as `ClearInfo` does (`Renderer.clearDepth`). Verktex's `PathShape` is the
  better replacement, for a later phase.
- **Particles** (cursor trail, `GameEffect`, `com.acivev.ui.Effect`): AndEngine's `ParticleSystem`
  with its emitters, initializers and modifiers → Verktex's `ParticleSystem.emit`, given what the
  initializers and modifiers set (velocity, acceleration, rotation, scale and alpha over the
  lifetime).
- **Storyboard** (`com/edlplan/framework/support/`: `BatchEngine`, `AbstractBatch`,
  `TextureQuadBatch`, `SupportSprite`, `BlendType`): the classes stay. `SupportSprite` becomes a
  Verktex component and the batch flushes its quads through the `Renderer` (`Buffer.addVertex`,
  `drawVertices`, the `BlendMode` from `BlendType`) instead of `GLES20`.
- **Video**: `VideoTexture`, `UIVideoSprite` and the ExoPlayer and FFmpeg backends → Verktex's
  `Video(path)`, which has the same fallback.
- Custom draws in HUD elements (the hit error meters, the aim error meter, the leaderboard), the
  mod icons, the room player card, the replay analysis overlay and `StatisticSelector`, which use
  `GLHelper`/`GL10` for blending, scissors or lines → `blendMode`, `clipping` and Verktex shapes.
- `reportGlesVersion` → the graphics backend Verktex chose.

### 1.9 The pseudo-engine's UI (`com/osudroid/ui/v2/`, `com/reco1l/osu/ui/entity/`)

Verktex grew from this layer, so its UI is mostly the same with other names (see
[Mappings](#mappings)). The DSL builders keep their shape (`linearContainer { }`, `box { }`,
`text { }`). `UIFlexContainer` (two uses) → a `LinearContainer`, with the flexible children filling
what's left. Sizes in `FillParent`/`MatchContent` → `Dimension`s (`fillParent()`/`wrap()`), and
`relativeSizeAxes`/`relativePositionAxes` → relative `Dimension`s.

### 1.10 Audio

- The game's audio code stays on BASS, now Verktex's copy of the classes.
- Verktex initializes BASS itself for its own audio driver. Keep its audio backend on BASS (not
  Oboe) through `VerktexSettings.AudioBackend` and `VerktexOptions`, keep `SongService`'s
  `BASS_SetConfig` calls, and drop its `BASS_Init`, which would fail as BASS is already started.
  Check the device period and buffer configs still apply once BASS is started.
- Moving to Verktex's `Sample`s and streams is a later phase.

### 1.11 The host: `MainActivity`

Last, once every scene is ported.

- `MainActivity extends BaseGameActivity` → `extends AndroidGameHost`.
- `onLoadEngine` (configuration, Firebase, `Config.loadConfig`, folders, online) → the start of
  `onCreate`, before `super.onCreate`, where Verktex is initialized. Permissions
  (`checkPermissions`, `PermissionActivity`) are checked there as before.
- `onLoadResources` (`ResourceManager`'s loading) → `onEngineInitialized`.
- `onLoadScene`/`onLoadComplete` → `onEngineStarted`, which sets the splash with
  `Verktex.resetScenes`.
- `onSetContentView`'s `FrameLayout` with the fragment container → `addContentView` of a
  `FrameLayout` over Verktex's view after `super.onCreate`, its id given to
  `ActivityOverlay.initial`. The fragments show over the game as today.
- `EngineOptions`: the wake lock → `keepScreenOn`, music and sound options → nothing.
- The frame limiter (`applyFrameLimiterSetting`, the render surface's VSync, presentation time and
  choreographer pacing): `FrameLimiterMode` maps one to one to Verktex's `FrameSync` (`VSync`,
  `VSyncLowLatency` → `LowLatencyVSync`, `RefreshRate2x/4x/8x` → `Limit2x/4x/8x`, `Unlimited`), set
  through `VerktexOptions.frameSync` or `Verktex.applyFrameSync`. The display listener and the
  highest refresh rate mode stay. `FPSCounter`'s presented frame clock → Verktex's
  `PerformanceStats`.
- `onPause`/`onResume`/`onDestroy` keep their game logic and call `super`, which pauses and resumes
  Verktex.

### 1.12 Tests and checks

- `./gradlew test` passes; the engine tests are excluded (1.1).
- `grep -rE 'org\.anddev|com\.(reco1l|rian|edlplan)\.andengine' src` finds only the excluded
  folders.
- On a device, against an upstream build of the same commit, compare each screen: splash and
  loading, main menu, song select (sorting, search, scoreboard), mod menu, the loader, gameplay
  (circles, sliders, spinners, follow points, cursor and trail, HUD and its editor, breaks, skip,
  pause and fail menus, Flashlight, storyboard and video), results, settings and the other
  fragments over the game, multiplayer lobby and room, calibration. Skins: the default one, a
  texture skin and a beatmap skin, and changing the skin.
- Replays: a replay watched in both builds ends with the same score, accuracy and max combo.
- The frame limiter's modes, back on each screen, and the game going to
  the background and back mid-play.

## Mappings

### AndEngine

| AndEngine | Verktex |
|---|---|
| `BaseGameActivity`, `Engine`, `EngineOptions` | `AndroidGameHost`, `Verktex`, `VerktexOptions` |
| `Camera`/`SmoothCamera` and its resolution policy | `Verktex.resolutionPolicy` (Phase 0, 1.4) |
| `HUD` | `Verktex.addOverlay` |
| `Scene`, child scenes | `Scene`, a modal `Container` (1.4) |
| `Entity`, `IEntity` | `Container`, `Component` |
| `Sprite`, `TiledSprite`/`AnimatedSprite` | `Sprite`, `AnimatedSprite` |
| `Rectangle` | `Box` |
| `Line` | `Line` |
| `Text`, `ChangeableText` | `Text` |
| `Font`, `StrokeFont` | `FontFamily` and a size, `TextEffect` |
| `TextureRegion`, `BitmapTextureAtlas`, `TextureOptions` | `TextureReference`, a `TextureStore` |
| `IEntityModifier` and its kinds | transforms (1.6) |
| `ParticleSystem` and its initializers/modifiers | `ParticleSystem.emit` |
| `TouchEvent`, `ITouchArea`, `IOnSceneTouchListener` | `PointerEvent`, `onInputEvent` |
| `IUpdateHandler` | `onUpdate(clock)` |
| `runOnUpdateThread` | `Verktex.scheduleOnUpdate` |
| `GLHelper`, `GL10` blending and scissors | `blendMode`, `clipping` |
| `Debug`, `MathUtils`, `HorizontalAlign` | `Log`, `kotlin.math`/`FloatMath`, `TextAlign` |

### `com.reco1l.andengine`

| Pseudo-engine | Verktex |
|---|---|
| `UIEngine` | `Verktex` |
| `UIScene` | `Scene` |
| `UIComponent`, `UIContainer` | `Component`, `Container` |
| `UILinearContainer`, `UIScrollableContainer`, `UIConstraintContainer` | `LinearContainer`, `ScrollableContainer`, `ConstraintContainer` |
| `UIFlexContainer` | `LinearContainer` (1.9) |
| `UIBox`, `UICircle`, `UILine`, `UITriangle` | `Box`, `Circle`, `Line`, `Triangle` |
| `UITriangleMesh` | the game's `TriangleMesh` (1.8) |
| `UISprite`, `UIAnimatedSprite`, `UIShapedSprite` | `Sprite`, `AnimatedSprite`, `Sprite` with `radius`/`clipping` |
| `UIVideoSprite`, `VideoTexture` and its backends | `Video` |
| `UIText`, `UITextureText`, `FontAwesomeIcon` | `Text`, `TextureText`, `Icon` |
| `UIButton`, `UITextButton`, `UICard`, `UIBadge` | `Button`, `TextButton`, `Card`, `Badge` |
| `UICheckbox`, `UIDropdown`, `UISelect`, `UISlider`, `UITextInput` | `Checkbox`, `Dropdown`, `Select`, `SeekBar`, `TextInput` |
| `UIModal` | `Modal` |
| `CircularProgressBar` | `Arc` (or `LoadingIndicator` where it spins) |
| `form/Form*` | `form/Form*` (`FormSlider` → `FormSeekBar`) |
| `Theme`, `IFocusable` | `Theme`, `IFocusable` |
| `Anchor`, `Axes`, `Vec2`/`Vec4` | `Anchor`, `Dimension`s, `Vec2`/`Vec4` |
| `UniversalModifier`, `UniversalModifierSequence` | transforms, `TransformSequence` |
| `ScissorStack`, `CullingMode`, `ClearInfo`/`DepthInfo` | `clipping`, nothing, `Renderer.clearDepth`/`DepthState` |
| `UIResourceManager` | `Textures`, `Fonts` |

### `com.rian.andengine`

| Pseudo-engine | Verktex |
|---|---|
| `timing/*` | `time/*` (1.2) |
| `modifier/*` | transforms (1.6) |
| `HUD` | `Verktex.addOverlay` |

## Risks

- **Toolchain.** AGP 9 and Kotlin 2.4 touch every Gradle plugin the game uses (Firebase, Room's KSP,
  serialization). Phase 0 takes them alone so the switch doesn't mix both.
- **Input order.** Touch areas and the tree dispatch differently where components overlap (1.7).
- **Color inheritance.** Plain AndEngine entities didn't take their parent's color or alpha;
  Verktex's components always do (1.5).
- **Depth for slider bodies.** The mesh needs a depth buffer in Verktex's GL ES backends, and
  Vulkan's if it's chosen.
- **Verktex's own overlays under the reference resolution.** Toasts and dialogs Verktex shows as
  overlays are scaled with the game's space, as everything AndEngine drew was. Check they keep a
  readable size at the game's resolution.
- **BASS started twice.** Verktex owns `BASS_Init` (1.10).
- **One big branch.** Nothing between 1.1 and 1.12 runs. The steps keep the areas apart so review
  can follow them, and the facades (principle 2) keep most call sites to type changes.
