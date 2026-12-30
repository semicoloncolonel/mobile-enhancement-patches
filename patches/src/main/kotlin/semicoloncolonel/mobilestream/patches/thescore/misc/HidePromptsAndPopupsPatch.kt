package semicoloncolonel.mobilestream.patches.thescore.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatch
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import semicoloncolonel.mobilestream.patches.shared.misc.isOptionOn
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly
import semicoloncolonel.mobilestream.patches.thescore.shared.Constants

// theScore 26.17.0. The dialogs that open on their own wait in one queue, which
// asks each in turn whether it wants to show. The queue now starts without the
// dialogs chosen here. R8 renamed the classes, so each is found by the text or
// the saved flag it uses:
//
// Rating card: its window is named "app_rating".
// Betting promotions: the announcements for theScore Bet, which remember that
//   they were seen under these keys. Three of them share a parent class.
//
// The chat code of conduct, the notice about muting, and the dialogs that
// theScore sends from its server stay in the queue.

private const val FILTER = "Lsemicoloncolonel/mobilestream/extension/thescore/DialogFilter;"
private const val LIST = "Ljava/util/List;"
private const val QUEUE_TEXT = "DialogRecord "
private const val RATING_TEXT = "app_rating"
private val PROMOTION_KEYS = listOf(
    "com.fivemobile.thescore.has_seen_tsb_announcement_modal",
    "com.thescore.tsb_launch_modal_ontario",
)

private fun Method.references() = implementation?.instructions?.toList().orEmpty().mapNotNull { (it as? ReferenceInstruction)?.reference }

private fun ClassDef.hasText(text: String) =
    methods.any { method -> method.references().any { (it as? StringReference)?.string == text } }

private fun String.className() = removePrefix("L").removeSuffix(";").replace('/', '.')

// The rating card's entry hands out one shared object, which opens the window.
private fun BytecodePatchContext.opensRatingCard(dialog: ClassDef) = dialog.methods.any { method ->
    val opener = method.implementation?.instructions?.firstOrNull()?.takeIf { it.opcode == Opcode.SGET_OBJECT }
        ?.let { ((it as ReferenceInstruction).reference as FieldReference).type }
    opener != null && classDefByOrNull(opener)?.methods?.toList().orEmpty().any { open ->
        open.implementation?.instructions?.toList().orEmpty()
            .filter { it.opcode == Opcode.NEW_INSTANCE }
            .any { classDefByOrNull(((it as ReferenceInstruction).reference as TypeReference).type)?.hasText(RATING_TEXT) == true }
    }
}

@Suppress("unused")
val hidePromptsAndPopupsPatch: BytecodePatch = bytecodePatch(
    name = "Hide prompts and pop-ups (experimental)",
    description = "Hides the prompts and pop-ups you choose in the patch options.",
) {
    category("Interface")
    compatibleWith(Constants.PROMPTS_COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    booleanOption(
        key = "rating",
        default = true,
        title = "Rating card",
        description = "Stops the app's own card that asks for a rating.",
    )
    booleanOption(
        key = "bettingPromotions",
        default = true,
        title = "Betting promotions",
        description = "Stops the announcements for theScore Bet.",
    )

    execute {
        var queue: ClassDef? = null
        // The queue holds the list of dialogs and the one on screen. Another class logs the same text.
        classDefForEach { classDef ->
            val fields = classDef.fields.map { it.type }
            if (fields.size == 2 && fields.count { it == LIST } == 1 && classDef.hasText(QUEUE_TEXT)) queue = classDef
        }
        val queueClass = queue ?: throw PatchException("The dialog queue was not found")
        val dialogType = queueClass.fields.map { it.type }.single { it != LIST }
        val dialogs = mutableListOf<ClassDef>()
        classDefForEach { if (dialogType in it.interfaces) dialogs += it }

        val hidden = mutableListOf<String>()
        if (isOptionOn(hidePromptsAndPopupsPatch, "rating")) {
            hidden += dialogs.singleOrNull { opensRatingCard(it) }?.type
                ?: throw PatchException("The rating card was not found")
        }
        if (isOptionOn(hidePromptsAndPopupsPatch, "bettingPromotions")) {
            PROMOTION_KEYS.forEach { key ->
                hidden += dialogs.singleOrNull { it.hasText(key) }?.type
                    ?: throw PatchException("The promotion $key was not found")
            }
        }
        if (hidden.isEmpty()) return@execute

        mutableClassDefBy(FILTER).methods.single { it.name == "hiddenDialogs" }
            .returnEarly("const-string v0, \"${hidden.joinToString(",") { it.className() }}\"\nreturn-object v0")
        mutableClassDefBy(queueClass.type).methods
            .single { it.name == "<init>" && it.parameterTypes.map(CharSequence::toString) == listOf(LIST) }
            .addInstructions(
                0,
                """
                    invoke-static { p1 }, $FILTER->without(Ljava/util/List;)Ljava/util/List;
                    move-result-object p1
                """,
            )
    }
}
