package semicoloncolonel.mobilestream.patches.xfinity.misc

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element
import semicoloncolonel.mobilestream.patches.xfinity.shared.Constants

// Xfinity 6.17.0-3 draws every screen with light colors. The application
// theme AppTheme inherits CL.Theme.Light, which inherits Base.Theme.XfinityApp,
// which inherits Theme.MaterialComponents.Light, so the whole chain is a light
// theme. AppTheme.Dark is only AppTheme with a black window background, not a
// designed dark theme, and res/values-night holds only the Medallia SDK's
// DayNight backport, so the app has no withheld dark palette.
//
// Android's Force Dark darkens a light app while the phone is in dark mode,
// but only when the app's theme allows it. The patch sets
// android:forceDarkAllowed on the three light themes the activities resolve
// through: AppTheme, its parent CL.Theme.Light, and the root
// Base.Theme.XfinityApp (which also backs AppTheme.NoUI and the light dialogs).
//
// WebView screens (the xA3 Assistant, help pages, Plaid bank linking) load
// remote content that Force Dark does not darken on newer Android, so they
// stay light. Photos, videos, and brand imagery keep their own colors.

private val FORCE_DARK_THEMES = setOf("AppTheme", "CL.Theme.Light", "Base.Theme.XfinityApp")

@Suppress("unused")
val darkModePatch = resourcePatch(
    name = "Dark mode",
    description = "Lets Android darken the app while the phone is in dark mode. " +
        "Android picks the colors, so some screens may look different from a designed dark theme.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    execute {
        var themes = 0
        document("res/values/styles.xml").use { document ->
            val styles = document.getElementsByTagName("style")
            for (i in 0 until styles.length) {
                val style = styles.item(i) as Element
                if (style.getAttribute("name") !in FORCE_DARK_THEMES) continue
                val items = style.getElementsByTagName("item")
                val existing = (0 until items.length).map { items.item(it) as Element }
                    .firstOrNull { it.getAttribute("name") == "android:forceDarkAllowed" }
                val item = existing ?: document.createElement("item").also {
                    it.setAttribute("name", "android:forceDarkAllowed")
                    style.appendChild(it)
                }
                item.textContent = "true"
                themes++
            }
        }
        if (themes < FORCE_DARK_THEMES.size) throw PatchException("Xfinity: light themes not found ($themes)")
    }
}
