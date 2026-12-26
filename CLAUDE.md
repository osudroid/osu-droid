# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build Commands

```bash
# Assemble debug APK
./gradlew assembleDebug

# Assemble pre-release APK
./gradlew assemblePre_release

# Assemble release APK
./gradlew assembleRelease

# Run all unit tests
./gradlew test

# Run a single test class
./gradlew test --tests "com.osudroid.beatmaps.BeatmapTest"

# Run Android Lint
./gradlew lint
```

Requires **Java 17**, the **android-36.1** SDK platform (`compileSdk`; `targetSdk` stays 29), **Android NDK 22.1.7171670** with **CMake 3.22.1** for Verktex's natives. The old engine's modules (`:AndEngine`, `:LibBASS`, `:FFmpeg`), out of the build, needed **Android NDK 30.0.16248370** and **CMake 4.1.2**. The build runs on Gradle 9.9.2 with AGP 9.5.3, which compiles Kotlin itself (no `kotlin-android` plugin: the Kotlin sources in `src/` are listed in `kotlin.srcDirs`, and the compiler options are in the `kotlin { compilerOptions }` block), and Kotlin 2.4.10 with KSP 2.3.14.

The game runs on Verktex: the main app and its translations (`:LanguagePack`) are the only Gradle modules, and the old engine's modules (`:AndEngine`, `:LibBASS`, `:FFmpeg`) are kept in the repository but no longer built. The old engine's sources in `src/` (`com/reco1l/andengine/`, `com/rian/andengine/` and a few helpers) are kept too, excluded from the build by `oldEngineSources` in `build.gradle`, their tests by `oldEngineTests`. Tests live under `tests/test/kotlin/` (not the standard `src/test/`).

The game is being ported to Verktex (https://github.com/Reco1I/verktex), see `docs/plans/verktex-port.md`. Verktex is its own repository, checked out as a git submodule in `verktex/` and included with `includeBuild('verktex')`: clone with `--recurse-submodules`, or run `git submodule update --init` after cloning. Its tasks run from here as `:verktex:<project>:<task>`, and it needs its own `verktex/local.properties`, which `settings.gradle` copies from the game's when it's missing. A change to the engine is committed and pushed in `verktex/` first, then the game commits the submodule's new commit.

## Architecture Overview

### Package Structure

The codebase is split across multiple main package roots:

- **`ru/nsu/ccfit/zuev/osu/`** — Legacy Java code. Contains the original `MainActivity`, `GameScene`, `MainScene`, `ResourceManager`, and `Config`. Most subsystems here are singletons.
- **`com/acivev/`** — Vibration and haptic feedback management (`VibratorManager`, `VibratorCheckUtils`, etc.) as well as snow effects (`ui/Effect.kt`).
- **`com/edlplan/andengine/`** — Helpers for AndEngine's texture management as well as triangle-based rendering (`TriangleBuilder`, `TriangleRenderer`, etc.).
- **`com/edlplan/framework/`** — Parsing and rendering of storyboard elements, including sprites, animations, and video (`OsbContext`, `StoryboardSprite`, etc.). Also contains some helper classes for AndEngine and utility classes for Android development.
- **`com/edlplan/osu/`** — Slider body rendering (`AbstractSliderBody`, `DrawLinePath`, `SliderBody`, etc.) and some beatmap parsing.
- **`com/edlplan/replay/`** — Replay imports and exports.
- **`com/edlplan/ui/`** — Fragments and utilities to manage their lifecycle (`ActivityOverlay`, `BaseFragment`, `BeatmapPropertiesFragment`, etc.).
- **`com/osudroid/`** — Modern Kotlin code. Contains beatmap parsing, difficulty calculation, the mod system, multiplayer, Room database, and newer UI scenes.
- **`com/reco1l/andengine/`** — (Excluded from the build, replaced by Verktex.) Kotlin extensions on top of AndEngine for layout, sprites, animations, and UI components (`UISprite`, `UIScene`, `UIEngine`, etc.).
- **`com/reco1l/framework/`** — Kotlin extensions for some Android classes and existing classes, such as bitmaps and easing. 
- **`com/reco1l/osu/ui`** — New UI components, primarily dialogs and settings preferences.
- **`com/rian/andengine/`** — (Excluded from the build, replaced by Verktex.) Kotlin extensions on top of AndEngine for modifiers and clock-based timing (`FramedClock`, `ThrottledFrameClock`, `UniversalModifier`, etc.).
- **`com/rian/framework/`** — A couple of utility classes such as `RollingNumber`.
- **`tests/test/kotlin/`** — Unit tests for beatmap parsing, difficulty calculation, and other core logic.
- **`tests/test/resources/`** — Resources for unit tests, such as beatmap and storyboard files.

### Game Loop

`MainActivity` (extends Verktex's `AndroidGameHost`) starts the engine and owns the scene lifecycle; scenes are Verktex `Scene`s, laid out in the game's fixed resolution through `Verktex.resolutionPolicy`. The scene flow for singleplayer is:

```
SplashScene → LoadingScreen → MainScene (menu hub)
                                  ↓
                              SongMenu → GameLoaderScene → GameScene (gameplay) → ScoringScene (results)
```

For multiplayer, the flow is:

```
SplashScene → LoadingScreen → MainScene (menu hub) → LobbyScene
                                                         ↓
                                                     RoomScene → GameLoaderScene → GameScene (gameplay) → ScoringScene (results)
```

`GameScene` drives the main gameplay loop: hit object spawning, input polling, scoring, and replay recording. It is the central class for gameplay logic.

### Rendering

Verktex handles all rendering: the game's UI is a tree of Verktex `Component`s (`Container`, `Sprite`, `Text`…), animated with Verktex's transforms. Use Verktex's own API rather than helpers over it, and add what other games would need too to the engine. Menus over a scene (the mod menu, the calibration) are scenes pushed over it with `Verktex.pushScene`; `Scenes.setScene` changes the current one.

### Asset / Resource Loading

`ResourceManager` (singleton) loads all skins, textures, sounds, and fonts. Textures use `BitmapTextureAtlas`. Skin resolution falls back to the default skin when a custom skin is missing an asset.

### Audio

BASS native library, Verktex's copy (`com.un4seen.bass`), started by Verktex's audio driver. Access is through `BassSoundProvider`, `SongService`, and the `com/reco1l/framework/bass/` wrappers.

### Beatmaps & Difficulty

Beatmap files are parsed in `com/osudroid/beatmaps/`. Difficulty calculation (star rating and PP) lives in `com/osudroid/difficulty/` and implements both the osu!droid and osu!standard algorithms. `BeatmapDifficultyCalculator` is the main entry point.

### Mod System

Mods are defined in `com/osudroid/mods/`. Each mod implements modifier interfaces and can alter difficulty attributes, hit windows, and gameplay behavior. `ModCombination` aggregates active mods.

### Data Persistence

Room database accessed via `DatabaseManager`. DAOs and entities are under `com/osudroid/data/`. Schemas are versioned in `schemas/`. `Config` (SharedPreferences) stores user settings.

### Multiplayer

Socket.IO for real-time lobby/room events. REST calls use OkHttp3. Firebase Messaging handles push notifications. Multiplayer logic lives in `com/osudroid/multiplayer/`.

## Key Conventions

- New gameplay/beatmap/difficulty code goes in `com/osudroid/` (Kotlin).
- UI components are Verktex components; the game's own go in `com/osudroid/ui/` (Kotlin). Don't change the excluded old engine sources.
- Legacy Java files in `ru/nsu/ccfit/zuev/osu/` are modified in-place; avoid moving them.

@CLAUDE.local.md