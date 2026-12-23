package semicoloncolonel.mobilestream.patches.instabridge.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget

// Instabridge (com.instabridge.android). Wi-Fi hotspot map and eSIM app.
//
// Instabridge is a root-mount-only app. It ships Pairip VM encryption with
// Google's key-import anti-tamper (com.pairip.vmencryption): its real
// Application runs only when a per-device key, transferred from the Play Store
// at install time and held in the hardware keystore, is present. A re-signed,
// non-Play install never receives that key, so the original app never starts
// and every screen falls back to a placeholder that exits. A SignatureCheck in
// com.pairip.application.Application also throws on a re-signed build before the
// license check runs. None of this can be undone without extracting the
// hardware key or shipping third-party VM-decrypted code, so the app is not
// supported for re-signed (STANDARD / Shizuku) installs.
//
// Under a root mount the stock package, Google's signature, and the imported
// keystore key are all kept, so the app runs normally and the privacy patch
// takes effect. The patch is therefore mount-only. See docs/known-issues.md.
object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Instabridge",
        packageName = "com.instabridge.android",
        description = "Wi-Fi hotspot map and eSIM.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x00C853,
        targets = listOf(
            devTarget("26.12.7", versionCode = 101910),
        ),
    )
}
