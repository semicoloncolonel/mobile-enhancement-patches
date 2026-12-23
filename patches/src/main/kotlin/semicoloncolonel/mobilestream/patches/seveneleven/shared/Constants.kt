package semicoloncolonel.mobilestream.patches.seveneleven.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "7-Eleven",
        packageName = "com.sei.android",
        description = "The 7-Eleven rewards, fuel, and delivery app (shared codebase with Speedway).",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xF37032,
        targets = listOf(
            AppTarget("4.2612.0", versionCode = 118265),
        ),
    )
}
