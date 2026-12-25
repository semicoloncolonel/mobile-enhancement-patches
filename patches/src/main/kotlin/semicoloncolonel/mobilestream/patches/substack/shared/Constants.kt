package semicoloncolonel.mobilestream.patches.substack.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Substack",
        packageName = "com.substack.app",
        description = "The Substack reader app.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xFF6719,
        targets = listOf(
            AppTarget("3.14.0", versionCode = 115818),
            AppTarget("3.15.0", versionCode = 116490),
            AppTarget("3.15.1", versionCode = 116715),
            AppTarget("3.16.0", versionCode = 116974),
            AppTarget("3.17.0", versionCode = 117618),
            AppTarget("3.18.0", versionCode = 118262),
            AppTarget("3.19.1", versionCode = 119302),
            devTarget("3.19.2", versionCode = 119587),
            // No version code: predates the version code rule.
            AppTarget("3.13.1"),
            // No version code: predates the version code rule.
            AppTarget("3.12.0"),
        ),
    )
}
