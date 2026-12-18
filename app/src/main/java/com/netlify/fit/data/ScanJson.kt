package com.netlify.fit.data

import org.json.JSONArray
import org.json.JSONObject

/** Native tarama sonuçlarını index.html'in okuyacağı JSON'a çevirir. */
object ScanJson {

    fun device(d: DeviceProfile): JSONObject = JSONObject().apply {
        put("name", d.name)
        put("release", d.androidRelease)
        put("soc", d.soc)
        put("ramGb", d.ramGb)
        put("freeGb", d.freeStorageMb / 1024.0)
        put("cores", d.cores)
        put("freqMhz", d.maxFreqMhz)
        put("width", d.widthPx)
        put("height", d.heightPx)
        put("dpi", d.densityDpi)
        put("gl", glText(d.glEsVersion))
        put("vulkan", d.hasVulkan)
        put("abi", d.abis.firstOrNull() ?: "")
        put("score", d.score)
        put("tier", d.tier.label)
        put("tierText", when (d.tier) {
            Tier.LIMITED -> "Hafif uygulamalar rahat; ağır oyunlarda zorlanır."
            Tier.MID -> "Çoğu oyun orta ayarlarda çalışır."
            Tier.STRONG -> "Ağır oyunları yüksek ayarlarda çalıştırabilir."
            Tier.TOP -> "Neredeyse her şeyi en yüksek ayarlarda çalıştırır."
        })
    }

    fun app(a: AppProfile, r: CompatResult): JSONObject = JSONObject().apply {
        put("pkg", a.packageName)
        put("label", a.label)
        put("icon", a.iconPng?.let { "data:image/png;base64,$it" } ?: JSONObject.NULL)
        put("isGame", a.isGame)
        put("isSystem", a.isSystem)
        put("sizeMb", a.apkSizeMb)
        put("minSdk", a.minSdk)
        put("targetSdk", a.targetSdk)
        put("gl", if (a.glEsRequired > 0) glText(a.glEsRequired) else "")
        put("vulkan", a.needsVulkan)
        put("engine", a.engine.label)
        put("abis", JSONArray(a.abis.toList()))
        put("verdict", r.verdict.name)
        put("title", r.verdict.title)
        put("hint", r.verdict.hint)
        put("need", r.need)
        put("have", r.have)
        put("reasons", JSONArray().apply {
            r.reasons.forEach { put(JSONObject().put("kind", it.kind.name).put("text", it.text)) }
        })
    }
}
