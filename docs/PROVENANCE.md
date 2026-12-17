# Source provenance and build boundary

This is the source-only companion to the verified Pocket Phone 2.0.30 build. The released binary is identified by SHA-256 `9f3185123da702e3327d25e80491c360c118fcbc2dd833eea1bb181b23c3aaa2`; the binary is not tracked here.

- `src/` contains source additions for the client, independent in-game front lens and render hooks, handset UI, apps, and codec bridge. `browser/` and `codec/` contain the authored Windows helper source. The H.264 helper calls Windows Media Foundation rather than redistributing an encoder implementation.
- `Patch.java`, `LauncherPatch.java` and `CallPatch.java` describe bytecode transformations created for this overlay. They patch the local donor's `PhoneScreen`, `PocketClient`, `Cloud`, `Dialer`, `Sound` and player render mixin, and update Fabric metadata and the mixin list. The Java source and compiled classes of those original implementations are not tracked.
- Three additional classes, `CameraFeed`, `Video` and `VideoRate`, are rebuilt from the selected local baseline and the tracked source transformations. Their manifests contain exact source hashes, numeric input spans, and added text. `scripts/reconstruct-overlay.ps1` checks the input and output of each transformation. Use the original user-held **1.9.1 recovery source tree**; do not regenerate it from another version or commit any of the original/reconstructed files.
- All other original donor content stays in the user-held JAR and is assembled locally. Mojang's binaries/mappings, Fabric and other dependencies, Microsoft SDK libraries, original/recovered sources, build outputs, personal profiles, authentication data, media, and test output are out of tree. Retain corresponding third-party notices when preparing a local build; this repo makes no license claim over those materials.
- Standalone local rebuilds recompile both Windows helpers, so their binary fingerprints can differ from the previously verified release. The new local build is independently checked by the headless suite.

The main source repository can be cloned and reviewed without the private inputs. Building a runnable mod requires the inputs in the README.

The [MIT License](../LICENSE) applies only to original contributions that evanredwasabi has rights to license. See [license scope](../LICENSE-SCOPE.md); no third-party grant or permission to redistribute the assembled JAR as a whole is implied.
