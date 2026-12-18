package com.netlify.fit.data

import kotlin.math.min
import kotlin.math.roundToInt

enum class Verdict(val title: String, val hint: String) {
    EASY("Rahat kaldırır", "Bu uygulama telefonunun gücünün rahatça altında."),
    OK("Kaldırır", "Normal ayarlarda sorunsuz çalışması beklenir."),
    STRUGGLE("Zorlanır", "Açılır ama takılma olabilir. Grafik ve çözünürlük ayarını düşür."),
    NO("Kaldırmaz", "Bu telefonda çalışmayabilir ya da çok kötü performans verir."),
}

enum class ReasonKind { OK, WARN, BAD }
data class Reason(val kind: ReasonKind, val text: String)

data class CompatResult(
    val verdict: Verdict,
    val need: Int,
    val have: Int,
    val reasons: List<Reason>,
)

object CompatEngine {

    fun evaluate(d: DeviceProfile, a: AppProfile, knownApps: Map<String, KnownApp> = emptyMap()): CompatResult {
        val known = knownApps[a.packageName]
        val need = known?.need ?: estimateNeed(a)
        val reasons = mutableListOf<Reason>()
        var blocked = false

        if (a.minSdk > d.sdk) {
            blocked = true
            reasons += Reason(ReasonKind.BAD, "En az Android sürüm düzeyi ${a.minSdk} istiyor; telefonun ${d.sdk} düzeyinde.")
        } else {
            reasons += Reason(ReasonKind.OK, "Android sürümün uyumlu (en az ${a.minSdk} gerekiyor).")
        }
        if (a.glEsRequired > d.glEsVersion) {
            blocked = true
            reasons += Reason(ReasonKind.BAD, "OpenGL ES ${glText(a.glEsRequired)} gerekiyor; telefonun ${glText(d.glEsVersion)} destekliyor.")
        }
        if (a.needsVulkan && !d.hasVulkan) {
            blocked = true
            reasons += Reason(ReasonKind.BAD, "Vulkan grafik desteği gerekiyor; telefonunda yok.")
        }
        if (a.abis.isNotEmpty() && a.abis.none { it in d.abis }) {
            blocked = true
            reasons += Reason(ReasonKind.BAD, "Yerel kütüphaneleri (${a.abis.joinToString()}) telefonunun işlemci mimarisiyle (${d.abis.first()}) uyuşmuyor.")
        }

        val minRam = known?.minRamMb ?: if (a.isGame && need >= 55) 3500 else 0
        if (minRam > 0 && d.totalRamMb < minRam * 0.9) {
            reasons += Reason(ReasonKind.WARN, "RAM düşük (${"%.1f".format(d.ramGb)} GB). Bu uygulama için en az ${"%.0f".format(minRam / 1024.0)} GB önerilir; kapanma yaşanabilir.")
        } else if (minRam > 0) {
            reasons += Reason(ReasonKind.OK, "RAM yeterli (${"%.1f".format(d.ramGb)} GB).")
        }
        if (d.freeStorageMb < maxOf(1500.0, a.apkSizeMb * 2)) {
            reasons += Reason(ReasonKind.WARN, "Boş alan az (${d.freeStorageMb / 1024} GB). Güncelleme ve oyun verisi için yer açman iyi olur.")
        }
        if (a.isGame && a.engine == Engine.UNREAL) {
            reasons += Reason(ReasonKind.WARN, "Unreal Engine kullanıyor; bu motor genelde güçlü işlemci ister.")
        }

        val margin = d.score - need
        var v = when {
            blocked -> Verdict.NO
            margin >= 15 -> Verdict.EASY
            margin >= 0 -> Verdict.OK
            margin >= -15 -> Verdict.STRUGGLE
            else -> Verdict.NO
        }
        if (!blocked && minRam > 0 && d.totalRamMb < minRam * 0.9 && v.ordinal < Verdict.STRUGGLE.ordinal) {
            v = Verdict.STRUGGLE
        }
        return CompatResult(v, need, d.score, reasons)
    }

    private fun estimateNeed(a: AppProfile): Int {
        var n = if (a.isGame) 25.0 else 8.0
        n += min(a.apkSizeMb / 1500.0, 1.0) * 25
        n += when (a.engine) {
            Engine.UNREAL -> 25.0
            Engine.UNITY -> 10.0
            Engine.GODOT, Engine.COCOS -> 6.0
            Engine.NATIVE -> if (a.isGame) 8.0 else 3.0
            Engine.NONE -> 0.0
        }
        val major = a.glEsRequired ushr 16
        val minor = a.glEsRequired and 0xFFFF
        n += when {
            major > 3 || (major == 3 && minor >= 2) -> 10.0
            major == 3 && minor == 1 -> 6.0
            major == 3 -> 3.0
            else -> 0.0
        }
        if (a.needsVulkan) n += 10
        n += (a.targetSdk - 28).coerceIn(0, 6) / 6.0 * 5
        return n.roundToInt().coerceIn(0, 100)
    }
}
