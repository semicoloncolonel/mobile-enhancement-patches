package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.webFilterPatch

@Suppress("unused")
val hideCartSuggestionsPatch = bytecodePatch(
    name = "Hide cart suggestions",
    description = "Hides the \"We'd love to tell you about...\" products in the cart.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, webFilterPatch)

    execute {
        enableWebFilter("hideCartSuggestions")
    }
}
