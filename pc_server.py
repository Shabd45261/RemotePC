#!/usr/bin/env python3
"""
RemotePC - control this Windows PC from an Android browser or the companion app.

Runs on Python stdlib + the packages already installed here (flask, mss,
pyautogui, pyperclip, Pillow). No npm / node needed on the PC side.

Start:  python pc_server.py
Then on Android use the auto-discovering app, or open:
        http://<this-pc-LAN-IP>:8899/?t=<token printed at startup>
"""
import ctypes
import io
import json
import os
import platform
import secrets
import socket
import threading
import time

import mss
import pyautogui
import pyperclip
from flask import Flask, Response, jsonify, request, send_from_directory
from PIL import Image

BASE = os.path.dirname(os.path.abspath(__file__))
WEB_DIR = os.path.join(BASE, "web")
PORT = int(os.environ.get("REMOTEPC_PORT", "8899"))
DISCOVERY_PORT = 47777
TOKEN_DIR = os.path.join(os.getenv("APPDATA", os.path.expanduser("~")), "RemotePC")
TOKEN_FILE = os.path.join(TOKEN_DIR, "token.txt")

pyautogui.FAILSAFE = False
pyautogui.PAUSE = 0.0


# ---------------------------------------------------------------- token / net
def load_token():
    try:
        os.makedirs(TOKEN_DIR, exist_ok=True)
        if os.path.exists(TOKEN_FILE):
            with open(TOKEN_FILE, "r", encoding="utf-8") as fh:
                token = fh.read().strip()
                if token:
                    return token
        token = secrets.token_urlsafe(18)
        with open(TOKEN_FILE, "w", encoding="utf-8") as fh:
            fh.write(token)
        return token
    except Exception:
        return "remotepc"


TOKEN = load_token()


def lan_ip():
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return "127.0.0.1"


# ---------------------------------------------------------------- screen grab
class Frame:
    def __init__(self):
        self.data = None
        self.w = 0
        self.h = 0


frame = Frame()
frame_lock = threading.Lock()


def capture_loop():
    global frame
    with mss.mss() as sct:
        monitor = sct.monitors[1]
        while True:
            try:
                raw = sct.grab(monitor)
                img = Image.frombytes("RGB", raw.size, raw.bgra, "raw", "BGRX")
                with frame_lock:
                    frame.w, frame.h = img.size
                max_w = 1280
                if img.width > max_w:
                    nh = int(img.height * max_w / img.width)
                    img = img.resize((max_w, nh), Image.LANCZOS)
                buf = io.BytesIO()
                img.save(buf, "JPEG", quality=72)
                with frame_lock:
                    frame.data = buf.getvalue()
            except Exception as exc:
                print("[capture] error:", exc, flush=True)
            time.sleep(1.0 / 15.0)


def mjpeg_generator():
    while True:
        with frame_lock:
            data = frame.data
        if data:
            yield (
                b"--frame\r\n"
                b"Content-Type: image/jpeg\r\n"
                b"Content-Length: " + str(len(data)).encode() + b"\r\n\r\n"
                + data + b"\r\n"
            )
        time.sleep(1.0 / 15.0)


# ---------------------------------------------------------------- focus probe
class RECT(ctypes.Structure):
    _fields_ = [
        ("left", ctypes.c_long), ("top", ctypes.c_long),
        ("right", ctypes.c_long), ("bottom", ctypes.c_long),
    ]


class GUITHREADINFO(ctypes.Structure):
    _fields_ = [
        ("cbSize", ctypes.c_uint), ("flags", ctypes.c_uint),
        ("hwndActive", ctypes.c_void_p), ("hwndFocus", ctypes.c_void_p),
        ("hwndCapture", ctypes.c_void_p), ("hwndMenuOwner", ctypes.c_void_p),
        ("hwndMoveSize", ctypes.c_void_p), ("hwndCaret", ctypes.c_void_p),
        ("rcCaret", RECT),
    ]


TEXT_CLASSES = (
    "edit", "richedit", "combobox", "textbox", "textfield",
    "chrome_renderwidgethosthwnd", "chrome_omniboxview",
    "windows.ui.core.corewindow", "webview", "atlas",
)


def focus_is_text():
    """True when the focused Windows control looks like a text entry field."""
    try:
        user32 = ctypes.windll.user32
        hwnd = user32.GetForegroundWindow()
        tid = user32.GetWindowThreadProcessId(hwnd, None)
        info = GUITHREADINFO()
        info.cbSize = ctypes.sizeof(info)
        if not user32.GetGUIThreadInfo(tid, ctypes.byref(info)):
            return False
        if not info.hwndFocus:
            return False
        buf = ctypes.create_unicode_buffer(256)
        user32.GetClassNameW(info.hwndFocus, buf, 256)
        cls = buf.value.lower()
        return any(key in cls for key in TEXT_CLASSES)
    except Exception:
        return False


