package com.apptools.youtubeweb;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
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
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.Toast;

/** Full-screen YouTube wrapper with background playback and ad blocking. */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://www.youtube.com/";
    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 10; Pixel 4) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";

    // Installs tiny helper functions used by the notification controls.
    private static final String PLAYER_JS =
            "(function(){"
          + "window.__ytPlay=function(){var v=document.querySelector('video');"
          + "if(v){v.muted=false;var p=v.play();if(p&&p.catch)p.catch(function(){});}};"
          + "window.__ytPause=function(){var v=document.querySelector('video');if(v)v.pause();};"
          + "window.__ytToggle=function(){var v=document.querySelector('video');"
          + "if(v){if(v.paused)window.__ytPlay();else v.pause();}};"
          + "})();";

    // Keeps YouTube from pausing itself when the app goes to the background.
    private static final String VISIBILITY_JS =
            "(function(){"
          + "try{Object.defineProperty(document,'visibilityState',"
          + "{get:function(){return 'visible';},configurable:true});}catch(e){}"
          + "try{Object.defineProperty(document,'hidden',"
          + "{get:function(){return false;},configurable:true});}catch(e){}"
          + "try{document.dispatchEvent(new Event('visibilitychange'));}catch(e){}"
          + "})();";

    // Removes the blue tap highlight and hides / skips YouTube ads.
    private static final String UI_AND_AD_JS =
            "(function(){"
          + "var s=document.createElement('style');s.type='text/css';"
          + "s.textContent='"
          + "*{ -webkit-tap-highlight-color: rgba(0,0,0,0) !important; }"
          + "a:active,button:active,[role=button]:active,.ytp-button:active{opacity:.65 !important;}"
          + ".ytp-ad-overlay-container,.ytp-ad-text,.ytp-ad-player-overlay,.ytp-ad-image-overlay,"
          + "ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,ytd-display-ad-renderer,"
          + "#ad-container,.ad-container{display:none !important;}';"
          + "(document.head||document.documentElement).appendChild(s);"
          + "window.__ytAdTimer=setInterval(function(){"
          + "var v=document.querySelector('video');"
          + "var ad=document.querySelector('.ad-showing');"
          + "if(ad&&v){"
          + "try{if(v.duration&&isFinite(v.duration))v.currentTime=v.duration;}catch(e){}"
          + "var b=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,"
          + ".ytp-ad-skip-button-text,.ytp-ad-skip-button-icon-only');"
          + "if(b)b.click();"
          + "}"
          + "},400);"
          + "})();";

    private static final int REQ_FILE = 1001;
    private static final int REQ_NOTIF = 1002;

    private WebView web;
    private ProgressBar progress;
    private View splash;
    private ValueCallback<Uri[]> filePathCallback;
    private boolean splashGone = false;
    private long lastBack = 0;
    private boolean adBlockEnabled = true;
    private boolean backgroundEnabled = true;
    private boolean receiverRegistered = false;

    private final BroadcastReceiver controlReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent != null ? intent.getStringExtra("action") : null;
            if ("play".equals(action) || "resume".equals(action)) runJs("window.__ytPlay&&window.__ytPlay();");
            else if ("pause".equals(action)) runJs("window.__ytPause&&window.__ytPause();");
            else if ("toggle".equals(action)) runJs("window.__ytToggle&&window.__ytToggle();");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        web = findViewById(R.id.webview);
        progress = findViewById(R.id.progress);
        splash = findViewById(R.id.splash);
        progress.setMax(100);

        adBlockEnabled = Prefs.isAdBlock(this);
        backgroundEnabled = Prefs.isBackground(this);

        registerControlReceiver();
        requestNotificationPermissionIfNeeded();
        setupWebView();
        web.loadUrl(HOME_URL);

        findViewById(R.id.more).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(v); }
        });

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

    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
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
        s.setUserAgentString(MOBILE_UA);

        web.setBackgroundColor(Color.WHITE);
        web.setLayerType(View.LAYER_TYPE_HARDWARE, null);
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
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                progress.setVisibility(View.GONE);
                runJs(PLAYER_JS);
                runJs(VISIBILITY_JS);
                if (adBlockEnabled) runJs(UI_AND_AD_JS);
                else runJs(UI_ONLY_JS);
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
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try { request.grant(request.getResources()); }
                        catch (Exception ignored) { request.deny(); }
                    }
                });
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                filePathCallback = cb;
                try {
                    Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("image/*");
                    startActivityForResult(Intent.createChooser(intent, "Choose file"), REQ_FILE);
                } catch (Exception e) {
                    cb.onReceiveValue(null);
                    filePathCallback = null;
                }
                return true;
            }
        });
    }

    private static final String UI_ONLY_JS =
            "(function(){var s=document.createElement('style');s.type='text/css';"
          + "s.textContent='*{ -webkit-tap-highlight-color: rgba(0,0,0,0) !important; }"
          + "a:active,button:active,[role=button]:active,.ytp-button:active{opacity:.65 !important;}';"
          + "(document.head||document.documentElement).appendChild(s);})();";

    private void runJs(String script) {
        try { web.evaluateJavascript(script, null); } catch (Exception ignored) { }
    }

    private boolean handleUrl(String url) {
        if (url == null) return false;
        if (url.startsWith("http://") || url.startsWith("https://")) return false;
        // Let the OS handle external schemes (mailto:, tel:, intent:, youtube: ...).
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

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add("Background playback: " + (backgroundEnabled ? "ON" : "OFF"));
        pm.getMenu().add("Ad blocker: " + (adBlockEnabled ? "ON" : "OFF"));
        pm.getMenu().add("Reload");
        pm.getMenu().add("Clear cache & cookies");
        pm.getMenu().add("About");
        pm.setOnMenuItemClickListener(item -> {
            String title = item.getTitle().toString();
            if (title.startsWith("Background playback")) {
                backgroundEnabled = !backgroundEnabled;
                Prefs.setBackground(this, backgroundEnabled);
                if (!backgroundEnabled) stopService(new Intent(this, PlaybackService.class));
                Toast.makeText(this, "Background playback " + (backgroundEnabled ? "on" : "off"),
                        Toast.LENGTH_SHORT).show();
            } else if (title.startsWith("Ad blocker")) {
                adBlockEnabled = !adBlockEnabled;
                Prefs.setAdBlock(this, adBlockEnabled);
                Toast.makeText(this, "Ad blocker " + (adBlockEnabled ? "on" : "off"), Toast.LENGTH_SHORT).show();
                web.reload();
            } else if (title.equals("Reload")) {
                web.reload();
            } else if (title.equals("Clear cache & cookies")) {
                web.clearCache(true);
                CookieManager.getInstance().removeAllCookies(null);
                web.reload();
            } else if (title.equals("About")) {
                Toast.makeText(this, "YouTube Web wrapper 1.0\nBackground playback + ad blocker",
                        Toast.LENGTH_LONG).show();
            }
            return true;
        });
        pm.show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (backgroundEnabled) {
            // Ask the page whether a video is actually playing before starting the service.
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

    @Override
    protected void onResume() {
        super.onResume();
        stopService(new Intent(this, PlaybackService.class));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_FILE || filePathCallback == null) return;
        Uri[] results = null;
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            results = new Uri[]{data.getData()};
        }
        filePathCallback.onReceiveValue(results);
        filePathCallback = null;
    }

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
        if (receiverRegistered) {
            unregisterReceiver(controlReceiver);
            receiverRegistered = false;
        }
        stopService(new Intent(this, PlaybackService.class));
        web.setWebViewClient(null);
        web.setWebChromeClient(null);
        web.destroy();
        super.onDestroy();
    }
}
