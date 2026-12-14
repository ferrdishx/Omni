# Download source checks — 2026-12-13

These checks run the exact bundled yt-dlp 2026.12.06 ZIP application with desktop Python and FFmpeg. They verify extraction and actual short downloads, not the Android UI or the phone's network. No account credentials or cookies were used. Test media remain temporary and are not shipped in the APK.

| Source | Public sample | Result | Downloaded sample |
| --- | --- | --- | --- |
| Instagram | https://www.instagram.com/reel/Chunk8-jurw/ | Metadata and media passed | 2.07 s, 906,509 bytes |
| X | https://x.com/SpaceX/status/2077785645645209727 | Media passed | 2.07 s, 2,682,835 bytes |
| HLS | https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8 | Metadata and media passed | 2.04 s, 70,312 bytes |
| DASH | https://storage.googleapis.com/shaka-demo-assets/angel-one/dash.mpd | Metadata and separate video/audio merge passed | 2.30 s, 77,547 bytes |
| Direct MP4 | https://download.samplelib.com/mp4/sample-5s.mp4 | Media passed | 2.07 s, 1,191,807 bytes |

The DASH manifest has separate video and audio tracks, so the test uses the app-compatible `bestvideo[height<=360]+bestaudio/best[height<=360]/best` selector. A combined-only `best` selector did not work for that manifest.

Other probes exposed source-specific restrictions: an older Star Wars Twitter Amplify endpoint returned HTTP 500, Vimeo video 1084537 required login, one Google sample returned HTTP 403, and a removed Blender sample returned HTTP 404. These failures are not evidence that all links on those services fail, and the passing samples do not guarantee that all links work. Private, expired, region-restricted or protected media can remain unavailable.

The app now extracts a URL from shared captions instead of passing the entire caption to the engine. Original signed stream query strings are preserved. Android sharing brings the existing app task to Home and opens download options.

## YouTube playlist check

The public Computerphile playlist `https://www.youtube.com/playlist?list=PLzH6n4zXuckpfMu_4Ff8E7Z1behQks5ba` was listed successfully using `--flat-playlist --playlist-end 3 --dump-single-json`. The sample returned three valid IDs and titles: `NxYEzbbpk-4`, `8GIbOJtUw8w` and `SEeQgNdJ6AQ`.

Attempts to download the first two entries both as short FFmpeg sections and using the normal native downloader returned HTTP 403 from YouTube media endpoints on this host. Thus listing passed, but a complete playlist download was not verified. This is a per-video transfer failure, not a failure to enumerate the playlist. Desktop Node 24 was supplied as the JS runtime for this test; the Android app uses its bundled runtime.

The playlist UI now clears old selection during reload, disables confirmation while loading or after failure, and checks selected indices before enqueueing. The parser tolerates null entries. Actual Android playlist downloads still require device/network verification.