# ---------------------------------------------------------------- input actions
KEYMAP = {
    "ctrl": "ctrl", "control": "ctrl", "shift": "shift", "alt": "alt",
    "win": "winleft", "meta": "winleft", "super": "winleft",
    "tab": "tab", "esc": "esc", "escape": "esc", "enter": "enter",
    "return": "enter", "space": "space", "up": "up", "down": "down",
    "left": "left", "right": "right", "backspace": "backspace",
    "delete": "del", "del": "del", "home": "home", "end": "end",
    "pgup": "pageup", "pageup": "pageup", "pgdn": "pagedown",
    "pagedown": "pagedown", "caps": "capslock", "capslock": "capslock",
    "insert": "insert", "printscreen": "printscreen", "prtsc": "printscreen",
    "pause": "pause", "numlock": "numlock", "scrolllock": "scrolllock",
}
for _i in range(1, 13):
    KEYMAP["f%d" % _i] = "f%d" % _i


def px(nx, ny):
    with frame_lock:
        w, h = frame.w or 1920, frame.h or 1080
    return max(0, min(w - 1, int(float(nx) * w))), max(0, min(h - 1, int(float(ny) * h)))


def type_text(text):
    if not text:
        return
    try:
        if text.isascii() and len(text) <= 3:
            pyautogui.write(text, interval=0.01)
            return
        old = None
        try:
            old = pyperclip.paste()
        except Exception:
            pass
        pyperclip.copy(text)
        pyautogui.hotkey("ctrl", "v")
        if old is not None:
            threading.Timer(0.6, lambda: pyperclip.copy(old)).start()
    except Exception as exc:
        print("[text] error:", exc, flush=True)


def run_command(c):
    typ = c.get("type")
    x, y = px(c.get("x", 0.5), c.get("y", 0.5))
    if typ == "move":
        pyautogui.moveTo(x, y)
    elif typ == "click":
        btn = c.get("button", "left")
        if "x" in c and "y" in c:
            pyautogui.click(x, y, button=btn, clicks=int(c.get("count", 1)), interval=0.08)
        else:
            pyautogui.click(button=btn, clicks=int(c.get("count", 1)), interval=0.08)
    elif typ == "down":
        if "x" in c and "y" in c:
            pyautogui.mouseDown(x, y, button=c.get("button", "left"))
        else:
            pyautogui.mouseDown(button=c.get("button", "left"))
    elif typ == "up":
        if "x" in c and "y" in c:
            pyautogui.mouseUp(x, y, button=c.get("button", "left"))
        else:
            pyautogui.mouseUp(button=c.get("button", "left"))
    elif typ == "moverel":
        pyautogui.moveRel(int(c.get("dx", 0)), int(c.get("dy", 0)))
    elif typ == "scroll":
        clicks = int(c.get("clicks", 0))
        if c.get("horizontal"):
            pyautogui.keyDown("shift")
            try:
                pyautogui.scroll(clicks, x, y)
            finally:
                pyautogui.keyUp("shift")
        else:
            pyautogui.scroll(clicks, x, y)
    elif typ == "key":
        keys = [KEYMAP.get(str(k).lower(), str(k).lower()) for k in c.get("keys", [])]
        if keys:
            if len(keys) == 1:
                pyautogui.press(keys[0])
            else:
                pyautogui.hotkey(*keys)
    elif typ == "keydown":
        k = KEYMAP.get(str(c.get("key", "")).lower(), c.get("key", ""))
        pyautogui.keyDown(k)
    elif typ == "keyup":
        k = KEYMAP.get(str(c.get("key", "")).lower(), c.get("key", ""))
        pyautogui.keyUp(k)
    elif typ == "text":
        type_text(c.get("text", ""))
    elif typ == "gesture":
        name = c.get("name")
        gestures = {
            "three_up": ("winleft", "d"),
            "three_down": ("winleft", "tab"),
            "three_left": ("alt", "shift", "tab"),
            "three_right": ("alt", "tab"),
            "three_tap": ("winleft", "s"),
            "four_left": ("ctrl", "winleft", "left"),
            "four_right": ("ctrl", "winleft", "right"),
            "four_tap": ("winleft", "d"),
        }
        if name in gestures:
            pyautogui.hotkey(*gestures[name])
    else:
        return False
    return True


