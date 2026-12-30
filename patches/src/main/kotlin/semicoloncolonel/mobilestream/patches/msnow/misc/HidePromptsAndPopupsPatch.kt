package semicoloncolonel.mobilestream.patches.msnow.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.BytecodePatch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import semicoloncolonel.mobilestream.patches.msnow.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.isOptionOn
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// MS NOW 14.8.0. The rating request is Google Play's sheet, which Hide rating
// prompt stops.
//
// Surveys: one method of the Iterate library opens a survey, first its small
//   prompt or, when it has none, the survey itself. It now returns at once.
// Update prompt: the server sends a notice of type "hard", "soft", or
//   "unavailable". One method turns it into the app's own notice, and answers
//   null for a type it does not know. "soft" now counts as unknown. The other
//   two still show, because the app does not work past them.

private const val SURVEY = "Lcom/iteratehq/iterate/model/Survey;"

internal object ShowSurveyFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("survey", "survey_text_font", "button_font"),
    custom = { method, _ ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.map(CharSequence::toString).let { it.size == 3 && it[0] == SURVEY && it[1] == "J" } &&
            // The method that opens the survey itself also passes the sign-in token.
            method.implementation?.instructions?.none {
                (it as? ReferenceInstruction)?.reference?.toString() == "auth_token"
            } == true
    },
)

internal object ServerNoticeToStringFingerprint : Fingerprint(
    name = "toString",
    strings = listOf("AppKillSwitchDto(type="),
)

internal object NoticeToStringFingerprint : Fingerprint(
    name = "toString",
    strings = listOf("AppKillSwitch(type="),
)

@Suppress("unused")
val hidePromptsAndPopupsPatch: BytecodePatch = bytecodePatch(
    name = "Hide prompts and pop-ups (experimental)",
    description = "Hides the prompts and pop-ups you choose in the patch options.",
) {
    category("Interface")
    compatibleWith(Constants.PROMPTS_COMPATIBILITY)

    booleanOption(
        key = "surveys",
        default = true,
        title = "Surveys",
        description = "Stops the survey pop-ups.",
    )
    booleanOption(
        key = "updatePrompt",
        default = true,
        title = "Update prompt",
        description = "Stops the optional update notice. A required update still shows its notice.",
    )

    execute {
        if (isOptionOn(hidePromptsAndPopupsPatch, "surveys")) ShowSurveyFingerprint.method.returnEarly("return-void")

        if (isOptionOn(hidePromptsAndPopupsPatch, "updatePrompt")) {
            val received = ServerNoticeToStringFingerprint.classDef.type
            val notice = NoticeToStringFingerprint.classDef.type
            // The type is the first value that toString prints.
            val type = ServerNoticeToStringFingerprint.method.implementation!!.instructions
                .first { it.opcode == Opcode.IGET_OBJECT }
                .let { (it as ReferenceInstruction).reference as FieldReference }
            if (type.type != "Ljava/lang/String;") throw PatchException("The update notice's type was not found")

            Fingerprint(returnType = notice, parameters = listOf(received)).method.addInstructionsWithLabels(
                0,
                """
                    iget-object v0, p0, $received->${type.name}:Ljava/lang/String;
                    const-string v1, "soft"
                    invoke-virtual { v1, v0 }, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                    move-result v0
                    if-eqz v0, :keep
                    const/4 v0, 0x0
                    return-object v0
                    :keep
                    nop
                """,
            )
        }
    }
}
