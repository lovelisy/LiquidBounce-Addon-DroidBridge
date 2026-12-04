# LiquidBounce DroidBridge

A [LiquidBounce](https://github.com/CCBlueX/LiquidBounce) add-on that renders the client's web UI with CEF on Android.

Chromium runs in the official [MCEF Engine Plugin](https://github.com/RainClay/Mcef-Android) host process, not inside
Minecraft's JVM. Frames come back as BGRA over `127.0.0.1:39090` and are uploaded as a texture. This repository only
builds the add-on jar; the host APK is not built or bundled here.

| Host APK | Source |
|---|---|
| `McefEnginePlugin-0.19.0.apk` | [MCEF for Android 2.4.0](https://github.com/RainClay/Mcef-Android/releases/tag/v2.4.0-android) |

## Requirements

| | |
|---|---|
| Android | 8.0 or newer, arm64-v8a |
| Launcher | Zalith Launcher 2 |
| Game | Minecraft 26.3, Fabric 0.20.0 or newer |
| Client | LiquidBounce `nextgen` |
| Host | [MCEF Engine Plugin 0.19.0](https://github.com/RainClay/Mcef-Android/releases/tag/v2.4.0-android) (MCEF 2.4.0, IPC protocol 2) |

## How it fits together

| Part | What it does |
|---|---|
| `src/main/kotlin/.../cef` | CEF browser backend: creates the browser and uploads its frames as a texture |
| `src/main/java/com/cinemamod/mcef` | JNI bindings for `libmcef.so`, loaded from the jar |
| `src/main/resources/natives/android-arm64/libmcef.so` | The MCEF bridge to the host process, taken from the 2.4.0 release |
| MCEF Engine Plugin APK | Owns `libcef.so`, runs the CEF browser and serves frames over `127.0.0.1:39090` |

The game process cannot load `libcef.so` itself, so the browser runs in the engine plugin's host process. The add-on
talks to it over the local IPC bridge and draws the returned BGRA frames through LiquidBounce's texture pipeline.

The bridge uses MCEF IPC protocol version 2. Since MCEF 2.4.0 the plugin validates every field of the handshake
(`cmd`, `protocol`, `hostVersion`) within three seconds of each connection — it used to look for the string `hello`
only, which could silently accept a malformed reply. The bundled `libmcef.so` and the installed plugin must come from
the same release; mixing versions fails with `handshake rejected: protocol ...` in the plugin log.

> **Set the plugin's canvas quality to `AUTO`.** LiquidBounce computes mouse coordinates as `viewport * quality`. A
> fixed canvas preset makes the host's canvas size disagree with that, and every click lands in the wrong place.

Forward/back are not implemented: MCEF 2.4.0's IPC protocol has no `goBack` / `goForward` command, so the host treats
them as no-ops. The add-on still declares the JNI methods — they are part of `libmcef.so`'s registration table — but
the buttons do nothing.

## Building

```
./gradlew build
```

CI builds the jar on `main` and publishes it to the `snapshot` release.

## Installing

1. Install `McefEnginePlugin-0.19.0.apk` from the
   [official release](https://github.com/RainClay/Mcef-Android/releases/tag/v2.4.0-android). It provides `libcef.so`
   and `libmcef.so`.
2. **Open the plugin once.** The launcher only reads the plugin's library path through `PackageManager`; it never
   creates the plugin process, so the auto-start in `Application.onCreate` does not run until you open the plugin's
   settings screen (or press "Start host" there). Once started, the host runs as a foreground service.
3. In the plugin settings, set the canvas quality to `AUTO` (the default is `HD`).
4. Put the jar into the `mods` folder of the client.
5. Start the game. `droidbridge-cef` is the only selectable browser backend.

> This add-on does not start the host itself: `CefriumHostService` is declared `exported="false"`, so it cannot be
> started from another app. If the host is not running, `initialize` fails to connect and the game tells you to open
> the plugin.

## Credits and licenses

This project is licensed under GPL-3.0 (see `LICENSE`).

| Component | License | Source |
|---|---|---|
| LiquidBounce | GPL-3.0 | https://github.com/CCBlueX/LiquidBounce |
| MCEF Engine Plugin (host APK, IPC protocol 2) | GPL-3.0 | [RainClay/Mcef-Android](https://github.com/RainClay/Mcef-Android) · [v2.4.0-android](https://github.com/RainClay/Mcef-Android/releases/tag/v2.4.0-android) |
| MCEF-Android JNI bindings (`McefNative`, `GlfwToAndroidKey`) | GPL-3.0-or-later, Copyright (C) 2026 Rain_Clay and contributors | https://github.com/RainClay/Mcef-Android |
| `libmcef.so` | GPL-3.0-or-later, from the MCEF Engine Plugin | https://github.com/RainClay/Mcef-Android |
| Cefrium (host runtime) | LGPL-3.0-or-later | https://codeberg.org/cefrium/cef-android |
| Chromium Embedded Framework | BSD-3-Clause | https://bitbucket.org/chromiumembedded/cef |

The original copyright headers are kept in the source files they belong to.
