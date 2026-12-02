/* RemotePC web client - pointer/touch gestures -> PC commands */
(function () {
  "use strict";

  function queryParam(name) {
    var q = (location.search || "").replace(/^\?/, "");
    var pairs = q.split("&");
    for (var i = 0; i < pairs.length; i++) {
      var kv = pairs[i].split("=");
      if (decodeURIComponent(kv[0]) === name) return decodeURIComponent(kv[1] || "");
    }
    return "";
  }
  function hypot(x, y) {
    return Math.hypot ? Math.hypot(x, y) : Math.sqrt(x * x + y * y);
  }

  var TOKEN = queryParam("t");
  var stage = document.getElementById("stage");
  var img = document.getElementById("screen");
  var fab = document.getElementById("fab");
  var modeBtn = document.getElementById("modeBtn");
  var mouseBtn = document.getElementById("mouseBtn");
  var infoBtn = document.getElementById("infoBtn");
  var vkb = document.getElementById("vkb");
  var vkbKeys = document.getElementById("vkbKeys");
  var chordText = document.getElementById("chordText");
  var mousePad = document.getElementById("mousePad");
  var mouseLeft = document.getElementById("mouseLeft");
  var mouseRight = document.getElementById("mouseRight");
  var mouseScroll = document.getElementById("mouseScroll");
  var errBox = document.getElementById("error");
  var panbar = document.getElementById("panbar");
  var panLabel = document.getElementById("panLabel");
  var panLeft = document.getElementById("panLeft");
  var panRight = document.getElementById("panRight");

  var mode = "wide";
  var panX = 50;
  var NAT = { w: 1920, h: 1080 };
  var pts = new Map();
  var maxCount = 0;
  var lastCentroid = null;
  var lastDist = null;
  var lastScroll = 0;
  var lastMove = 0;
  var panUsed = false;
  var swipeStart = null;
  var fabDrag = null;

  var mouseMode = false;
  var mouseDrag = false;
  var doubleArmed = false;
  var lastTapTime = 0;
  var lastTapPos = { x: 0, y: 0 };
  var MOUSE_SENS = 1.6;

  var kbLayout = 0;              // 0 letters, 1 symbols, 2 function row
  var chord = [];                // selected keys waiting for SEND
  var layouts;

  function request(url, method, body) {
    return new Promise(function (resolve, reject) {
      if (window.fetch) {
        fetch(url, {
          method: method || "GET",
          headers: method === "POST" ? { "Content-Type": "application/json" } : {},
          body: body
        }).then(function (r) { return r.json(); }).then(resolve).catch(reject);
        return;
      }
      var x = new XMLHttpRequest();
      x.open(method || "GET", url, true);
      if (method === "POST") x.setRequestHeader("Content-Type", "application/json");
      x.onreadystatechange = function () {
        if (x.readyState !== 4) return;
        if (x.status >= 200 && x.status < 300) {
          try { resolve(JSON.parse(x.responseText)); } catch (e) { resolve({}); }
        } else {
          reject(new Error("HTTP " + x.status));
        }
      };
      x.send(body || null);
    });
  }

  /* Plain JPEG polling works on old Android WebViews; MJPEG multipart often does not. */
  var frameErrors = 0;
  function nextFrame() {
    img.src = "/screen.jpg?t=" + encodeURIComponent(TOKEN) + "&r=" + Date.now();
  }
  img.onload = function () {
    frameErrors = 0;
    errBox.classList.add("hidden");
    setTimeout(nextFrame, 70);
  };
  img.onerror = function () {
    frameErrors++;
    if (frameErrors === 2) {
      errBox.textContent = "Cannot load the PC screen. Check the address and token, and make sure the server is running.";
      errBox.classList.remove("hidden");
    }
    setTimeout(nextFrame, 700);
  };
  nextFrame();

  request("/info?t=" + encodeURIComponent(TOKEN))
    .then(function (d) { if (d && d.w) NAT = { w: d.w, h: d.h }; })
    .catch(function () {});

  function clamp(v) { return Math.max(0, Math.min(1, v)); }

  function send(obj) {
    return request("/cmd?t=" + encodeURIComponent(TOKEN), "POST", JSON.stringify(obj))
      .then(function (j) {
        if (j && j.keyboard) openKeyboard();
        return j;
      }).catch(function () { return {}; });
  }

  function openKeyboard() {
    vkb.classList.remove("hidden");
    mousePad.classList.add("hidden");
    mouseMode = false;
    mouseBtn.textContent = "MOUSE";
  }
  function closeKeyboard() {
    vkb.classList.add("hidden");
  }
  function toggleKeyboard() {
    if (vkb.classList.contains("hidden")) openKeyboard();
    else closeKeyboard();
  }

  /* ------------------------------------------------ in-app keyboard */
  function K(label, value, extra) {
    var d = { label: label, value: value, type: "text" };
    if (extra) for (var p in extra) d[p] = extra[p];
    return d;
  }
  function M(label, value) { return K(label, value, { modType: true }); }
  function F(label) { return K(label, label.toLowerCase(), { type: "key" }); }

  layouts = [
    [ // letters
      [K("1 !", "1", { sh: "!" }), K("2 @", "2", { sh: "@" }), K("3 #", "3", { sh: "#" }),
       K("4 $", "4", { sh: "$" }), K("5 %", "5", { sh: "%" }), K("6 ^", "6", { sh: "^" }),
       K("7 &", "7", { sh: "&" }), K("8 *", "8", { sh: "*" }), K("9 (", "9", { sh: "(" }),
       K("0 )", "0", { sh: ")" })],
      ["q","w","e","r","t","y","u","i","o","p"].map(function (c) { return K(c, c); }),
      ["a","s","d","f","g","h","j","k","l","."].map(function (c) { return K(c, c); }),
      [M("SHIFT", "shift"), K("z","z"),K("x","x"),K("c","c"),K("v","v"),K("b","b"),
       K("n","n"),K("m","m"),K(",",","), K("⌫", "backspace", { type: "key" })],
      [K("123?", "", { act: "layout" }), K("◀", "left", { type: "key" }),
       K("▶", "right", { type: "key" }),
       K("SPACE", " ", { wide: true }), K("-", "-"), K("_", "_"),
       K("SEND", "", { act: "send", cls: "send" })]
    ],
    [ // symbols
      ["!","@","#","$","%","^","&","*","(",")"].map(function (c) { return K(c, c); }),
      ["_","+","=","{","}","[","]","\\","|","~"].map(function (c) { return K(c, c); }),
      [":",";","\"","'","<",">","?","/",",","."].map(function (c) { return K(c, c); }),
      [M("SHIFT", "shift"),K("1","1"),K("2","2"),K("3","3"),K("4","4"),K("5","5"),
       K("6","6"),K("7","7"),K("8","8"),K("⌫", "backspace", { type: "key" })],
      [K("ABC", "", { act: "layout" }), K("◀", "left", { type: "key" }),
       K("▶", "right", { type: "key" }),
       K("SPACE", " ", { wide: true }), K("F-ROW", "", { act: "layout" }),
       K("SEND", "", { act: "send", cls: "send" })]
    ],
    [ // function / control row
      ["F1","F2","F3","F4","F5","F6"].map(F),
      ["F7","F8","F9","F10","F11","F12"].map(F),
      [M("CTRL", "ctrl"), M("SHIFT", "shift"), M("ALT", "alt"), M("WIN", "winleft"),
       F("ESC"), F("TAB")],
      [F("ENTER"), K("BACKSPACE", "backspace", { type: "key" }),
       K("DELETE", "delete", { type: "key" }), K("HOME", "home", { type: "key" }),
       K("END", "end", { type: "key" }), K("PGUP", "pageup", { type: "key" }),
       K("PGDN", "pagedown", { type: "key" })],
      [K("ABC", "", { act: "layout" }), K("◀", "left", { type: "key" }),
       K("▶", "right", { type: "key" }),
       K("↑", "up", { type: "key" }), K("↓", "down", { type: "key" }),
       K("←", "left", { type: "key" }), K("→", "right", { type: "key" }),
       K("SEND", "", { act: "send", cls: "send" })]
    ]
  ];

  function hasModifier(name) {
    for (var i = 0; i < chord.length; i++) if (chord[i].value === name) return true;
    return false;
  }
  function updateChord() {
    var txt = "";
    for (var i = 0; i < chord.length; i++) txt += (i ? " + " : "") + chord[i].label;
    chordText.textContent = txt || "Tap keys to build a combo, then press SEND";
    renderKeyboard();
  }
  function renderKeyboard() {
    vkbKeys.innerHTML = "";
    var rows = layouts[kbLayout];
    for (var r = 0; r < rows.length; r++) {
      var row = document.createElement("div");
      row.className = "vkb-row";
      for (var i = 0; i < rows[r].length; i++) {
        var d = rows[r][i];
        var b = document.createElement("button");
        b.type = "button";
        b.className = "vkb-key" + (d.wide ? " wide" : "") + (d.cls ? " " + d.cls : "");
        if (d.modType) b.className += " mod";
        for (var j = 0; j < chord.length; j++) {
          if (chord[j].value === d.value && chord[j].label === d.label) b.className += " sel";
        }
        b.textContent = d.label;
        bindKey(b, d);
        row.appendChild(b);
      }
      vkbKeys.appendChild(row);
    }
  }
  function effectiveValue(d) {
    if (hasModifier("shift") && d.sh) return d.sh;
    if (hasModifier("shift") && d.value && d.value.length === 1 &&
        d.value >= "a" && d.value <= "z") return d.value.toUpperCase();
    return d.value;
  }
  function buildItem(d) {
    return { label: d.label, value: effectiveValue(d), type: d.type,
             modType: !!d.modType, act: d.act || "" };
  }
  function toggleSelect(d) {
    var item = buildItem(d);
    var found = -1;
    for (var i = 0; i < chord.length; i++) {
      if (chord[i].label === item.label) { found = i; break; }
    }
    if (found >= 0) chord.splice(found, 1);
    else chord.push(item);
    updateChord();
  }
  function fireKey(d) {
    if (d.act === "send") { sendChord(); return; }
    if (d.act === "layout") {
      var holding = chord.some(function (x) { return x.modType; });
      kbLayout = holding ? 0 : (kbLayout + 1) % 3;
      renderKeyboard();
      return;
    }
    var item = buildItem(d);
    send(item.type === "text" ? { type: "text", text: item.value }
                              : { type: "key", keys: [item.value] });
  }
  function bindKey(el, d) {
    var timer = null, longFired = false, sx = 0, sy = 0;
    function down(x, y) {
      sx = x; sy = y;
      longFired = false;
      timer = setTimeout(function () {
        longFired = true;
        toggleSelect(d);
      }, 420);
    }
    function up(x, y) {
      if (timer) { clearTimeout(timer); timer = null; }
      if (longFired) return;
      if (hypot(x - sx, y - sy) > 14) return;
      // Modifiers and layout/send always act as selections/actions.
      // Normal keys type immediately unless a chord is already being built.
      if (d.act === "send" || d.act === "layout" || d.modType || chord.length > 0) {
        if (d.act === "send" || d.act === "layout") fireKey(d);
        else toggleSelect(d);
      } else {
        fireKey(d);
      }
    }
    if (window.PointerEvent) {
      el.addEventListener("pointerdown", function (e) {
        e.preventDefault(); down(e.clientX, e.clientY);
      });
      el.addEventListener("pointerup", function (e) {
        e.preventDefault(); up(e.clientX, e.clientY);
      });
      el.addEventListener("pointercancel", function () { if (timer) clearTimeout(timer); });
    } else {
      el.addEventListener("touchstart", function (e) {
        e.preventDefault();
        var t = e.changedTouches[0];
        if (t) down(t.clientX, t.clientY);
      }, { passive: false });
      el.addEventListener("touchend", function (e) {
        e.preventDefault();
        var t = e.changedTouches[0];
        if (t) up(t.clientX, t.clientY);
      }, { passive: false });
    }
  }
  function sendChord() {
    var mods = [], keys = [];
    for (var i = 0; i < chord.length; i++) {
      (chord[i].modType ? mods : keys).push(chord[i]);
    }
    var steps = [];
    mods.forEach(function (m) { steps.push(function () { return send({ type: "keydown", key: m.value }); }); });
    if (!keys.length) {
      steps.push(function () { return send({ type: "key", keys: ["enter"] }); });
    } else if (keys.length === 1) {
      steps.push(function () {
        return send(keys[0].type === "text" ? { type: "text", text: keys[0].value }
                                             : { type: "key", keys: [keys[0].value] });
      });
    } else {
      keys.forEach(function (k) { steps.push(function () { return send({ type: "keydown", key: k.value }); }); });
      keys.slice().reverse().forEach(function (k) { steps.push(function () { return send({ type: "keyup", key: k.value }); }); });
    }
    mods.slice().reverse().forEach(function (m) { steps.push(function () { return send({ type: "keyup", key: m.value }); }); });
    chord = [];
    updateChord();
    steps.reduce(function (p, fn) { return p.then(fn); }, Promise.resolve());
  }

  function mapPoint(cx, cy) {
    var r = img.getBoundingClientRect();
    var nw = img.naturalWidth || NAT.w;
    var nh = img.naturalHeight || NAT.h;
    if (!nw || !nh || !r.width || !r.height) return { x: 0.5, y: 0.5 };
    if (mode === "wide") {
      var s = Math.min(r.width / nw, r.height / nh);
      var dw = nw * s, dh = nh * s;
      var ox = r.left + (r.width - dw) / 2;
      var oy = r.top + (r.height - dh) / 2;
      return { x: clamp((cx - ox) / dw), y: clamp((cy - oy) / dh) };
    }
    var sc = Math.max(r.width / nw, r.height / nh);
    var visW = r.width / sc, visH = r.height / sc;
    var offX = (nw - visW) * panX / 100;
    var offY = (nh - visH) * 0.5;
    return {
      x: clamp((offX + (cx - r.left) / sc) / nw),
      y: clamp((offY + (cy - r.top) / sc) / nh)
    };
  }

  function centroid() {
    var x = 0, y = 0, n = 0;
    pts.forEach(function (p) { x += p.x; y += p.y; n++; });
    return n ? { x: x / n, y: y / n } : { x: 0, y: 0 };
  }

  function dist2() {
    var a = null, b = null;
    pts.forEach(function (p) { if (!a) a = p; else if (!b) b = p; });
    return (a && b) ? hypot(a.x - b.x, a.y - b.y) : 0;
  }

  function zoom(clicks) {
    var c = centroid();
    send({ type: "keydown", key: "ctrl" }).then(function () {
      return send({ type: "scroll", x: mapPoint(c.x, c.y).x, y: mapPoint(c.x, c.y).y, clicks: clicks });
    }).then(function () {
      return send({ type: "keyup", key: "ctrl" });
    });
  }

  function updatePan() {
    panX = Math.max(0, Math.min(100, panX));
    img.style.objectPosition = panX + "% 50%";
    panLabel.textContent = Math.round(panX) + "%";
  }

  function toggleMode() {
    if (mode === "wide") {
      mode = "portrait";
      stage.classList.remove("wide");
      stage.classList.add("portrait");
      modeBtn.textContent = "9:16";
      panbar.classList.remove("hidden");
    } else {
      mode = "wide";
      stage.classList.remove("portrait");
      stage.classList.add("wide");
      modeBtn.textContent = "16:9";
      panbar.classList.add("hidden");
    }
    updatePan();
  }

  modeBtn.addEventListener("click", toggleMode);
  panLeft.addEventListener("click", function () { panX -= 12; updatePan(); });
  panRight.addEventListener("click", function () { panX += 12; updatePan(); });
  infoBtn.addEventListener("click", function () {
    request("/info?t=" + encodeURIComponent(TOKEN))
      .then(function (d) { alert("PC: " + d.name + "\nScreen: " + d.w + "x" + d.h + "\nToken: " + d.token); })
      .catch(function () { alert("Cannot reach PC server"); });
  });

  mouseBtn.addEventListener("click", function () {
    mouseMode = !mouseMode;
    mouseBtn.textContent = mouseMode ? "TOUCH" : "MOUSE";
    if (mouseMode) {
      closeKeyboard();
      mousePad.classList.remove("hidden");
    } else {
      mousePad.classList.add("hidden");
      mouseDrag = false;
      doubleArmed = false;
    }
  });
  mouseLeft.addEventListener("click", function (e) { e.preventDefault(); send({ type: "click", button: "left" }); });
  mouseRight.addEventListener("click", function (e) { e.preventDefault(); send({ type: "click", button: "right" }); });
  mouseScroll.addEventListener("click", function (e) { e.preventDefault(); send({ type: "scroll", clicks: 2 }); });

  /* ---------- gestures on the screen area ---------- */
  function onDown(e) {
    e.preventDefault();
    try { stage.setPointerCapture(e.pointerId); } catch (err) {}
    pts.set(e.pointerId, {
      sx: e.clientX, sy: e.clientY, x: e.clientX, y: e.clientY,
      lx: e.clientX, ly: e.clientY,
      t: Date.now(), moved: false, dragSent: false
    });
    maxCount = pts.size;
    lastCentroid = centroid();
    if (pts.size === 2) lastDist = dist2();
    if (pts.size >= 3) swipeStart = { x: lastCentroid.x, y: lastCentroid.y, count: pts.size, t: Date.now() };
  }

  function onMove(e) {
    if (!pts.has(e.pointerId)) return;
    e.preventDefault();
    var p = pts.get(e.pointerId);
    p.x = e.clientX;
    p.y = e.clientY;
    if (hypot(p.x - p.sx, p.y - p.sy) > 8) p.moved = true;
    var c = centroid();

    if (mouseMode) {
      var mdx = (p.x - p.lx) * MOUSE_SENS;
      var mdy = (p.y - p.ly) * MOUSE_SENS;
      if (mdx || mdy) send({ type: "moverel", dx: Math.round(mdx), dy: Math.round(mdy) });
      p.lx = p.x; p.ly = p.y;
      return;
    }

    if (pts.size === 1) {
      if (p.moved) {
        if (!p.dragSent) { p.dragSent = true; send({ type: "down", x: mapPoint(p.x, p.y).x, y: mapPoint(p.x, p.y).y }); }
        var now = Date.now();
        if (now - lastMove > 30) {
          lastMove = now;
          var m = mapPoint(p.x, p.y);
          send({ type: "move", x: m.x, y: m.y });
        }
      }
    } else if (pts.size === 2) {
      var dx = c.x - lastCentroid.x;
      var dy = c.y - lastCentroid.y;
      var d = dist2();
      var dd = d - lastDist;
      if (mode === "portrait" && Math.abs(dx) > Math.abs(dy) * 1.6 && Math.abs(dx) > 2) {
        panX += dx / Math.max(1, stage.clientWidth) * 180;
        updatePan();
        panUsed = true;
      } else if (Math.abs(dd) > 12) {
        zoom(dd > 0 ? 2 : -2);
        lastDist = d;
      } else {
        var t = Date.now();
        if (t - lastScroll > 45 && Math.max(Math.abs(dx), Math.abs(dy)) > 1) {
          lastScroll = t;
          var q = mapPoint(c.x, c.y);
          if (Math.abs(dy) >= Math.abs(dx)) {
            send({ type: "scroll", x: q.x, y: q.y, clicks: dy > 0 ? -3 : 3 });
          } else {
            send({ type: "scroll", x: q.x, y: q.y, clicks: dx > 0 ? 3 : -3, horizontal: true });
          }
        }
      }
      lastCentroid = c;
    }
  }

  function finishPointer(e) {
    if (!pts.has(e.pointerId)) return;
    e.preventDefault();
    var p = pts.get(e.pointerId);
    var count = maxCount;
    var duration = Date.now() - p.t;
    var c = centroid();

    if (mouseMode) {
      var now = Date.now();
      if (mouseDrag) {
        send({ type: "up", button: "left" });
        mouseDrag = false;
        doubleArmed = false;
      } else if (!p.moved && duration < 320) {
        if (now - lastTapTime < 330 && hypot(p.x - lastTapPos.x, p.y - lastTapPos.y) < 35) {
          send({ type: "click", button: "left", count: 2 });
          doubleArmed = true;
          lastTapTime = 0;
        } else if (doubleArmed) {
          doubleArmed = false;
          send({ type: "down", button: "left" });
          mouseDrag = true;
        } else {
          send({ type: "click", button: "left" });
          lastTapTime = now;
          lastTapPos = { x: p.x, y: p.y };
        }
      }
      pts.delete(e.pointerId);
      if (pts.size === 0) { maxCount = 0; lastCentroid = null; lastDist = null; panUsed = false; swipeStart = null; }
      return;
    }

    if (count === 1) {
      if (p.dragSent) {
        var m = mapPoint(p.x, p.y);
        send({ type: "up", x: m.x, y: m.y });
      } else if (!p.moved && duration < 350) {
        var k = mapPoint(p.x, p.y);
        send({ type: "click", x: k.x, y: k.y, button: "left" });
      }
    } else if (count === 2) {
      var anyMoved = false;
      pts.forEach(function (q) { if (q.moved) anyMoved = true; });
      if (!panUsed && !anyMoved && duration < 400) {
        var r = mapPoint(c.x, c.y);
        send({ type: "click", x: r.x, y: r.y, button: "right" });
      }
    } else if (count >= 3 && swipeStart) {
      var dx = c.x - swipeStart.x;
      var dy = c.y - swipeStart.y;
      if (hypot(dx, dy) > 60) {
        var name;
        if (Math.abs(dx) > Math.abs(dy)) {
          name = count >= 4 ? (dx > 0 ? "four_right" : "four_left")
                            : (dx > 0 ? "three_right" : "three_left");
        } else {
          name = count >= 4 ? "four_tap" : (dy > 0 ? "three_down" : "three_up");
        }
        send({ type: "gesture", name: name });
      } else if (duration < 350 && count === 3) {
        send({ type: "gesture", name: "three_tap" });
      }
    }

    pts.delete(e.pointerId);
    if (pts.size === 0) {
      maxCount = 0; lastCentroid = null; lastDist = null;
      panUsed = false; swipeStart = null;
    } else {
      maxCount = pts.size;
      lastCentroid = centroid();
      if (pts.size === 2) lastDist = dist2();
      if (pts.size >= 3) swipeStart = { x: lastCentroid.x, y: lastCentroid.y, count: pts.size, t: Date.now() };
    }
  }

  stage.addEventListener("pointerdown", onDown);
  stage.addEventListener("pointermove", onMove);
  stage.addEventListener("pointerup", finishPointer);
  stage.addEventListener("pointercancel", finishPointer);

  /* Android 5 WebView has no Pointer Events - map touch events to the same logic. */
  if (!window.PointerEvent) {
    function touchEvent(e) {
      return { pointerId: e.identifier + 1, clientX: e.clientX, clientY: e.clientY,
               preventDefault: function () {} };
    }
    stage.addEventListener("touchstart", function (e) {
      e.preventDefault();
      for (var i = 0; i < e.changedTouches.length; i++) onDown(touchEvent(e.changedTouches[i]));
    }, { passive: false });
    stage.addEventListener("touchmove", function (e) {
      e.preventDefault();
      for (var i = 0; i < e.changedTouches.length; i++) onMove(touchEvent(e.changedTouches[i]));
    }, { passive: false });
    stage.addEventListener("touchend", function (e) {
      e.preventDefault();
      for (var i = 0; i < e.changedTouches.length; i++) finishPointer(touchEvent(e.changedTouches[i]));
    }, { passive: false });
    stage.addEventListener("touchcancel", function (e) {
      for (var i = 0; i < e.changedTouches.length; i++) finishPointer(touchEvent(e.changedTouches[i]));
    }, { passive: false });
  }

  /* ---------- movable circular keyboard button (browser/PWA fallback) ---------- */
  function fabDown(e) {
    e.preventDefault();
    try { fab.setPointerCapture(e.pointerId); } catch (err) {}
    var r = fab.getBoundingClientRect();
    fabDrag = { id: e.pointerId, dx: e.clientX - r.left, dy: e.clientY - r.top, x: e.clientX, y: e.clientY, moved: false };
  }
  function fabMove(e) {
    if (!fabDrag || fabDrag.id !== e.pointerId) return;
    e.preventDefault();
    if (hypot(e.clientX - fabDrag.x, e.clientY - fabDrag.y) > 5) fabDrag.moved = true;
    if (fabDrag.moved) {
      fab.style.left = (e.clientX - fabDrag.dx) + "px";
      fab.style.top = (e.clientY - fabDrag.dy) + "px";
      fab.style.right = "auto";
    }
  }
  function fabUp(e) {
    if (!fabDrag) return;
    e.preventDefault();
    if (!fabDrag.moved) openKeyboard();
    fabDrag = null;
  }
  fab.addEventListener("pointerdown", fabDown);
  fab.addEventListener("pointermove", fabMove);
  fab.addEventListener("pointerup", fabUp);
  if (!window.PointerEvent) {
    function fabTouch(e, kind) {
      var t = e.changedTouches[0];
      if (!t) return;
      e.preventDefault();
      var ev = { pointerId: t.identifier + 1, clientX: t.clientX, clientY: t.clientY,
                 preventDefault: function () {} };
      if (kind === "down") fabDown(ev);
      else if (kind === "move") fabMove(ev);
      else fabUp(ev);
    }
    fab.addEventListener("touchstart", function (e) { fabTouch(e, "down"); }, { passive: false });
    fab.addEventListener("touchmove", function (e) { fabTouch(e, "move"); }, { passive: false });
    fab.addEventListener("touchend", function (e) { fabTouch(e, "up"); }, { passive: false });
  }

  document.addEventListener("gesturestart", function (e) { e.preventDefault(); });
  document.addEventListener("contextmenu", function (e) { e.preventDefault(); });
  renderKeyboard();
  updatePan();
})();
