# Reshare

Android app: share an Instagram post or reel to **Reshare**. It downloads the video (or the
photos of a carousel) on the phone and opens your messaging app with the files attached. You
pick the chat and tap Send. No server and no account required for public posts.

```
Instagram ── Share ▸ Reshare ──▶ "Downloading…" card ──▶ WhatsApp/Signal/… with the video attached
```

## Install

```
./gradlew assembleRelease
adb install app/build/outputs/apk/release/app-release.apk   # or copy the APK to the phone
```
(Release is signed with the debug key; it's a personal sideloaded app.)

## Settings (open the app)

- **Send to**: "Ask every time" shows the share sheet; picking an app (e.g. WhatsApp, Signal)
  skips it. For WhatsApp you can also enter a number (country code first, e.g. `33612345678`)
  to open that chat directly, which leaves only the Send tap. This uses WhatsApp's unofficial `jid` extra.
- **Also add to the message**: nothing, the Instagram link, or author + caption + link.
- **Instagram account**: optional. Logging in (Instagram's own login page in a WebView) makes
  private accounts you follow work, and avoids the logged-out rate limit.
- **Try a link**: paste a link to test without leaving the app.

## How it works

- `InstagramFetcher` loads `instagram.com/robots.txt` in an invisible WebView and runs
  `assets/fetch.js` there. Its `fetch()` calls are same-origin, carry the WebView's cookies,
  and have a real Chromium TLS fingerprint, which Instagram checks for. The script follows
  yt-dlp's Instagram extractor:
  1. logged in: `/api/v1/media/<id>/info/`
  2. logged out: the `PolarisLoggedOutDesktopWWWPostRootContentQuery` GraphQL query (LSD token from `/`)
  3. fallback: the post page's embedded `xig_polaris_media` JSON
- The media id is the shortcode decoded from base 64 (`Links.mediaId`).
- `Downloader` keeps the highest-resolution version of each file in `cache/shared/` (removed after a day),
  and `FileProvider` hands it to the messaging app.

## When Instagram changes things

Logged-out access is the fragile part (`doc_id` and headers in `fetch.js`). Compare with the
current yt-dlp `yt_dlp/extractor/instagram.py` (`InstagramIE._real_extract`) and update
`fetch.js`. Logging in uses the more stable v1 API.

Not supported: stories and highlights.

## Tests

`./gradlew testDebugUnitTest`: link parsing, shortcode → id, media JSON parsing.
