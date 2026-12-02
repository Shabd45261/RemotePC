package com.apptools.youtubeweb;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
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
import android.os.Message;
import android.view.KeyEvent;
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

/** Full-screen YouTube wrapper: ad blocking, background playback, quality cap, fullscreen. */
public class MainActivity extends Activity {

    private static final String HOME_URL = "https://www.youtube.com/";
    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 10; Pixel 4) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";

    private static final String PLAYER_JS =
            "(function(){"
          + "window.__ytPlay=function(){var v=document.querySelector('video');"
          + "if(v){v.muted=false;var p=v.play();if(p&&p.catch)p.catch(function(){});}};"
          + "window.__ytPause=function(){var v=document.querySelector('video');if(v)v.pause();};"
          + "window.__ytToggle=function(){var v=document.querySelector('video');"
          + "if(v){if(v.paused)window.__ytPlay();else v.pause();}};"
          + "})();";

    private static final String VISIBILITY_JS =
            "(function(){"
          + "try{Object.defineProperty(document,'visibilityState',"
          + "{get:function(){return 'visible';},configurable:true});}catch(e){}"
          + "try{Object.defineProperty(document,'hidden',"
          + "{get:function(){return false;},configurable:true});}catch(e){}"
          + "try{document.dispatchEvent(new Event('visibilitychange'));}catch(e){}"
          + "})();";

    private static final String DARK_JS =
            "(function(){"
          + "try{var om=window.matchMedia;window.matchMedia=function(q){"
          + "if(/prefers-color-scheme:\\s*dark/.test(q))return {matches:true,media:q,"
          + "addListener:function(){},removeListener:function(){},"
          + "addEventListener:function(){},removeEventListener:function(){}};"
          + "return om.call(this,q);};}catch(e){}"
          + "try{var st=document.createElement('style');st.type='text/css';"
          + "st.textContent='html,body{background:#000!important;color:#eee!important;}';"
          + "(document.head||document.documentElement).appendChild(st);}catch(e){}"
          + "})();";

    /**
     * All in-page behaviour in one install script.
     * __AGGRESSIVE__ -> true/false, __YT_QUALITY__ -> 'hd720' or ''.
     */
    private static final String BOOT_JS_TEMPLATE =
            "(function(){"
            // 1. Tap feedback + promotion hiding
          + "var st=document.createElement('style');st.type='text/css';"
          + "st.textContent='video,a,button,[role=button],input,textarea{-webkit-tap-highlight-color:transparent!important;} "
          + "video{-webkit-user-select:none!important;} "
          + "a:active,button:active,[role=button]:active,.ytp-button:active{opacity:.65!important;} "
          + "ytd-app-promotion-renderer,ytm-app-promotion-renderer,.ytm-app-promotion{display:none!important;}';"
          + "(document.head||document.documentElement).appendChild(st);"
            // 2. Hide the Open in app buttons / bars
          + "window.__ytHideApp=function(){"
          + "var re=/open in app|open app|get the app|download the app|watch in the app|install the app|open in the youtube app/i;"
          + "var a=document.querySelectorAll('a,button,div,span,yt-formatted-string,paper-button');"
          + "for(var i=0;i<a.length;i++){var e=a[i];if(e.children.length>2)continue;"
          + "var t=(e.textContent||'').trim();if(!t||t.length>120||!re.test(t))continue;"
          + "var n=e,p=e.parentElement;if(p&&p.children.length<=2&&((p.textContent||'').trim().length)<=140)n=p;"
          + "n.style.setProperty('display','none','important');}"
          + "};__ytHideApp();"
            // 3. Strip ads out of YouTube's player-response JSON before the player reads it
          + "(function(){try{var of=window.fetch;if(!of)return;window.fetch=function(){var a=arguments;"
          + "return of.apply(this,a).then(function(r){"
          + "var u=(typeof a[0]==='string')?a[0]:(a[0]&&a[0].url)||'';"
          + "if(u.indexOf('youtubei/v1/player')<0)return r;"
          + "return r.clone().json().then(function(j){"
          + "if(j){j.playerAds=[];j.adPlacements=[];if(j.adBreak)delete j.adBreak;}"
          + "return new Response(JSON.stringify(j),{status:r.status,statusText:r.statusText,headers:r.headers});"
          + "}).catch(function(){return r;});});};}catch(e){}})();"
            // 4. Cap playback quality (works for normal videos and Shorts)
          + "window.__ytCap=function(){var q=__YT_QUALITY__;if(!q)return;"
          + "var es=document.querySelectorAll('ytd-player,shorts-player,ytd-shorts-player-renderer,#player');"
          + "for(var i=0;i<es.length;i++){try{var p=es[i].getPlayer&&es[i].getPlayer();"
          + "if(p){try{p.setPlaybackQualityRange(q,q);}catch(e){}"
          + "try{p.setPlaybackQuality(q);}catch(e){}}}catch(e){}}};"
          + "window.__ytCap();setInterval(window.__ytCap,1500);"
            // 5. In-feed ad removal as nodes appear
          + "var sel='ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,ytd-display-ad-renderer,"
          + "ytd-ad-slot-betting-renderer,ytd-inline-survey-renderer,ytd-promoted-sparkles-web-renderer';"
          + "var as=document.createElement('style');as.type='text/css';as.textContent=sel+'{display:none!important;}';"
          + "(document.head||document.documentElement).appendChild(as);"
          + "function kill(n){if(!n||n.nodeType!==1)return;"
          + "try{if(n.matches&&n.matches(sel)){n.remove();return;}}catch(e){}"
          + "try{var l=n.querySelectorAll(sel);for(var i=0;i<l.length;i++)l[i].remove();}catch(e){}}"
          + "var busy=false;try{new MutationObserver(function(ms){if(busy)return;busy=true;"
          + "setTimeout(function(){for(var i=0;i<ms.length;i++){var a=ms[i].addedNodes;"
          + "for(var j=0;j<a.length;j++)kill(a[j]);}__ytHideApp();busy=false;},200);})"
          + ".observe(document.documentElement||document.body,{childList:true,subtree:true});}catch(e){}"
            // 6. Skip / one-time seek past a pre-roll ad (no repeated seek loop)
          + "var adOpen=false,seekDone=false,tries=0;"
          + "setInterval(function(){var v=document.querySelector('video');"
          + "var ad=document.querySelector('.ad-showing');"
          + "if(ad&&v){if(!adOpen){adOpen=true;seekDone=false;tries=0;}"
          + "var b=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,"
          + ".ytp-ad-skip-button-text,.ytp-ad-skip-button-icon-only');"
          + "if(b){try{b.click();}catch(e){}}"
          + "if(__AGGRESSIVE__&&!seekDone&&++tries>3){seekDone=true;"
          + "setTimeout(function(){var v2=document.querySelector('video');"
          + "if(v2&&document.querySelector('.ad-showing')){"
          + "try{v2.currentTime=(v2.duration&&isFinite(v2.duration))?"
          + "Math.max(0,v2.duration-0.25):Math.min(v2.currentTime+30,300);}catch(e){}"
          + "}},300);}"
          + "}else{adOpen=false;seekDone=false;tries=0;}},400);"
          + "})();";

    private static final int REQ_FILE = 1001;
    private static final int REQ_NOTIF = 1002;

    private WebView web;
    private ProgressBar progress;
    private View splash;
    private FrameLayout fullscreenContainer;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private int previousOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private AlertDialog popupDialog;

    private ValueCallback<Uri[]> filePathCallback;
    private boolean splashGone = false;
    private long lastBack = 0;
    private boolean adBlockEnabled = true;
    private boolean backgroundEnabled = true;
    private boolean aggressiveAds = true;
    private boolean qualityCap = true;
    private boolean darkMode = true;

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
        fullscreenContainer = findViewById(R.id.fullscreen_container);
        progress.setMax(100);

        adBlockEnabled = Prefs.isAdBlock(this);
        backgroundEnabled = Prefs.isBackground(this);
        aggressiveAds = Prefs.isAggressive(this);
        qualityCap = Prefs.isQualityCap(this);
        darkMode = Prefs.isDark(this);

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

    private boolean receiverRegistered = false;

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
        s.setUserAgentString(MOBILE_UA);
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                s.setForceDark(darkMode ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
            } catch (Exception ignored) { }
        }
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
            @Override
            public void onPageStarted(WebView v, String url, Bitmap favicon) {
                progress.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                progress.setVisibility(View.GONE);
                runJs(PLAYER_JS);
                runJs(VISIBILITY_JS);
                if (darkMode) runJs(DARK_JS);
                runJs(bootJs());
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
            public boolean onCreateWindow(final WebView view, boolean isDialog,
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
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, String url) {
                        return handleUrl(url);
                    }

                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        return handleUrl(r.getUrl().toString());
                    }

                    @Override
                    public void onPageFinished(WebView v, String url) {
                        String title = v.getTitle();
                        dialog.setTitle(title != null && title.length() > 80
                                ? title.substring(0, 80) : title);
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

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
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

            @Override
            public void onHideCustomView() {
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

    private void applyImmersiveMode(boolean on) {
        View decor = getWindow().getDecorView();
        if (on) {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                  | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                  | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                  | View.SYSTEM_UI_FLAG_FULLSCREEN
                  | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        } else {
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    private String bootJs() {
        return BOOT_JS_TEMPLATE
                .replace("__AGGRESSIVE__", aggressiveAds ? "true" : "false")
                .replace("__YT_QUALITY__", qualityCap ? "'hd720'" : "''");
    }

    private void runJs(String script) {
        try { web.evaluateJavascript(script, null); } catch (Exception ignored) { }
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

    private void showMenu(View anchor) {
        PopupMenu pm = new PopupMenu(this, anchor);
        pm.getMenu().add("Background playback: " + (backgroundEnabled ? "ON" : "OFF"));
        pm.getMenu().add("Ad blocker: " + (adBlockEnabled ? "ON" : "OFF"));
        pm.getMenu().add("Aggressive ad skip: " + (aggressiveAds ? "ON" : "OFF"));
        pm.getMenu().add("Quality cap 720p: " + (qualityCap ? "ON" : "OFF"));
        pm.getMenu().add("Dark mode: " + (darkMode ? "ON" : "OFF"));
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
            } else if (title.startsWith("Aggressive ad skip")) {
                aggressiveAds = !aggressiveAds;
                Prefs.setAggressive(this, aggressiveAds);
                Toast.makeText(this, "Aggressive ad skip " + (aggressiveAds ? "on" : "off")
                        + " — reload to apply", Toast.LENGTH_SHORT).show();
            } else if (title.startsWith("Quality cap")) {
                qualityCap = !qualityCap;
                Prefs.setQualityCap(this, qualityCap);
                Toast.makeText(this, "Quality cap " + (qualityCap ? "on (720p)" : "off")
                        + " — reload to apply", Toast.LENGTH_SHORT).show();
            } else if (title.startsWith("Dark mode")) {
                darkMode = !darkMode;
                Prefs.setDark(this, darkMode);
                if (Build.VERSION.SDK_INT >= 29) {
                    try {
                        web.getSettings().setForceDark(darkMode
                                ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
                    } catch (Exception ignored) { }
                }
                Toast.makeText(this, "Dark mode " + (darkMode ? "on" : "off"), Toast.LENGTH_SHORT).show();
                web.reload();
            } else if (title.equals("Reload")) {
                web.reload();
            } else if (title.equals("Clear cache & cookies")) {
                web.clearCache(true);
                CookieManager.getInstance().removeAllCookies(null);
                web.reload();
            } else if (title.equals("About")) {
                Toast.makeText(this, "YouTube Web wrapper 1.4\nDark mode, ads blocked, quality capped",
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
        if (customView != null) {
            web.getWebChromeClient().onHideCustomView();
            return;
        }
        if (popupDialog != null && popupDialog.isShowing()) {
            popupDialog.dismiss();
            return;
        }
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
        if (popupDialog != null && popupDialog.isShowing()) popupDialog.dismiss();
        stopService(new Intent(this, PlaybackService.class));
        web.setWebViewClient(null);
        web.setWebChromeClient(null);
        web.destroy();
        super.onDestroy();
    }
}
