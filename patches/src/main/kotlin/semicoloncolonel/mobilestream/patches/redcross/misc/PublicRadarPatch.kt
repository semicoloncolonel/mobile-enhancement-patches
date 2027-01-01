package semicoloncolonel.mobilestream.patches.redcross.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import semicoloncolonel.mobilestream.patches.redcross.shared.Constants

// ─────────────────────────────────────────────────────────────────────────────
// Red Cross Emergency 5.5.1 draws its Radar map layer with OpenWeather's
// tiles. The key for them comes from a server that asks Firebase App Check to
// confirm the app, which it does only for the Red Cross's own build, so a
// patched app has no key and no weather layers.
//
// The Radar layer now uses the public NEXRAD mosaic of the National Weather
// Service's radars, served by the Iowa Environmental Mesonet at Iowa State
// University. It needs no key, and it covers the contiguous United States. The
// layer is drawn without waiting for a key, and RadarTiles supplies its tiles.
// The other weather layers have no equivalent there and are left as they are.
// ─────────────────────────────────────────────────────────────────────────────

private const val EXTENSION = "Lsemicoloncolonel/mobilestream/extension/redcross/RadarTiles;"

private object RadarTileFingerprint : Fingerprint(
    parameters = listOf("I", "I", "I"),
    strings = listOf("https://maps.openweathermap.org/maps/2.0/radar/"),
)

private object RadarLayerFingerprint : Fingerprint(
    strings = listOf("Set the MapOverlayManager tiles API key when the app is initialised"),
    custom = { method, _ ->
        method.implementation?.instructions?.any {
            (it as? ReferenceInstruction)?.reference.toString() == "Ljava/lang/System;->currentTimeMillis()J"
        } == true
    },
)

@Suppress("unused")
val publicRadarPatch = bytecodePatch(
    name = "Public weather radar",
    description = "Draws the map's Radar layer from public National Weather Service radar, which works in a patched app.",
) {
    category("Interface")
    compatibleWith(Constants.EMERGENCY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS)

    extendWith("extensions/extension.mpe")

    execute {
        // The layer stops without a key. It is not used after this.
        val radarLayer = RadarLayerFingerprint.classDef.type
        RadarLayerFingerprint.method.apply {
            val readKey = instructions.indexOfFirst {
                it.opcode == Opcode.IGET_OBJECT &&
                    ((it as ReferenceInstruction).reference as FieldReference).type == "Ljava/lang/String;"
            }
            if (readKey < 0) throw PatchException("Red Cross: radar key not found")
            val key = getInstruction<TwoRegisterInstruction>(readKey).registerA
            addInstruction(readKey + 1, "const-string v$key, \"\"")
        }

        // The map asks for a key before it adds a layer of this type.
        var checks = 0
        mutableClassDefBy("Lcom/cube/arc/hzd/fragments/MapFragment;").methods.forEach { method ->
            val indices = method.implementation?.instructions?.withIndex()?.filter { (_, it) ->
                it.opcode == Opcode.INSTANCE_OF &&
                    ((it as ReferenceInstruction).reference as TypeReference).type == radarLayer
            }?.map { it.index }.orEmpty()
            indices.forEach {
                val register = method.getInstruction<TwoRegisterInstruction>(it).registerA
                method.replaceInstruction(it, "const/4 v$register, 0x0")
                checks++
            }
        }
        if (checks != 1) throw PatchException("Red Cross: expected one radar key check, found $checks")

        RadarTileFingerprint.method.apply {
            val tile = returnType
            val noTile = instructions.first {
                it.opcode == Opcode.SGET_OBJECT && ((it as ReferenceInstruction).reference as FieldReference).type == tile
            }.let { (it as ReferenceInstruction).reference }
            addInstructionsWithLabels(
                0,
                """
                    invoke-static/range { p1 .. p3 }, $EXTENSION->tile(III)[B
                    move-result-object v1
                    if-eqz v1, :none
                    new-instance v0, $tile
                    const/16 v2, 0x100
                    invoke-direct { v0, v1, v2, v2 }, $tile-><init>([BII)V
                    return-object v0
                    :none
                    sget-object v0, $noTile
                    return-object v0
                """,
            )
        }
    }
}
