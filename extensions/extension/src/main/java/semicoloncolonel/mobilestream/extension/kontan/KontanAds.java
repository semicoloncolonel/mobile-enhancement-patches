package semicoloncolonel.mobilestream.extension.kontan;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

/**
 * Kontan (Flutter), "Skip ads". The google_mobile_ads plugin calls this
 * instead of loadAd on its banner views. No ad is requested, and the view's
 * own listener is told that the ad loaded, so the app replaces its grey
 * loading box with the view, which is empty.
 *
 * The Google Mobile Ads classes are not visible here at compile time, so they
 * are reached by reflection.
 */
@SuppressWarnings("unused")
public final class KontanAds {
    private static final String TAG = "MSP-KontanAds";

    private KontanAds() {
    }

    public static void skipLoad(final Object adView, Object request) {
        if (adView == null) return;
        // A real answer comes after loadAd has returned, so this one does too.
        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                reportLoaded(adView);
            }
        });
    }

    private static void reportLoaded(Object adView) {
        try {
            Object listener = adView.getClass().getMethod("getAdListener").invoke(adView);
            if (listener == null) return;
            Class.forName("com.google.android.gms.ads.AdListener").getMethod("onAdLoaded").invoke(listener);
        } catch (Throwable t) {
            Log.w(TAG, "reportLoaded failed", t);
        }
    }
}
