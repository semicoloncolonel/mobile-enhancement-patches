package semicoloncolonel.mobilestream.patches.citizen.privacy

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.citizen.shared.BACKGROUND_LOCATION
import semicoloncolonel.mobilestream.patches.citizen.shared.Constants
import semicoloncolonel.mobilestream.patches.citizen.shared.LOCATION_HELPER
import semicoloncolonel.mobilestream.patches.citizen.shared.askForApproximateInsteadOf
import semicoloncolonel.mobilestream.patches.citizen.shared.removePermission
import semicoloncolonel.mobilestream.patches.citizen.shared.requireNativeLibs

// Citizen 0.1323.0 follows the phone in the background in three ways:
//
//   LocationFetcher asks Play services for an update every 15 minutes, from
//     each launch, phone restart, and app update. LocationUpdatesBroadcastReceiver
//     uploads each one that arrives while the app is closed.
//   A silent push of the type SILENT_LOCATION_UPDATE starts LocationGetService,
//     which uploads the current position.
//   UpdateLocationWorker does the same on a timer, when the server turns it on.
//
// Without the permission, Android gives the app no position while it is closed.
// The three are also turned off, because the app is told that it has the
// permission (see LocationPermissions) and would keep trying.
//
// A Protect session or an agent call that the user starts is a foreground
// service, which Android allows without the permission. Those still work.
private val removeBackgroundLocationPatch = resourcePatch {
    execute { removePermission(BACKGROUND_LOCATION) }
}

// LocationFetcher's registration for the updates.
internal object RegisterLocationUpdatesFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf(),
    strings = listOf(
        "sp0n.citizen.receivers.LocationUpdatesBroadcastReceiver.ACTION_PROCESS_UPDATES",
        "Can't run since we don't have location permission",
    ),
)

internal object LocationUpdatesReceiverFingerprint : Fingerprint(
    definingClass = "Lsp0n/citizen/receivers/LocationUpdatesBroadcastReceiver;",
    name = "onReceive",
    returnType = "V",
)

internal object LocationWorkerEnabledFingerprint : Fingerprint(
    definingClass = "Lsp0n/citizen/data/variablesettings/FeatureConfigValue\$PeriodicLocationUpdates;",
    name = "getWorkerEnabled",
    returnType = "Z",
)

// MessageReceivedUseCase, which handles every push message.
internal object SilentLocationPushFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("Processing Silent Location Update push"),
)

@Suppress("unused")
val disableBackgroundLocationPatch = bytecodePatch(
    name = "Disable background location tracking",
    description = "Removes location access while the app is closed and the prompts to allow it all the time. Nearby " +
        "alerts and your Safety Network use the place where you last opened Citizen. A Protect session you start " +
        "still shares your location.",
    default = false,
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, removeBackgroundLocationPatch)

    execute {
        RegisterLocationUpdatesFingerprint.method.returnEarly()
        LocationUpdatesReceiverFingerprint.method.returnEarly()
        LocationWorkerEnabledFingerprint.method.returnEarly(false)

        // The push handler starts the service only with background access.
        SilentLocationPushFingerprint.method.apply {
            val check = instructions.indexOfFirst {
                ((it as? ReferenceInstruction)?.reference as? MethodReference)?.let { reference ->
                    reference.definingClass == LOCATION_HELPER && reference.name == "isBackgroundLocationGranted"
                } == true
            }
            if (check < 0) throw PatchException("The silent location push does not check for background access")
            val register = getInstruction<OneRegisterInstruction>(check + 1).registerA
            addInstruction(check + 2, "const/4 v$register, 0x0")
        }

        askForApproximateInsteadOf(BACKGROUND_LOCATION)
    }
}
