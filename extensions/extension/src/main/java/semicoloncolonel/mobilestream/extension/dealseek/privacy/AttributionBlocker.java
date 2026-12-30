package semicoloncolonel.mobilestream.extension.dealseek.privacy;

import android.util.Log;

import java.net.URL;

/**
 * DealSeek: "Block DealSeek analytics & tracking", for the ad measurement the
 * app sends to its own server.
 *
 * TrackerBlocker works by host, and these requests go to DealSeek's own API, so
 * they are matched by path. A blocked request is swapped for a closed local
 * port, and the app's JavaScript gets its usual network error.
 */
@SuppressWarnings("unused")
public final class AttributionBlocker {
    private static final String TAG = "MSP-PRIVACY";

    /** A closed local port: a request sent here fails the way an offline one does. */
    private static final String BLOCKED_URL = "http://127.0.0.1:9/";

    /**
     * /attribution/ad-ids          the advertising ID and details of the device
     * /attribution/register        the AppsFlyer ID and the campaign that led to the install
     * /attribution/pending-events  ad events waiting for that AppsFlyer ID
     */
    private static final String BLOCKED_PATH = "/attribution/";

    private AttributionBlocker() {
    }

    private static boolean isBlocked(URL url) {
        String host = url.getHost().toLowerCase();
        if (!host.equals("dealseek.com") && !host.endsWith(".dealseek.com")) return false;
        if (!url.getPath().contains(BLOCKED_PATH)) return false;
        Log.i(TAG, "blocked ad measurement -> " + url.getPath());
        return true;
    }

    /** Called with the URL of each expo/fetch request. */
    public static URL filterJsRequestUrl(URL url) {
        try {
            return url != null && isBlocked(url) ? new URL(BLOCKED_URL) : url;
        } catch (Throwable ignored) {
            return url;
        }
    }

    /** Called with the URL of each React Native NetworkingModule request. */
    public static String filterJsRequestUrl(String url) {
        try {
            return url != null && isBlocked(new URL(url)) ? BLOCKED_URL : url;
        } catch (Throwable ignored) {
            return url;
        }
    }
}
