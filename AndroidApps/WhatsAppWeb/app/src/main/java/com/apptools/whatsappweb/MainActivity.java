package com.apptools.whatsappweb;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.view.animation.AlphaAnimation;
import android.view.animation.Animation;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.io.File;

/** Full-screen WhatsApp Web wrapper with native-feeling WebView behaviour. */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://web.whatsapp.com/";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36";
    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 10; Pixel 4) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";

    private static final String DARK_JS =
            "(function(){"
          + "try{document.documentElement.style.colorScheme='dark';}catch(e){}"
          + "try{localStorage.setItem('theme','dark');}catch(e){}"
          + "try{document.documentElement.setAttribute('data-theme','dark');}catch(e){}"
          + "if(!window.__waDarkMM){window.__waDarkMM=true;"
          + "try{var om=window.matchMedia;window.matchMedia=function(q){"
          + "try{if(/prefers-color-scheme\\s*:\\s*dark/i.test(q))return{matches:true,media:q,onchange:null,"
          + "addListener:function(){},removeListener:function(){},addEventListener:function(){},removeEventListener:function(){},dispatchEvent:function(){return false;}};"
          + "if(/prefers-color-scheme\\s*:\\s*light/i.test(q))return{matches:false,media:q,onchange:null,"
          + "addListener:function(){},removeListener:function(){},addEventListener:function(){},removeEventListener:function(){},dispatchEvent:function(){return false;}};"
          + "}catch(e){}return om.call(this,q);};}catch(e){}}"
          + "try{var st=document.createElement('style');st.type='text/css';st.id='waweb-dark';"
          + "st.textContent='html{color-scheme:dark!important;}html,body{background:#0a0a0a!important;color:#e9edef!important;}"
          + "html,body{background-color:#0a0a0a!important;}"
          // never recolour or hide logos / icons / media
          + "img,svg,video,canvas,picture,[data-icon]{background:transparent!important;}"
          + "img,svg{opacity:1!important;visibility:visible!important;}"
          // keep the brand logo visible on dark loading screens
          + ".landing-main,.landing-title,#app,.app-wrapper{background:#0a0a0a!important;}"
          + "';"
          + "(document.head||document.documentElement).appendChild(st);}catch(e){}"
          + "})();";

    private static final int REQ_FILE = 1001;
    private static final int REQ_PERMS = 1002;

    private WebView web;
    private ProgressBar progress;
    private View splash;
    private ValueCallback<Uri[]> filePathCallback;
    private Uri cameraUri;
    private boolean pendingChooser = false;
    private boolean splashGone = false;
    private long lastBack = 0;
    private boolean adBlockEnabled = true;
    private boolean desktopMode = true;
    private boolean darkMode = true;
    private boolean immersiveMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        web = findViewById(R.id.webview);
        progress = findViewById(R.id.progress);
        splash = findViewById(R.id.splash);
        progress.setMax(100);

        adBlockEnabled = Prefs.isAdBlock(this);
        desktopMode = Prefs.isDesktop(this);
        darkMode = Prefs.isDark(this);

        setupWebView();
        web.loadUrl(HOME_URL);

        findViewById(R.id.more).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(v); }
        });
        makeDraggable(findViewById(R.id.more));

        // Safety net: never let the splash stick if the page never reports finished.
        web.postDelayed(new Runnable() {
            @Override public void run() { hideSplash(); }
        }, 5000);
    }

    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        // Device-width viewport so WhatsApp's own narrow-screen responsive layout kicks in.
        s.setLoadWithOverviewMode(false);
        s.setUseWideViewPort(false);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setTextZoom(100);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setNeedInitialFocus(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }
        s.setUserAgentString(desktopMode ? DESKTOP_UA : MOBILE_UA);
        // No WebView FORCE_DARK here: algorithmic darkening double-inverts WhatsApp's own
        // dark theme and can hide the brand logo. We force dark in JS instead.
        web.setBackgroundColor(darkMode ? Color.BLACK : Color.WHITE);
        // Avoid forcing a hardware layer: it can make video surfaces flicker.
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);

        CookieManager.getInstance().setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        }

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
                progress.setVisibility(View.VISIBLE);
                // Apply dark mode as early as possible so the loading screen + logo stay dark.
                if (darkMode) {
                    try { web.evaluateJavascript(DARK_JS, null); } catch (Exception ignored) { }
                }
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                progress.setVisibility(View.GONE);
                if (darkMode) {
                    try { web.evaluateJavascript(DARK_JS, null); } catch (Exception ignored) { }
                }
                injectUiTweaks();
                hideSplash();
            }

            @Override
            public void onReceivedError(WebView v, int errorCode, String description, String failingUrl) {
                hideSplash();
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return handleUrl(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return handleUrl(r.getUrl().toString());
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, String url) {
                if (adBlockEnabled && AdBlocker.isBlocked(url)) return AdBlocker.emptyResponse();
                return null;
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (adBlockEnabled && AdBlocker.isBlocked(r.getUrl().toString())) return AdBlocker.emptyResponse();
                return null;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int newProgress) {
                progress.setProgress(newProgress);
                if (newProgress >= 100) progress.setVisibility(View.GONE);
            }

            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                // Camera + microphone are needed for WhatsApp web calls.
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { request.grant(request.getResources()); }
                        catch (Exception ignored) { request.deny(); }
                    }
                });
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin,
                                                            GeolocationPermissions.Callback callback) {
                callback.invoke(origin, true, false);
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                filePathCallback = cb;
                openFileChooser();
                return true;
            }
        });
    }

    /** Native feel + Android-friendly layout + hide the "Download for Windows" promo. */
    private void injectUiTweaks() {
        String js =
                "(function(){"
              + "var st=document.createElement('style');st.type='text/css';"
              + "st.textContent='"
              + "a,button,[role=button],[contenteditable=true],video{-webkit-tap-highlight-color:transparent!important;}"
              + "a:active,button:active,[role=button]:active{opacity:.65!important;}"
              + "html,body,#app,.app-wrapper,.app,.two{width:100%!important;min-width:0!important;max-width:100%!important;overflow-x:hidden!important;}"
              + ".chatlist,.pane,.pane-chat,.conversation-panel-wrapper,[data-testid=chat-list],[data-testid=conversation-panel-wrapper]{min-width:0!important;max-width:100%!important;}"
              + "';"
              + "(document.head||document.documentElement).appendChild(st);"
              + "var m=document.querySelector('meta[name=viewport]');"
              + "if(m){m.setAttribute('content','width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no');}"
              + "window.__waHidePromo=function(){"
              + "var re=/download for (windows|mac|macos)|get whatsapp for windows|download whatsapp for/i;"
              + "var a=document.querySelectorAll('a,button,div,span,header,[aria-label],[title]');"
              + "for(var i=0;i<a.length;i++){var e=a[i];"
              + "var t=((e.textContent||'')+' '+(e.getAttribute('aria-label')||'')+' '+(e.getAttribute('title')||'')).trim();"
              + "if(!t||t.length>160||!re.test(t))continue;"
              + "var node=e,p=e.parentElement;"
              + "if(p&&p.children.length<=2&&((p.textContent||'').trim().length)<=170)node=p;"
              + "node.style.setProperty('display','none','important');}"
              + "};"
              + "__waHidePromo();"
              + "try{var busy=false;new MutationObserver(function(){"
              + "if(busy)return;busy=true;setTimeout(function(){__waHidePromo();busy=false;},200);"
              + "}).observe(document.documentElement||document.body,{childList:true,subtree:true});}catch(e){}"
              // Keyboard fix: clicking a button must not steal focus into an editable / pop the keyboard.
              + "(function(){"
              + "function isEditable(el){if(!el)return false;var t=(el.tagName||'').toLowerCase();"
              + "if(t==='input'||t==='textarea')return true;if(el.isContentEditable)return true;"
              + "var ce=el.getAttribute&&el.getAttribute('contenteditable');return ce===''||ce==='true'||ce==='plaintext-only';}"
              + "var userEditing=false;"
              + "function track(e){var t=e.target;userEditing=isEditable(t)||(t&&t.closest&&!!t.closest('input,textarea,[contenteditable]'));}"
              + "document.addEventListener('pointerdown',track,true);"
              + "document.addEventListener('touchstart',track,true);"
              + "document.addEventListener('mousedown',track,true);"
              + "if(!window.__waFocusGuard){window.__waFocusGuard=true;var origFocus=HTMLElement.prototype.focus;"
              + "HTMLElement.prototype.focus=function(){"
              + "if(isEditable(this)&&!userEditing){return;}"
              + "return origFocus.apply(this,arguments);};}"
              + "})();"
              + "})();";
        try { web.evaluateJavascript(js, null); } catch (Exception ignored) { }
    }

    private boolean handleUrl(String url) {
        if (url == null) return false;
        if (url.startsWith("http://") || url.startsWith("https://")) return false;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(Intent.createChooser(i, "Open with"));
        } catch (Exception ignored) {
            return true;
        }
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

    /** Lets the user drag the settings button away from the site's own controls. */
    private void makeDraggable(final View button) {
        button.setOnTouchListener(new View.OnTouchListener() {
            private int lastX, lastY;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        lastX = (int) event.getRawX();
                        lastY = (int) event.getRawY();
                        moved = false;
                        return false;
                    case MotionEvent.ACTION_MOVE: {
                        int dx = (int) event.getRawX() - lastX;
                        int dy = (int) event.getRawY() - lastY;
                        if (Math.abs(dx) > 6 || Math.abs(dy) > 6) moved = true;
                        lp.rightMargin = Math.max(0, lp.rightMargin - dx);
                        lp.bottomMargin = Math.max(0, lp.bottomMargin - dy);
                        v.setLayoutParams(lp);
                        lastX = (int) event.getRawX();
                        lastY = (int) event.getRawY();
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                        return moved;
                    default:
                        return false;
                }
            }
        });
    }

    private void setImmersiveMode(boolean on) {
        immersiveMode = on;
        View decor = getWindow().getDecorView();
        if (on) {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                  | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                  | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_FULLSCREEN
                  | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } else {
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }
    }

    private boolean isImmersiveMode() {
        return immersiveMode;
    }

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add("Ad blocker: " + (adBlockEnabled ? "ON" : "OFF"));
        pm.getMenu().add("Desktop site: " + (desktopMode ? "ON" : "OFF"));
        pm.getMenu().add("Dark mode: " + (darkMode ? "ON" : "OFF"));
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
            } else if (title.startsWith("Desktop site")) {
                desktopMode = !desktopMode;
                Prefs.setDesktop(this, desktopMode);
                web.getSettings().setUserAgentString(desktopMode ? DESKTOP_UA : MOBILE_UA);
                web.reload();
            } else if (title.startsWith("Fullscreen")) {
                setImmersiveMode(!isImmersiveMode());
                Toast.makeText(this, "Fullscreen " + (isImmersiveMode() ? "on" : "off"),
                        Toast.LENGTH_SHORT).show();
            } else if (title.startsWith("Dark mode")) {
                darkMode = !darkMode;
                Prefs.setDark(this, darkMode);
                web.setBackgroundColor(darkMode ? Color.BLACK : Color.WHITE);
                Toast.makeText(this, "Dark mode " + (darkMode ? "on" : "off"), Toast.LENGTH_SHORT).show();
                web.reload();
            } else if (title.equals("Reload")) {
                web.reload();
            } else if (title.equals("Clear cache & cookies")) {
                web.clearCache(true);
                CookieManager.getInstance().removeAllCookies(null);
                web.reload();
            } else if (title.equals("About")) {
                Toast.makeText(this, "WhatsApp Web wrapper 1.0\nAd blocker: "
                        + (adBlockEnabled ? "on" : "off"), Toast.LENGTH_LONG).show();
            }
            return true;
        });
        pm.show();
    }

    // ---------- File chooser (attachments / camera) ----------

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

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS && pendingChooser) {
            pendingChooser = false;
            launchChooser(); // Permissions denied simply means camera/audio won't be offered.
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
            if (filePathCallback != null) {
                filePathCallback.onReceiveValue(null);
                filePathCallback = null;
            }
        }
    }

    private Uri createCameraUri() {
        ContentValues values = new ContentValues();
        String name = "IMG_" + System.currentTimeMillis() + ".jpg";
        values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        if (Build.VERSION.SDK_INT <= 28) {
            File pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
            values.put(MediaStore.Images.Media.DATA, new File(pictures, name).getAbsolutePath());
        }
        return getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE || filePathCallback == null) return;

        Uri[] results = null;
        if (resultCode == RESULT_OK) {
            if (data != null) {
                String dataString = data.getDataString();
                if (dataString != null) {
                    results = new Uri[]{Uri.parse(dataString)};
                } else {
                    ClipData clip = data.getClipData();
                    if (clip != null) {
                        results = new Uri[clip.getItemCount()];
                        for (int i = 0; i < clip.getItemCount(); i++) results[i] = clip.getItemAt(i).getUri();
                    }
                }
            }
            if (results == null && cameraUri != null) results = new Uri[]{cameraUri};
        }

        filePathCallback.onReceiveValue(results);
        filePathCallback = null;
        cameraUri = null;
    }

    // ---------- Navigation ----------

    @Override
    public void onBackPressed() {
        if (web.canGoBack()) {
            web.goBack();
            return;
        }
        if (System.currentTimeMillis() - lastBack < 2000) {
            super.onBackPressed();
            return;
        }
        lastBack = System.currentTimeMillis();
        Toast.makeText(this, "Press back again to exit", Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            View anchor = findViewById(R.id.more);
            if (anchor != null) showMenu(anchor);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        web.setWebViewClient(null);
        web.setWebChromeClient(null);
        web.destroy();
        super.onDestroy();
    }
}
