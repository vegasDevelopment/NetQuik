package com.netlify.fit.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.FeatureInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.Base64
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

enum class Engine(val label: String) {
    NONE("Yok"), NATIVE("Yerel kod"), UNITY("Unity"), UNREAL("Unreal Engine"),
    GODOT("Godot"), COCOS("Cocos")
}

data class AppProfile(
    val packageName: String,
    val label: String,
    val iconPng: String?,
    val isGame: Boolean,
    val isSystem: Boolean,
    val apkSizeMb: Double,
    val minSdk: Int,
    val targetSdk: Int,
    val glEsRequired: Int,
    val needsVulkan: Boolean,
    val abis: Set<String>,
    val engine: Engine,
)

object AppScanner {

    private val GAME_HINTS = listOf(
        "game", "gaming", "supercell", "tencent", "garena", "roblox", "mojang", "mihoyo",
        "hoyoverse", "netease", "gameloft", "zynga", "rovio", "activision", "epicgames",
        "kiloo", "playrix", "moonton", "riotgames", "konami", "bandainamco",
    )

    /** Başlatıcıda görünen tüm uygulamaları tarar; internet veya özel izin gerekmez. */
    suspend fun scan(ctx: Context): List<AppProfile> = withContext(Dispatchers.Default) {
        val pm = ctx.packageManager
        val pkgs = queryLaunchers(pm)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != ctx.packageName }
        coroutineScope {
            pkgs.map { p -> async { runCatching { profile(pm, p) }.getOrNull() } }
                .awaitAll()
                .filterNotNull()
        }
    }

    @Suppress("DEPRECATION")
    private fun queryLaunchers(pm: PackageManager): List<ResolveInfo> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return if (Build.VERSION.SDK_INT >= 33)
            pm.queryIntentActivities(i, PackageManager.ResolveInfoFlags.of(0L))
        else pm.queryIntentActivities(i, 0)
    }

    @Suppress("DEPRECATION")
    private fun packageInfo(pm: PackageManager, pkg: String): PackageInfo? = try {
        if (Build.VERSION.SDK_INT >= 33)
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(PackageManager.GET_CONFIGURATIONS.toLong()))
        else pm.getPackageInfo(pkg, PackageManager.GET_CONFIGURATIONS)
    } catch (e: Exception) {
        null
    }

    @Suppress("DEPRECATION")
    private fun profile(pm: PackageManager, pkg: String): AppProfile? {
        val pi = packageInfo(pm, pkg) ?: return null
        val ai = pi.applicationInfo ?: return null

        var gl = 0
        var vulkan = false
        pi.reqFeatures?.forEach { f ->
            val n: String? = f.name
            if (n == null) gl = maxOf(gl, f.reqGlEsVersion)
            else if (n.startsWith("android.hardware.vulkan") && (f.flags and FeatureInfo.FLAG_REQUIRED) != 0) vulkan = true
        }

        val files = buildList {
            add(ai.sourceDir)
            ai.splitSourceDirs?.let { addAll(it) }
        }
        val sizeMb = files.sumOf { File(it).length() } / 1048576.0

        val abis = mutableSetOf<String>()
        var anyLib = false
        var unity = false
        var unreal = false
        var godot = false
        var cocos = false
        for (path in files) {
            try {
                ZipFile(path).use { z ->
                    val en = z.entries()
                    while (en.hasMoreElements()) {
                        val n = en.nextElement().name
                        if (!n.startsWith("lib/")) continue
                        val parts = n.split('/')
                        if (parts.size < 3) continue
                        abis += parts[1]
                        anyLib = true
                        val f = parts.last().lowercase()
                        when {
                            f.contains("unreal") || f.contains("libue4") -> unreal = true
                            f.contains("libunity") || f.contains("il2cpp") -> unity = true
                            f.contains("godot") -> godot = true
                            f.contains("cocos") -> cocos = true
                        }
                    }
                }
            } catch (e: Exception) {
                // Okunamayan paketi atla
            }
        }
        val engine = when {
            unreal -> Engine.UNREAL
            unity -> Engine.UNITY
            godot -> Engine.GODOT
            cocos -> Engine.COCOS
            anyLib -> Engine.NATIVE
            else -> Engine.NONE
        }

        val byCategory = ai.category == ApplicationInfo.CATEGORY_GAME
        val byFlag = (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        val byEngine = engine == Engine.UNITY || engine == Engine.UNREAL ||
            engine == Engine.GODOT || engine == Engine.COCOS
        val byName = GAME_HINTS.any { pkg.lowercase().contains(it) }
        val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

        val icon = runCatching { iconToBase64(pm.getApplicationIcon(ai)) }.getOrNull()

        return AppProfile(
            packageName = pkg,
            label = pm.getApplicationLabel(ai).toString(),
            iconPng = icon,
            isGame = byCategory || byFlag || byEngine || byName,
            isSystem = isSystem,
            apkSizeMb = sizeMb,
            minSdk = ai.minSdkVersion,
            targetSdk = ai.targetSdkVersion,
            glEsRequired = gl,
            needsVulkan = vulkan,
            abis = abis,
            engine = engine,
        )
    }

    private fun iconToBase64(d: Drawable): String {
        val out = ByteArrayOutputStream()
        d.toBitmap(64, 64).compress(Bitmap.CompressFormat.PNG, 100, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
