package semicoloncolonel.mobilestream.extension.barnesnoble;

import android.net.Uri;
import android.util.Log;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import java.io.ByteArrayInputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import semicoloncolonel.mobilestream.extension.shared.privacy.TrackerBlocker;

/**
 * Barnes & Noble (258): filter for the app's web pages and JavaScript requests.
 *
 * Every screen of the app is a web page in React Native's web view, most of
 * them from tapcart.studio. A page is a list of blocks, and each block sits in
 * an element whose data-tc-selectable attribute holds the block's ID.
 * {@link #onPage} hides a block by its ID. The IDs come from the store's pages,
 * not from the app, so the store can change one at any time.
 *
 * Every switch is off until a patch overwrites it to return true.
 */
@SuppressWarnings("unused")
public final class BarnesNobleWebFilter {
    private static final String TAG = "MSP-BN";
    private static final String BLOCKED_URL = "http://127.0.0.1:9/";

    /** LaunchDarkly's usage events. Its other hosts deliver the app's feature flags. */
    private static final String FLAG_EVENTS_HOST = "events.launchdarkly.com";

    /** Google Tag Manager, on the pages of www.barnesandnoble.com. */
    private static final String TAG_MANAGER_HOST = "www.googletagmanager.com";

    /** Cloudflare's page-load measurements. */
    private static final String PAGE_BEACON_HOST = "static.cloudflareinsights.com";

    private static final Set<String> logged = Collections.synchronizedSet(new HashSet<>());

    private BarnesNobleWebFilter() {
    }

    /** Overwritten to return true by "Block Barnes & Noble analytics & tracking". */
    public static boolean blockTrackers() {
        return false;
    }

    /** Overwritten to return true by "Hide Premium promotions". */
    public static boolean hideCartBanner() {
        return false;
    }

    /** Overwritten to return true by "Hide Premium promotions". */
    public static boolean hideProductMessage() {
        return false;
    }

    // The cart's "Join Premium Membership" banner, and the product page's line
    // about Premium savings. The app loads its pages ahead of time and fills
    // them later, so the rule is added to every page, whatever it shows.
    private static final String CART_BANNER_ID = "6a10a636ee2abf14488e5ab6";
    private static final String PRODUCT_MESSAGE_ID = "69d91f145208f55951d16f1c";

    private static String hideRule(String blockId) {
        return "[data-tc-selectable*=\"" + blockId + "\"]{display:none !important}";
    }

    /** Called from the web view clients' onPageFinished and doUpdateVisitedHistory. */
    public static void onPage(WebView view, String url) {
        try {
            if (view == null || url == null) return;
            String host = Uri.parse(url).getHost();
            if (host == null || !host.equalsIgnoreCase("tapcart.studio")) return;
            String css = (hideCartBanner() ? hideRule(CART_BANNER_ID) : "")
                    + (hideProductMessage() ? hideRule(PRODUCT_MESSAGE_ID) : "");
            if (css.isEmpty()) return;
            view.evaluateJavascript("(function(){if(document.getElementById('msp-hide'))return;"
                    + "var s=document.createElement('style');s.id='msp-hide';s.textContent='" + css + "';"
                    + "(document.head||document.documentElement).appendChild(s);})();", null);
        } catch (Throwable t) {
            Log.w(TAG, "could not hide promotions", t);
        }
    }

    private static boolean isTracker(String host, String path) {
        return blockTrackers() && (TrackerBlocker.isBlocked(host, path)
                || host.equals(FLAG_EVENTS_HOST) || host.equals(TAG_MANAGER_HOST)
                || host.equals(PAGE_BEACON_HOST));
    }

    private static void log(String host, String path) {
        if (logged.add(host + path)) Log.i(TAG, "blocked tracker -> " + host + path);
    }

    /** Called from the web view clients' added shouldInterceptRequest. Null lets the request through. */
    public static WebResourceResponse intercept(WebResourceRequest request) {
        try {
            if (request == null || request.getUrl() == null) return null;
            Uri url = request.getUrl();
            String host = url.getHost() == null ? "" : url.getHost().toLowerCase();
            String path = url.getPath() == null ? "" : url.getPath();
            if (request.isForMainFrame() || !isTracker(host, path)) return null;
            log(host, path);
            return new WebResourceResponse("application/json", StandardCharsets.UTF_8.name(), 404, "Not Found",
                    Collections.singletonMap("Access-Control-Allow-Origin", "*"),
                    new ByteArrayInputStream(new byte[0]));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Called from React Native's NetworkingModule. A blocked request goes to a closed local port. */
    public static String filterJsRequestUrl(String url) {
        try {
            if (url == null) return null;
            URL parsed = new URL(url);
            String host = parsed.getHost() == null ? "" : parsed.getHost().toLowerCase();
            String path = parsed.getPath() == null ? "" : parsed.getPath();
            if (!isTracker(host, path)) return url;
            log(host, path);
            return BLOCKED_URL;
        } catch (Throwable ignored) {
            // Not an http(s) URL: React Native handles those itself.
            return url;
        }
    }

    /** Called from expo/fetch. */
    public static URL filterJsRequestUrl(URL url) {
        try {
            if (url != null && BLOCKED_URL.equals(filterJsRequestUrl(url.toString()))) return new URL(BLOCKED_URL);
        } catch (Throwable ignored) {
            // Leave the request as it is.
        }
        return url;
    }
}
