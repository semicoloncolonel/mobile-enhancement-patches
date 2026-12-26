package semicoloncolonel.mobilestream.patches.disney.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.stringOption
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import semicoloncolonel.mobilestream.patches.disney.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// Disney+ downloads a schedule of themed launch videos (splashItems in
// app-start-1.2.json), each with dates and countries. It keeps the videos for
// the viewer's country in files/splash-video, and plays the first one whose
// dates include today. Only TVs and Meta headsets play them. Phones use the
// LOTTIE launch mode, and the schedule has no Lottie animations.
//
// Three changes make a phone play one of them on every launch:
// - The schedule holds only the chosen video, with dates that always match. It
//   is replaced in the StartupConfigData constructors, so the downloaded, the
//   filtered, and the stored schedule all have it.
// - The method that lists a schedule entry's files for a launch mode gives
//   LOTTIE the video too, so phones download it.
// - The launch mode becomes VIDEO instead of LOTTIE once the video is stored.
//   Phone builds ship an empty default video, so until then the normal
//   animation plays.
//
// Skip launch video is on by default and forces the NONE mode. This patch is
// the one that has to be chosen, so it takes that change back out.

private const val LAUNCH_VIDEO = "Lsemicoloncolonel/mobilestream/extension/disney/misc/DisneyLaunchVideo;"
private const val SPLASH_MODE = "Lcom/bamtechmedia/dominguez/splash/SplashMode;"
private const val CONFIG_MODEL = "Lcom/bamtechmedia/dominguez/config/model"
private const val STARTUP_CONFIG = "$CONFIG_MODEL/StartupConfigData;"

private val videos = mapOf(
    "Winter holidays" to "splash-winter-holidays-2026.mp4",
    "Halloween" to "splash-halloween.mp4",
    "Avatar" to "splash-avatar.mp4",
    "Avengers: Doomsday" to "splash-avengers-doomsday.mp4",
    "Grogu" to "splash-grogu.mp4",
    "Percy Jackson" to "splash-percy-jackson-s3.mp4",
    "The Devil Wears Prada" to "splash-dwp.mp4",
    "Toy Story" to "splash-toystory.mp4",
)

internal object SplashFilesFingerprint : Fingerprint(
    returnType = "Ljava/util/List;",
    parameters = listOf("$CONFIG_MODEL/SplashConfigItem;", SPLASH_MODE, "Z"),
)

private object LaunchVideoFileNameFingerprint : Fingerprint(
    definingClass = LAUNCH_VIDEO,
    name = "fileName",
    returnType = "Ljava/lang/String;",
)

private fun Instruction.readsMode(name: String) = opcode == Opcode.SGET_OBJECT &&
    ((this as ReferenceInstruction).reference as FieldReference).let {
        it.definingClass == SPLASH_MODE && it.name == name
    }

@Suppress("unused")
val chooseLaunchVideoPatch = bytecodePatch(
    name = "Choose launch video (experimental)",
    description = "Plays one of the themed Disney+ launch videos every time the app opens, all year. The app downloads " +
        "the video from Disney the first time it opens, and plays it from the next time on. " +
        "The videos are widescreen, so an upright phone shows them as a band across the middle. " +
        "Replaces Skip launch video. Experimental. Confirmed on a phone with 26.22.0 only.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    extendWith("extensions/extension.mpe")

    val video by stringOption(
        key = "video",
        default = videos.getValue("Winter holidays"),
        values = videos,
        title = "Launch video",
        description = "The video to play.",
        required = true,
    ) { it in videos.values }

    execute {
        LaunchVideoFileNameFingerprint.method.returnEarly("const-string v0, \"$video\"\nreturn-object v0")

        // Both constructors that store the list. The third one calls the second.
        val constructors = mutableClassDefBy(STARTUP_CONFIG).methods.mapNotNull { method ->
            val index = method.implementation?.instructions?.indexOfFirst {
                it.opcode == Opcode.IPUT_OBJECT &&
                    ((it as ReferenceInstruction).reference as FieldReference).type == "Ljava/util/List;"
            } ?: -1
            if (index < 0) null else method to index
        }
        if (constructors.size != 2) {
            throw PatchException("Expected two constructors that store the schedule, found ${constructors.size}")
        }
        constructors.forEach { (method, index) ->
            val register = (method.instructions.elementAt(index) as TwoRegisterInstruction).registerA
            // Labels on the store have to stay in front of the new call.
            method.addInstructions(
                index + 1,
                """
                    invoke-static { v$register }, $LAUNCH_VIDEO->schedule(Ljava/util/List;)Ljava/util/List;
                    move-result-object v$register
                    ${(method.instructions.elementAt(index) as ReferenceInstruction).let {
                    val receiver = (it as TwoRegisterInstruction).registerB
                    val field = it.reference as FieldReference
                    "iput-object v$register, v$receiver, $STARTUP_CONFIG->${field.name}:${field.type}"
                }}
                """,
            )
        }

        SplashFilesFingerprint.method.returnEarly(
            """
                invoke-static { p1 }, $LAUNCH_VIDEO->addresses(Ljava/lang/Enum;)Ljava/util/List;
                move-result-object v0
                return-object v0
            """,
        )

        SplashModeSelectorFingerprint.method.apply {
            val index = instructions.indexOfLast { it.readsMode("LOTTIE") }
            if (index < 0) throw PatchException("The phone launch mode was not found")
            val mode = (instructions.elementAt(index) as OneRegisterInstruction).registerA
            // The mode is returned next, so any other local register is free.
            val free = if (mode == 0) 1 else 0
            addInstructionsWithLabels(
                index + 1,
                """
                    invoke-static { }, $LAUNCH_VIDEO->isReady()Z
                    move-result v$free
                    if-eqz v$free, :animation
                    sget-object v$mode, $SPLASH_MODE->VIDEO:$SPLASH_MODE
                    :animation
                    nop
                """,
            )
        }
    }

    finalize {
        SplashModeSelectorFingerprint.method.apply {
            val (first, second) = instructions.take(2)
            if (first.readsMode("NONE") && second.opcode == Opcode.RETURN_OBJECT) removeInstructions(0, 2)
        }
    }
}
