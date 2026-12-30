package semicoloncolonel.mobilestream.patches.kontan.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import semicoloncolonel.mobilestream.patches.kontan.shared.Constants
import semicoloncolonel.mobilestream.patches.kontan.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.shared.misc.gms.gmsCoreSupportPatch
import semicoloncolonel.mobilestream.patches.shared.misc.hasSignature

// Kontan 1.5.3 signs in with Google through Credential Manager. Google Play
// services shows the account picker, and then refuses a re-signed copy.
// GmsCore presents the original package name and certificate instead. See
// GmsCoreSupportBuilder for the details.

private const val MAIN_ACTIVITY = "Lco/id/kontannews/MainActivity;"

// The shared patch hooks the launch activity's onCreate. MainActivity only
// inherits it from Flutter's activity, which R8 renamed, so MainActivity gets
// an onCreate of its own that calls the inherited one. R8 made the inherited
// one final, and Android refuses to load a class that overrides a final
// method, so that flag is removed.
private val addOnCreatePatch = bytecodePatch {
    dependsOn(requireNativeLibs)

    execute {
        val activity = mutableClassDefBy(MAIN_ACTIVITY)
        if (activity.methods.any { it.name == "onCreate" }) return@execute
        val parent = activity.superclass ?: throw PatchException("Kontan MainActivity has no superclass")
        val inherited = mutableClassDefBy(parent).methods.firstOrNull {
            it.name == "onCreate" && it.hasSignature("V", "Landroid/os/Bundle;")
        } ?: throw PatchException("Kontan Flutter activity onCreate not found")
        inherited.accessFlags = inherited.accessFlags and AccessFlags.FINAL.value.inv()

        activity.methods.add(
            ImmutableMethod(
                MAIN_ACTIVITY,
                "onCreate",
                listOf(ImmutableMethodParameter("Landroid/os/Bundle;", null, null)),
                "V",
                AccessFlags.PUBLIC.value,
                null,
                null,
                MutableMethodImplementation(3),
            ).toMutable().apply {
                addInstructions(
                    0,
                    """
                        invoke-super { p0, p1 }, $parent->onCreate(Landroid/os/Bundle;)V
                        return-void
                    """,
                )
            },
        )
    }
}

@Suppress("unused")
val gmsCoreSupportPatch = gmsCoreSupportPatch(
    compatibility = Constants.COMPATIBILITY,
    appName = "Kontan",
    packageName = "co.id.kontannews",
    clonePackageName = "app.mobilestream.kontan",
    // SHA-1 of the Play app signing certificate.
    signature = "5208428b9ffe7eefae34524a811ea71f6daa8080",
    launcherActivity = MAIN_ACTIVITY,
    extraPatches = setOf(addOnCreatePatch),
)
