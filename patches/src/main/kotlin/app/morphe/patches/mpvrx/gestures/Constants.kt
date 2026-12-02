package app.morphe.patches.mpvrx.gestures

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    val COMPATIBILITY_MPVRX = Compatibility(
        name = "mpvRx",
        packageName = "app.gyrolet.mpvrx",
        apkFileType = ApkFileType.APK,
        appIconColor = 0x000000,
        targets = listOf(
            AppTarget(
                version = "3.2.0",
            ),
            AppTarget(
                version = null,
                isExperimental = true,
            ),
        ),
    )

    val COMPATIBILITY_MPVRX_PLAYSTORE = Compatibility(
        name = "mpvRx (Play Store)",
        packageName = "com.gyrolet.mpvrx",
        apkFileType = ApkFileType.APK,
        appIconColor = 0x000000,
        targets = listOf(
            AppTarget(
                version = "3.2.0",
            ),
            AppTarget(
                version = null,
                isExperimental = true,
            ),
        ),
    )
}
