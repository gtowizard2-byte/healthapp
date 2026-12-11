package com.akshar.healthapp.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Open Food Facts: a free, open food database with barcodes. No account needed. */
object FoodApi {
    private const val UA = "HealthApp/0.2 (personal Android app)"
    private const val FIELDS = "code,product_name,brands,nutriments,serving_quantity,serving_size"

    private fun get(url: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", UA)
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        try {
            if (c.responseCode == 404) return JSONObject()
            if (c.responseCode !in 200..299) error("Food database replied ${c.responseCode}")
            return JSONObject(c.inputStream.bufferedReader().readText())
        } finally {
            c.disconnect()
        }
    }

    private fun parse(p: JSONObject): Food? {
        val name = p.optString("product_name").trim()
        val n = p.optJSONObject("nutriments") ?: return null
        var kcal = n.optDouble("energy-kcal_100g", Double.NaN)
        if (kcal.isNaN()) kcal = n.optDouble("energy_100g", Double.NaN) / 4.184
        if (name.isEmpty() || kcal.isNaN()) return null
        val serving = p.optDouble("serving_quantity", Double.NaN).takeIf { !it.isNaN() && it > 0 }
        val code = p.optString("code").ifBlank { null }
        return Food(
            id = if (code != null) "off-$code" else newId(),
            name = name,
            brand = p.optString("brands").split(",").first().trim(),
            barcode = code,
            kcal100 = kcal,
            protein100 = n.optDouble("proteins_100g", 0.0).let { if (it.isNaN()) 0.0 else it },
            carbs100 = n.optDouble("carbohydrates_100g", 0.0).let { if (it.isNaN()) 0.0 else it },
            fat100 = n.optDouble("fat_100g", 0.0).let { if (it.isNaN()) 0.0 else it },
            servingGrams = serving ?: 100.0,
            servingLabel = if (serving != null) p.optString("serving_size").ifBlank { "${serving.toInt()} g" } else "100 g",
        )
    }

    suspend fun search(query: String): List<Food> = withContext(Dispatchers.IO) {
        val q = URLEncoder.encode(query, "UTF-8")
        val json = get("https://world.openfoodfacts.org/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1&page_size=30&fields=$FIELDS")
        val arr = json.optJSONArray("products") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { parse(arr.getJSONObject(it)) }
    }

    suspend fun barcode(code: String): Food? = withContext(Dispatchers.IO) {
        val json = get("https://world.openfoodfacts.org/api/v2/product/$code?fields=$FIELDS")
        val p = json.optJSONObject("product") ?: return@withContext null
        if (!p.has("code")) p.put("code", code)
        parse(p)
    }
}
