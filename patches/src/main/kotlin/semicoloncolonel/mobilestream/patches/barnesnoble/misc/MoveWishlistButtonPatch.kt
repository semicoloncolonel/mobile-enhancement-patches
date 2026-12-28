package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.webFilterPatch

// Barnes & Noble 258 places the heart 55 pixels from the right edge, which is
// inside a square cover but on the edge of a narrow one.

@Suppress("unused")
val moveWishlistButtonPatch = bytecodePatch(
    name = "Move wishlist button",
    description = "Moves the heart on product pages to the right, so it does not cover the edge of a book's cover.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, webFilterPatch)

    execute {
        enableWebFilter("moveWishlistButton")
    }
}
