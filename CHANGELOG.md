# Pocket Phone version history

This is a historical changelog for the Fabric builds. Everything up to 2.0.32 is for Minecraft Java **1.21.11**; 2.0.33 is for **26.3**. A “fixed” entry describes the behavior verified for that build, not a guarantee across all servers, Windows installations, or modpacks. The latest published GitHub releases are [**2.0.33**](https://github.com/evanbluewasabi/pocket-phone/releases/tag/v2.0.33) for 26.3 and [**2.0.32**](https://github.com/evanbluewasabi/pocket-phone/releases/tag/v2.0.32) for 1.21.11. Older files are retained for comparison and troubleshooting, not recommended over the current release.

## 2.0.33: Minecraft 26.3

Ported to Minecraft Java 26.3 with every 2.0.32 feature carried over. Keyboard input, file choosing, the front camera and the seed map were rewritten for 26.3. The full in-game test passed on OpenGL and Vulkan, and two 26.3 clients held a video call at about 30 FPS in both directions.

This version runs only on 26.3; keep 2.0.32 on 1.21.11. The call code of both versions exchanged video and voice data in a headless test. The live Internet relay, a real microphone, live YouTube and shader packs were not tested. Source and details are in [`26.3/`](26.3/README.md).

## 2.0.32: Mod Menu contributor credit

Added `GumpDisease` under Contributors in Mod Menu. `evanredwasabi` remains the author. No gameplay or platform compatibility changes.

## 2.0.31: Mod Menu credit

Added the `evanredwasabi` author credit shown by Fabric Mod Menu. This is a metadata-only update; features and Windows/macOS compatibility are unchanged.

## 2.0.30 through 2.0.26: FaceTime and the launcher

| Version | Added or fixed | Issues and limits |
| --- | --- | --- |
| **2.0.30** | Added negotiated Windows H.264 for FaceTime. Two isolated Windows clients received about 30 distinct frames per second at 432 × 624, up from about 17, without raising the existing bandwidth cap. Iris/Sodium, active BSL, simulated latency, mixed versions, and fallback were checked. | Both peers must support the new mode. Older or unsupported clients, or an encoder failure, use JPEG. Not 1080p60. Live Internet relay and real microphone were not verified. |
| **2.0.29** | Used a 432 × 624 portrait stream for the front camera, instead of sending a wide frame and cropping much of it on the phone. A controlled one-versus-two-client test found no material difference in the older stream's resolution or decoded frame rate. | Mixed 2.0.28/2.0.29 clients fall back to the earlier format. Typical controlled JPEG results were about 16–17 FPS; this was a sharpness fix, not the 30 FPS update. |
| **2.0.28** | Fixed the Iris crash by running the selfie render before, not inside, Minecraft's main world render. Fixed a BSL depth artifact found in testing. | Shaders-off was not a workaround for 2.0.27: Iris itself was loaded on both crashing clients. The fix was reproduced and verified on matching test clients; not a live call test. |
| **2.0.27** | Added a separate arm's-length in-game selfie lens, leaving gameplay in first person. Video connects after the other player accepts a video call, and the sharper tier ramps up sooner on a healthy test link. | **Known crash with Iris**, even with shaders off. Superseded by 2.0.28. |
| **2.0.26** | Added swipe-up Lock Screen, cosmetic Face ID-style feedback, clock/wallpaper/motion customization, and persistent multi-page app arrangement. Revised FaceTime hold and self-view; Minecraft HUD stays in front. Accepted video calls start the in-game camera; connected calls default unmuted when the mic is available. | No biometric scan, password, webcam, or auto-answer. Voice-only calls leave the camera off. The old selfie capture could use a cropped third-person view; natural first-person framing arrived in 2.0.27. Call defaults were tested with fixtures, not real microphones. |

## 2.0.25 through 2.0.15: Music, fullscreen, and handset polish

| Version | Added or fixed | Issues and limits |
| --- | --- | --- |
| **2.0.25** | Music took the Notes tile and kept the pixelated icon and existing Windows media controls. Removed the top Music shortcut. | Saved Notes were not deleted. Music is not a streaming service. Controls were tested with synthetic media rather than a real Windows media session. |
| **2.0.24** | Removed the top-left blue Videos shortcut and its hit target. | Camera recording, Photos, and Search/YouTube playback remained available. |
| **2.0.23** | Raised the held phone just enough to clear the hotbar, health, armor, hunger, XP, and relevant meters without resizing it. | Mounted-meter geometry was tested offline, not in a live mounted world. |
| **2.0.22** | Kept the landscape handset level and the wrist connected, fixing the mirrored arm disappearing in the earlier candidate. | Both hands were checked using the test skin, not all custom skins. |
| **2.0.21** | Intermediate level handset and revised grip. | Superseded before delivery: right-hand wrist could disappear due to mirrored face culling. |
| **2.0.20** | Rounded the visible glass for Photos and browser video, and added a mirrored inward landscape tilt. | The inward tilt was superseded by the level hold in 2.0.22. |
| **2.0.19** | Intermediate inward tilt and rounded browser glass. | Superseded before delivery: Photos still drew a rectangular black background at the corners. |
| **2.0.18** | Fixed YouTube's own fullscreen button; it now fills the handset rather than the Minecraft window. A rigid quarter-turn preserved physical dimensions. | Verified with a signed-out YouTube video. Not a claim about all streaming services. |
| **2.0.17** | Kept landscape fullscreen handheld at the lower side instead of zooming across the game view. | This was verified with saved clips and an HTML5 browser fixture; YouTube's own button needed 2.0.18. |
| **2.0.16** | Added a short, 220 ms eased turn into and out of fullscreen for browser and saved clips, with upright video and no playback restart. | Web control regression used an HTML5 fixture, not a signed-in streaming service. |
| **2.0.15** | Initial fullscreen/landscape work and removal of the extra Camera preview character; selfies still worked. | Test build. Final in-game browser fullscreen verification was interrupted and this JAR was not delivered as a finished release. |

## 2.0.14 through 2.0.10: Search and updated apps

| Version | Added or fixed | Issues and limits |
| --- | --- | --- |
| **2.0.14** | Recovered from intermittent WebView2 capture failures, with bounded retries, a fallback capture path, and a manual display retry if needed. | Tested against injected errors, Google, and an HTML5 video; not all websites or DRM. |
| **2.0.13 diagnostic** | Added sanitized browser diagnostics that isolated `CAPTURE_LIVE` failing with COM `0x8000FFFF` after navigation succeeded. | Diagnostic only. The popup could look like a missing WebView2 runtime even though the runtime was present; use 2.0.14 or later. |
| **2.0.12** | Replaced Clock with Search. Windows WebView2 handles Google, sites, and in-phone video while the player keeps moving. Search does not require MCEF. | Google and a public MP4 were tested. Instagram, TikTok, and DRM were not verified; intermittent capture failures were fixed later. |
| **2.0.11** | Added circular call controls, swipeable Camera modes, refreshed Gallery, and optional vanilla seed terrain for opt-in Find My. | Separate legacy Videos launcher used an optional MCEF-based local chooser. This is distinct from later WebView2 Search. |
| **2.0.10** | Added automatic phone-service sign-in on eligible multiplayer joins. | Did not auto-answer, turn on the camera, or enable location sharing. Live cross-server behavior was not verified in the handoff. |

## Earlier 2.x builds

| Version | Added or fixed | Issues and limits |
| --- | --- | --- |
| **2.0.9** | Separated live POV switching from the voice-call session and added recovery tests for switching. | Fixed behavior in simulated/loopback tests; the original live cross-server case was not confirmed. |
| **2.0.8** | Adaptive startup quality and decoded-frame feedback for call video. | Investigated an early cross-server freeze; later reports identified POV changes as the trigger. |
| **2.0.7** | Refined the Music controls and improved Windows album-art reading. | Not all Windows media players were exercised. |
| **2.0.6** | Improved direct video recovery after interruptions and prevented excessive bursts on quiet links. | A simulated blackout recovered; sustained absence of video could still stop video without ending voice. |
| **2.0.5** | Added the Windows Now Playing controls with an in-phone click wheel. | Controls an existing Windows media session; individual players can decline commands. |
| **2.0.4** | Targeted 30 FPS **local Camera recordings**, bounded recording writes, and smoothed playback. | Not the live FaceTime frame rate. Older clips retain their original playback speed. |
| **2.0.3** | Moved the local selfie camera slightly farther away and checked perspective switching while recording. | Local Camera change, not a fix for live calls. |
| **2.0.0–2.0.2** | Added the expanded home screen, Camera, Photos, Notes, Find My, and Arcade; improved selfie framing, pose, and switching. | The old handoff does not establish the exact split between each of these three versions. Early local clip features should not be confused with FaceTime. |

## Still not established by the release tests

- Live Internet relay performance on a real cross-server call, all microphones, and every Iris/Sodium/shaderpack combination.
- Instagram, TikTok, and protected playback; Search/YouTube test coverage was for public, signed-out playback.
- 60 FPS and 1080p FaceTime modes. 2.0.30 targets about 30 FPS at 432 × 624 on supported Windows peers.

The Git source tree is the current source patch kit, not a full Git history of earlier builds. An old JAR's archive entry does not imply the current source can rebuild that version.
