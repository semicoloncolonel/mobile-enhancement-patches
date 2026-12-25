package semicoloncolonel.mobilestream.patches.medscape.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Medscape",
        packageName = "com.medscape.android",
        description = "Medscape medical reference and news app.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x145894,
        targets = listOf(
            AppTarget("13.5.0.17056396", versionCode = 255),
            devTarget("13.6.0.17734323", versionCode = 259),
        )
    )
}
