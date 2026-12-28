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

    /** Overwritten to return true by "Hide cart suggestions". */
    public static boolean hideCartSuggestions() {
        return false;
    }

    /** Overwritten to return true by "Move wishlist button". */
    public static boolean moveWishlistButton() {
        return false;
    }

    /** Overwritten to return true by "Allow text selection and zoom". */
    public static boolean allowSelection() {
        return false;
    }

    /** Overwritten to return true by "Allow text selection and zoom". */
    public static boolean allowZoom() {
        return false;
    }

    /** Overwritten by "Show library and price links" to return the user's library search address. */
    public static String libraryUrl() {
        return "";
    }

    /** Overwritten to return true by "Show library and price links". */
    public static boolean showWorldCat() {
        return false;
    }

    /** Overwritten to return true by "Show library and price links". */
    public static boolean showPrices() {
        return false;
    }

    // The cart's "Join Premium Membership" banner and "We'd love to tell you
    // about..." products, and the product page's line about Premium savings.
    private static final String CART_BANNER_ID = "6a10a636ee2abf14488e5ab6";
    private static final String CART_SUGGESTIONS_ID = "69d91f145208f55951d16dbb";
    private static final String PRODUCT_MESSAGE_ID = "69d91f145208f55951d16f1c";

    /** The product page's pictures, with the wishlist button on top. */
    private static final String PRODUCT_PICTURES_ID = "6a9858aac2e6cb824e6e3835";

    /** The product page's title, author, and price. The links go under it. */
    private static final String PRODUCT_DETAILS_ID = "69d91f145208f55951d16f77";

    private static String hideRule(String blockId) {
        return "[data-tc-selectable*=\"" + blockId + "\"]{display:none !important}";
    }

    private static final String ZOOM_SCRIPT =
            // A product page adds a second tag while it starts, and the last one counts.
            "function zoom(){document.querySelectorAll('meta[name=viewport]').forEach(function(v){"
                    + "v.content='width=device-width, initial-scale=1, minimum-scale=1, maximum-scale=5, viewport-fit=cover, user-scalable=yes'})}"
                    + "zoom();if(!window.__mspZoom&&document.head){window.__mspZoom=1;"
                    + "new MutationObserver(zoom).observe(document.head,{childList:true})}";

    // A product page names the book's ISBN only in its cover pictures, such as
    // 9781668224632_p0.jpg. The product's own pictures come before its title, and
    // suggested books come after it. The app reuses a page for another product, so
    // the links are checked after each change.
    private static final String LINKS_SCRIPT =
            "var t=0;function add(){t=0;var h=document.querySelector('[data-tc-selectable*=\"" + PRODUCT_DETAILS_ID + "\"]');"
                    + "if(!h)return;var n='';for(var i=0;i<document.images.length;i++){"
                    + "if(!(h.compareDocumentPosition(document.images[i])&2))break;"
                    + "var m=/\\/(97[89]\\d{10})_p\\d/.exec(document.images[i].src);if(m){n=m[1];break}}"
                    + "var o=document.getElementById('msp-links');if(o){if(o.dataset.n===n&&h.contains(o))return;o.remove()}"
                    + "if(!n)return;var b=document.createElement('div');b.id='msp-links';b.dataset.n=n;"
                    + "b.style.cssText='display:flex;flex-wrap:wrap;gap:8px 20px;padding:8px 16px';"
                    + "L.forEach(function(l){var a=document.createElement('a');a.textContent=l[0];"
                    + "a.style.cssText='color:#00628a;text-decoration:underline;font-size:14px;padding:6px 0';"
                    + "a.onclick=function(e){e.preventDefault();e.stopPropagation();"
                    + "Tapcart.action('screen/open',{destination:{type:'web',url:l[1].split('{isbn}').join(n),openInBrowser:true}})};"
                    + "b.appendChild(a)});h.appendChild(b)}"
                    + "new MutationObserver(function(){if(!t)t=setTimeout(add,300)})"
                    + ".observe(document.documentElement,{childList:true,subtree:true,attributes:true,attributeFilter:['src']});add();";

    private static String links() {
        StringBuilder links = new StringBuilder();
        // The patch accepts only an https address without quotes or backslashes.
        if (!libraryUrl().isEmpty()) links.append("['Find at my library','").append(libraryUrl()).append("'],");
        if (showWorldCat()) links.append("['Find in libraries','https://search.worldcat.org/search?q=bn%3A{isbn}'],");
        if (showPrices()) links.append("['Compare prices','https://www.bookfinder.com/isbn/{isbn}/'],");
        return links.toString();
    }

    /** Called from the web view clients' onPageFinished and doUpdateVisitedHistory. */
    public static void onPage(WebView view, String url) {
        try {
            if (view == null || url == null) return;
            String host = Uri.parse(url).getHost();
            if (host == null || !host.equalsIgnoreCase("tapcart.studio")) return;
            // The app loads its pages ahead of time and fills them later, so
            // the rules are added to every page, whatever it shows. A page can
            // also drop them while it starts, so each call adds what is missing.
            String css = (hideCartBanner() ? hideRule(CART_BANNER_ID) : "")
                    + (hideCartSuggestions() ? hideRule(CART_SUGGESTIONS_ID) : "")
                    + (hideProductMessage() ? hideRule(PRODUCT_MESSAGE_ID) : "")
                    + (moveWishlistButton() ? "[data-tc-selectable*=\"" + PRODUCT_PICTURES_ID
                    + "\"] div[style*=\"right: 55px\"]{right:24px !important}" : "")
                    + (allowSelection() ? "body,body *:not(button):not(button *)"
                    + "{-webkit-user-select:text !important;user-select:text !important}" : "")
                    // The pages allow only panning, which turns pinching off. The picture
                    // slider must still get sideways swipes itself.
                    + (allowZoom() ? "body{touch-action:manipulation !important}"
                    + ".touch-pan-y{touch-action:pan-y pinch-zoom !important}" : "")
                    // The pages call themselves dark along with the phone, although their
                    // colors stay light. Android darkens only a page that says it is light.
                    + (BarnesNobleSettings.canDarken() ? ":root{color-scheme:light !important}"
                    // This button's gradient stays light, so its icon must stay dark.
                    + "[aria-label=\"Quick add to cart\"]{color-scheme:only light !important}" : "");
            String links = links();
            String script = (css.isEmpty() ? "" : "if(!document.getElementById('msp-style')){var s=document.createElement('style');"
                    + "s.id='msp-style';s.textContent='" + css + "';(document.head||document.documentElement).appendChild(s)}")
                    + (allowZoom() ? ZOOM_SCRIPT : "")
                    + (links.isEmpty() ? "" : "if(!window.__mspLinks){window.__mspLinks=1;var L=[" + links + "];" + LINKS_SCRIPT + "}");
            if (script.isEmpty()) return;
            view.evaluateJavascript("(function(){" + script + "})();", null);
        } catch (Throwable t) {
            Log.w(TAG, "could not change a page", t);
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
