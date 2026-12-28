package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableSetting
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.settingsFilterPatch

@Suppress("unused")
val hideMembershipTabPatch = bytecodePatch(
    name = "Hide Membership tab",
    description = "Removes the Membership tab from the bottom bar. Leave this off if you use the tab for your membership card.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, settingsFilterPatch)

    execute {
        enableSetting("hideMembershipTab")
    }
}
