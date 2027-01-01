package com.example.kasir

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Permanent local override for a menu item's name and/or price.
 * Stored natively so daily web resets, server redeploys, or WebView cache clears
 * never wipe cashier price changes on this device.
 */
data class MenuPriceOverride(
    val id: String,
    val originalName: String,
    val displayName: String,
    val customPrice: Long,
    val originalPrice: Long = 0L,
    val category: String = "",
    val updatedAtMs: Long = 0L
) {
    val effectiveName: String
        get() = displayName.trim().ifEmpty { originalName.trim() }
}

/**
 * Menu entry discovered from the currently loaded web page so the cashier can
 * pick an existing item to customize without retyping its name.
 */
data class ScrapedWebMenuItem(
    val originalName: String,
    val currentPrice: Long,
    val originalPrice: Long = 0L,
    val category: String = ""
)

object MenuPriceOverrideCodec {

    fun encode(items: List<MenuPriceOverride>): String {
        val array = JSONArray()
        items.forEach { item ->
            val cleanOrig = item.originalName.trim()
            if (cleanOrig.isEmpty() || item.customPrice <= 0L) return@forEach
            val cleanDisplay = item.displayName.trim().ifEmpty { cleanOrig }
            array.put(
                JSONObject()
                    .put("id", item.id.ifBlank { UUID.randomUUID().toString() })
                    .put("originalName", cleanOrig)
                    .put("displayName", cleanDisplay)
                    .put("customPrice", item.customPrice)
                    .put("originalPrice", item.originalPrice.coerceAtLeast(0L))
                    .put("category", item.category.trim())
                    .put("updatedAtMs", item.updatedAtMs.coerceAtLeast(0L))
            )
        }
        return array.toString()
    }

    fun decode(raw: String?): List<MenuPriceOverride> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val byKey = LinkedHashMap<String, MenuPriceOverride>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val orig = obj.optString("originalName", "").trim()
                val price = obj.optLong("customPrice", 0L)
                if (orig.isEmpty() || price <= 0L) continue
                val display = obj.optString("displayName", "").trim().ifEmpty { orig }
                val updated = obj.optLong("updatedAtMs", 0L).coerceAtLeast(0L)
                val entry = MenuPriceOverride(
                    id = obj.optString("id", "").ifBlank { "menu_${orig.lowercase().hashCode()}" },
                    originalName = orig,
                    displayName = display,
                    customPrice = price,
                    originalPrice = obj.optLong("originalPrice", 0L).coerceAtLeast(0L),
                    category = obj.optString("category", "").trim(),
                    updatedAtMs = updated
                )
                val key = normalizeKey(orig)
                val prev = byKey[key]
                if (prev == null || entry.updatedAtMs >= prev.updatedAtMs) {
                    byKey[key] = entry
                }
            }
            byKey.values.sortedBy { it.effectiveName.lowercase() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsert(
        existing: List<MenuPriceOverride>,
        originalName: String,
        displayName: String = originalName,
        customPrice: Long,
        originalPrice: Long = 0L,
        category: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): List<MenuPriceOverride> {
        val cleanOrig = originalName.trim()
        if (cleanOrig.isEmpty() || customPrice <= 0L) return existing
        val cleanDisplay = displayName.trim().ifEmpty { cleanOrig }
        val key = normalizeKey(cleanOrig)
        val prev = existing.firstOrNull {
            normalizeKey(it.originalName) == key || normalizeKey(it.displayName) == key
        }
        val nextItem = MenuPriceOverride(
            id = prev?.id ?: "menu_${UUID.randomUUID()}",
            originalName = prev?.originalName ?: cleanOrig,
            displayName = cleanDisplay,
            customPrice = customPrice,
            originalPrice = if (originalPrice > 0L) originalPrice else (prev?.originalPrice ?: 0L),
            category = category.trim().ifEmpty { prev?.category.orEmpty() },
            updatedAtMs = nowMs
        )
        return (existing.filterNot { it.id == nextItem.id || normalizeKey(it.originalName) == normalizeKey(nextItem.originalName) } + nextItem)
            .sortedBy { it.effectiveName.lowercase() }
    }

    fun removeById(existing: List<MenuPriceOverride>, id: String): List<MenuPriceOverride> {
        return existing.filterNot { it.id == id }
    }

    fun decodeScrapedItems(rawJson: String?): List<ScrapedWebMenuItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(rawJson)
            val seen = LinkedHashSet<String>()
            val result = mutableListOf<ScrapedWebMenuItem>()
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val orig = obj.optString("originalName", "").trim()
                if (orig.isEmpty()) continue
                val key = normalizeKey(orig)
                if (!seen.add(key)) continue
                result.add(
                    ScrapedWebMenuItem(
                        originalName = orig,
                        currentPrice = obj.optLong("currentPrice", 0L).coerceAtLeast(0L),
                        originalPrice = obj.optLong("originalPrice", 0L).coerceAtLeast(0L),
                        category = obj.optString("category", "").trim()
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun normalizeKey(value: String): String {
        return value.trim().lowercase().replace(Regex("\\s+"), " ")
    }
}

/**
 * Safely filters and persists web localStorage keys that hold menu/price overrides
 * so daily web resets never drop saved web-app edits.
 */
object WebMenuStorageSnapshotCodec {
    private val INCLUDE_KEYWORDS = listOf("menu", "harga", "price", "override", "catalog", "bawaan")
    private val EXCLUDE_KEYWORDS = listOf(
        "auth", "token", "session", "cookie", "user", "login", "pass",
        "cart", "keranjang", "order", "pesanan", "queue", "antrean",
        "printer", "bluetooth", "usb", "theme", "dark", "sound", "notif", "toast"
    )

    fun isMenuOverrideKey(key: String): Boolean {
        val lower = key.trim().lowercase()
        if (lower.isEmpty() || lower.length > 120) return false
        if (EXCLUDE_KEYWORDS.any { lower.contains(it) }) return false
        return INCLUDE_KEYWORDS.any { lower.contains(it) }
    }

    fun encode(entries: Map<String, String>): String {
        val obj = JSONObject()
        entries.forEach { (k, v) ->
            if (isMenuOverrideKey(k) && v.length <= 150_000) {
                obj.put(k, v)
            }
        }
        return obj.toString()
    }

    fun decode(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (!isMenuOverrideKey(key)) continue
                val value = obj.optString(key, "")
                if (value.isNotEmpty()) {
                    result[key] = value
                }
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun upsertEntry(existingRaw: String?, key: String, value: String): String? {
        if (!isMenuOverrideKey(key) || value.length > 150_000) return null
        val trimmed = value.trim()
        // Never overwrite a valid saved snapshot with an empty reset payload
        if (trimmed.isEmpty() || trimmed == "{}" || trimmed == "[]" || trimmed == "null") {
            return null
        }
        val map = decode(existingRaw).toMutableMap()
        map[key] = value
        return encode(map)
    }
}
