package semicoloncolonel.mobilestream.patches.redcross.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import org.w3c.dom.Element
import semicoloncolonel.mobilestream.patches.redcross.shared.Constants

// ─────────────────────────────────────────────────────────────────────────────
// Red Cross Emergency 5.5.1 ships its guides, checklists, and quizzes inside
// the app, so they already work offline. The list of open shelters and other
// Red Cross sites does not: EocManager.getEocFacilities() downloads it and
// keeps it only in memory, so without a connection the screen shows an error.
//
// The method now does three more things:
//
//   After a download    the list is saved on the phone
//   After a failure     the saved list is shown, if there is one. Every site's
//                       name starts with the time the list was saved, because
//                       a shelter can fill up or close at any time
//   On the next visit   a list that came from the phone is not treated as
//                       loaded, so the app asks the server again
//
// The screen loads the list once, when it is created. While a saved list is
// shown, the extension repeats that first load every half minute through a
// method added to the screen's view model, so the live list replaces the saved
// one soon after the connection returns.
//
// Weather alerts are never saved. An old alert must not look current.
//
// The app's Gson and its models are renamed. Gson is found by the text of its
// toString(), and the rest by their place in the method.
// ─────────────────────────────────────────────────────────────────────────────

private const val EXTENSION = "Lsemicoloncolonel/mobilestream/extension/redcross/OfflineShelters;"
private const val CONTINUATION = "Lcom/cube/arc/hzd/lib/manager/EocManager\$getEocFacilities\$1;"

private object GetFacilitiesFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    custom = { method, classDef ->
        classDef.type.startsWith("Lcom/cube/arc/hzd/lib/manager/") && !classDef.type.contains("\$") &&
            method.implementation?.instructions?.any {
                it.opcode == Opcode.NEW_INSTANCE &&
                    ((it as ReferenceInstruction).reference as TypeReference).type == CONTINUATION
            } == true
    },
)

private object ShelterScreenFingerprint : Fingerprint(
    definingClass = "Lcom/cube/arc/hzd/viewmodels/MapsAndSheltersViewModel;",
    name = "<init>",
)

private object GsonFingerprint : Fingerprint(
    name = "toString",
    strings = listOf("{serializeNulls:false,factories:"),
)

// A site's card shows one line of its name, which the saved time would fill.
private val siteNameLinesPatch = resourcePatch {
    execute {
        document("res/layout/view_map_facility_card_list_item.xml").use { document ->
            val views = document.getElementsByTagName("*")
            val title = (0 until views.length).map { views.item(it) as Element }
                .firstOrNull { it.getAttribute("android:id").endsWith("/text_title") }
                ?: throw PatchException("Red Cross: site name view not found")
            title.setAttribute("android:maxLines", "3")
        }
    }
}

