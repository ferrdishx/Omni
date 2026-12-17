# Preview builds

Local deliverable builds must explicitly select the preserved private preview key:

```sh
./gradlew -Pomni.previewKeystore=/absolute/private/path/Omni-Preview-Signing.keystore :app:assembleDebug :app:lintDebug
```

With that property, the application ID is `com.omni.app.preview` and the label is `Omni Preview`. Without it, CI builds use `com.omni.app.ci` and `Omni CI Preview` so ephemeral CI signatures cannot be mistaken for install-over updates.

The preview key uses the Android debug alias and password defaults. It is a test key, not the official release key. Keep the key private and preserve it outside transient SDK directories. Never commit it or store it in a public workflow cache.

Expected preview signing certificate SHA-256:

```
7be8777c54419aeb613aaa24f1ff2e91ca06da8a88d3c60b007fe2623557912c
```

Verify both certificate and application ID before delivery. This preview cannot update the earlier `com.omni.app.musicpreview` or `com.omni.app.audiopreview` editions, whose delivered signing keys were unavailable.

Standalone audio checks:

```sh
javac -d /tmp/omni-tests app/src/main/java/com/omni/app/ui/player/audio/PcmEqualizer.java app/src/main/java/com/omni/app/ui/player/audio/TransitionMath.java tests/PcmEqualizerTest.java tests/TransitionMathTest.java tests/TransitionFilterTest.java
java -cp /tmp/omni-tests PcmEqualizerTest
java -cp /tmp/omni-tests TransitionMathTest
java -cp /tmp/omni-tests TransitionFilterTest
```

Crossfade preloads the incoming deck while the audible outgoing deck continues untouched. MediaSession switches to the prepared incoming player at the start of the overlap. Presets, volume curves, blend midpoint and temporary per-deck low/high-pass filters can be adjusted in the editor. Preview deliberately jumps near the end of the current queued track. AutoMix analysis has been removed. Player appearances are Classic, Glass, Vinyl and Minimal. Physical-device checks remain necessary for playback, gestures, document folders, SD card removal and audio focus.

Version 1.4.1 adds a transport fade applied to the native deck volumes, composed with crossfade gain. Explicit play/pause commands from app controls and the MediaSession wrapper use the fade; safety pauses such as audio-focus loss stay immediate. The fade-in waits for playback readiness. The seek tracker holds a requested position until acknowledgment or a bounded timeout, and both audio/video sliders retain their local target across the asynchronous handoff.

Additional standalone checks use `PendingSeek.java`, `TransportMath.java`, `MediaLinks.java`, `PlaybackInteractionTest.java` and `MediaLinksTest.java`. The source check matrix is in `docs/DOWNLOAD_SOURCE_CHECKS.md`.
