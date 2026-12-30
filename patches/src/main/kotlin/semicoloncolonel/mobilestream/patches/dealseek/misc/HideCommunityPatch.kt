package semicoloncolonel.mobilestream.patches.dealseek.misc

import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patcher.patch.resourcePatch
import semicoloncolonel.mobilestream.patches.dealseek.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.disableExpoUpdatesPatch

// ─────────────────────────────────────────────────────────────────────────────
// DealSeek 1.72.0 — Hide community.
//
// The app asks useCommunityEnabled whether the community is offered in the
// selected country. It now always answers no. The app then leaves out the
// comments button on deals, "post to community", community posts in the deal
// calendar, public profiles and their badges, and the community notification
// settings, and it sends links to community screens to the home screen.
//
// With the community off, its tab turns into a list of DealSeek's own articles.
// TabLayout filters the tab list with a lookup object, {home, blog, top, ...},
// where "blog" is the community tab and takes its value from the "collections"
// setting. That value becomes false, so the tab is left out.
// ─────────────────────────────────────────────────────────────────────────────

private val hideCommunityInBundlePatch = rawResourcePatch {
    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        bundle.returnAtStart("useCommunityEnabled", HermesBundle.Value.FALSE)
        bundle.storeFalse("", listOf("explore", "collections", "top_deals", "name_brand"), "collections")
        file.writeBytes(bundle.toByteArray())
    }
}

@Suppress("unused")
val hideCommunityPatch = resourcePatch(
    name = "Hide community",
    description = "Removes the Community tab, comments on deals, and the other community features.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMMUNITY_COMPATIBILITY)

    dependsOn(hideCommunityInBundlePatch, disableExpoUpdatesPatch)
}