# ---------------------------------------------------------------- discovery
def all_local_ips():
    ips = []
    try:
        for info in socket.getaddrinfo(socket.gethostname(), None, socket.AF_INET):
            ip = info[4][0]
            if ip.startswith("127."):
                continue
            if ip not in ips:
                ips.append(ip)
    except Exception:
        pass
    primary = lan_ip()
    if primary not in ips:
        ips.insert(0, primary)
    return ips


def best_ip_for(client_ip):
    """Pick the local interface that can actually reach the discovering phone."""
    try:
        probe = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        probe.connect((client_ip, 9))
        ip = probe.getsockname()[0]
        probe.close()
        if ip and not ip.startswith("127."):
            return ip
    except Exception:
        pass
    return lan_ip()


def discovery_loop():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
    s.bind(("0.0.0.0", DISCOVERY_PORT))
    while True:
        try:
            data, addr = s.recvfrom(1024)
            if b"REMOTEPC" not in data:
                continue
            best = best_ip_for(addr[0])
            urls = ["http://%s:%d" % (best, PORT)]
            for ip in all_local_ips():
                url = "http://%s:%d" % (ip, PORT)
                if url not in urls:
                    urls.append(url)
            reply = {
                "name": platform.node(), "url": urls[0], "urls": urls,
                "token": TOKEN, "w": frame.w, "h": frame.h,
            }
            s.sendto(json.dumps(reply).encode(), addr)
            print("[discover] replied to", addr, "with", urls, flush=True)
        except Exception as exc:
            print("[discover] error:", exc, flush=True)


# ---------------------------------------------------------------- flask app
app = Flask(__name__, static_folder=None)


@app.after_request
def cors(resp):
    resp.headers["Access-Control-Allow-Origin"] = "*"
    resp.headers["Access-Control-Allow-Headers"] = "Content-Type, X-Token"
    resp.headers["Access-Control-Allow-Methods"] = "GET, POST, OPTIONS"
    if request.path in ("/", "/app.js", "/style.css"):
        resp.headers["Cache-Control"] = "no-store, no-cache, must-revalidate, max-age=0"
    return resp


def authed():
    token = request.args.get("t") or request.headers.get("X-Token", "")
    return secrets.compare_digest(str(token), str(TOKEN))


@app.route("/")
def index():
    return send_from_directory(WEB_DIR, "index.html")


@app.route("/app.js")
def app_js():
    return send_from_directory(WEB_DIR, "app.js")


@app.route("/style.css")
def style_css():
    return send_from_directory(WEB_DIR, "style.css")


@app.route("/screen.mjpg")
def screen():
    if not authed():
        return "unauthorized", 401
    return Response(mjpeg_generator(), mimetype="multipart/x-mixed-replace; boundary=frame")


@app.route("/screen.jpg")
def screen_jpg():
    """Single JPEG frame - works on every WebView, unlike MJPEG streams."""
    if not authed():
        return "unauthorized", 401
    with frame_lock:
        data = frame.data or b""
    resp = Response(data, mimetype="image/jpeg")
    resp.headers["Cache-Control"] = "no-store, no-cache, must-revalidate, max-age=0"
    return resp


@app.route("/info")
def info():
    if not authed():
        return "unauthorized", 401
    with frame_lock:
        w, h = frame.w, frame.h
    return jsonify({"w": w, "h": h, "token": TOKEN, "name": platform.node()})


@app.route("/cmd", methods=["POST", "OPTIONS"])
def cmd():
    if request.method == "OPTIONS":
        return "", 204
    if not authed():
        return "unauthorized", 401
    try:
        data = request.get_json(force=True)
        ok = run_command(data)
        return jsonify({"ok": ok, "keyboard": focus_is_text()})
    except Exception as exc:
        return jsonify({"ok": False, "error": str(exc)}), 400


if __name__ == "__main__":
    print("=" * 62, flush=True)
    print(" RemotePC server", flush=True)
    print(" PC browser : http://localhost:%d/?t=%s" % (PORT, TOKEN), flush=True)
    print(" Android    : http://%s:%d/?t=%s" % (lan_ip(), PORT, TOKEN), flush=True)
    print(" Token      : %s" % TOKEN, flush=True)
    print(" Discovery  : UDP broadcast port %d" % DISCOVERY_PORT, flush=True)
    print("=" * 62, flush=True)
    threading.Thread(target=capture_loop, daemon=True).start()
    threading.Thread(target=discovery_loop, daemon=True).start()
    app.run(host="0.0.0.0", port=PORT, threaded=True, debug=False)
