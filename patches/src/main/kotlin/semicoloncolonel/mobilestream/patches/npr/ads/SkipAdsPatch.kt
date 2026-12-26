package semicoloncolonel.mobilestream.patches.npr.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import semicoloncolonel.mobilestream.patches.npr.shared.Constants
import semicoloncolonel.mobilestream.patches.npr.shared.NPR_WEB_CLEANUP
import semicoloncolonel.mobilestream.patches.npr.shared.callsMethod
import semicoloncolonel.mobilestream.patches.npr.shared.webViewPageMethod

// NPR 7.10.0. The app's org.npr classes keep their names.
//
// - Sponsor banners: every sponsorship slot in the feed, both the full-width
//   modules and the ads placed inside headline lists, is rendered by
//   SponsorshipModuleViewHolder. Its bind method now hides the slot's root
//   view and gives it zero height: the slot is a RecyclerView row, and a
//   RecyclerView keeps a hidden row's height, which left a blank block. The
//   Prebid, Amazon, and Ad Manager requests behind it are also not made.
// - Video: full-screen videos get their pre-roll ad tag from the item's
//   sponsorship URL when the media item is built. With no ad tag, the player
//   skips IMA and starts the video. The same URL still works as the tap-through
//   link on audio sponsorship cards.
// - Web pages: stories that open as npr.org pages inside the app have their
//   ad slots collapsed, so no blank space is left where an ad would load.
//
// Sponsorship credits read inside podcast episodes and the live stream are
// part of the audio and still play.

private const val VIEW_HOLDER = "Lorg/npr/one/modules/module/SponsorshipModuleViewHolder;"

internal object SponsorshipBindFingerprint : Fingerprint(
    definingClass = VIEW_HOLDER,
    returnType = "V",
    parameters = listOf("Lorg/npr/one/base/data/model/NPRItemVM;"),
    custom = { method, _ -> method.name.startsWith("bind") },
)

internal object SponsorshipBidFingerprint : Fingerprint(
    definingClass = VIEW_HOLDER,
    name = "requestBidAndLoadAds",
    returnType = "V",
)

internal object VideoMediaItemFingerprint : Fingerprint(
    definingClass = "Lorg/npr/one/player/view/FullScreenVideoViewModel;",
    name = "recToMediaItem",
    returnType = "Landroidx/media3/common/MediaItem;",
)

// 7.12.0 renames these classes, methods, and fields. The bid request keeps its
// log message, the bind method is the one in the same class that sets the ad
// unit, and the media item keeps its null-check message.
internal object RenamedSponsorshipBidFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("calling initiateBidRequests "),
)

internal object RenamedVideoMediaItemFingerprint : Fingerprint(
    strings = listOf("rec", "setMediaId(...)"),
    custom = { method, _ -> method.parameterTypes.size == 1 },
)

@Suppress("unused")
val skipAdsPatch = bytecodePatch(
    name = "Skip ads",
    description = "Removes the sponsor banners in the feed, the ad spaces in web stories, and the ads before videos.",
) {
    category("Ads")
    compatibleWith(Constants.COMPATIBILITY)

    extendWith("extensions/extension.mpe")

    execute {
        webViewPageMethod().addInstruction(
            0,
            "invoke-static { p0 }, $NPR_WEB_CLEANUP->hideAds(Landroid/webkit/WebView;)V",
        )

        val bid = SponsorshipBidFingerprint.methodOrNull ?: RenamedSponsorshipBidFingerprint.method
        val bind = SponsorshipBindFingerprint.methodOrNull
            ?: mutableClassDefBy(bid.definingClass).methods.singleOrNull {
                it.returnType == "V" && it.parameterTypes.size == 1 && it.callsMethod("setAdUnitId")
            } ?: throw PatchException("Sponsorship bind method not found")
        // The slot's root is the only ViewGroup the bind method reads.
        val rootView = bind.implementation!!.instructions.firstNotNullOfOrNull {
            ((it as? ReferenceInstruction)?.reference as? FieldReference)
                ?.takeIf { field -> field.definingClass == bid.definingClass && field.type == "Landroid/view/ViewGroup;" }
        } ?: throw PatchException("Sponsorship root view not found")
        bind.addInstructions(
            0,
            """
                iget-object v0, p0, $rootView
                invoke-static { v0 }, Lsemicoloncolonel/mobilestream/extension/npr/AdRowCollapser;->collapse(Landroid/view/View;)V
                return-void
            """,
        )
        bid.addInstructions(0, "return-void")

        (VideoMediaItemFingerprint.methodOrNull ?: RenamedVideoMediaItemFingerprint.method).apply {
            val instructions = implementation!!.instructions.toList()
            val named = instructions.indexOfFirst {
                it.opcode == Opcode.IGET_OBJECT &&
                    ((it as ReferenceInstruction).reference as FieldReference).name == "sponsorshipRelatedUrl"
            }
            // Renamed: the ad tag is the one value that is read, checked for null,
            // and only then turned into a new object.
            val index = if (named != -1) named else instructions.indices.firstOrNull { i ->
                instructions[i].opcode == Opcode.IGET_OBJECT &&
                    instructions.getOrNull(i + 1)?.opcode == Opcode.IF_EQZ &&
                    instructions.getOrNull(i + 2)?.opcode == Opcode.NEW_INSTANCE
            } ?: -1
            if (index == -1) throw PatchException("sponsorshipRelatedUrl read not found in recToMediaItem")
            val register = (instructions[index] as TwoRegisterInstruction).registerA
            replaceInstruction(index, "const/4 v$register, 0x0")
        }
    }
}
