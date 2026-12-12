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
javac -d /tmp/omni-tests app/src/main/java/com/omni/app/ui/player/audio/PcmEqualizer.java app/src/main/java/com/omni/app/ui/player/audio/TransitionMath.java tests/PcmEqualizerTest.java tests/TransitionMathTest.java
java -cp /tmp/omni-tests PcmEqualizerTest
java -cp /tmp/omni-tests TransitionMathTest
```

Crossfade uses a second deck to overlap the outgoing track while the MediaSession remains on the main player. AutoMix estimates tempo and intro/outro energy from bounded local PCM samples. It does not perform harmonic key matching, beat-grid synchronization or time stretching. Failed analysis uses fixed-duration crossfade. Physical-device checks are still required for playback, gestures, document-folder access, SD card removal and audio focus.
