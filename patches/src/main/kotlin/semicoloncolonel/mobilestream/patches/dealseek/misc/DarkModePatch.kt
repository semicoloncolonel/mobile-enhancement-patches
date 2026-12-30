package semicoloncolonel.mobilestream.patches.dealseek.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.w3c.dom.Element
import semicoloncolonel.mobilestream.patches.dealseek.shared.Constants

// ─────────────────────────────────────────────────────────────────────────────
// DealSeek 1.72.0 — Dark mode.
//
// DealSeek draws every screen with light colors and has no dark palette. This
// patch used to turn on Android's Force Dark, which guesses at each color as it
// is drawn: it left the home screen's gradient white, drew dark status bar
// icons on a dark bar, and lost some icons.
//
// The app is React Native, and every color its JavaScript picks reaches one of
// a few native setters. DarkPalette (extension) has a dark color for each, by
// role, and the patch sends the setters through it:
//
//   backgrounds, borders  the two static methods that BaseViewManager and
//                         ReactViewManager hand every view's color to. Their
//                         names are obfuscated, so they are read from the calls.
//   text                  React Native's color spans, which get an
//                         updateDrawState that recolors the paint.
//   text fields           ReactTextInputManager's text and placeholder color.
//   icons                 IconGlyphView, DealSeek's own icon view (1.72.0),
//                         RenderableView.setupPaint (react-native-svg), and
//                         the tint color of images.
//   gradients             the view behind the ExpoLinearGradient module.
//   rounded cards, blur   Expo's squircle and blur views.
//   status bar            WindowUtilKt.setStatusBarStyle.
//
// AppTheme stays a DayNight theme, so the text that has no color of its own and
// Android's own dialogs turn dark with the phone. Force Dark is off, or it would
// darken the result a second time.
// ─────────────────────────────────────────────────────────────────────────────

private const val PALETTE = "Lsemicoloncolonel/mobilestream/extension/dealseek/misc/DarkPalette;"
private const val MAIN_ACTIVITY = "Lcom/dealseekorg/dealseek/MainActivity;"
private const val INTEGER = "Ljava/lang/Integer;"
private const val TEXT_PAINT = "Landroid/text/TextPaint;"
private const val LINEAR_GRADIENT = "Landroid/graphics/LinearGradient;"

private val darkModeThemePatch = resourcePatch {
    execute {
        var themes = 0
        document("res/values/styles.xml").use { document ->
            val styles = document.getElementsByTagName("style")
            for (i in 0 until styles.length) {
                val style = styles.item(i) as Element
                if (style.getAttribute("name") != "AppTheme") continue
                style.setAttribute("parent", "@style/Theme.AppCompat.DayNight.NoActionBar")
                val items = style.getElementsByTagName("item")
                val existing = (0 until items.length).map { items.item(it) as Element }
                    .firstOrNull { it.getAttribute("name") == "android:forceDarkAllowed" }
                val item = existing ?: document.createElement("item").also {
                    it.setAttribute("name", "android:forceDarkAllowed")
                    style.appendChild(it)
                }
                item.textContent = "false"
                themes++
            }
        }
        if (themes == 0) throw PatchException("DealSeek: AppTheme not found")
    }
}

@Suppress("unused")
val darkModePatch = bytecodePatch(
    name = "Dark mode",
    description = "Gives the app dark colors while the phone is in dark mode. " +
        "Reopen the app after you switch the phone between light and dark.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(darkModeThemePatch)
    extendWith("extensions/extension.mpe")

    execute {
        method(MAIN_ACTIVITY, "onCreate").addInstructions(
            0,
            "invoke-static/range { p0 .. p0 }, $PALETTE->start(Landroid/app/Activity;)V",
        )

        // Backgrounds and borders.
        applicator("Lcom/facebook/react/uimanager/BaseViewManager;", "setBackgroundColor")
            .mapParameter(1, INTEGER, "background")
        applicator("Lcom/facebook/react/views/view/ReactViewManager;", "setBorderColor")
            .mapParameter(2, INTEGER, "border")

        // Text.
        recolorSpans("Landroid/text/style/ForegroundColorSpan;", "textSpan")
        recolorSpans("Landroid/text/style/BackgroundColorSpan;", "textBackgroundSpan")
        val textInput = "Lcom/facebook/react/views/textinput/ReactTextInputManager;"
        method(textInput, "setColor").mapParameter(2, INTEGER, "text")
        method(textInput, "setPlaceholderTextColor").mapParameter(2, INTEGER, "text")

        // Icons.
        recolorSvgPaint()
        recolorIconGlyphs()
        val tintSetters = listOf(
            "Lcom/facebook/react/views/image/ReactImageManager;" to "setTintColor",
            "Lcom/dylanvann/fastimage/FastImageViewManager;" to "setTintColor",
            "Lexpo/modules/image/ExpoImageViewWrapper;" to "setTintColor\$expo_image_release",
        )
        tintSetters.forEach { (type, name) ->
            methodOrNull(type, name)?.let { it.mapParameter(it.parameterTypes.size, INTEGER, "text") }
        }

        // Gradients.
        recolorExpoGradient()

        // Expo's squircle and blur views, where the app has them.
        val squircle = "Lexpo/modules/squircleview/ExpoSquircleView;"
        methodOrNull(squircle, "setViewBackgroundColor")?.mapParameter(1, "I", "background")
        methodOrNull(squircle, "setBorderColor")?.mapParameter(1, "I", "border")
        methodOrNull("Lexpo/modules/blur/enums/TintStyle;", "toBlurEffect")?.mapReturnedColor()

        // Status bar.
        method("Lcom/facebook/react/views/view/WindowUtilKt;", "setStatusBarStyle").addInstructions(
            0,
            """
                invoke-static/range { p1 .. p1 }, $PALETTE->statusBarStyle(Ljava/lang/String;)Ljava/lang/String;
                move-result-object p1
            """.trimIndent(),
        )
    }
}