@Suppress("unused")
val offlineSheltersPatch = bytecodePatch(
    name = "Save shelters for offline use",
    description = "Shows the last saved list of open shelters and Red Cross sites when there is no connection. Each site shows when the list was saved.",
) {
    category("Interface")
    compatibleWith(Constants.EMERGENCY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS, siteNameLinesPatch)

    extendWith("extensions/extension.mpe")

    execute {
        val gson = classDefBy(GsonFingerprint.classDef.type)
        fun gsonMethod(returnType: String, vararg parameters: String) = gson.methods.filter {
            AccessFlags.PUBLIC.isSet(it.accessFlags) && it.returnType == returnType &&
                it.parameterTypes.map { type -> type.toString() } == parameters.toList()
        }.singleOrNull() ?: throw PatchException("Gson method (${parameters.joinToString()}) not found")

        val toJson = gsonMethod("Ljava/lang/String;", "Ljava/lang/Object;")
        val fromJson = gsonMethod("Ljava/lang/Object;", "Ljava/lang/Class;", "Ljava/lang/String;")

        val getFacilities = GetFacilitiesFingerprint.method
        addReload(getFacilities)

        getFacilities.apply {
            fun reference(index: Int) = (getInstruction(index) as ReferenceInstruction).reference as MethodReference

            // facilities.getData(), whose result decides if the list is loaded.
            val getData = instructions.indexOfFirst {
                it.opcode == Opcode.INVOKE_VIRTUAL &&
                    ((it as ReferenceInstruction).reference as MethodReference).returnType == "Ljava/util/List;"
            }
            if (getData < 0) throw PatchException("Red Cross: facilities list not found")
            val facilities = reference(getData).definingClass

            // The flows' setters: list.setValue(facilities), then state.update(null, loaded).
            val setList = instructions.withIndex().last { (_, it) ->
                it.opcode == Opcode.CHECK_CAST && ((it as ReferenceInstruction).reference as TypeReference).type == facilities
            }.index.let { cast ->
                (cast until instructions.count()).first { getInstruction(it).opcode == Opcode.INVOKE_VIRTUAL }
            }
            val setState = (setList + 1 until instructions.count()).first {
                getInstruction(it).opcode == Opcode.INVOKE_VIRTUAL && reference(it).returnType == "Z"
            }
            val loaded = (setList + 1 until setState).map { getInstruction(it) }
                .first { it.opcode == Opcode.SGET_OBJECT }.let { (it as ReferenceInstruction).reference }

            // The start of the failure path, after the last return of the success path.
            val failure = setState + 2
            if (getInstruction(setState + 1).opcode != Opcode.RETURN_OBJECT ||
                getInstruction(failure).opcode != Opcode.INVOKE_STATIC ||
                getInstruction(failure + 1).opcode != Opcode.MOVE_RESULT_OBJECT
            ) {
                throw PatchException("Red Cross: facilities failure path changed")
            }
            // The registers this version uses: v2 Unit, v3 list flow, v4 null,
            // v5 state flow. v0, v1, v6, and p1 are free on the failure path.
            if (implementation!!.registerCount != 9 ||
                getInstruction<OneRegisterInstruction>(setState + 1).registerA != 2
            ) {
                throw PatchException("Red Cross: facilities registers changed")
            }

            val original = getInstruction(failure)
            val originalCall = (original as ReferenceInstruction).reference
            replaceInstruction(failure, "invoke-static { }, $EXTENSION->load()Ljava/lang/String;")
            addInstructionsWithLabels(
                failure + 1,
                """
                    move-result-object p1
                    if-eqz p1, :fail
                    new-instance v1, ${gson.type}
                    invoke-direct { v1 }, ${gson.type}-><init>()V
                    const-class v0, $facilities
                    invoke-virtual { v1, v0, p1 }, ${gson.type}->${fromJson.name}(Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Object;
                    move-result-object p1
                    if-eqz p1, :fail
                    invoke-virtual { v3, p1 }, ${reference(setList)}
                    sget-object p1, $loaded
                    invoke-virtual { v5, v4, p1 }, ${reference(setState)}
                    return-object v2
                    :fail
                    invoke-static { }, $originalCall
                """,
            )

            // The list was just downloaded: save it. v3 still holds the flow.
            addInstructions(
                setState + 1,
                """
                    invoke-virtual { v3 }, ${reference(setList).definingClass}->getValue()Ljava/lang/Object;
                    move-result-object p0
                    new-instance p1, ${gson.type}
                    invoke-direct { p1 }, ${gson.type}-><init>()V
                    invoke-virtual { p1, p0 }, ${gson.type}->${toJson.name}(Ljava/lang/Object;)Ljava/lang/String;
                    move-result-object p0
                    invoke-static { p0 }, $EXTENSION->save(Ljava/lang/String;)V
                """,
            )

            // A saved list does not count as loaded.
            val list = getInstruction<OneRegisterInstruction>(getData + 1).registerA
            addInstructions(
                getData + 2,
                """
                    invoke-static { v$list }, $EXTENSION->loadedList(Ljava/util/List;)Ljava/util/List;
                    move-result-object v$list
                """,
            )
        }
    }
}

/** Adds mspReload() to the shelter screen's view model, a copy of the launch that loads the list. */
private fun BytecodePatchContext.addReload(getFacilities: Method) {
    val constructor = ShelterScreenFingerprint.method
    val code = constructor.instructions.toList()
    fun reference(index: Int) = (code[index] as ReferenceInstruction).reference

    // viewModelScope.launch { EocManager.getEocFacilities() }
    val create = code.indexOfLast { it.opcode == Opcode.NEW_INSTANCE }
    val load = classDefBy((reference(create) as TypeReference).type)
    val loadsList = load.methods.any { method ->
        method.implementation?.instructions?.any {
            (it as? ReferenceInstruction)?.reference?.let { ref ->
                ref is MethodReference && ref.definingClass == getFacilities.definingClass && ref.name == getFacilities.name
            } == true
        } == true
    }
    val scope = create - 2
    val initialize = (create until code.size).first { code[it].opcode == Opcode.INVOKE_DIRECT }
    val launch = (initialize until code.size).first { code[it].opcode == Opcode.INVOKE_STATIC }
    if (!loadsList || code[scope].opcode != Opcode.INVOKE_STATIC) {
        throw PatchException("Red Cross: the shelter screen no longer loads the list when it is created")
    }

    val viewModel = mutableClassDefBy(constructor.definingClass)
    viewModel.methods.add(
        ImmutableMethod(
            viewModel.type, "mspReload", emptyList(), "V",
            AccessFlags.PUBLIC.value, null, null, MutableMethodImplementation(5),
        ).toMutable().apply {
            addInstructions(
                0,
                """
                    invoke-static { p0 }, ${reference(scope)}
                    move-result-object v0
                    new-instance v1, ${load.type}
                    const/4 v2, 0x2
                    const/4 v3, 0x0
                    invoke-direct { v1, v2, v3 }, ${reference(initialize)}
                    const/4 v2, 0x3
                    invoke-static { v0, v3, v1, v2 }, ${reference(launch)}
                    return-void
                """,
            )
        },
    )
    constructor.addInstructions(scope, "invoke-static { p0 }, $EXTENSION->screen(Ljava/lang/Object;)V")
}
