package semicoloncolonel.mobilestream.patches.disney.misc

import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.ResourcePatch
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.patch.stringOption
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import org.w3c.dom.Document
import org.w3c.dom.Element
import semicoloncolonel.mobilestream.patches.disney.shared.Constants

// Disney+ ships several complete color themes, each a style named
// Ripley.ThemeOverlay.Semantic.*. An enum names them, and almost every screen
// asks one method which to use. Regular profiles get CLASSIC_GA, Kids profiles
// CLASSIC_JUNIOR, and the server can assign one of the COHORT themes to a
// profile. Only the CLASSIC_GA answer is changed, so Kids profiles and
// assigned themes stay as they are.
//
// The letters move between versions: navy is COHORT_C up to 26.21.0 and
// COHORT_B from 26.22.0. A theme is therefore chosen by its background color,
// and the letter is read from the app's own styles.
//
// Some older layouts, such as sign-in and profile editing, take their
// background from primaryBg instead, so that is set to the same color.
//
// Most COHORT themes were made for younger profiles, and the app applies its
// Kids style underneath them. The Kids navigation bar, buttons, and label
// colors would show through wherever the theme sets none of its own, so the
// chosen theme is given the regular profile's value for each of those.

private const val OVERLAY_PREFIX = "Ripley.ThemeOverlay.Semantic.Cohort"
private const val CLASSIC_COLORS = "Ripley.Color.Disney"
private const val REGULAR_STYLE = "DisneyTheme.NoActionBar.Base.Main"
private const val KIDS_STYLE = "DisneyTheme.ThemeOverlay.Kids"

// The older layouts' background, and the see-through versions of it that fade
// images into the background, with their opacity.
private val backgrounds = mapOf(
    "primaryBg" to "ff",
    "primaryBg00" to "00",
    "primaryBg40" to "66",
    "primaryBg80" to "cc",
)

// Each choice and its theme's background color. The choices are words because
// the command-line patcher reads an all-digit value as a number.
private val themeColors = mapOf(
    "navy" to "012c51",
    "bright-blue" to "0054ab",
    "black-teal" to "001925",
    "near-black" to "080809",
)

private var cohort: String? = null

private fun Document.styles() = getElementsByTagName("style").let { styles ->
    (0 until styles.length).map { styles.item(it) as Element }
}

private fun Element.items() = getElementsByTagName("item").let { items ->
    (0 until items.length).map { items.item(it) as Element }
}

// Every value a style sets, including the ones it takes from its parents.
private fun Map<String, Element>.resolve(name: String): Map<String, String> {
    val style = this[name] ?: return emptyMap()
    val parent = if (style.hasAttribute("parent")) {
        style.getAttribute("parent").removePrefix("@style/")
    } else {
        name.substringBeforeLast('.', "")
    }
    return resolve(parent) + style.items().associate { it.getAttribute("name") to it.textContent }
}

private fun Document.replaceKidsValues(theme: Element) {
    val styles = styles().associateBy { it.getAttribute("name") }
    val regular = styles.resolve(REGULAR_STYLE)
    val kids = styles.resolve(KIDS_STYLE)
    if (regular.isEmpty() || kids.isEmpty()) throw PatchException("The regular and Kids styles were not found")

    val own = theme.items().map { it.getAttribute("name") }.toSet()
    kids.forEach { (name, kidsValue) ->
        val value = regular[name] ?: return@forEach
        if (value == kidsValue || name in own || name.startsWith("window")) return@forEach
        theme.appendChild(
            createElement("item").apply {
                setAttribute("name", name)
                textContent = value
            },
        )
    }
}

private val themeResourcesPatch: ResourcePatch = resourcePatch {
    execute {
        val color = themeColors.getValue(changeThemePatch.options["theme"].value as String)

        fun recolor(document: Document) {
            val classic = document.styles().singleOrNull { it.getAttribute("name") == CLASSIC_COLORS }
                ?: throw PatchException("$CLASSIC_COLORS not found")
            val items = classic.items().associateBy { it.getAttribute("name") }
            backgrounds.forEach { (name, alpha) ->
                val item = items[name] ?: throw PatchException("$name not found in $CLASSIC_COLORS")
                item.textContent = "#$alpha$color"
            }
        }

        document("res/values/styles.xml").use { document ->
            val theme = document.styles().firstOrNull { style ->
                style.getAttribute("name").startsWith(OVERLAY_PREFIX) && style.items().any {
                    it.getAttribute("name") == "dsSurfaceBase" && it.textContent.equals("#ff$color", true)
                }
            } ?: throw PatchException(
                "This version of Disney+ does not have the chosen theme. " +
                    "Choose another one in the patch options. Near black needs 26.22.0 or later.",
            )
            cohort = theme.getAttribute("name").removePrefix(OVERLAY_PREFIX)
            recolor(document)
            document.replaceKidsValues(theme)
        }
        // The same style is defined again here, and wins on a device that
        // reports itself as a TV.
        document("res/values-television/styles.xml").use(::recolor)
    }
}

private fun Method.themeReads(theme: String, name: String) =
    implementation?.instructions?.withIndex()?.filter { (_, instruction) ->
        instruction.opcode == Opcode.SGET_OBJECT &&
            ((instruction as ReferenceInstruction).reference as FieldReference).let {
                it.definingClass == theme && it.name == name
            }
    }?.map { it.index }.orEmpty()

@Suppress("unused")
val changeThemePatch: BytecodePatch = bytecodePatch(
    name = "Change theme (experimental)",
    description = "Changes the app's colors to another of the themes built into Disney+. Kids profiles keep their own. " +
        "Experimental. Confirmed on a phone with 26.22.0 only.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(themeResourcesPatch)

    stringOption(
        key = "theme",
        default = "navy",
        values = mapOf(
            "Navy" to "navy",
            "Bright blue" to "bright-blue",
            "Black and teal" to "black-teal",
            "Near black (26.22.0 or later)" to "near-black",
        ),
        title = "Theme",
        description = "The theme to use. Near black is only in version 26.22.0 and later.",
        required = true,
    ) { it in themeColors }

    execute {
        val chosen = "COHORT_" + (cohort ?: throw PatchException("No theme was chosen"))

        val themes = mutableListOf<String>()
        classDefForEach { classDef ->
            val names = classDef.staticFields.filter { it.type == classDef.type }.map { it.name }
            if ("CLASSIC_GA" in names && "CLASSIC_JUNIOR" in names && chosen in names) themes += classDef.type
        }
        val theme = themes.singleOrNull() ?: throw PatchException("Expected one theme enum, found $themes")

        // The one method that answers with a theme and knows both classic ones.
        val resolvers = mutableListOf<Method>()
        classDefForEach { classDef ->
            classDef.methods.filterTo(resolvers) {
                it.returnType == theme &&
                    it.themeReads(theme, "CLASSIC_GA").isNotEmpty() &&
                    it.themeReads(theme, "CLASSIC_JUNIOR").isNotEmpty()
            }
        }
        val resolver = resolvers.singleOrNull()
            ?: throw PatchException("Expected one theme resolver, found ${resolvers.size}")

        mutableClassDefBy(resolver.definingClass).methods.single {
            it.name == resolver.name && it.returnType == theme && it.parameterTypes == resolver.parameterTypes
        }.apply {
            themeReads(theme, "CLASSIC_GA").forEach { index ->
                val register = (instructions.elementAt(index) as OneRegisterInstruction).registerA
                replaceInstruction(index, "sget-object v$register, $theme->$chosen:$theme")
            }
        }
    }
}
