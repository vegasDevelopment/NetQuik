package com.netlify.fit.data

import android.content.Context
import org.json.JSONObject

data class KnownApp(val need: Int, val minRamMb: Int)

/** assets/known_apps.json dosyasından bilinen uygulama değerlerini okur. */
object KnownApps {
    fun load(ctx: Context): Map<String, KnownApp> = try {
        val text = ctx.assets.open("known_apps.json").bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("apps")
        buildMap {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                put(o.getString("package"), KnownApp(o.getInt("need"), o.optInt("minRamMb", 0)))
            }
        }
    } catch (e: Exception) {
        emptyMap()
    }
}
