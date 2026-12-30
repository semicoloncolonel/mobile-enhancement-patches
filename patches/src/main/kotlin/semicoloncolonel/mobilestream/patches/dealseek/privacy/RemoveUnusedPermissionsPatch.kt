package semicoloncolonel.mobilestream.patches.dealseek.privacy

import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element
import semicoloncolonel.mobilestream.patches.dealseek.shared.Constants

// DealSeek 1.72.0 declares these from the defaults of the Expo libraries it
// includes. Its JavaScript never calls the contacts library, only defines the
// audio recorder, and never asks to draw over other apps. The camera and
// storage permissions stay, because the profile photo uses them.
private val UNUSED = setOf(
    "android.permission.READ_CONTACTS",
    "android.permission.WRITE_CONTACTS",
    "android.permission.RECORD_AUDIO",
    "android.permission.SYSTEM_ALERT_WINDOW",
)

@Suppress("unused")
val removeUnusedPermissionsPatch = resourcePatch(
    name = "Remove unused permissions",
    description = "Removes the app's permissions for contacts, the microphone, and drawing over other apps, " +
        "which no feature uses.",
) {
    category("Privacy")
    compatibleWith(Constants.COMMUNITY_COMPATIBILITY)

    execute {
        document("AndroidManifest.xml").use { document ->
            val manifest = document.getElementsByTagName("manifest").item(0) as Element
            val permissions = document.getElementsByTagName("uses-permission")
            (0 until permissions.length)
                .map { permissions.item(it) as Element }
                .filter { it.getAttribute("android:name") in UNUSED }
                .forEach { manifest.removeChild(it) }
        }
    }
}
