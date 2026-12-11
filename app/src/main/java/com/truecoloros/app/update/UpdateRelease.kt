package com.truecoloros.app.update

/** Latest published GitHub release that ships an APK. */
data class UpdateRelease(
    val versionName: String,
    val versionCode: Int,
    val title: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val htmlUrl: String,
)
