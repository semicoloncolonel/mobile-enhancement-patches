package semicoloncolonel.mobilestream.patches.redcross.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.redcross.shared.Constants

// ─────────────────────────────────────────────────────────────────────────────
// Red Cross Emergency 5.5.1 finds a ZIP code or a city with Google Places. That
// service checks the app's signature, so a patched app always answers "No
// results found", and no location can be added for alerts.
//
// LocationManager.searchUSLocation and getPlaceLocation are the only two calls.
// Both now use Android's own geocoder through LocationSearch. The first is
// answered on another thread: it suspends the coroutine, and LocationSearch
// resumes it. LocationsSearchViewModel tells LocationSearch when the search
// text changes, so an answer to an earlier search is dropped.
// ─────────────────────────────────────────────────────────────────────────────

private const val EXTENSION = "Lsemicoloncolonel/mobilestream/extension/redcross/LocationSearch;"
private const val MANAGER = "Lcom/cube/arc/hzd/lib/manager/LocationManager"
private const val VIEW_MODEL = "Lcom/cube/arc/hzd/viewmodels/LocationsSearchViewModel;"
private const val CONTINUATION = "Lkotlin/coroutines/jvm/internal/BaseContinuationImpl;"
private const val SUSPENDED = "Lkotlin/coroutines/intrinsics/CoroutineSingletons;"

private open class CoroutineFingerprint(name: String) : Fingerprint(
    custom = { method, _ ->
        method.implementation?.instructions?.any {
            it.opcode == Opcode.NEW_INSTANCE &&
                (it as ReferenceInstruction).reference.toString() == "$MANAGER${'$'}$name${'$'}1;"
        } == true
    },
)

private object SearchFingerprint : CoroutineFingerprint("searchUSLocation")
private object PlaceFingerprint : CoroutineFingerprint("getPlaceLocation")

@Suppress("unused")
val locationSearchPatch = bytecodePatch(
    name = "Fix location search",
    description = "Finds ZIP codes and cities with Android's own location search, because Google's does not work in a patched app.",
) {
    category("Interface")
    compatibleWith(Constants.EMERGENCY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS)

    extendWith("extensions/extension.mpe")

    execute {
        val resume = mutableClassDefBy(CONTINUATION).methods.singleOrNull {
            it.returnType == "V" && it.parameterTypes.map(CharSequence::toString) == listOf("Ljava/lang/Object;") &&
                it.name != "<init>"
        } ?: throw PatchException("Red Cross: coroutine resume method not found")
        mutableClassDefBy(EXTENSION).methods.first { it.name == "resume" }.addInstructions(
            0,
            """
                check-cast p0, $CONTINUATION
                invoke-virtual { p0, p1 }, $CONTINUATION->${resume.name}(Ljava/lang/Object;)V
                return-void
            """,
        )

        val place = PlaceFingerprint.method
        val result = place.parameterTypes[1].toString()

        SearchFingerprint.method.apply {
            val suspended = instructions.first {
                it.opcode == Opcode.SGET_OBJECT &&
                    ((it as ReferenceInstruction).reference as FieldReference).type == SUSPENDED
            }.let { (it as ReferenceInstruction).reference }
            addInstructions(
                0,
                """
                    move-object/from16 v0, p1
                    move-object/from16 v1, p4
                    move-object/from16 v2, p5
                    const-class v3, $result
                    invoke-static { v0, v1, v2, v3 }, $EXTENSION->search(Landroid/content/Context;Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Class;)V
                    sget-object v0, $suspended
                    return-object v0
                """,
            )
        }

        // The result's fields, in its constructor's order: title, subtitle,
        // primary, secondary, full text, place ID, and place types.
        val fields = classDefBy(result).methods.first { it.name == "<init>" }.implementation!!.instructions
            .filter { it.opcode == Opcode.IPUT_OBJECT }
            .map { (it as ReferenceInstruction).reference }
        if (fields.size != 7) throw PatchException("Red Cross: unexpected search result fields")

        place.apply {
            val spec = instructions.mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
                .firstOrNull { it.name == "<init>" && it.parameterTypes.size == 10 }?.definingClass
                ?: throw PatchException("Red Cross: location description not found")
            val otherLocation = instructions.first {
                it.opcode == Opcode.SGET_OBJECT &&
                    ((it as ReferenceInstruction).reference as FieldReference).type == "$MANAGER${'$'}LocationType;"
            }.let { (it as ReferenceInstruction).reference }
            addInstructions(
                0,
                """
                    move-object/from16 v6, p2
                    iget-object v0, v6, ${fields[0]}
                    iget-object v1, v6, ${fields[1]}
                    iget-object v2, v6, ${fields[5]}
                    iget-object v3, v6, ${fields[6]}
                    const-class v4, $spec
                    sget-object v5, $otherLocation
                    const-class v6, Lcom/google/android/gms/maps/model/LatLngBounds;
                    invoke-static/range { v0 .. v6 }, $EXTENSION->place(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/util/List;Ljava/lang/Class;Ljava/lang/Object;Ljava/lang/Class;)Ljava/lang/Object;
                    move-result-object v0
                    return-object v0
                """,
            )
        }

        val setQuery = mutableClassDefBy(VIEW_MODEL).methods.singleOrNull {
            it.returnType == "V" && it.parameterTypes.map(CharSequence::toString) ==
                listOf("Landroid/content/Context;", "Ljava/lang/String;")
        } ?: throw PatchException("Red Cross: search text method not found")
        setQuery.addInstructions(0, "invoke-static { }, $EXTENSION->typed()V")
    }
}
