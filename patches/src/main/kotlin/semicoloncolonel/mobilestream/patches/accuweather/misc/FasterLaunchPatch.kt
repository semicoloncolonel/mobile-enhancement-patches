package semicoloncolonel.mobilestream.patches.accuweather.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import semicoloncolonel.mobilestream.patches.accuweather.shared.Constants

// ─────────────────────────────────────────────────────────────────────────────
// AccuWeather 21.2.3 finds your location before it loads the home page. It asks
// Google Play services, then GPS, and gives each one 15 seconds. Without a fix,
// such as indoors with Google Location Accuracy off, the screen stays blank for
// 30 seconds. The unmodified app does the same.
//
// When both give up, the app uses the last location it saved. LaunchLocation
// shortens the two waits while the app is opening, so that happens sooner.
// Widgets and background updates keep the full wait.
// ─────────────────────────────────────────────────────────────────────────────

private const val EXTENSION = "Lsemicoloncolonel/mobilestream/extension/accuweather/LaunchLocation;"

private object PlayServicesLocationFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    strings = listOf("Google Play Services not available, cannot fetch current location."),
)

private object GpsLocationFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    strings = listOf("gps", "Failed to fetch current location"),
)

private object HomeOnCreateFingerprint : Fingerprint(
    definingClass = "Lcom/accuweather/android/home/ui/HomeActivity;",
    name = "onCreate",
    parameters = listOf("Landroid/os/Bundle;"),
)

@Suppress("unused")
val fasterLaunchPatch = bytecodePatch(
    name = "Faster launch",
    description = "Opens the app with your last location when a new one takes more than a few seconds to find. Otherwise the screen can stay blank for 30 seconds.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS)

    extendWith("extensions/extension.mpe")

    execute {
        HomeOnCreateFingerprint.method.addInstructions(0, "invoke-static { }, $EXTENSION->opened()V")

        mapOf(
            PlayServicesLocationFingerprint to "playServicesTimeout",
            GpsLocationFingerprint to "gpsTimeout",
        ).forEach { (fingerprint, timeout) ->
            fingerprint.method.apply {
                // The timeout is the only long the method reads from a field.
                val read = instructions.withIndex().singleOrNull { (_, it) -> it.opcode == Opcode.IGET_WIDE }?.index
                    ?: throw PatchException("AccuWeather: location timeout not found")
                val low = getInstruction<TwoRegisterInstruction>(read).registerA
                addInstructions(
                    read + 1,
                    """
                        invoke-static/range { v$low .. v${low + 1} }, $EXTENSION->$timeout(J)J
                        move-result-wide v$low
                    """,
                )
            }
        }
    }
}
