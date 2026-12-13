package semicoloncolonel.mobilestream.extension.walmart;

import android.util.Log;

/**
 * Collapses the deals banner row at the bottom of a Walmart deal list.
 *
 * Adapted from Mlkem's Walmart Canada patches (GPL-3.0), ChecklistTools.hidePromotionHolder:
 * https://github.com/Mlkem/Morphe/blob/f12eeb8/extensions/canada/src/main/java/app/canada/walmart/ChecklistTools.java
 * Changed for Walmart US: the holder is the banner row's own view holder, so the
 * row stays collapsed for as long as it exists.
 */
@SuppressWarnings("unused")
public final class ListDealsBanner {
    private static final String TAG = "MSP-Walmart";

    private ListDealsBanner() {
    }

    /** Injection point: the end of the banner delegate's bind, with its view holder. */
    public static void hide(Object holder) {
        try {
            WalmartViews.collapse(WalmartViews.itemView(holder));
        } catch (Throwable t) {
            Log.w(TAG, "could not hide the list deals banner: " + t);
        }
    }
}
