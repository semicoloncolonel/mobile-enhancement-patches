package semicoloncolonel.mobilestream.patches.abcnews.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import semicoloncolonel.mobilestream.patches.abcnews.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.isOptionOn

// ABC News 8.103.0.
//
// Permission screens: once per launch, the home screen may open a full-screen
//   request to turn on notifications or location. A flag makes it once per
//   launch, and the code answers "no screen" when the flag was already set. It
//   now always takes that answer.
// Tips: the home screen picks a bubble (My News, vertical video) from a fixed
//   list. The list is now empty.
// Setup reminder: after setup was left early, the fifth launch starts it again.
//   The count that triggers it is now out of reach.
// Update prompt: the version check answers MANDATORY, SUGGESTED, or nothing.
//   SUGGESTED is now nothing. A mandatory update still shows its screen.

private fun Instruction.text() = ((this as? ReferenceInstruction)?.reference as? StringReference)?.string
private fun Instruction.called() = (this as? ReferenceInstruction)?.reference as? MethodReference
private fun Instruction.staticField() =
    if (opcode == Opcode.SGET_OBJECT) (this as ReferenceInstruction).reference as FieldReference else null

private fun Method.readsStatic(name: String) = implementation?.instructions?.any { it.staticField()?.name == name } == true

internal object PermissionScreenFingerprint : Fingerprint(
    strings = listOf("abcnews://homeAlert/push", "abcnews://homeAlert/location"),
)

internal object HomeTipsFingerprint : Fingerprint(
    name = "<clinit>",
    strings = listOf("myNewsPopupView", "vertsPopupView"),
)

internal object SetupReminderFingerprint : Fingerprint(
    strings = listOf("onboarding_launch_count", "READY_TO_RE_PROMPT"),
)

internal object UpdateCheckFingerprint : Fingerprint(
    custom = { method, _ ->
        method.readsStatic("SUGGESTED") && method.readsStatic("MANDATORY") &&
            method.implementation!!.instructions.any { it.called()?.name == "parseInt" }
    },
)

@Suppress("unused")
val hidePromptsAndPopupsPatch: BytecodePatch = bytecodePatch(
    name = "Hide prompts and pop-ups",
    description = "Hides the prompts and pop-ups you choose in the patch options.",
) {
    category("Interface")
    compatibleWith(Constants.PROMPTS_COMPATIBILITY)

    booleanOption(
        key = "permissionScreens",
        default = true,
        title = "Notification and location requests",
        description = "Stops the full-screen requests on the home screen. You can still allow both in Android's settings.",
    )
    booleanOption(
        key = "tips",
        default = true,
        title = "Tips",
        description = "Hides the bubbles on the home screen that point out features.",
    )
    booleanOption(
        key = "setupReminder",
        default = true,
        title = "Setup reminder",
        description = "Stops the setup screens from coming back after you leave them early.",
    )
    booleanOption(
        key = "updatePrompt",
        default = true,
        title = "Update prompt",
        description = "Stops the suggested update screen. A required update still shows it.",
    )

    execute {
        if (isOptionOn(hidePromptsAndPopupsPatch, "permissionScreens")) {
            val method = PermissionScreenFingerprint.method
            val instructions = method.instructions.toList()
            val answer = instructions.indexOfFirst { it.text() == "abcnews://homeAlert/push" }
            // The method also holds unrelated code, so take the closest check before the answer.
            val check = instructions.take(answer).indexOfLast { it.called()?.name == "compareAndSet" }
            if (check < 0) throw PatchException("The once-per-launch check was not found")
            val first = (instructions[check + 1] as OneRegisterInstruction).registerA
            method.addInstruction(check + 2, "const/16 v$first, 0x0")
        }

        if (isOptionOn(hidePromptsAndPopupsPatch, "tips")) {
            val method = HomeTipsFingerprint.method
            val store = method.instructions.indexOfFirst { it.opcode == Opcode.SPUT_OBJECT }
            val list = (method.instructions.toList()[store] as OneRegisterInstruction).registerA
            method.addInstructions(
                store,
                """
                    invoke-static { }, Ljava/util/Collections;->emptyList()Ljava/util/List;
                    move-result-object v$list
                """,
            )
        }

        if (isOptionOn(hidePromptsAndPopupsPatch, "setupReminder")) {
            val method = SetupReminderFingerprint.method
            val instructions = method.instructions.toList()
            val status = instructions.indexOfFirst { it.text() == "READY_TO_RE_PROMPT" }
            val limit = instructions.take(status).indexOfLast { (it as? WideLiteralInstruction)?.wideLiteral == 5L }
            if (limit < 0) throw PatchException("The setup reminder's launch count was not found")
            val register = (instructions[limit] as OneRegisterInstruction).registerA
            method.replaceInstruction(limit, "const v$register, 0x7fffffff")
        }

        if (isOptionOn(hidePromptsAndPopupsPatch, "updatePrompt")) {
            val method = UpdateCheckFingerprint.method
            val suggested = method.instructions.indexOfFirst { it.staticField()?.name == "SUGGESTED" }
            val register = (method.instructions.toList()[suggested] as OneRegisterInstruction).registerA
            method.replaceInstruction(suggested, "const/16 v$register, 0x0")
        }
    }
}
