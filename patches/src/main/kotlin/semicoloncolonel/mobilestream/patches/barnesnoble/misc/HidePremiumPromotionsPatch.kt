package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.webFilterPatch

// Barnes & Noble 258. The cart's "Join Premium Membership" banner and the
// product page's "Premium Members save an extra 10%" line are blocks of web
// pages. BarnesNobleWebFilter hides them with a style rule. The Membership tab,
// the free Rewards sign-up, and a member's own discounts are not touched.

@Suppress("unused")
val hidePremiumPromotionsPatch = bytecodePatch(
    name = "Hide Premium promotions",
    description = "Hides promotions for the paid Barnes & Noble Premium Membership.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, webFilterPatch)

    val cartBanner by booleanOption(
        key = "cartBanner",
        default = true,
        title = "Cart banner",
        description = "Hides the \"Join Premium Membership\" banner in the cart.",
    )
    val productMessage by booleanOption(
        key = "productMessage",
        default = true,
        title = "Product page message",
        description = "Hides the line about Premium savings and Rewards stamps under a product's title.",
    )

    execute {
        if (cartBanner == true) enableWebFilter("hideCartBanner")
        if (productMessage == true) enableWebFilter("hideProductMessage")
    }
}
