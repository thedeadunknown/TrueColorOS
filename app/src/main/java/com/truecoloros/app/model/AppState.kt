package com.truecoloros.app.model

import com.truecoloros.app.access.RootStatus
import com.truecoloros.app.data.AnimSettings
import com.truecoloros.app.data.DeviceInfo
import com.truecoloros.app.update.UpdateRelease

enum class AccessMode(val label: String) {
    AUTO("Auto"),
    SHIZUKU("Shizuku"),
    ADB("ADB"),
    ROOT("Root"),
}

enum class AodPower {
    UNKNOWN,
    OFF,
    PARTIAL,
    ON,
}

enum class ShizukuStatus {
    CHECKING,
    NOT_INSTALLED,
    NOT_RUNNING,
    PERMISSION_REQUIRED,
    AUTHORIZED,
}

/** True while AOD cannot be toggled because no access is granted yet. */
val AodUiState.needsAccess: Boolean
    get() = when (accessMode) {
        AccessMode.SHIZUKU -> shizukuStatus != ShizukuStatus.AUTHORIZED
        AccessMode.ADB -> !adbConnected
        AccessMode.ROOT -> rootStatus != RootStatus.GRANTED
        AccessMode.AUTO -> shizukuStatus != ShizukuStatus.AUTHORIZED &&
            rootStatus != RootStatus.GRANTED &&
            !adbConnected
    }

/**
 * Control center glass blur writes debug.systemui.gaussblur_level, a key ColorOS only reads from
 * version 17 on. Older builds ignore it, so the toggle stays locked there.
 */
val AodUiState.ccGlassSupported: Boolean
    get() = (device.osMajor ?: 0) >= 17

val AodUiState.wallpaperBlurUnsupportedReason: String?
    get() = when {
        device.launcherBlurProp == "0" ->
            "Not supported on this phone. Its launcher has this blur turned off."
        device.lightOsProp.equals("true", ignoreCase = true) ->
            "Not supported on this phone. Its lighter version of ColorOS skips this blur."
        else -> null
    }

val AodUiState.wallpaperBlurSupported: Boolean
    get() = wallpaperBlurUnsupportedReason == null

/** Home button caption while access is missing; Shizuku is asked first, root second. */
val AodUiState.grantLabel: String
    get() = when (accessMode) {
        AccessMode.SHIZUKU -> "Grant Shizuku access"
        AccessMode.ADB -> "Pair with Wireless ADB"
        AccessMode.ROOT -> "Grant root access"
        AccessMode.AUTO -> "Grant Shizuku, ADB, or root"
    }

enum class ThemeMode(val label: String) {
    SYSTEM("Follow system"),
    LIGHT("Light"),
    DARK("Dark"),
}

data class KeyColorOption(
    val name: String,
    val argb: Int,
)

val KeyColorOptions = listOf(
    KeyColorOption("Default", 0),
    KeyColorOption("Blue", 0xFF3182F6.toInt()),
    KeyColorOption("Green", 0xFF29A857.toInt()),
    KeyColorOption("Purple", 0xFF8B5CF6.toInt()),
    KeyColorOption("Amber", 0xFFE58E26.toInt()),
    KeyColorOption("Red", 0xFFE5484D.toInt()),
    KeyColorOption("Teal", 0xFF14A39A.toInt()),
)

data class Notice(
    val text: String,
    val isError: Boolean = false,
)

/** In-app updater state. The release is kept after the sheet closes so it can be reopened. */
data class UpdateState(
    val checking: Boolean = false,
    val dialogOpen: Boolean = false,
    val release: UpdateRelease? = null,
    val downloading: Boolean = false,
    val progress: Float? = null,
    val downloaded: Boolean = false,
    val error: String? = null,
)

data class AodUiState(
    val accessMode: AccessMode = AccessMode.AUTO,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.CHECKING,
    val shizukuUid: String? = null,
    val rootStatus: RootStatus = RootStatus.UNKNOWN,
    val adbConnected: Boolean = false,
    val adbConnectPort: Int? = null,
    val adbPairingHost: String? = null,
    val adbPairingPort: Int? = null,
    val adbBusy: Boolean = false,
    val adbDialogOpen: Boolean = false,
    val adbStatus: String? = null,
    val power: AodPower = AodPower.UNKNOWN,
    val aodValues: Map<String, String?> = emptyMap(),
    val fullScreenAod: Boolean = true,
    val allDayPanoramic: Boolean = true,
    // Blur & Anims prop state
    val animLevelRaw: String = "",
    val animLevelApplied: AnimSettings.Level? = null,
    val animLevelSelected: AnimSettings.Level = AnimSettings.Level.FLAGSHIP,
    val autoRefreshOnOpen: Boolean = true,
    val instantAnimApply: Boolean = false,
    val ccGlassBlur: Boolean = false,
    /** system_material_blur_enable + animationBlurrySwitch + gaussblur_level, toggled together. */
    val liveCcBlur: Boolean = false,
    /** system_material_stroke_enable = 1 draws the contour glow around surfaces. */
    val contourGlow: Boolean = false,
    val liveAlertBlur: Boolean = false,
    /** animationBlurrySwitch = 1 enables wallpaper blur on supported devices. */
    val wallpaperBlur: Boolean = false,
    val restartPending: Boolean = false,
    /** A Blurs action was blocked because no Shizuku/root access is granted. */
    val restartNeedsAccess: Boolean = false,
    // Appearance / KernelSU Theme state
    val themeMode: ThemeMode = ThemeMode.DARK,
    val monetEnabled: Boolean = false,
    val keyColor: Int = 0,
    val blurEnabled: Boolean = true,
    val blurIntensity: Int = 4,
    val liquidGlassEnabled: Boolean = true,
    // Device & status
    val device: DeviceInfo = DeviceInfo(),
    val update: UpdateState = UpdateState(),
    val busy: Boolean = false,
    val busyText: String = "",
    val notice: Notice? = null,
) {
    val isOn: Boolean get() = power == AodPower.ON
}