private fun Method.isBridge() = AccessFlags.BRIDGE.isSet(accessFlags)

/** The method [name] of [type], or null when this version of the app has no such class or method. */
private fun BytecodePatchContext.methodOrNull(type: String, name: String): MutableMethod? {
    classDefByOrNull(type) ?: return null
    return mutableClassDefBy(type).methods.singleOrNull {
        it.name == name && !it.isBridge() && it.implementation != null
    }
}

private fun BytecodePatchContext.method(type: String, name: String): MutableMethod =
    methodOrNull(type, name) ?: throw PatchException("DealSeek: $type->$name not found")

/**
 * The static method that the color setter [name] of the view manager [type]
 * passes its view and color to.
 */
private fun BytecodePatchContext.applicator(type: String, name: String): MutableMethod {
    val target = method(type, name).instructions
        .filter { it.opcode == Opcode.INVOKE_STATIC }
        .map { (it as ReferenceInstruction).reference as MethodReference }
        .singleOrNull {
            it.returnType == "V" && it.parameterTypes.size >= 2 &&
                it.parameterTypes.first().toString() == "Landroid/view/View;" &&
                it.parameterTypes.last().toString() == INTEGER
        } ?: throw PatchException("DealSeek: $type->$name does not pass its color on")
    return mutableClassDefBy(target.definingClass).methods.single {
        it.name == target.name && it.returnType == target.returnType &&
            it.parameterTypes.map(CharSequence::toString) == target.parameterTypes.map(CharSequence::toString)
    }
}

/** Sends parameter register p[register], a color of [type], through DarkPalette's [role]. */
private fun MutableMethod.mapParameter(register: Int, type: String, role: String) {
    val moveResult = if (type == "I") "move-result" else "move-result-object"
    addInstructions(
        0,
        """
            invoke-static/range { p$register .. p$register }, $PALETTE->$role($type)$type
            $moveResult p$register
        """.trimIndent(),
    )
}

/** Sends every color this method returns through DarkPalette's background. */
private fun MutableMethod.mapReturnedColor() {
    instructions.withIndex().filter { it.value.opcode == Opcode.RETURN }.map { it.index }.reversed().forEach { index ->
        val register = (instructions[index] as OneRegisterInstruction)
            .registerA
        addInstructions(
            index,
            """
                invoke-static/range { v$register .. v$register }, $PALETTE->background(I)I
                move-result v$register
            """.trimIndent(),
        )
    }
}

/**
 * Gives React Native's own subclass of [span] an updateDrawState that lets
 * DarkPalette's [role] recolor the paint after the span has set it. React
 * Native's spans are the ones that implement an interface of its own.
 */
private fun BytecodePatchContext.recolorSpans(span: String, role: String) {
    val types = mutableListOf<String>()
    classDefForEach { classDef ->
        if (classDef.superclass == span && classDef.interfaces.isNotEmpty() &&
            classDef.methods.none { it.name == "updateDrawState" }
        ) {
            types += classDef.type
        }
    }
    if (types.isEmpty()) throw PatchException("DealSeek: no subclass of $span found")
    types.forEach { type ->
        val update = ImmutableMethod(
            type,
            "updateDrawState",
            listOf(ImmutableMethodParameter(TEXT_PAINT, null, null)),
            "V",
            AccessFlags.PUBLIC.value,
            null,
            null,
            MutableMethodImplementation(2),
        ).toMutable()
        update.addInstructions(
            0,
            """
                invoke-super { p0, p1 }, $span->updateDrawState($TEXT_PAINT)V
                invoke-static { p1 }, $PALETTE->$role($TEXT_PAINT)V
                return-void
            """.trimIndent(),
        )
        mutableClassDefBy(type).methods.add(update)
    }
}

