package com.netlify.fit.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

enum class Tier(val label: String) {
    LIMITED("Sınırlı güç"), MID("Orta güç"), STRONG("Güçlü"), TOP("Çok güçlü")
}

data class DeviceProfile(
    val name: String,
    val androidRelease: String,
    val sdk: Int,
    val soc: String,
    val totalRamMb: Long,
    val freeStorageMb: Long,
    val cores: Int,
    val maxFreqMhz: Int,
    val abis: List<String>,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val glEsVersion: Int,
    val hasVulkan: Boolean,
    val score: Int,
) {
    val ramGb: Double get() = totalRamMb / 1024.0
    val tier: Tier
        get() = when {
            score < 35 -> Tier.LIMITED
            score < 60 -> Tier.MID
            score < 80 -> Tier.STRONG
            else -> Tier.TOP
        }
}

fun glText(v: Int): String = "${v ushr 16}.${v and 0xFFFF}"

object DeviceScanner {

    fun scan(ctx: Context): DeviceProfile {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val totalRamMb = mi.totalMem / (1024 * 1024)
        val freeMb = StatFs(Environment.getDataDirectory().path).availableBytes / (1024 * 1024)
        val cores = Runtime.getRuntime().availableProcessors()
        val freq = maxFreqMhz(cores)
        val dm = ctx.resources.displayMetrics
        val gl = am.deviceConfigurationInfo.reqGlEsVersion
        val vulkan = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)
        val soc = if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.isNotBlank() &&
            Build.SOC_MODEL != Build.UNKNOWN
        ) Build.SOC_MODEL else Build.HARDWARE
        val name = if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) Build.MODEL
        else "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"

        val ram = min(totalRamMb / 8192.0, 1.0) * 40
        val cpu = min(cores, 8) / 8.0 * 10 + (if (freq > 0) min(freq / 3000.0, 1.0) * 20 else 10.0)
        val major = gl ushr 16
        val minor = gl and 0xFFFF
        val gpu = when {
            vulkan -> 15.0
            major > 3 || (major == 3 && minor >= 2) -> 8.0
            major == 3 -> 5.0
            else -> 0.0
        }
        val os = (Build.VERSION.SDK_INT - 24).coerceIn(0, 10) / 10.0 * 15
        val score = (ram + cpu + gpu + os).roundToInt().coerceIn(0, 100)

        return DeviceProfile(
            name = name, androidRelease = Build.VERSION.RELEASE, sdk = Build.VERSION.SDK_INT,
            soc = soc, totalRamMb = totalRamMb, freeStorageMb = freeMb, cores = cores,
            maxFreqMhz = freq, abis = Build.SUPPORTED_ABIS.toList(),
            widthPx = dm.widthPixels, heightPx = dm.heightPixels, densityDpi = dm.densityDpi,
            glEsVersion = gl, hasVulkan = vulkan, score = score,
        )
    }

    /** Bazı cihazlarda okunamaz; o zaman 0 döner. */
    private fun maxFreqMhz(cores: Int): Int = try {
        var best = 0
        for (i in 0 until cores) {
            val f = File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            if (f.canRead()) best = maxOf(best, f.readText().trim().toInt() / 1000)
        }
        best
    } catch (e: Exception) {
        0
    }
}
