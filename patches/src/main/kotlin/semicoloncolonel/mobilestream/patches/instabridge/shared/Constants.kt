package semicoloncolonel.mobilestream.patches.instabridge.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

// Instabridge (com.instabridge.android). Wi-Fi map and VPN app.
//
// It ships Google's Pairip licensing (com.pairip.licensecheck). A re-signed
// build fails the on-device license check and cannot start. The Pairip patch
// lets it start. Premium, VPN access, and hotspot data are server- or
// Play-Billing-gated; this does not unlock them. The app uses Google Play
// Services for ads and billing, so a non-GMS device needs GmsCore.
object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Instabridge",
        packageName = "com.instabridge.android",
        description = "Wi-Fi hotspot map and VPN.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x00C853,
        targets = listOf(
            AppTarget(version = "26.12.11", versionCode = 101912),
        ),
    )
}