/** Recolors the paint each time react-native-svg gives it a plain color. */
private fun BytecodePatchContext.recolorSvgPaint() {
    val setupPaint = method("Lcom/horcrux/svg/RenderableView;", "setupPaint")
    val sites = setupPaint.instructions.withIndex().filter { (_, instruction) ->
        val reference = (instruction as? ReferenceInstruction)?.reference as? MethodReference
        reference?.definingClass == "Landroid/graphics/Paint;" &&
            (reference.name == "setColor" || reference.name == "setARGB")
    }.map { it.index }
    if (sites.isEmpty()) throw PatchException("DealSeek: SVG paint color not found")
    sites.reversed().forEach { index ->
        val paint = when (val call = setupPaint.instructions[index]) {
            is FiveRegisterInstruction -> call.registerC
            is RegisterRangeInstruction -> call.startRegister
            else -> throw PatchException("DealSeek: unexpected SVG paint call")
        }
        setupPaint.addInstructions(
            index + 1,
            "invoke-static/range { v$paint .. v$paint }, $PALETTE->icon(Landroid/graphics/Paint;)V",
        )
    }
}

/** Recolors the line and fill colors that DealSeek's own icon view, where the app has it, draws with. */
private fun BytecodePatchContext.recolorIconGlyphs() {
    val view = "Lcom/dealseek/iconglyph/IconGlyphView;"
    val draw = methodOrNull(view, "onDraw") ?: return
    val reads = draw.instructions.withIndex().filter { (_, instruction) ->
        val field = (instruction as? ReferenceInstruction)?.reference as? FieldReference
        field?.definingClass == view &&
            (instruction.opcode == Opcode.IGET && field.name == "color" ||
                instruction.opcode == Opcode.IGET_OBJECT && field.name == "fill")
    }.map { it.index }
    if (reads.isEmpty()) throw PatchException("DealSeek: icon color not found")
    reads.reversed().forEach { index ->
        val read = draw.instructions[index]
        val register = (read as TwoRegisterInstruction).registerA
        val (type, moveResult) =
            if (read.opcode == Opcode.IGET) "I" to "move-result" else INTEGER to "move-result-object"
        draw.addInstructions(
            index + 1,
            """
                invoke-static/range { v$register .. v$register }, $PALETTE->text($type)$type
                $moveResult v$register
            """.trimIndent(),
        )
    }
}

/**
 * Recolors the gradients of expo-linear-gradient. Its view is obfuscated, so it
 * is found from the module that registers the name ExpoLinearGradient: of the
 * classes that module names, it is the one that builds a LinearGradient.
 */
private fun BytecodePatchContext.recolorExpoGradient() {
    fun Method.references() = implementation?.instructions
        ?.mapNotNull { (it as? ReferenceInstruction)?.reference } ?: emptyList()

    val named = mutableSetOf<String>()
    classDefForEach { classDef ->
        val references = classDef.methods.flatMap { it.references() }
        if (references.any { it is StringReference && it.string == "ExpoLinearGradient" }) {
            references.filterIsInstance<TypeReference>().forEach { named += it.type }
        }
    }

    fun Method.buildsGradient() = references().any {
        it is MethodReference && it.definingClass == LINEAR_GRADIENT && it.name == "<init>" &&
            it.parameterTypes.map(CharSequence::toString).contains("[I")
    }
    val view = named.filter { type -> classDefByOrNull(type)?.methods?.any { it.buildsGradient() } == true }
        .singleOrNull() ?: throw PatchException("DealSeek: gradient view not found")
    val build = mutableClassDefBy(view).methods.single { it.buildsGradient() }
    val index = build.instructions.indexOfFirst {
        val reference = (it as? ReferenceInstruction)?.reference as? MethodReference
        reference?.definingClass == LINEAR_GRADIENT && reference.name == "<init>"
    }
    // LinearGradient(this, x0, y0, x1, y1, colors, ...): colors is the sixth register.
    val call = build.instructions[index] as? RegisterRangeInstruction
        ?: throw PatchException("DealSeek: unexpected gradient call")
    val colors = call.startRegister + 5
    build.addInstructions(
        index,
        """
            invoke-static/range { v$colors .. v$colors }, $PALETTE->gradient([I)[I
            move-result-object v$colors
        """.trimIndent(),
    )
}
