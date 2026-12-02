# Android 5 (API 21) Web Wrappers

Two standalone Android Studio projects:

| Project | Package | APK |
|---|---|---|
| `WhatsAppWeb` | `com.apptools.whatsappweb` | `apks/WhatsAppWeb-v1.1.apk` |
| `YouTubeWeb` | `com.apptools.youtubeweb` | `apks/YouTubeWeb-v1.2.apk` |

Both are **minSdk 21 (Android 5.0 Lollipop)**, compileSdk 36, targetSdk 34, Java 17, no third-party dependencies.

## Install

With a device connected and USB debugging on:

```
adb install -r apks\WhatsAppWeb-v1.1.apk
adb install -r apks\YouTubeWeb-v1.2.apk
```

Or just copy the APKs to the phone and tap them (enable "Install unknown apps" for your file manager).

To rebuild from source:

```
cd WhatsAppWeb
gradlew assembleDebug
```

`JAVA_HOME` must point to a JDK 17 (e.g. `C:\Program Files\Java\jdk-17`). The Gradle 9.6 wrapper is included. Copy `local.properties.example` to `local.properties` and set `sdk.dir` to your Android SDK path (it is gitignored because it is machine-specific).

## Native feel (both apps)

- Full-screen WebView — no browser address bar or browser chrome.
- Branded splash screen + thin top progress bar instead of a white flash.
- **Blue tap highlight removed**: injected CSS sets `-webkit-tap-highlight-color: transparent`, so the site's own ripple/active animations show through. A smooth opacity fade is applied on `:active` as a fallback.
- Hardware-accelerated WebView, double-tap-to-exit, back button navigates the WebView history first.
- Floating ⋮ button (and hardware Menu key) opens settings.

## WhatsApp Web

- Desktop user agent by default so the full WhatsApp Web UI loads (toggleable in the ⋮ menu).
- Camera + microphone permission grants for web calls, geolocation, attachments (file / camera), cookies/session persistence.
- Ad/tracker request blocking via `shouldInterceptRequest` (toggleable).

## YouTube Web

- **Background playback**: on Home/screen-off the app starts a foreground service with a `PARTIAL_WAKE_LOCK`, audio focus, and an ongoing notification with **Play / Pause** and **Close** controls.
- A `document.visibilityState`/`hidden` override prevents YouTube from pausing itself when the page is hidden.
- On returning to the app, the service stops and control returns to the in-app player.
- **Ad blocker**: two layers —
  1. Network-level blocking of known ad/tracking hosts (`doubleclick.net`, `googleadservices.com`, `googlesyndication.com`, …). `googlevideo.com` is deliberately **not** blocked so real video keeps working.
  2. In-page JS/CSS that hides ad slots/overlays and clicks "Skip ad" when present.
  Both are toggleable in the ⋮ menu.

## YouTube v1.1 fixes

- **Sign-in**: enabled multiple windows and implemented `onCreateWindow`, so Google's OAuth popup (accounts.google.com) opens in a dialog and completes. Third-party cookies are enabled for the popup too.
- **Fullscreen**: implemented `onShowCustomView` / `onHideCustomView` with a real fullscreen container, immersive flags, and landscape rotation. Back exits fullscreen first.
- **Buffering**: removed the aggressive ad-skip JS that force-seeked the player every 400 ms and hid its ad overlay (this caused a seek/rebuffer loop). Ad blocking is now safe: host-level blocking plus in-feed ad CSS and clicking "Skip ad" only when it actually appears. Also switched to a device-width viewport instead of a scaled desktop layout.

## v1.2 / v1.1 fixes

- **Ad blocker (YouTube v1.2)**: replaced the one-time CSS+interval approach with a `MutationObserver` that removes in-feed ad elements as they appear, a broader ad selector list, and a Skip-button clicker. Added an **Aggressive ad skip** toggle (default on): it seeks past an ad **once**, not repeatedly — the old repeated seek was what caused buffering. Turn it off if the player ever stalls.
- **Flicker fix (both apps)**: removed `setLayerType(LAYER_TYPE_HARDWARE)` from the WebViews. Forcing video into a GPU layer caused blue/green flashes at higher resolutions on older WebViews. The tap-highlight CSS is now scoped to actual clickable elements and `video` instead of every element on the page.

## Notes / limitations

- Both sites run inside the system WebView. On a real Android 5 device the WebView component must be reasonably up to date; very old WebView versions may not render modern WhatsApp Web or YouTube correctly.
- Background playback depends on the device not force-stopping the foreground service (Chinese OEM battery managers may need the app whitelisted). It also requests notification permission on Android 13+.
- Ad blocking is best-effort: sites can change their ad delivery, so some ads may still appear. Toggle it off if the player behaves oddly.
- QR-code scan is still required to link WhatsApp Web on first use.
