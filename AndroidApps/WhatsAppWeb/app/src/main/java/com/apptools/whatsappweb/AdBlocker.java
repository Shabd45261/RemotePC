package com.apptools.whatsappweb;

import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Blocks requests to known ad / tracking hosts at the WebView network layer. */
final class AdBlocker {

    private static final Set<String> BLOCKED_HOSTS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            // WhatsApp ads and tracking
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
            "bitcoinadvertising.com",
            // Additional WhatsApp ad hosts
            "www.whatsapp.com/ads",
            "apiwhatsapp.com/ads",
            "graph.facebook.com/ads",
            "connect.facebook.net/ads",
            "www.facebook.com/ads",
            "www.facebook.com/tr",
            "www.whatsapp.net/ads"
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
