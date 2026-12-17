# Lyrics

The audio player's Lyrics button opens a dedicated screen with timed line focus, animated opacity and surrounding text blur. Android 12+ supports blur; older Android versions and reduced-motion/performance settings use readable opacity changes. Manual scrolling suspends following; Follow resumes it. Tapping a timed line seeks to it. Earlier/Later adjusts a persistent per-track offset in 250 ms steps, up to 10 seconds. Tap the offset to reset it.

An exact artist/title/album/duration lookup uses LRCLIB, following its documented public API at https://lrclib.net/docs. Search requires a user-selected match. Plain lyrics are explicitly unsynced; instrumental results have their own state. No artificial line or word timings are generated. Enhanced LRC word timestamps can highlight words as their timestamps pass.

Import LRC accepts UTF-8 files up to 1 MB, validates timestamps and stores lyrics privately by media URI. Online matches are cached for offline use. Requests are serialized with spacing, bounded reads and timeouts; the client identifies itself with an app User-Agent and backs off on service limits. Imported files need no ongoing storage permission.

Validation: parser tests cover fractional and multiple timestamps, enhanced words, offsets, invalid input, duplicate timestamps and binary time lookup. A live LRCLIB lookup returned 47 synced lines for an official documentation example. No fetched lyric text or test media is included in the repository. Full Android device visual/playback verification remains necessary.

## 1.6 player integration

Lyrics are embedded in the player artwork area, including outside the optional music appearance mode. There is no lyrics Dialog or separate full-screen Surface. In the music appearance mode, the Lyrics button crossfades between artwork and lyrics while the seek, transport, volume and bottom controls remain on the same player surface. A compact artwork/title header replaces the large cover when lyrics are visible.

The active line transitions to full opacity and scale; surrounding lines blur and dim. Following scrolls toward a fixed upper focal area over 720 ms, with a fallback for large seeks. Enhanced LRC words use a clipped text overlay interpolated between their supplied timestamps. Line-only LRC keeps line-level focus; it does not invent word synchronization. Manual drag still suspends following. Search/import/offset controls live under the lyrics options button.

The Home toggle persists a reversible Apple Music-inspired appearance: red accents, neutral surfaces, Inter typography, local collection shelves, a category-based library landing page, upstream Backdrop glass navigation/miniplayer and a dedicated audio player. Downloads and folder management retain their existing behavior. This is an Omni appearance mode, not a connection to an Apple Music account or catalog. Audio output opens actual Android Bluetooth/sound settings; no AirPlay or Dolby capability is claimed.
