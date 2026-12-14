# Player research for Omni

Reviewed 2026-12-14. This is an initial engineering assessment, not device benchmarking or a feature implementation. BitChord source was inspected at commit `84e796cd9145d7e4f3ded092b40fcdda0d31b5b2`; other projects below were assessed from their primary repository documentation. No third-party implementation has been copied into Omni by this study.

## What to study first

| Project | Useful evidence | Recommendation for Omni | Integration cost / maintenance |
| --- | --- | --- | --- |
| [BitChord](https://github.com/kushagrasinghx/BitChord) | Inspected lyrics model, provider repository, TTML parser, lyric clock/focus helpers and crossfade controller/tests | Prioritize accurate lyric data and an independent animation clock; review transition headroom tests | Medium for a focused lyrics adaptation; high for transplanting its entire playback stack |
| [Auxio](https://github.com/OxygenCobalt/Auxio) | README documents rich metadata, multiple artists, SD-aware folder management, playlists and state persistence | Study indexing, recording identity, sorting and permission recovery | Medium; architecture differs and README points to different stable/development branches |
| [Gramophone](https://github.com/FoedusProgramme/Gramophone) | README documents MediaStore, folder browsing, ReplayGain 2.0 and LRC/TTML/SRT lyrics | Reference Android media behavior, local lyrics discovery and loudness handling | Medium; its Media3 submodule means playback changes should not be copied blindly |
| [SimpMusic](https://github.com/maxrave-dev/SimpMusic) | README lists multiple player styles, lyric editing, several providers and offline playback | Study provider selection, lyric timing editing and consistent player layouts | High for backend/accounts; targeted UI/data ideas are more manageable |
| [Metrolist](https://github.com/MetrolistGroup/Metrolist) | README documents backup/import, multiple output targets and player customization | Reference backup boundaries and queue/library portability before online expansion | High for service integrations and multiplatform architecture |
| [OuterTune](https://github.com/OuterTune/OuterTune) | Repository describes a Compose client combining local files and YouTube Music | Secondary reference for separating local and remote track identity | Check branch/activity before selecting code; current default is `lite` |
| [am-lyrics](https://github.com/binimum/am-lyrics) | Actual project linked by BitChord's credits: a Web Component, not a drop-in Compose dependency | Reference timing and animation behavior; compare with a native implementation | WebView integration adds a second rendering/lifecycle stack; do not assume lower cost |
| [Apple Music-like Lyrics](https://github.com/amll-dev/applemusic-like-lyrics) | React/Vue lyric component | Secondary reference for animation and rich timed text | Web technology plus different license; not an immediate Android dependency |
| [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) | Already used by Omni's Compose navigation and backdrop rendering | Keep a single glass implementation and profile it on the S9 | Existing dependency; avoid stacking competing blur engines |
| [AndroidX Media3](https://github.com/androidx/media) | Official playback libraries and demo/source tree | Keep as the playback foundation and consult its behavior before importing app-specific workarounds | Lowest architectural disruption; upgrades still need regression tests |

## BitChord source findings

Source links are pinned so later changes do not silently change the evidence:

- [LyricsRepository.kt](https://github.com/kushagrasinghx/BitChord/blob/84e796cd9145d7e4f3ded092b40fcdda0d31b5b2/shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/lyrics/LyricsRepository.kt): ordered providers, concurrent attempts, cancellation and recording identification. Recommendation: begin with a small bounded provider set, caching and explicit provenance rather than contacting every service.
- [LyricLine.kt](https://github.com/kushagrasinghx/BitChord/blob/84e796cd9145d7e4f3ded092b40fcdda0d31b5b2/shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/lyrics/LyricLine.kt) and [TtmlLyrics.kt](https://github.com/kushagrasinghx/BitChord/blob/84e796cd9145d7e4f3ded092b40fcdda0d31b5b2/shared/src/jvmSharedMain/kotlin/com/music/bitchord/data/lyrics/TtmlLyrics.kt): explicit word/syllable spans and overlapping vocal data. Omni's current LRC model cannot represent all of this faithfully.
- [LyricClock.kt](https://github.com/kushagrasinghx/BitChord/blob/84e796cd9145d7e4f3ded092b40fcdda0d31b5b2/sharedUi/src/jvmSharedMain/kotlin/com/music/bitchord/ui/player/LyricClock.kt): frame-time progression corrected by dated player observations and explicit seek discontinuities. Candidate replacement for simple periodic interpolation after measurement.
- [CrossfadeController.kt](https://github.com/kushagrasinghx/BitChord/blob/84e796cd9145d7e4f3ded092b40fcdda0d31b5b2/app/src/main/java/com/music/bitchord/playback/CrossfadeController.kt) and [CrossfadeHeadroomTest.kt](https://github.com/kushagrasinghx/BitChord/blob/84e796cd9145d7e4f3ded092b40fcdda0d31b5b2/app/src/test/java/com/music/bitchord/playback/CrossfadeHeadroomTest.kt): incoming-deck preparation, role handoff and correlated-signal gain checks. Omni already uses incoming-deck prebuffering; investigate gain headroom and edge cases rather than replacing the engine wholesale.

These are code observations, not proof that the app performs correctly on the S9. AutoMix remains out of scope as requested.

## Reuse and license tracking

Repository labels inspected: BitChord, Auxio, Gramophone, SimpMusic, Metrolist and OuterTune identify GPL-3.0; am-lyrics identifies MPL-2.0; Apple Music-like Lyrics identifies AGPL-3.0; Kyant and Media3 identify Apache-2.0. These labels are a starting inventory, not a blanket clearance for every file, asset, submodule or provider. Before actual reuse, record the exact revision, file-level notices, modifications and required attribution/source delivery in the project. Service availability and terms are separate from the code license.

## A maintainable solo roadmap

1. **Stabilize the current release on the S9.** Check play/pause, rapid seeks, queue changes during crossfade, interruptions, screen-off playback and lyric scrolling. Define reproducible cases before adding more visual effects.
2. **Improve lyric data first.** Introduce a format-neutral document with line/word/syllable start and end, source and recording identity. Add bounded TTML import, parser fixtures for overlaps/duets and a provider interface. Preserve offline LRC and no-match behavior.
3. **Improve lyric rendering second.** Separate frame clock, layout and text highlighting. Measure frame times; cache text measurements and reduce blur/animation work offscreen. Handle pause, speed changes, seeking and manual scrolling explicitly.
4. **Make the library dependable.** Incremental scanning, duplicate identity, folder/SD permission recovery, playlist backup/restore and richer tags come before more streaming integrations. Test missing files and card removal without breaking the queue.
5. **Refine playback.** Investigate clipping/headroom, optional ReplayGain and crossfade interruption cases. Keep EQ, transport fade and transition gain composition explicit.
6. **Consider online services later.** YouTube Music/Spotify, account synchronization and a hosted backend remain deferred. Each adds an ongoing integration and support burden; do not promise catalog access merely from playlist import.

A complete independent app is feasible when its supported paths are coherent and dependable. The proposed scope is a strong local music player plus Omni's multi-source downloads, with optional integrations added one at a time. No background research process or recurring task was created; this document is the checkpoint for the next development session.
