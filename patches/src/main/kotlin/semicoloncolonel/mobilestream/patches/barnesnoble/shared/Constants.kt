package semicoloncolonel.mobilestream.patches.barnesnoble.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget
import semicoloncolonel.mobilestream.patches.shared.misc.requireNativeLibsPatch

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Barnes & Noble",
        packageName = "com.barnesandnoble.app",
        description = "The Barnes & Noble shopping app. It does not read NOOK books.",
        // A React Native (Hermes) app whose native libraries are only in the
        // per-ABI split, so a base APK alone is refused (requireNativeLibs).
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x00628A,
        targets = listOf(
            devTarget("258", versionCode = 258),
        ),
    )
}

/** Every Barnes & Noble patch depends on this check. */
internal val requireNativeLibs = requireNativeLibsPatch("Barnes & Noble", "libreactnative.so")
