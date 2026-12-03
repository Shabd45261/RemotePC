package com.apptools.youtubeweb;

import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Blocks ad / tracking hosts at the WebView network layer. */
final class AdBlocker {

    // googlevideo.com is intentionally NOT blocked: it serves real video content.
    private static final Set<String> BLOCKED_HOSTS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            // YouTube ads and tracking
            "doubleclick.net",
            "googleadservices.com",
            "googlesyndication.com",
            "googleadexchange.com",
            "google-analytics.com",
            "googletagmanager.com",
            "admob.com",
            "adservice.google.com",
            "adgoogle.com",
            "adnxs.com",
            "amazon-adsystem.com",
            "scorecardresearch.com",
            "quantserve.com",
            "crashlytics.com",
            "fabric.io",
            "ads-twitter.com",
            "taboola.com",
            "outbrain.com",
            "popads.net",
            "popunder.net",
            // Additional YouTube ad hosts
            "youtube.com/ads",
            "googlevideo.com",
            "ssl.google.com",
            "www.google.com",
            "pagead2.googlesyndication.com",
            "adview.googlesyndication.com",
            "imasdk.googleapis.com",
            "pubads.g.doubleclick.net",
            "adstrad.g.doubleclick.net",
            "google.com/ads",
            "google.com/youtube/ads",
            "doubleclick.net/dfas",
            "stats.g.doubleclick.net",
            "www.google-analytics.com/yt",
            "yt3.ggpht.com/ads"
    )));

    private AdBlocker() {
    }

    static boolean isBlocked(String url) {
        if (url == null) return false;
        try {
            String host = android.net.Uri.parse(url).getHost();
            if (host == null) return false;
            host = host.toLowerCase(Locale.US);
            for (String blocked : BLOCKED_HOSTS) {
                if (host.equals(blocked) || host.endsWith("." + blocked)) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    static WebResourceResponse emptyResponse() {
        return new WebResourceResponse("text/plain", "UTF-8",
                new ByteArrayInputStream("".getBytes(StandardCharsets.UTF_8)));
    }
}
