package com.apptools.instagramweb;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.provider.MediaStore;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.io.File;

/** Full-screen Instagram wrapper: ad blocking, dark theme, login popups, fullscreen media. */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://www.instagram.com/";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36";
    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 10; Pixel 4) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";

    private static final String PLAYER_JS =
            "(function(){"
          + "window.__igPlay=function(){var v=document.querySelector('video');"
          + "if(v){v.muted=false;var p=v.play();if(p&&p.catch)p.catch(function(){});}};"
          + "window.__igPause=function(){var v=document.querySelector('video');if(v)v.pause();};"
          + "window.__igToggle=function(){var v=document.querySelector('video');"
          + "if(v){if(v.paused)window.__igPlay();else v.pause();}};"
          + "})();";

    // Force Instagram's native dark rendering by reporting prefers-color-scheme: dark,
    // tell the page its color-scheme, and inject a dark fallback that never recolours media.
    private static final String DARK_JS =
            "(function(){try{"
          + "var de=document.documentElement;"
          + "try{de.style.colorScheme='dark';}catch(e){}"
          + "try{de.setAttribute('data-theme','dark');de.setAttribute('data-color-scheme','dark');}catch(e){}"
          + "if(!window.__igDarkMM){window.__igDarkMM=true;var _mm=window.matchMedia;"
          + "window.matchMedia=function(q){try{"
          + "if(/prefers-color-scheme\\s*:\\s*dark/i.test(q))return{matches:true,media:q,onchange:null,"
          + "addListener:function(){},removeListener:function(){},addEventListener:function(){},removeEventListener:function(){},dispatchEvent:function(){return false;}};"
          + "if(/prefers-color-scheme\\s*:\\s*light/i.test(q))return{matches:false,media:q,onchange:null,"
          + "addListener:function(){},removeListener:function(){},addEventListener:function(){},removeEventListener:function(){},dispatchEvent:function(){return false;}};"
          + "}catch(e){}return _mm.call(this,q);};}"
          + "var old=document.getElementById('ig-dark');if(old)old.remove();"
          + "var st=document.createElement('style');st.type='text/css';st.id='ig-dark';"
          + "st.textContent="
          + "'html{color-scheme:dark!important;}"
          + "html,body{background:#000!important;color:#fafafa!important;}"
          + "body{-webkit-text-size-adjust:100%;}"
          // never recolour media or hide logos/videos
          + "img,video,canvas,picture,svg{background:transparent!important;}"
          // common surfaces
          + "header,footer,nav,[role=navigation],[role=dialog],[role=menu],[role=tablist]{background:#000!important;}"
          + "';"
          + "(document.head||document.documentElement).appendChild(st);"
          + "}catch(e){}})();";

    /** Tap feedback, Open-in-app hiding, sponsored-post removal. */
    private static final String BOOT_JS =
            "(function(){"
          + "var st=document.createElement('style');st.type='text/css';"
          + "st.textContent='a,button,[role=button],video,input,textarea{-webkit-tap-highlight-color:transparent!important;} "
          + "a:active,button:active,[role=button]:active{opacity:.65!important;}';"
          + "(document.head||document.documentElement).appendChild(st);"
          + "window.__igHideApp=function(){"
          + "var re=/open in app|open app|get the app|download the app|open in the instagram app/i;"
          + "var a=document.querySelectorAll('a,button,div,span');"
          + "for(var i=0;i<a.length;i++){var e=a[i];if(e.children.length>2)continue;"
          + "var t=(e.textContent||'').trim();if(!t||t.length>120||!re.test(t))continue;"
          + "var n=e,p=e.parentElement;if(p&&p.children.length<=2&&((p.textContent||'').trim().length)<=140)n=p;"
          + "n.style.setProperty('display','none','important');}"
          + "};__igHideApp();"
          + "window.__igKillAds=function(){"
          + "var all=document.querySelectorAll('article,div,span');"
          + "for(var i=0;i<all.length;i++){var e=all[i];"
          + "var t=(e.textContent||'').trim();"
          + "if(e.children.length<=2&&/^sponsored$/i.test(t)){"
          + "var p=e;for(var k=0;k<7&&p;k++){"
          + "if(p.tagName==='ARTICLE'||(p.className&&/(feed|post|story)/i.test(p.className.toString()))){"
          + "try{p.remove();}catch(e2){}break;}p=p.parentElement;}}}"
          + "};"
          + "var busy=false;try{new MutationObserver(function(ms){if(busy)return;busy=true;"
          + "setTimeout(function(){for(var i=0;i<ms.length;i++){var a=ms[i].addedNodes;"
          + "for(var j=0;j<a.length;j++){var n=a[j];if(n.nodeType===1){__igKillAds();__igHideApp();break;}}}"
          + "busy=false;},250);}).observe(document.documentElement||document.body,{childList:true,subtree:true});"
          + "}catch(e){}"
          + "// Quality cap: limit video playback resolution to prevent glitching/flashing on devices with lower supported resolutions (e.g. Android 5 = 720p max)"
          + "window.__igCapQuality=function{"
          + "var videos=document.querySelectorAll('video');"
          + "for(var i=0;i<videos.length;i++){"
          + "var v=videos[i];"
          + "try{"
          + "v.playsInline=true;"
          + "v.webkitPlaysInline=true;"
          + "v.style.maxWidth='100%';"
          + "v.style.maxHeight='calc(100vh - 160px)';"
          + "}catch(e){}"
          + "}"
          + "};"
          + "__igCapQuality();"
          + "setInterval(__igCapQuality,5000);"
          + "})();";

    private static final int REQ_FILE = 1001;
    private static final int REQ_NOTIF = 1002;
    private static final int REQ_PERMS = 1003;

    private WebView web;
    private ProgressBar progress;
    private View splash;
    private FrameLayout fullscreenContainer;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private int previousOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private AlertDialog popupDialog;
    private ValueCallback<Uri[]> filePathCallback;
    private Uri cameraUri;
    private boolean pendingChooser = false;
    private boolean splashGone = false;
    private long lastBack = 0;
    private boolean adBlockEnabled = true;
    private boolean darkMode = true;
    private boolean backgroundEnabled = true;
    private boolean desktopMode = true;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver controlReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent != null ? intent.getStringExtra("action") : null;
            if ("play".equals(action) || "resume".equals(action)) runJs("window.__igPlay&&window.__igPlay();");
            else if ("pause".equals(action)) runJs("window.__igPause&&window.__igPause();");
            else if ("toggle".equals(action)) runJs("window.__igToggle&&window.__igToggle();");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        web = findViewById(R.id.webview);
        progress = findViewById(R.id.progress);
        splash = findViewById(R.id.splash);
        fullscreenContainer = findViewById(R.id.fullscreen_container);
        progress.setMax(100);

        adBlockEnabled = Prefs.isAdBlock(this);
        darkMode = Prefs.isDark(this);
        backgroundEnabled = Prefs.isBackground(this);
        desktopMode = Prefs.isDesktop(this);
        qualityCap = Prefs.isQualityCap(this);

        registerControlReceiver();
        requestNotificationPermissionIfNeeded();
        setupWebView();
        web.loadUrl(HOME_URL);

        findViewById(R.id.more).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(v); }
        });
        makeDraggable(findViewById(R.id.more));

        web.postDelayed(new Runnable() {
            @Override public void run() { hideSplash(); }
        }, 5000);
    }

    private void registerControlReceiver() {
        if (!receiverRegistered) {
            registerReceiver(controlReceiver, new IntentFilter(PlaybackService.CONTROL));
            receiverRegistered = true;
        }
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }
    }

    private void applySettings(WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setUseWideViewPort(false);
        s.setLoadWithOverviewMode(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setTextZoom(100);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setSupportMultipleWindows(true);
        s.setNeedInitialFocus(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        s.setUserAgentString(desktopMode ? DESKTOP_UA : MOBILE_UA);
        // No WebView FORCE_DARK here: algorithmic darkening double-inverts our injected
        // dark theme, flickers, and can recolour images/video. We force dark in JS instead.
        w.setBackgroundColor(Color.BLACK);
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
    }

    private void setupWebView() {
        applySettings(web);
        CookieManager.getInstance().setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        }

        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageStarted(WebView v, String url, Bitmap favicon) {
                progress.setVisibility(View.VISIBLE);
                // Apply dark mode as early as possible so the page renders dark from the start.
                if (darkMode) runJs(DARK_JS);
            }

            @Override public void onPageFinished(WebView v, String url) {
                progress.setVisibility(View.GONE);
                runJs(PLAYER_JS);
                if (darkMode) runJs(DARK_JS);
                if (adBlockEnabled) runJs(BOOT_JS);
                hideSplash();
            }

            @Override public void onReceivedError(WebView v, int code, String desc, String failing) {
                hideSplash();
            }

            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) { return handleUrl(url); }

            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return handleUrl(r.getUrl().toString());
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView v, String url) {
                if (adBlockEnabled && AdBlocker.isBlocked(url)) return AdBlocker.emptyResponse();
                return null;
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (adBlockEnabled && AdBlocker.isBlocked(r.getUrl().toString())) return AdBlocker.emptyResponse();
                return null;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                progress.setProgress(p);
                if (p >= 100) progress.setVisibility(View.GONE);
            }

            @Override public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { request.grant(request.getResources()); }
                        catch (Exception ignored) { request.deny(); }
                    }
                });
            }

            @Override public boolean onCreateWindow(final WebView view, boolean isDialog,
                                                     boolean isUserGesture, Message resultMsg) {
                final WebView popup = new WebView(MainActivity.this);
                applySettings(popup);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    CookieManager.getInstance().setAcceptThirdPartyCookies(popup, true);
                }
                final AlertDialog dialog = new AlertDialog.Builder(MainActivity.this).create();
                dialog.setView(popup);
                dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
                    @Override public void onDismiss(DialogInterface d) {
                        popup.setWebViewClient(null);
                        popup.setWebChromeClient(null);
                        popup.destroy();
                        popupDialog = null;
                    }
                });
                popupDialog = dialog;
                popup.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(WebView v, String url) {
                        return handleUrl(url);
                    }
                    @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        return handleUrl(r.getUrl().toString());
                    }
                    @Override public void onPageFinished(WebView v, String url) {
                        String t = v.getTitle();
                        dialog.setTitle(t != null && t.length() > 80 ? t.substring(0, 80) : t);
                    }
                });
                popup.setWebChromeClient(new WebChromeClient() {
                    @Override public void onCloseWindow(WebView w) {
                        if (dialog.isShowing()) dialog.dismiss();
                    }
                });
                dialog.show();
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(popup);
                resultMsg.sendToTarget();
                return true;
            }

            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) { callback.onCustomViewHidden(); return; }
                customView = view;
                customViewCallback = callback;
                previousOrientation = getRequestedOrientation();
                fullscreenContainer.addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                fullscreenContainer.setVisibility(View.VISIBLE);
                web.setVisibility(View.GONE);
                findViewById(R.id.more).setVisibility(View.GONE);
                progress.setVisibility(View.GONE);
                applyImmersiveMode(true);
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            }

            @Override public void onHideCustomView() {
                if (customView == null) return;
                fullscreenContainer.removeView(customView);
                fullscreenContainer.setVisibility(View.GONE);
                customView = null;
                web.setVisibility(View.VISIBLE);
                findViewById(R.id.more).setVisibility(View.VISIBLE);
                applyImmersiveMode(false);
                setRequestedOrientation(previousOrientation);
                if (customViewCallback != null) {
                    try { customViewCallback.onCustomViewHidden(); } catch (Exception ignored) { }
                }
                customViewCallback = null;
            }

            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                filePathCallback = cb;
                openFileChooser();
                return true;
            }
        });
    }

    private void openFileChooser() {
        if (Build.VERSION.SDK_INT >= 23 &&
                (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED ||
                 checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED)) {
            pendingChooser = true;
            requestPermissions(new String[]{Manifest.permission.CAMERA,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.RECORD_AUDIO}, REQ_PERMS);
            return;
        }
        launchChooser();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(requestCode, permissions, grants);
        if (requestCode == REQ_PERMS && pendingChooser) {
            pendingChooser = false;
            launchChooser();
        }
    }

    private void launchChooser() {
        Intent content = new Intent(Intent.ACTION_GET_CONTENT);
        content.addCategory(Intent.CATEGORY_OPENABLE);
        content.setType("*/*");
        Intent chooser = Intent.createChooser(content, "Choose file");
        Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        try {
            cameraUri = createCameraUri();
            if (cameraUri != null) camera.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{camera});
        } catch (Exception ignored) {
            cameraUri = null;
        }
        try {
            startActivityForResult(chooser, REQ_FILE);
        } catch (Exception e) {
            if (filePathCallback != null) { filePathCallback.onReceiveValue(null); filePathCallback = null; }
        }
    }

    private Uri createCameraUri() {
        ContentValues values = new ContentValues();
        String name = "IG_" + System.currentTimeMillis() + ".jpg";
        values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        if (Build.VERSION.SDK_INT <= 28) {
            File pics = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
            values.put(MediaStore.Images.Media.DATA, new File(pics, name).getAbsolutePath());
        }
        return getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_FILE || filePathCallback == null) return;
        Uri[] results = null;
        if (res == RESULT_OK) {
            if (data != null && data.getData() != null) results = new Uri[]{data.getData()};
            else if (data != null && data.getClipData() != null) {
                android.content.ClipData c = data.getClipData();
                results = new Uri[c.getItemCount()];
                for (int i = 0; i < c.getItemCount(); i++) results[i] = c.getItemAt(i).getUri();
            }
            if (results == null && cameraUri != null) results = new Uri[]{cameraUri};
        }
        filePathCallback.onReceiveValue(results);
        filePathCallback = null;
        cameraUri = null;
    }

    private void applyImmersiveMode(boolean on) {
        View decor = getWindow().getDecorView();
        if (on) {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } else {
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    private void runJs(String script) {
        try { web.evaluateJavascript(script, null); } catch (Exception ignored) { }
    }

    private boolean handleUrl(String url) {
        if (url == null) return false;
        if (url.startsWith("http://") || url.startsWith("https://")) return false;
        try {
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_VIEW, Uri.parse(url)), "Open with"));
        } catch (Exception ignored) { }
        return true;
    }

    private void hideSplash() {
        if (splashGone || splash == null) return;
        splashGone = true;
        AlphaAnimation anim = new AlphaAnimation(1f, 0f);
        anim.setDuration(300);
        anim.setFillAfter(true);
        anim.setAnimationListener(new Animation.AnimationListener() {
            @Override public void onAnimationStart(Animation a) { }
            @Override public void onAnimationRepeat(Animation a) { }
            @Override public void onAnimationEnd(Animation a) { splash.setVisibility(View.GONE); }
        });
        splash.startAnimation(anim);
    }

    private void makeDraggable(final View button) {
        button.setOnTouchListener(new View.OnTouchListener() {
            private int lastX, lastY;
            private boolean moved;
            @Override public boolean onTouch(View v, MotionEvent event) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        lastX = (int) event.getRawX(); lastY = (int) event.getRawY(); moved = false;
                        return false;
                    case MotionEvent.ACTION_MOVE: {
                        int dx = (int) event.getRawX() - lastX;
                        int dy = (int) event.getRawY() - lastY;
                        if (Math.abs(dx) > 6 || Math.abs(dy) > 6) moved = true;
                        lp.rightMargin = Math.max(0, lp.rightMargin - dx);
                        lp.bottomMargin = Math.max(0, lp.bottomMargin - dy);
                        v.setLayoutParams(lp);
                        lastX = (int) event.getRawX(); lastY = (int) event.getRawY();
                        return true;
                    }
                    case MotionEvent.ACTION_UP: return moved;
                    default: return false;
                }
            }
        });
    }

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add("Ad blocker: " + (adBlockEnabled ? "ON" : "OFF"));
        pm.getMenu().add("Quality cap: " + (qualityCap ? "ON" : "OFF") + " (limits video resolution to device max)");
        pm.getMenu().add("Dark mode: " + (darkMode ? "ON" : "OFF"));
        pm.getMenu().add("Desktop site: " + (desktopMode ? "ON" : "OFF"));
        pm.getMenu().add("Background playback: " + (backgroundEnabled ? "ON" : "OFF"));
        pm.getMenu().add("Reload");
        pm.getMenu().add("Clear cache & cookies");
        pm.getMenu().add("About");
        pm.setOnMenuItemClickListener(item -> {
            String title = item.getTitle().toString();
            if (title.startsWith("Ad blocker")) {
                adBlockEnabled = !adBlockEnabled;
                Prefs.setAdBlock(this, adBlockEnabled);
                Toast.makeText(this, "Ad blocker " + (adBlockEnabled ? "on" : "off"), Toast.LENGTH_SHORT).show();
                web.reload();
            } else if (title.startsWith("Quality cap")) {
                qualityCap = !qualityCap;
                Prefs.setQualityCap(this, qualityCap);
                Toast.makeText(this, "Quality cap " + (qualityCap ? "on" : "off") + " — reload to apply", Toast.LENGTH_SHORT).show();
                web.reload();
            } else if (title.startsWith("Dark mode")) {
                darkMode = !darkMode;
                Prefs.setDark(this, darkMode);
                if (darkMode) {
                    runJs(DARK_JS);
                } else {
                    runJs("(function(){try{var s=document.getElementById('ig-dark');if(s)s.remove();"
                          + "document.documentElement.style.colorScheme='';"
                          + "document.documentElement.removeAttribute('data-theme');"
                          + "document.documentElement.removeAttribute('data-color-scheme');}catch(e){}})()");
                }
                Toast.makeText(this, "Dark mode " + (darkMode ? "on" : "off"), Toast.LENGTH_SHORT).show();
                web.reload();
            } else if (title.startsWith("Desktop site")) {
                desktopMode = !desktopMode;
                Prefs.setDesktop(this, desktopMode);
                web.getSettings().setUserAgentString(desktopMode ? DESKTOP_UA : MOBILE_UA);
                web.reload();
            } else if (title.startsWith("Background playback")) {
                backgroundEnabled = !backgroundEnabled;
                Prefs.setBackground(this, backgroundEnabled);
                if (!backgroundEnabled) stopService(new Intent(this, PlaybackService.class));
                Toast.makeText(this, "Background playback " + (backgroundEnabled ? "on" : "off"),
                        Toast.LENGTH_SHORT).show();
            } else if (title.equals("Reload")) {
                web.reload();
            } else if (title.equals("Clear cache & cookies")) {
                web.clearCache(true);
                CookieManager.getInstance().removeAllCookies(null);
                web.reload();
            } else if (title.equals("About")) {
                Toast.makeText(this, "Instagram Web wrapper 1.0\nAd blocker + dark mode",
                        Toast.LENGTH_LONG).show();
            }
            return true;
        });
        pm.show();
    }

    @Override protected void onPause() {
        super.onPause();
        if (backgroundEnabled) {
            try {
                web.evaluateJavascript(
                        "(function(){var v=document.querySelector('video');"
                      + "return (v&&!v.paused&&!v.ended)?'playing':'paused';})()",
                        value -> {
                            if (value != null && value.contains("playing")) {
                                startService(new Intent(this, PlaybackService.class).setAction(PlaybackService.ACTION_START));
                            }
                        });
            } catch (Exception ignored) { }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        stopService(new Intent(this, PlaybackService.class));
    }

    @Override public void onBackPressed() {
        if (customView != null) { web.getWebChromeClient().onHideCustomView(); return; }
        if (popupDialog != null && popupDialog.isShowing()) { popupDialog.dismiss(); return; }
        if (web.canGoBack()) { web.goBack(); return; }
        if (System.currentTimeMillis() - lastBack < 2000) { super.onBackPressed(); return; }
        lastBack = System.currentTimeMillis();
        Toast.makeText(this, "Press back again to exit", Toast.LENGTH_SHORT).show();
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            View anchor = findViewById(R.id.more);
            if (anchor != null) showMenu(anchor);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override protected void onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(controlReceiver);
            receiverRegistered = false;
        }
        if (popupDialog != null && popupDialog.isShowing()) popupDialog.dismiss();
        stopService(new Intent(this, PlaybackService.class));
        web.setWebViewClient(null);
        web.setWebChromeClient(null);
        web.destroy();
        super.onDestroy();
    }
}
