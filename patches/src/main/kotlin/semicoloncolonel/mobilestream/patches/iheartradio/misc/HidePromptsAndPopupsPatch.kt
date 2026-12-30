package semicoloncolonel.mobilestream.patches.iheartradio.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.BytecodePatch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.returnEarly
import semicoloncolonel.mobilestream.patches.iheartradio.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.isOptionOn

// iHeartRadio 10.68.0.
//
// Tips: each tooltip answers eligibleToShow, in BaseTooltip or in its own
//   override. Every answer is now no.
// Update prompt: CheckUpgradeStep runs at launch and shows one dialog for both
//   optional and required updates. An optional update now ends the step the way
//   an up-to-date app does. A required update still shows the dialog, because
//   the app does not work without it.

private const val APP = "Lcom/clearchannel/iheartradio"
private const val UPGRADE_STEP = "$APP/bootstrap/modes/steps/CheckUpgradeStep;"

@Suppress("unused")
val hidePromptsAndPopupsPatch: BytecodePatch = bytecodePatch(
    name = "Hide prompts and pop-ups (experimental)",
    description = "Hides the prompts and pop-ups you choose in the patch options.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    booleanOption(
        key = "tips",
        default = true,
        title = "Tips",
        description = "Hides the tooltips that point out features.",
    )
    booleanOption(
        key = "updatePrompt",
        default = true,
        title = "Update prompt",
        description = "Stops the optional update dialog at launch. A required update still shows it.",
    )

    execute {
        if (isOptionOn(hidePromptsAndPopupsPatch, "tips")) {
            val tooltips = mutableListOf<String>()
            classDefForEach { classDef ->
                if (classDef.type.startsWith("$APP/tooltip/") &&
                    classDef.methods.any { it.name == "eligibleToShow" && it.implementation != null }
                ) {
                    tooltips += classDef.type
                }
            }
            if ("$APP/tooltip/BaseTooltip;" !in tooltips) throw PatchException("Tooltips not found")
            tooltips.forEach { type ->
                mutableClassDefBy(type).methods.single { it.name == "eligibleToShow" }.returnEarly(false)
            }
        }

        if (isOptionOn(hidePromptsAndPopupsPatch, "updatePrompt")) {
            mutableClassDefBy(UPGRADE_STEP).methods.single { it.name == "showUpgradeDialog" }.addInstructionsWithLabels(
                0,
                """
                    invoke-direct { p0 }, $UPGRADE_STEP->forcedUpgrade()Z
                    move-result v0
                    if-nez v0, :required
                    invoke-interface { p1 }, Lio/reactivex/c;->onComplete()V
                    return-void
                    :required
                    nop
                """,
            )
        }
    }
}
