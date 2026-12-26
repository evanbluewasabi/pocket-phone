# Pocket Phone

| Minecraft (Fabric) | Version | Source |
| --- | --- | --- |
| Java 26.3 | 2.0.33 | [`26.3/`](26.3/README.md), together with the shared files in this folder |
| Java 1.21.11 | 2.0.32 | This folder |

Pocket Phone puts a handheld phone inside Minecraft Java 26.3 and 1.21.11 (Fabric). This overlay adds the first-person video-call pose, lock screen and Home editing, in-game Camera and Photos, Find My, Windows media controls, and a WebView2 Search app. Direct video can reach 30 FPS at 432×624 on two compatible Windows x64 clients. It uses Windows Media Foundation when available and falls back to JPEG when either side cannot use the codec. The webcam is never used.

## Current availability

**Pocket Phone is currently invite-only.** The installable mod JAR is shared only with people approved by `evanredwasabi`; it is not available as a public download. If you received a copy, please ask before passing it on. This describes how the JAR is shared, not an in-game access check. The [MIT license for covered source contributions](LICENSE-SCOPE.md) is separate.

## Windows and macOS compatibility

**Windows x64 is the tested platform. macOS compatibility is unverified** on both Apple silicon and Intel Macs. This project does not currently ship a supported macOS build.

- **Search and in-phone web video (including YouTube): Windows only.** These use the [Microsoft Edge WebView2 Runtime](https://learn.microsoft.com/microsoft-edge/webview2/), not the system browser.
- **Music controls: Windows only.** The Music app controls active [Windows media sessions](https://learn.microsoft.com/uwp/api/windows.media.control.globalsystemmediatransportcontrolssessionmanager).
- **Fast FaceTime video: Windows x64 only.** The roughly 30 FPS H.264 mode needs [Windows Media Foundation](https://learn.microsoft.com/windows/win32/medfound/h-264-video-encoder) on both clients. The mod is designed to fall back to JPEG when either client cannot use H.264, but Mac-to-Windows and Mac-to-Mac calls have not been tested.
- **Core phone apps:** The launcher, in-game Camera and Photos, and other core features have not been verified on macOS. Don’t assume they work just because Minecraft and Fabric run on a Mac. The included build scripts also target Windows.

GitHub releases: [2.0.33 for 26.3](https://github.com/evanbluewasabi/pocket-phone/releases/tag/v2.0.33), [2.0.32 for 1.21.11](https://github.com/evanbluewasabi/pocket-phone/releases/tag/v2.0.32) · [View version history and known issues](CHANGELOG.md)

## About this repository

This is a **source overlay**, not the full mod or a standalone Gradle project. It only contains the authored additions, changes, build scripts and tests. It does not include the original Pocket Phone JAR, recovered baseline sources, Minecraft binaries, WebView2 SDK redistributables, or a packaged release. The three transformations in `overlay/` store added text and references to spans in private baseline sources, not the recovered class bodies.

## Credits

- **evanredwasabi**: project lead and maintainer of this Pocket Phone edition.
- **GumpDisease**: Former project owner.

## License

Original source contributions that evanredwasabi has rights to license are available under the [MIT License](LICENSE). Keep the copyright and license notices when reusing them. The original mod, third-party materials, and assembled release JARs are not licensed as a whole by this repository. See [license scope](LICENSE-SCOPE.md) and [source provenance](docs/PROVENANCE.md).

## Build the 1.21.11 version on Windows

These steps are for 1.21.11 only. See [`26.3/README.md`](26.3/README.md) for what the 26.3 port contains and needs.

Use PowerShell 7 (`pwsh`), a JDK with Java 21 or later, and the in-box 64-bit .NET Framework C# compiler. The scripts run from already-populated Fabric Loom/Gradle caches; they do not install dependencies, log in or launch Minecraft. A fresh Windows machine without the local inputs below cannot build this overlay from the clone alone.

| Local input | What it supplies |
| --- | --- |
| Original `pocket-phone-1.9.1+1.21.11.jar` | Unmodified donor from your own copy. SHA-256: `646913aaa0cc026b6ea082160bc831266f67e49eff486a007e6fd4563c65d48e`. |
| Local 1.9.1 recovered source directory | `CameraFeed.java`, `Video.java`, and `VideoRate.java` from the matching recovery workspace. Their normalized hashes must match the manifests in `overlay/`. |
| Local library list and Loom cache | Semicolon-separated absolute JAR paths; first the named merged Minecraft 1.21.11 JAR, then the named Fabric API JAR. Include the loader, voice chat API and other locally provisioned dependencies for that build. The build uses Tiny Remapper 0.12.2, ASM 9.9, Mapping IO 0.8.0 and MixinExtras 0.5.0 from the cache. |
| WebView2 Windows x64 build inputs | `Microsoft.Web.WebView2.Core.dll` and `WebView2Loader.dll` from Microsoft.Web.WebView2 1.0.4370.26, plus the corresponding `LICENSE.txt` and `NOTICE.txt`. The helper script checks the DLL digests. |

Supply paths explicitly or place the inputs under the ignored `inputs/` folder as shown:

```powershell
.\build.ps1 -Base .\inputs\pocket-phone-1.9.1+1.21.11.jar `
  -RecoverySource .\inputs\recovery-source `
  -LibraryList .\inputs\libs.txt `
  -WebViewSdk .\inputs\webview2
.\checks.ps1 -Base .\inputs\pocket-phone-1.9.1+1.21.11.jar -LibraryList .\inputs\libs.txt
```

`build.ps1` prints the resulting JAR path and SHA-256. It builds in an ignored `.work/` folder, not in your launcher or world directory. Local rebuilds may have a different JAR digest because the two native helpers are recompiled locally. `checks.ps1` runs the headless suite using disposable protocol fixtures. It does not launch Minecraft. Source for the earlier in-game integration fixtures is included for reference; the launcher harness and captured media are not included.

If you already have a verified build, use it in a copy of a Minecraft 1.21.11 Fabric profile with Fabric API and Simple Voice Chat. Keep only one Pocket Phone JAR enabled. The Windows Search app uses an installed WebView2 Runtime. The faster front-camera path requires two compatible peers; there is no separate codec download.
