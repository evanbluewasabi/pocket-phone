# Pocket Phone 2.0.33 for Minecraft Java 26.3 (Fabric)

The authored source for the 26.3 port. It has the same features as 2.0.32 on Minecraft 1.21.11, which is still built from the repository root. One JAR cannot serve both: 2.0.33+26.3 runs only on 26.3, and 2.0.32+1.21.11 only on 1.21.11.

Requires Java 25, Fabric Loader 0.20.1 or later, Fabric API and Simple Voice Chat.

## What is in this folder

| Path | Contents |
| --- | --- |
| `src/` | Files that changed for 26.3, plus six new ones: `Keys`, `FilePicker`, `FrontExtractMixin`, `FrontSectionsMixin`, `FrontSkyMixin` and `GameRendererAccess`. |
| `game/` | In-game tests, run with Fabric's client game test API. |
| `tests/` | The one headless test that needed a change. |
| `resources/` | Fabric metadata and the mixin list. |
| `*.gradle`, `gradle.properties` | Build settings used for the port. |

Anything not repeated here is used unchanged from the repository root: the other files in `../src/`, the other tests, and the Windows helpers in `../browser/` and `../codec/`. The exception is `../src/FrontTargetMixin.java`, which 26.3 does not use; `FrontCameraContextMixin` now does its job.

**This folder does not build on its own.** The port also needs 26.3 versions of the original mod's classes. Those come from recovered code, so they are kept out of this repository, as explained in [source provenance](../docs/PROVENANCE.md). In the full Gradle project, mixins and `GameRendererAccess` live in `dev/pocket/mixin/` and everything else in `dev/pocket/`.

## What changed from 1.21.11

- **Keyboard and mouse:** 26.3 reports SDL scancodes instead of GLFW key codes. `Keys` translates them once for every app. Typed characters only arrive while a text field asks for them, so the phone now turns text input on and off with its fields.
- **Choosing files:** `FilePicker` uses SDL's file dialog, because the library used before is gone from 26.3.
- **Front camera:** 26.3 separates collecting a frame from drawing it. The selfie lens now draws one complete extra frame before the game starts its own, with its own fog, projection and settings buffers.
- **Seed map:** terrain lookups use the new density samplers, and still work when a server does not send the block tags that 26.x height maps read.
- **Screens and textures:** moved to the new GUI and GPU classes.

## Tested on 2026-12-25 (Windows x64)

- The full in-game test passed in real 26.3 clients on OpenGL and on Vulkan, and with a large 26.3 mod set including Sodium.
- Two separate 26.3 clients held a video call at about 30 FPS in HD in both directions.
- The call code from the 2.0.32 JAR and the new version exchanged video both ways, and passed voice data. This was a headless test, not a 1.21.11 game calling a 26.3 game.
- The seed map matched generated terrain at all 120 sampled positions across the Overworld, Nether and End.

**Not tested:** a call through the live Internet relay, a real microphone, live YouTube, shader packs, a real music player, and macOS. 26.1 and 26.2 are not supported.
