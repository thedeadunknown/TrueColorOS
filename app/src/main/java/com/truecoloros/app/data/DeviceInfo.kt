package com.truecoloros.app.data

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

data class DeviceInfo(
    val osLine: String = "Unknown",
    /** Major ColorOS/OxygenOS version (15, 16, 17…), or null when the ROM does not report one. */
    val osMajor: Int? = null,
    val detectedName: String = "Unknown Android device",
    val memoryLine: String = "Unknown",
    val storageLine: String = "Unknown",
    val securityPatch: String = "Unknown",
    val chipset: String = "Unknown",
    val display: String = "Unknown",
    val resolution: String = "Unknown",
    val battery: String = "Unknown",
    val launcherBlurProp: String = "",
    val lightOsProp: String = "",
)

object DeviceInfoReader {
    private const val DENSITY_DPI_PER_INCH = 160f

    // Marketing names for SoCs whose ro.soc.model is only a part number.
    private val SOC_NAMES = mapOf(
        "MT6768" to "MediaTek Helio G85",
        "MT6769" to "MediaTek Helio G88",
        "MT6785" to "MediaTek Helio G95",
        "MT6833" to "MediaTek Dimensity 700",
        "MT6877" to "MediaTek Dimensity 900",
        "MT6893" to "MediaTek Dimensity 1200",
        "MT6983" to "MediaTek Dimensity 9000",
        "MT6985" to "MediaTek Dimensity 9200",
        "MT6989" to "MediaTek Dimensity 9300",
        "SM6115" to "Qualcomm Snapdragon 662",
        "SM6225" to "Qualcomm Snapdragon 680",
        "SM6375" to "Qualcomm Snapdragon 695",
        "SM7125" to "Qualcomm Snapdragon 720G",
        "SM7325" to "Qualcomm Snapdragon 778G",
        "SM7475" to "Qualcomm Snapdragon 7+ Gen 2",
        "SM7550" to "Qualcomm Snapdragon 7 Gen 3",
        "SM8150" to "Qualcomm Snapdragon 855",
        "SM8250" to "Qualcomm Snapdragon 865",
        "SM8350" to "Qualcomm Snapdragon 888",
        "SM8450" to "Qualcomm Snapdragon 8 Gen 1",
        "SM8475" to "Qualcomm Snapdragon 8+ Gen 1",
        "SM8550" to "Qualcomm Snapdragon 8 Gen 2",
        "SM8650" to "Qualcomm Snapdragon 8 Gen 3",
        "SM8750" to "Qualcomm Snapdragon 8 Elite",
        "SM7675" to "Qualcomm Snapdragon 7+ Gen 3",
        "EXYNOS2200" to "Samsung Exynos 2200",
        "EXYNOS1380" to "Samsung Exynos 1380",
    )

    fun read(context: Context): DeviceInfo {
        val oxygen = property("ro.build.version.oxygenos")
        val coloros = property("ro.build.version.coloros")
        val oplus = property("ro.build.version.oplusrom")
        val oplusVer = property("ro.oplus.version")

        val brandOs = when {
            oxygen.isNotBlank() -> "OxygenOS ${cleanVersion(oxygen)}"
            coloros.isNotBlank() -> "ColorOS ${cleanVersion(coloros)}"
            oplus.isNotBlank() -> "ColorOS ${cleanVersion(oplus)}"
            oplusVer.isNotBlank() -> "ColorOS ${cleanVersion(oplusVer)}"
            else -> null
        }
        // OPlus ROMs expose the build as 15.0.1 / V16.0.2(EX01) / ColorOS_17.0.1, so the leading
        // number is the brand version, which is what feature gates care about.
        val romProps = listOf(oplus, coloros, oplusVer, oxygen)
        val osMajor = romProps.firstNotNullOfOrNull { versionMajor(it) }
            // An OPlus ROM that hides its version string still ships the matching Android release.
            ?: Build.VERSION.RELEASE.substringBefore('.').toIntOrNull()
                ?.takeIf { romProps.any { raw -> raw.isNotBlank() } }

        val androidVer = "Android ${Build.VERSION.RELEASE}"
        val osLine = if (brandOs == null) androidVer else "$brandOs · $androidVer"

        val manufacturer = Build.MANUFACTURER.orEmpty()
        val model = Build.MODEL.orEmpty()
        val detected = when {
            model.isBlank() -> manufacturer.ifBlank { "Unknown Android device" }
            manufacturer.isBlank() || model.contains(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
        val patch = Build.VERSION.SECURITY_PATCH.ifBlank { "Unknown" }
        return DeviceInfo(
            osLine = osLine,
            osMajor = osMajor,
            detectedName = detected,
            memoryLine = memoryLine(context),
            storageLine = storageLine(),
            securityPatch = patch,
            chipset = chipsetLine(),
            display = displayLine(context),
            resolution = resolutionLine(context),
            battery = batteryLine(context),
            launcherBlurProp = property("ro.launcher.blur.appLaunch"),
            lightOsProp = property("ro.oplus.lightos"),
        )
    }

    private fun versionMajor(raw: String): Int? =
        Regex("\\d+").find(raw)?.value?.toIntOrNull()?.takeIf { it in 1..99 }

    private fun cleanVersion(raw: String): String {
        val trimmed = raw.trim()
        return trimmed.removePrefix("V").removePrefix("v").ifBlank { trimmed }
    }

    private fun chipsetLine(): String {
        val soc = property("ro.soc.model").ifBlank {
            property("ro.hardware.chipname").ifBlank { property("ro.board.platform") }
        }.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) } ?: return "Unknown"
        SOC_NAMES[soc.uppercase()]?.let { return it }
        val vendor = property("ro.soc.manufacturer").ifBlank { null }
        return if (vendor == null) soc else "$soc · $vendor"
    }

