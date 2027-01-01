package semicoloncolonel.mobilestream.extension.accuweather;

import android.net.Uri;
import android.util.Log;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.Locale;

import semicoloncolonel.mobilestream.extension.shared.privacy.TrackerBlocker;

/**
 * AccuWeather: "Block ads", "Hide premium upsells", and the web part of "Block
 * AccuWeather analytics & tracking". The app's screens are pages of
 * accuweather.com, so ads and trackers are refused as the page asks for them,
 * and leftover slots and upsells are hidden with a style sheet.
 *
 * <p>Each switch is off until its patch turns it on.
 */
@SuppressWarnings("unused")
public final class AccuWeatherWebFilter {
    private static final String TAG = "MSP-AW";

    /** Ad networks. A host matches if it equals one of these or ends with it. */
    private static final String[] AD_HOSTS = {
            "3lift.com", "adnxs.com", "adsrvr.org", "ttdcdn.org", "amazon-adsystem.com", "casalemedia.com",
            "criteo.com", "criteo.net", "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "googletagservices.com", "adtrafficquality.google", "indexww.com", "media.net", "openx.net", "pubmatic.com",
            "rubiconproject.com", "sharethrough.com", "smartadserver.com", "ssp.yahoo.com", "taboola.com",
            "outbrain.com", "teads.tv", "33across.com", "lijit.com", "adsafeprotected.com", "doubleverify.com",
            "moatads.com",
    };

    /**
     * Raine is AccuWeather's own tracking, RapidEdge times the ad auctions, and
     * Ketch shows the cookie prompt. Without Ketch the page keeps its default,
     * which is targeted advertising off.
     */
    private static final String[] TRACKER_HOSTS = {
            "raine.accuweather.com", "rapidedge.io", "ketchcdn.com", "ketchjs.com",
    };

    private static final String AD_STYLE =
            ".ad,.oop-ad,.interstitial-ad,.hourly-list__ad,.daily__sticky-ad,.maps-page__ad"
                    + "{display:none!important}";

    private static final String UPSELL_STYLE =
            ".location-search-link-wrapper__upsell-pill,.upsell-top-banner,.upsell-bottom-banner,"
                    + ".lifestyle-list__category:has(>.upsell),.flyout-menu .feedback-cta,"
                    + ".flyout-menu button.external-link{display:none!important}";

    /**
     * Presses the purchase page's own X, so the app goes on as if you had
     * closed it. The page is covered meanwhile, but only for a few seconds, in
     * case the X is not found.
     */
    private static final String CLOSE_PURCHASE_PAGE =
            "if(location.pathname==='/account/upsell'&&!window.mspClosing){window.mspClosing=1;"
                    + "var c=document.createElement('div');c.style.cssText='position:fixed;inset:0;z-index:2147483647;"
                    + "background:#111318';document.documentElement.appendChild(c);var n=0;"
                    + "var t=setInterval(function(){var x=document.querySelector('svg.close');"
                    + "if(x)x.dispatchEvent(new MouseEvent('click',{bubbles:true}));"
                    + "if(++n>=20||location.pathname!=='/account/upsell'){clearInterval(t);"
                    + "c.remove();}},250);}";

    private AccuWeatherWebFilter() {
    }

    /** Overwritten by the patch. */
    public static boolean blockAds() {
        return false;
    }

    /** Overwritten by the patch. */
    public static boolean blockTrackers() {
        return false;
    }

    /** Overwritten by the patch. */
    public static boolean hideUpsells() {
        return false;
    }

    /** Called when a page first paints and when it finishes loading. */
    public static void onPage(WebView view, String url) {
        try {
            String host = url == null ? null : Uri.parse(url).getHost();
            if (host == null || !(host.equals("accuweather.com") || host.endsWith(".accuweather.com"))) return;
            String style = (blockAds() ? AD_STYLE : "") + (hideUpsells() ? UPSELL_STYLE : "");
            if (style.isEmpty()) return;
            view.evaluateJavascript("(function(){if(!document.getElementById('msp-style')){"
                    + "var s=document.createElement('style');s.id='msp-style';s.textContent='" + style + "';"
                    + "document.head.appendChild(s);}" + (hideUpsells() ? CLOSE_PURCHASE_PAGE : "") + "})()", null);
        } catch (Exception ex) {
            Log.w(TAG, "page not filtered: " + ex);
        }
    }

    /** An empty response for an ad or tracker, or null to load the request. */
    public static WebResourceResponse intercept(WebResourceRequest request) {
        try {
            if (request == null || request.isForMainFrame()) return null;
            String host = request.getUrl().getHost();
            if (host == null) return null;
            host = host.toLowerCase(Locale.ROOT);
            if ((blockAds() && matches(host, AD_HOSTS)) || (blockTrackers() && matches(host, TRACKER_HOSTS))) {
                return new WebResourceResponse("text/plain", "utf-8", 204, "No Content",
                        Collections.singletonMap("Access-Control-Allow-Origin", "*"),
                        new ByteArrayInputStream(new byte[0]));
            }
            return blockTrackers() ? TrackerBlocker.blockWebRequest(request) : null;
        } catch (Exception ex) {
            return null;
        }
    }

    private static boolean matches(String host, String[] domains) {
        for (String domain : domains) {
            if (host.equals(domain) || host.endsWith("." + domain)) return true;
        }
        return false;
    }
}
