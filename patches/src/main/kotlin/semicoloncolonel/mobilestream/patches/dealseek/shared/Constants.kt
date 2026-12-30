package semicoloncolonel.mobilestream.patches.dealseek.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.AppTarget
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "DealSeek",
        packageName = "com.dealseekorg.dealseek",
        description = "The DealSeek shopping-deals app. Needs the Pairip license-check patch to " +
            "run once re-signed.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xFF6329,
        targets = listOf(
            AppTarget("1.65.0", versionCode = 518),
            AppTarget("1.66.17", versionCode = 522),
            AppTarget("1.67.0", versionCode = 523),
            AppTarget("1.68.6", versionCode = 525),
            AppTarget("1.69.1", versionCode = 527),
            devTarget("1.70.13", versionCode = 531),
            devTarget("1.71.0", versionCode = 532),
            devTarget("1.72.0", versionCode = 533),
            // No version code: predates the version code rule.
            AppTarget("1.64.0"),
        )
    )

    /** 1.70.13 (version code 531) and later, which the patches that depend on the newer screens need. */
    val COMMUNITY_COMPATIBILITY = COMPATIBILITY.run {
        Compatibility(
            name = name!!,
            packageName = packageName!!,
            description = description,
            apkFileType = apkFileType,
            appIconColor = appIconColor,
            targets = targets!!.filter { target -> target.versionCodes.orEmpty().values.any { it >= 531 } },
        )
    }
}
