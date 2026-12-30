package semicoloncolonel.mobilestream.patches.citizen.shared

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.ResourcePatchContext
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import org.w3c.dom.Element

// Citizen 0.1323.0. The app treats every location permission below "precise"
// and "all the time" as a problem to solve: an onboarding step, banners on the
// home, alerts, and incident screens, and a dialog that sends the user to the
// Android settings when a request is refused. Removing a permission from the
// manifest alone would leave all of them in place.
//
// So the app's own code is also pointed at the approximate permission wherever
// it names the removed one. A check then passes once approximate location is
// allowed, a request asks for approximate location, and the prompts stay away.
// Without any location permission, the app still sees that it has none.
internal const val FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"
internal const val BACKGROUND_LOCATION = "android.permission.ACCESS_BACKGROUND_LOCATION"
private const val COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION"
private const val APP_PACKAGE = "Lsp0n/citizen/"

internal fun ResourcePatchContext.removePermission(name: String) {
    document("AndroidManifest.xml").use { document ->
        val manifest = document.documentElement
        val permissions = document.getElementsByTagName("uses-permission")
        (0 until permissions.length)
            .map { permissions.item(it) as Element }
            .filter { it.getAttribute("android:name") == name }
            .forEach { manifest.removeChild(it) }
    }
}

private fun Instruction.isString(value: String) =
    ((this as? ReferenceInstruction)?.reference as? StringReference)?.string == value

// R8 renamed many of the app's classes, but they still refer to classes that
// kept their names. The AndroidX and Mapbox classes that check for precise
// location do not, and they have to see the real permission.
private fun ClassDef.belongsToApp() = type.startsWith(APP_PACKAGE) ||
    fields.any { it.type.startsWith(APP_PACKAGE) } ||
    methods.any { method ->
        method.implementation?.instructions?.any { instruction ->
            (instruction as? ReferenceInstruction)?.reference?.toString()?.contains(APP_PACKAGE) == true
        } == true
    }

internal fun BytecodePatchContext.askForApproximateInsteadOf(permission: String) {
    // Collect first, mutate after: mutableClassDefBy swaps the class map
    // entry, which must not happen mid-iteration.
    val targets = mutableListOf<String>()
    classDefForEach { classDef ->
        val namesPermission = classDef.methods.any { method ->
            method.implementation?.instructions?.any { it.isString(permission) } == true
        }
        if (namesPermission && classDef.belongsToApp()) targets += classDef.type
    }
    if (LOCATION_HELPER !in targets) throw PatchException("$permission is not checked by $LOCATION_HELPER")

    targets.forEach { type ->
        mutableClassDefBy(type).methods.forEach { method ->
            // Snapshot: replaceInstruction mutates the live list.
            method.implementation?.instructions?.toList()?.forEachIndexed { index, instruction ->
                if (!instruction.isString(permission)) return@forEachIndexed
                val register = (instruction as OneRegisterInstruction).registerA
                method.replaceInstruction(index, "const-string v$register, \"$COARSE_LOCATION\"")
            }
        }
    }
}

internal const val LOCATION_HELPER = "Lsp0n/citizen/api/LocationHelper;"