    private fun displayLine(context: Context): String {
        val dp = context.resources.configuration.smallestScreenWidthDp
        if (dp <= 0) return "Unknown"
        return String.format(Locale.US, "%.2f″", dp / DENSITY_DPI_PER_INCH)
    }

    private fun resolutionLine(context: Context): String {
        val dm = context.resources.displayMetrics
        return if (dm.widthPixels <= 0 || dm.heightPixels <= 0) "Unknown" else "${dm.widthPixels} × ${dm.heightPixels}"
    }

    private fun batteryLine(context: Context): String {
        // PowerProfile is hidden API; readable when the platform allows it, otherwise fall back.
        val design = runCatching {
            val cls = Class.forName("com.android.internal.os.PowerProfile")
            val profile = cls.getConstructor(Context::class.java).newInstance(context)
            val mAh = cls.getMethod("getBatteryCapacity").invoke(profile) as? Double ?: 0.0
            mAh.roundToInt()
        }.getOrDefault(0)
        if (design > 0) return "$design mAh"
        return "Unknown"
    }

    private fun memoryLine(context: Context): String {
        val gb = runCatching {
            val am = context.getSystemService(ActivityManager::class.java)
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            mi.totalMem / 1_000_000_000.0
        }.getOrDefault(0.0)
        if (gb <= 0.0) return "Unknown"
        val marketed = listOf(6, 8, 12, 16, 24).minByOrNull { abs(it - gb) } ?: 12
        return "$marketed GB"
    }

    private fun storageLine(): String {
        val bytes = runCatching {
            StatFs(Environment.getDataDirectory().absolutePath).totalBytes
        }.getOrDefault(0L)
        if (bytes <= 0L) return "Unknown"
        val gb = bytes / 1_000_000_000.0
        val marketed = listOf(128, 256, 512, 1024).minByOrNull { abs(it - gb) } ?: 256
        return "$marketed GB"
    }

    private fun property(key: String): String = runCatching {
        val p = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
        if (p.waitFor(2, TimeUnit.SECONDS)) {
            p.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
        } else {
            p.destroy()
            ""
        }
    }.getOrDefault("")
}

object MemoryStore {
    private const val PREFS = "aod_memory"
    private const val KEY_VALUES = "values"
    private const val KEY_LOADED = "loaded"

    fun hasCached(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_LOADED, false)

    fun load(context: Context): Map<String, String?> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_VALUES, null)
            ?: return emptyMap()
        return raw.split('\u001f').mapNotNull { token ->
            val idx = token.indexOf('=')
            if (idx <= 0) null
            else token.substring(0, idx) to token.substring(idx + 1).ifEmpty { null }
        }.toMap()
    }

    fun save(context: Context, values: Map<String, String?>) {
        val encoded = AodSettings.entries.joinToString("\u001f") { entry ->
            "${entry.key}=${values[entry.key].orEmpty()}"
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_VALUES, encoded)
            .putBoolean(KEY_LOADED, true)
            .apply()
    }
}
