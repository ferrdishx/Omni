# Lyrics

The audio player's Lyrics button opens a dedicated screen with timed line focus, animated opacity and surrounding text blur. Android 12+ supports blur; older Android versions and reduced-motion/performance settings use readable opacity changes. Manual scrolling suspends following; Follow resumes it. Tapping a timed line seeks to it. Earlier/Later adjusts a persistent per-track offset in 250 ms steps, up to 10 seconds. Tap the offset to reset it.

An exact artist/title/album/duration lookup uses LRCLIB, following its documented public API at https://lrclib.net/docs. Search requires a user-selected match. Plain lyrics are explicitly unsynced; instrumental results have their own state. No artificial line or word timings are generated. Enhanced LRC word timestamps can highlight words as their timestamps pass.

Import LRC accepts UTF-8 files up to 1 MB, validates timestamps and stores lyrics privately by media URI. Online matches are cached for offline use. Requests are serialized with spacing, bounded reads and timeouts; the client identifies itself with an app User-Agent and backs off on service limits. Imported files need no ongoing storage permission.

Validation: parser tests cover fractional and multiple timestamps, enhanced words, offsets, invalid input, duplicate timestamps and binary time lookup. A live LRCLIB lookup returned 47 synced lines for an official documentation example. No fetched lyric text or test media is included in the repository. Full Android device visual/playback verification remains necessary.
