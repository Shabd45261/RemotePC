# RemotePC — control this Windows PC from Android

Three pieces:

1. `pc_server.py` — runs on the PC, streams the screen and injects mouse/keyboard input.
2. `web/` — the touch UI served by the PC (works in any Android browser too).
3. `android/` — a native Android app (WebView wrapper) that auto-discovers the PC on the LAN, adds a movable circular keyboard button, and invokes the default Android keyboard.

Built APK: **`D:\Youtube_Real\RemotePC\RemotePC.apk`** (debug-signed, ~0.84 MB).

---

## Quick start

### On the PC
1. Double-click `start_server.bat`.
2. Note the printed token and URL, e.g.
   `http://192.168.0.188:8899/?t=xxxxxxxx`.
3. If you turn the Windows firewall's Private profile on, run `allow_firewall.bat` as administrator.

### On Android
1. Copy `RemotePC.apk` to the phone and install it (enable *Install unknown apps* for your file manager/browser).
2. Connect to the **same Wi-Fi** as the PC.
3. Open the app. It broadcasts a UDP discovery packet, finds the PC, checks which advertised IP is actually reachable, and loads the control page automatically.
4. If discovery fails (some routers block broadcast or have AP isolation), type the URL manually, e.g. `192.168.0.188:8899`, and the token.

You can also skip the app and open the URL in Chrome, then **Add to Home screen** for a PWA-like launcher. The movable keyboard button is built into the web page too; the native app replaces it with its own button that calls the system IME directly.

---

## Controls / gestures

| Gesture | Action on PC |
|---|---|
| 1-finger tap | Left click at that point |
| 1-finger drag | Mouse move, then drag (button held) |
| 2-finger tap | Right click |
| 2-finger swipe | Scroll (vertical or horizontal) |
| 2-finger pinch | Ctrl + scroll (zoom) |
| 2-finger horizontal swipe in **9:16 mode** | Pan the portrait crop left/right |
| 3-finger swipe up | Show desktop (Win+D) |
| 3-finger swipe down | Task view (Win+Tab) |
| 3-finger swipe left / right | Previous / next app (Alt+Shift+Tab / Alt+Tab) |
| 3-finger tap | Open Windows search (Win+S) |
| 4-finger swipe left / right | Switch virtual desktop (Ctrl+Win+Left/Right) |
| 4-finger tap | Show desktop |

**Display modes:** the `16:9` / `9:16` button at the top-left toggles between full landscape view and a portrait crop. In 9:16 mode, `◀` / `▶` buttons move the crop across the unseen portion of the screen.

**Keyboard:** when a click lands on a control that looks like a text field (Edit, RichEdit, ComboBox, browser omnibox/content, etc.), the PC replies `keyboard: true` and the app opens the default Android keyboard automatically. You can also tap the movable circular `⌨` button anywhere on the screen to open it manually. Typed text is sent to the PC (ASCII typed directly, longer/Unicode text pasted via clipboard).

---

## v1.2 in-app keyboard & mouse (no system keyboard needed)

The floating `⌨` button opens a **custom keyboard drawn inside the app** (dark keys, like the mockup). It has three layouts:

- **Letters** — QWERTY with number/symbol row; SHIFT capitalises letters or gives the shifted symbol.
- **Symbols** (`123?` / `ABC` / `F-ROW`) — punctuation, brackets, operators, digits.
- **Function row** — `F1`–`F12`, `Ctrl`, `Shift`, `Alt`, `Win`, `Esc`, `Tab`, `Enter`, `Backspace`, `Delete`, `Home`, `End`, `PgUp`, `PgDn`, arrows.

**Combo/chord workflow:** tap (or hold) any keys to select them — they highlight blue. The bar at the top shows the current combo. Then press **SEND** and the app performs, in order: `keydown` for every modifier → press the other key(s) → `keyup` in reverse. Examples: `CTRL + S`, `CTRL + SHIFT + S`, `ALT + F4`, `WIN + R`, or three/four simultaneous keys. With a modifier selected, the layout button jumps straight back to the alphabet layout so you can pick the letter. Pressing SEND with no keys selected sends **Enter**.

**Mouse mode:** the `MOUSE` button in the top bar opens a two-panel mouse pad (left half = left click, right half = right click, bottom strip = scroll). While it is on, the PC screen works like a touchpad:
- glide a finger → relative mouse movement (`moverel`)
- single tap → left click
- double tap → double click
- after a double tap, place the finger and drag → hold + drag, then release

Switch back with the `TOUCH` button. The old 1/2/3/4-finger gestures still work in touch mode.

## Security notes

* Anyone on the same LAN who can discover the PC can control it — the discovery reply includes the token. Use this only on a trusted network.
* To change the token, delete `%APPDATA%\RemotePC\token.txt` and restart the server.
* To stop the server, close its window or press Ctrl+C in the terminal.
* Real-time Windows Defender remains on; no AV exclusions were added.

## Files

| File | Purpose |
|---|---|
| `pc_server.py` | Flask server, screen capture, input injection, UDP discovery |
| `start_server.bat` | One-click launcher |
| `allow_firewall.bat` | Opens TCP 8899 / UDP 47777 (run as admin) |
| `web/index.html`, `web/app.js`, `web/style.css` | Touch UI and gesture engine |
| `android/` | Gradle project (Java, no AndroidX) |
| `android/app/build.gradle.kts` | AGP 9.5.3, Gradle 9.6.0, compileSdk 35 |
| `RemotePC.apk` | Ready-to-install debug APK |

## Rebuild the APK

```powershell
$env:JAVA_HOME='C:\Program Files\Java\jdk-17'
$env:ANDROID_HOME='D:\Android\SDK'
cd D:\Youtube_Real\RemotePC\android
.\gradlew.bat assembleDebug --no-daemon
```
Output: `android\app\build\outputs\apk\debug\app-debug.apk`

## Troubleshooting

* **App says "No PC found"** — make sure both devices are on the same Wi-Fi, the server is running, and UDP 47777/TCP 8899 are allowed. Enter the address manually.
* **Black screen** — check the token in the URL; `/screen.mjpg` requires it.
* **Clicks land in the wrong place** — reload the page; it reads the true screen resolution from `/info`.
* **Keyboard does not appear** — tap the floating `⌨` button; some launchers/custom keyboards need the WebView to be focused first (the app requests focus automatically).
