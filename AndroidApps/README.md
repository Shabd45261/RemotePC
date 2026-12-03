# Android 5 (API 21) Web Wrappers

Three standalone Android Studio projects:

| Project | Package | APK |
|---|---|---|
| `WhatsAppWeb` | `com.apptools.whatsappweb` | `apks/WhatsAppWeb-v1.7.apk` |
| `YouTubeWeb` | `com.apptools.youtubeweb` | `apks/YouTubeWeb-v1.9.apk` |
| `InstagramWeb` | `com.apptools.instagramweb` | `apks/InstagramWeb-v1.3.apk` |

All are **minSdk 21 (Android 5.0 Lollipop)**, compileSdk 36, targetSdk 34, Java 17, no third-party dependencies.

## Install

With a device connected and USB debugging on:

```
adb install -r apks\WhatsAppWeb-v1.7.apk
adb install -r apks\YouTubeWeb-v1.9.apk
adb install -r apks\InstagramWeb-v1.3.apk
```

Or copy the APKs to the phone and tap them (enable "Install unknown apps" for your file manager).

To rebuild from source:

```
cd YouTubeWeb
gradlew assembleDebug
```

`JAVA_HOME` must point to JDK 17 (e.g. `C:\Program Files\Java\jdk-17`). Gradle 9.6 wrapper included. Copy `local.properties.example` to `local.properties` and set `sdk.dir` to your Android SDK path (gitignored because machine-specific).

`check_js.js` syntax-checks every injected JavaScript string: `node check_js.js`.

## Shared native feel (all three apps)

- Full-screen WebView, no browser chrome; branded splash + thin progress bar.
- Blue tap highlight removed (scoped CSS), smooth `:active` fade.
- Back navigates WebView history; double-tap to exit.
- Floating ⋮ settings button **at bottom-right, draggable** — move it anywhere so it never covers the site's top search icon.
- Dark mode (toggle in ⋮ menu), ad blocker (toggle), clear cache/cookies, reload.

## WhatsApp Web

- Desktop user agent by default (toggleable) so the full web UI loads.
- **Android-friendly layout**: `useWideViewPort` / `loadWithOverviewMode` are off, so WhatsApp's real narrow-screen breakpoints (≤1024/750/500 px) kick in.
- "Download for Windows/macOS" promo hidden by text/aria-label matching.
- Camera/mic grants for calls, geolocation, attachments (file + camera).

## YouTube Web

- **Background playback**: foreground service + `PARTIAL_WAKE_LOCK` + audio focus + notification Play/Pause/Close. Home/screen-off keeps audio going; returning to the app hands control back.
- `visibilityState`/`hidden` override stops YouTube pausing itself when hidden.
- **Fullscreen video** via `onShowCustomView`/`onHideCustomView` with immersive flags and landscape rotation.
- **Google sign-in** works via a real popup WebView (`onCreateWindow` + multiple windows + third-party cookies).
- **Ad blocker**: host blocking + `window.fetch` wrapper that strips `playerAds`/`adPlacements`/`adBreak` from `youtubei/v1/player` + in-feed ad removal + Skip clicker + optional one-time seek.
- **"Open in app" buttons hidden** by text matching.
- **Quality cap 720p (toggleable)** via YouTube's player API, covering normal videos and Shorts, to prevent blue glitches at high resolution.
- **Dark theme via CSS custom properties** (not force-dark), so channel names and bars keep correct colours.

## Instagram Web

- Desktop user agent by default (toggleable); login popups supported (Facebook/Instagram OAuth).
- **Ad blocker**: host blocking + removal of "Sponsored" feed posts via a `MutationObserver` and text matching.
- **Dark theme** (force-dark on Android 10+ plus CSS fallback), "Open in app" hiding, fullscreen media, file/camera chooser for posts and stories, background playback, draggable settings button.

## Version fixes

- **YouTube v1.9**: ported NewPipe's stream-selection strategy into the WebView. YouTube's player is now intercepted and its `streamingData` filtered to **H.264 (`avc1`) video + MP4/Opus audio only**, dropping VP9/AV1 (which the WebView MSE/MediaCodec path often fails to decode, causing buffering, glitching and reloads). Resolution is capped at 1080p, mirroring NewPipe's default (which drops 1440p/2160p). Applied to both live `youtubei/v1/player` fetches and the inline `ytInitialPlayerResponse`. The 720p quality toggle still works on top.
- **YouTube v1.8 / Instagram v1.3 / WhatsApp v1.7**: fixed Shorts escaping their container (fullscreen toggle no longer forces landscape orientation) and fixed normal videos not loading (video-stream host googlevideo.com was mistakenly blocked — removed). Ad blocking tightened to ad/tracking hosts only. Fullscreen toggle remains as a system-bar hider.
- **YouTube v1.7 / Instagram v1.2 / WhatsApp v1.6**: added a Fullscreen toggle in the ⋮ menu (immersive mode), stronger ad blocking (more ad/tracking hosts), and fixed the YouTube playback glitch where repeated quality capping every 2.5 s caused Shorts/high-resolution videos to rebuffer and reload.
- **YouTube v1.5**: dark theme no longer uses `FORCE_DARK_ON` (it double-inverted YouTube's own theme, hiding channel names and leaving bars white). Now applies YouTube's dark CSS custom properties. ⋮ button moved to bottom-right and made draggable so the top search icon works.
- **WhatsApp v1.4**: same draggable ⋮ fix.
- **YouTube v1.4 / v1.3**: `Open in app` hiding, stronger ad stripping via fetch interception, 720p cap for videos and Shorts, dark mode added.
- **v1.2 / v1.1**: MutationObserver ad removal, one-time ad seek, removal of forced hardware WebView layer (blue flicker), sign-in popup, fullscreen, responsive WhatsApp layout.

## Notes / limitations

- Sites run in the system WebView; on a real Android 5 device the WebView component must be reasonably up to date.
- Background playback depends on the OEM not force-stopping the foreground service (whitelist the app on aggressive battery managers). Notification permission requested on Android 13+.
- Ad blocking is best-effort: ad formats change, so some ads may slip through. Toggles are in the ⋮ menu.
- The 720p cap limits actual playback even if YouTube's quality menu shows a higher manual selection; there is no way to fake that menu label.
- QR scan is required to link WhatsApp Web on first use.
