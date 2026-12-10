# WallFlow — Android live wallpaper app

Native Android app (Kotlin, Jetpack Compose, Material 3) for live wallpapers, in the spirit of Wallpaper Engine.
Everything renders through Android's real `WallpaperService`; nothing is simulated inside the app UI.

## Build

```bash
# JDK 17 + Android SDK 35 required
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests
```

Toolchain used for the delivered APK: AGP 8.5.2, Gradle 8.7, Kotlin 2.0.21, compileSdk 35, minSdk 28.

## What is implemented

**Live wallpaper engine** (`wallpaper/WallFlowWallpaperService.kt`)
- Real `WallpaperService` with one engine; renderer chosen by the active wallpaper type.
- Keeps rendering after the app is closed (the service owns the renderer, not the activity).
- Pauses on `onVisibilityChanged(false)` (screen off, app in front), releases everything on destroy.
- Handles rotation/resize by rebuilding the GL surface, touch and gravity-sensor parallax offsets.

**Renderers**
- `GlVideoRenderer` — Media3 ExoPlayer decodes into a `SurfaceTexture`; a fragment shader applies fit/crop/stretch, brightness, contrast, saturation and blur. Frames are drawn only when a decoded frame arrives.
- `GlShaderRenderer` — procedural OpenGL ES wallpapers (7 built-ins: plasma, starfield, aurora, nebula, waves, AMOLED dust, neon grid) with time/palette/density/intensity/glow/particle/touch uniforms.
- `CanvasRenderer` — static images, GIF and animated WebP via `ImageDecoder`, with colour matrix and fit modes.

**Data**
- Room: wallpapers, playlists, playlist items. DataStore: app settings. SharedPreferences: active wallpaper + engine prefs (so the service never blocks).
- Per-wallpaper config persisted as JSON (`WallpaperConfig`), so new fields never break old rows.

**Import** (Storage Access Framework)
- Multiple files (`OpenMultipleDocuments`), folders (`OpenDocumentTree`), ZIP (`OpenDocument`).
- Magic-byte format detection, metadata probe (resolution, duration, fps, codec), size and free-space checks.
- ZIP extraction is guarded: entry count cap, size caps, path traversal rejected.
- Files are copied into app storage; the user's originals are never modified or deleted without an explicit choice.

**UI** (Compose, Material 3, dark-first)
- Discover (category chips over real content), Library (search, type filter, sort, grid), Favorites, Playlists (interval, shuffle, enable), Settings (theme, accent, grid, playback, performance, about), Preview with per-type customisation and a Home/Lock/Both apply dialog.

**Rotation**
- `RotationWorker` (WorkManager, periodic, min 15 min) picks the next wallpaper from the enabled playlist and applies it without the app being open.

**Discover honesty**
- The catalog holds only things that exist: the 7 built-in shader wallpapers (generated on device) and whatever the user imported. There is no fake online catalog and no pretend download.

## Building a release APK

`app/build.gradle` has a release signing config and R8 with resource shrinking. The keystore is **not** in this repo:
create your own and put these keys in `local.properties` (gitignored):

```
WALLFLOW_STORE_FILE=your-keystore.jks
WALLFLOW_STORE_PASSWORD=...
WALLFLOW_KEY_ALIAS=...
WALLFLOW_KEY_PASSWORD=...
``` R8 needs more RAM than a 2 GB build machine has; on this machine `minifyReleaseWithR8` kills the
Gradle daemon. Build the release on a machine with at least 4 GB (or in CI).

## Verified so far

- `assembleDebug` builds; APK is signed and installs (aapt2/apksigner checked).
- 11 unit tests pass: format detection by magic bytes, config round-trip, corrupt-JSON fallback.
- Screens render (headless Compose harness, `app/src/test/.../ScreenshotTest.kt`).
- NOT yet run on a device or emulator: the build machine has no KVM and one CPU core, and the Android emulator
  refuses to start an AVD below two cores.

## On-device check (5 steps)

1. Install the APK, allow "install unknown apps" if asked.
2. Library -> Import -> pick an MP4 and a photo.
3. Open the video -> Set wallpaper -> Home -> confirm on the system screen.
4. Press Home, open the app switcher, swipe WallFlow away; the video should keep playing.
5. Report: playback, continues after closing, stops on screen off, survives rotation, device model + Android version.

## Limitations (honest list)

1. Live wallpapers run on the home screen only — Android does not allow a live wallpaper on the lock screen. Choosing "Lock" or "Both" for a live wallpaper sets a still frame on the lock screen and says so.
2. WebM/VP9 depends on the device's platform decoder; there is no bundled software decoder.
3. Rotation intervals below 15 minutes are not possible without a foreground service.
4. Shader wallpapers have no generated thumbnail bitmap; cards show a palette gradient (the wallpaper itself renders live).
5. Online discovery is a data-layer seam only; no backend is configured, by design.
6. No device/emulator run was possible on the build machine (no KVM, single core), so the engine has been compiled and unit-tested but not yet exercised on a real screen.
7. Blur is a single 5-tap pass, not Muse's recommended quarter-resolution separable two-pass; fit/crop is computed per pixel rather than in the vertex stage.
8. Shader thumbnails need a real GL context; the headless harness falls back to a palette gradient.
9. Release APK (R8) cannot be produced on a 2 GB machine; debug APK is the installable artifact.
