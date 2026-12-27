package semicoloncolonel.mobilestream.patches.walmart.lists

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.walmart.shared.Constants
import semicoloncolonel.mobilestream.patches.walmart.shared.setWalmartSwitches

// ─────────────────────────────────────────────────────────────────────────────
// Show hidden price details.
//
// Walmart 26.49.1 has cart messages behind settings that are off unless Walmart
// turns them on: a price that changed since you added the item, a saved item that
// dropped in price or is back in stock, and how many are left. Another setting
// takes price increases out of the price change details, and one hides when you
// last bought an item. The barcode scanner's store and online prices have one too,
// and they show only when Walmart detects that you are in a store. WalmartSwitches holds the settings and their values.
// ─────────────────────────────────────────────────────────────────────────────

@Suppress("unused")
val hiddenPriceDetailsPatch = bytecodePatch(
    name = "Show hidden price details",
    description = "Shows when the price of an item in your cart goes up or down, when an item saved for later drops " +
        "in price or is back in stock, and how many are left when stock is low. In a store, the barcode scanner can " +
        "show the store price next to the online price.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    execute {
        setWalmartSwitches()
    }
}
