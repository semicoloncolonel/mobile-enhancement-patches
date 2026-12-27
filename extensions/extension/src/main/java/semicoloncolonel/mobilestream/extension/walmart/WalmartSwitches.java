package semicoloncolonel.mobilestream.extension.walmart;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Walmart's own settings that Show hidden price details turns on or off. */
@SuppressWarnings("unused")
public final class WalmartSwitches {
    private static final Set<String> ON = new HashSet<>(Arrays.asList(
            "cart.priceChange.enabled",
            "cart.saveForLater.priceDrop.enabled",
            "cart.saveForLater.backInStock.enabled",
            "cart.lowInventoryBadging.enabled",
            // The scanned product's store and online prices, when Walmart detects that you are in a store.
            "feature.scanner.barcode.dualpricing.enabled"));

    private static final Set<String> OFF = new HashSet<>(Arrays.asList(
            "cart.priceChange.hideIncrease.enabled",
            "item.previouslyPurchasedBadge.hidden.enabled"));

    private WalmartSwitches() {
    }

    /** Injection point: 1 for a setting to turn on, 0 for one to turn off, and -1 for any other. */
    public static int value(String key) {
        return ON.contains(key) ? 1 : OFF.contains(key) ? 0 : -1;
    }
}
