package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.stringOption
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.WEB_FILTER
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.webFilterPatch
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

private object LibraryUrlFingerprint : Fingerprint(
    definingClass = WEB_FILTER,
    name = "libraryUrl",
    returnType = "Ljava/lang/String;",
)

/** The address goes into a script, so quotes, backslashes, and spaces are refused. */
private val LIBRARY_URL = Regex("""https://[^\s'"\\<>]*\{isbn\}[^\s'"\\<>]*""")

@Suppress("unused")
val showLibraryAndPriceLinksPatch = bytecodePatch(
    name = "Show library and price links",
    description = "Adds links under a book's title that look up its ISBN at a library or compare prices. " +
        "They open in your browser.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, webFilterPatch)

    val libraryUrl by stringOption(
        key = "libraryUrl",
        default = "",
        title = "My library's search address",
        description = "Your library catalog's search address, with {isbn} where the book's ISBN goes. " +
            "Leave this blank to leave out the link.",
    )
    val worldCat by booleanOption(
        key = "worldCat",
        default = true,
        title = "Find in libraries",
        description = "Adds a link to WorldCat, which searches many libraries.",
    )
    val prices by booleanOption(
        key = "prices",
        default = true,
        title = "Compare prices",
        description = "Adds a link to BookFinder, which compares new and used prices.",
    )

    execute {
        val address = libraryUrl.orEmpty().trim()
        if (address.isNotEmpty()) {
            if (!LIBRARY_URL.matches(address)) {
                throw PatchException(
                    "My library's search address must start with https://, contain {isbn}, " +
                        "and have no spaces or quotation marks.",
                )
            }
            LibraryUrlFingerprint.method.returnEarly("const-string v0, \"$address\"\nreturn-object v0")
        }
        if (worldCat == true) enableWebFilter("showWorldCat")
        if (prices == true) enableWebFilter("showPrices")
    }
}
