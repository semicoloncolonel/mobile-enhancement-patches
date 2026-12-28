package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.webFilterPatch

// Barnes & Noble 258's pages turn off text selection with a style rule, and
// zoom with their viewport tag and another style rule. BarnesNobleWebFilter overrides both.

@Suppress("unused")
val allowTextSelectionAndZoomPatch = bytecodePatch(
    name = "Allow text selection and zoom",
    description = "Lets you select and copy text, and pinch to zoom.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, webFilterPatch)

    val selection by booleanOption(
        key = "selection",
        default = true,
        title = "Text selection",
        description = "Press and hold text to select and copy it.",
    )
    val zoom by booleanOption(
        key = "zoom",
        default = true,
        title = "Zoom",
        description = "Pinch a page to zoom in.",
    )

    execute {
        if (selection == true) enableWebFilter("allowSelection")
        if (zoom == true) enableWebFilter("allowZoom")
    }
}
