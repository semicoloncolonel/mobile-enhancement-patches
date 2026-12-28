package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs

// ─────────────────────────────────────────────────────────────────────────────
// Barnes & Noble 258 asks two things when it first opens: to track you, in a
// pop-up of its own, and to send notifications, in Android's. Neither is shown.
//
//   Tracking: React Native's DialogModule.showAlert answers this one pop-up as
//     if its left button, "Ask app not to track", was tapped (button -2). The
//     app then saves the refusal as usual.
//   Notifications: ReactActivity.requestPermissions, which every library in the
//     app goes through, answers "denied" when notifications are the only
//     permission asked for. Android's own setting is not changed.
// ─────────────────────────────────────────────────────────────────────────────

private const val PROMPTS = "Lsemicoloncolonel/mobilestream/extension/barnesnoble/BarnesNoblePrompts;"
private const val PERMISSION_LISTENER = "Lcom/facebook/react/modules/core/PermissionListener;"

private object ShowAlertFingerprint : Fingerprint(
    definingClass = "Lcom/facebook/react/modules/dialog/DialogModule;",
    name = "showAlert",
    returnType = "V",
)

private object RequestPermissionsFingerprint : Fingerprint(
    definingClass = "Lcom/facebook/react/ReactActivity;",
    name = "requestPermissions",
    parameters = listOf("[Ljava/lang/String;", "I", PERMISSION_LISTENER),
    returnType = "V",
)

@Suppress("unused")
val skipStartUpPromptsPatch = bytecodePatch(
    name = "Skip start-up prompts",
    description = "Declines the requests to track you and to send notifications, without showing them.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs)
    extendWith("extensions/extension.mpe")

    val tracking by booleanOption(
        key = "tracking",
        default = true,
        title = "Tracking request",
        description = "Declines the request to track your activity across other companies' apps and websites.",
    )
    val notifications by booleanOption(
        key = "notifications",
        default = true,
        title = "Notification request",
        description = "Declines the request to send notifications, whenever the app asks. You can still allow them in Android's settings.",
    )

    execute {
        if (tracking == true) {
            ShowAlertFingerprint.method.apply {
                addInstructionsWithLabels(
                    0,
                    """
                        const-string v0, "title"
                        invoke-interface { p1, v0 }, Lcom/facebook/react/bridge/ReadableMap;->hasKey(Ljava/lang/String;)Z
                        move-result v1
                        if-eqz v1, :show
                        invoke-interface { p1, v0 }, Lcom/facebook/react/bridge/ReadableMap;->getString(Ljava/lang/String;)Ljava/lang/String;
                        move-result-object v0
                        invoke-static { v0 }, $PROMPTS->isTrackingRequest(Ljava/lang/String;)Z
                        move-result v0
                        if-eqz v0, :show
                        const/4 v0, 0x2
                        new-array v0, v0, [Ljava/lang/Object;
                        const/4 v1, 0x0
                        const-string v2, "buttonClicked"
                        aput-object v2, v0, v1
                        const/4 v1, -0x2
                        invoke-static { v1 }, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
                        move-result-object v2
                        const/4 v1, 0x1
                        aput-object v2, v0, v1
                        invoke-interface { p3, v0 }, Lcom/facebook/react/bridge/Callback;->invoke([Ljava/lang/Object;)V
                        return-void
                    """,
                    ExternalLabel("show", getInstruction(0)),
                )
            }
        }
        if (notifications == true) {
            RequestPermissionsFingerprint.method.apply {
                addInstructionsWithLabels(
                    0,
                    """
                        invoke-static { p1 }, $PROMPTS->isNotificationRequest([Ljava/lang/String;)Z
                        move-result v0
                        if-eqz v0, :ask
                        invoke-static { p1 }, $PROMPTS->denied([Ljava/lang/String;)[I
                        move-result-object v0
                        invoke-interface { p3, p2, p1, v0 }, $PERMISSION_LISTENER->onRequestPermissionsResult(I[Ljava/lang/String;[I)Z
                        return-void
                    """,
                    ExternalLabel("ask", getInstruction(0)),
                )
            }
        }
    }
}
