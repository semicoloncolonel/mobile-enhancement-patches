package semicoloncolonel.mobilestream.patches.shudder.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Shudder",
        packageName = "com.dramafever.shudder",
        description = "The Shudder horror streaming app.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xE21F27,
        targets = listOf(
            // No version code: predates the version code rule.
            AppTarget("10.1.1"),
            AppTarget("11.6.3", versionCode = 3001756),
        ),
    )

    // Enable picture-in-picture was written against 11.6.3 only.
    val PLAYER_FEATURES_COMPATIBILITY = Compatibility(
        name = "Shudder",
        packageName = "com.dramafever.shudder",
        description = "The Shudder horror streaming app.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xE21F27,
        targets = listOf(AppTarget("11.6.3", versionCode = 3001756)),
    )
}
