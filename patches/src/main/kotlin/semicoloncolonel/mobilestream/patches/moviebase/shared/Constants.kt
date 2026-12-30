package semicoloncolonel.mobilestream.patches.moviebase.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    const val PACKAGE_NAME = "com.moviebase"

    val COMPATIBILITY = Compatibility(
        name = "Moviebase",
        packageName = PACKAGE_NAME,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x1B1D23,
        targets = listOf(
            // No version code: predates the version code rule.
            AppTarget("7.7.1"),
            // 7.7.2 and 7.8.1 ship Pairip's hard VM tier (libpairipcore.so) with
            // signature-keyed string encryption. A re-signed build fails a native
            // integrity check that no dex or Java patch can satisfy, so the app
            // redirects to the Play Store and self-destructs on launch. Removed
            // until a native bypass exists. See issue #710.
            // No version code: predates the version code rule.
            AppTarget("7.7.0"),
        )
    )
}
