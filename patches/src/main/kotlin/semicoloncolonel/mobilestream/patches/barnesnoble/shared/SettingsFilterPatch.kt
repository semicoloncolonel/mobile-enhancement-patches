package semicoloncolonel.mobilestream.patches.barnesnoble.shared

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// ─────────────────────────────────────────────────────────────────────────────
// Barnes & Noble 258 downloads one settings file with its tabs and colors.
// Tapcart's TurboSchemaModule hands it to JavaScript in two places: getConstants
// gives the copy saved on the phone, and buildFetchResult a new download. Both
// pass through BarnesNobleSettings, which does nothing until a patch turns on
// one of its switches. The saved copy itself is not changed.
// ─────────────────────────────────────────────────────────────────────────────

internal const val SETTINGS = "Lsemicoloncolonel/mobilestream/extension/barnesnoble/BarnesNobleSettings;"
private const val SCHEMA_MODULE = "Lcom/tapcart/turboschema/TurboSchemaModule;"

private object SettingsConstantsFingerprint : Fingerprint(
    definingClass = SCHEMA_MODULE,
    name = "getConstants",
    parameters = listOf(),
)

private object SettingsResultFingerprint : Fingerprint(
    definingClass = SCHEMA_MODULE,
    name = "buildFetchResult",
)

internal val settingsFilterPatch = bytecodePatch {
    extendWith("extensions/extension.mpe")

    execute {
        SettingsConstantsFingerprint.method.apply {
            val call = instructions.indexOfFirst {
                (it as? ReferenceInstruction)?.reference.toString().endsWith("->getSchema()Ljava/lang/String;")
            }
            if (call < 0) throw PatchException("Barnes & Noble: saved settings not found")
            val register = getInstruction<OneRegisterInstruction>(call + 1).registerA
            addInstructions(
                call + 2,
                """
                    invoke-static { v$register }, $SETTINGS->filterSettings(Ljava/lang/String;)Ljava/lang/String;
                    move-result-object v$register
                """,
            )
        }

        SettingsResultFingerprint.method.apply {
            val puts = instructions.withIndex().filter { (_, instruction) ->
                (instruction as? ReferenceInstruction)?.reference.toString()
                    .endsWith("->putString(Ljava/lang/String;Ljava/lang/String;)V")
            }.map { it.index }
            if (puts.isEmpty()) throw PatchException("Barnes & Noble: downloaded settings not found")
            puts.asReversed().forEach { index ->
                val put = getInstruction<FiveRegisterInstruction>(index)
                addInstructions(
                    index,
                    """
                        invoke-static { v${put.registerD}, v${put.registerE} }, $SETTINGS->filterResult(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
                        move-result-object v${put.registerE}
                    """,
                )
            }
        }
    }
}

private class SettingsSwitchFingerprint(name: String) : Fingerprint(
    definingClass = SETTINGS,
    name = name,
    returnType = "Z",
)

/** Turns on one of BarnesNobleSettings' switches. */
internal fun BytecodePatchContext.enableSetting(switch: String) {
    SettingsSwitchFingerprint(switch).method.returnEarly("const/4 v0, 0x1\nreturn v0")
}
