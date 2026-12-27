package com.crystaln.vpn.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URI

/** A saved remote subscription URL that periodically refreshes profiles. */
data class Subscription(
    val id: String,
    val url: String,
    val name: String,
    val enabled: Boolean = true,
    val autoRefresh: Boolean = true,
    /** Wall-clock millis; 0 means it has never been refreshed successfully. */
    val lastUpdated: Long = 0,
    /** Last refresh result: null=never, true=ok, false=failed. */
    val lastResult: Boolean? = null,
    val lastError: String? = null,
    /** Refresh interval for background WorkManager scheduling. */
    val intervalHours: Int = 6,
    /** User-defined key↔value metadata stored with the subscription and
     *  passed through export/import unchanged (e.g. group, tags, notes). */
    val metadata: Map<String, String> = emptyMap(),
)

/**
 * JSON-file backed subscription list. Separated from [ProfileStore] because a
 * subscription is metadata; profiles are the actual servers it imports.
 */
object SubscriptionsStore {
    private const val FILE = "subscriptions.json"
    private val lock = Any()

    @Volatile
    private var cache: MutableList<Subscription>? = null

    /** Test-only hook: clears the in-memory cache so a fresh context reloads from disk. */
    internal fun resetForTest() {
        synchronized(lock) {
            cache = null
        }
    }

    fun load(context: Context): List<Subscription> = synchronized(lock) {
        cache?.toList() ?: run {
            val list = mutableListOf<Subscription>()
            val f = File(context.filesDir, FILE)
            if (f.exists()) {
                try {
                    val root = JSONObject(f.readText())
                    val arr = root.optJSONArray("subscriptions") ?: JSONArray()
                    for (i in 0 until arr.length()) list += fromJson(arr.getJSONObject(i))
                } catch (_: Exception) {
                    // Same corrupt-file policy as profiles: preserve for manual
                    // recovery rather than overwrite on the next save.
                    try {
                        f.renameTo(File(context.filesDir, "$FILE.corrupt"))
                    } catch (_: Exception) {
                    }
                }
            }
            cache = list
            list.toList()
        }
    }

    fun byId(context: Context, id: String): Subscription? =
        load(context).firstOrNull { it.id == id }

    /** Adds or replaces a subscription with the same normalized URL. */
    fun add(context: Context, rawUrl: String): Subscription = synchronized(lock) {
        val url = normalizeUrl(rawUrl) ?: throw IllegalArgumentException("invalid url")
        val list = load(context).toMutableList()
        val existing = list.firstOrNull { it.url.equals(url, ignoreCase = true) }
        val sub = if (existing != null) {
            existing.copy(
                url = url,
                name = displayName(url),
                enabled = true,
            )
        } else {
            Subscription(
                id = java.util.UUID.randomUUID().toString(),
                url = url,
                name = displayName(url),
            )
        }
        val idx = list.indexOfFirst { it.id == sub.id }
        if (idx >= 0) list[idx] = sub else list += sub
        cache = list
        save(context)
        sub
    }

    fun update(context: Context, subscription: Subscription): Unit = synchronized(lock) {
        val list = load(context).toMutableList()
        val idx = list.indexOfFirst { it.id == subscription.id }
        if (idx >= 0) {
            list[idx] = subscription
            cache = list
            save(context)
        }
    }

    fun remove(context: Context, id: String): Unit = synchronized(lock) {
        val list = load(context).toMutableList()
        list.removeAll { it.id == id }
        cache = list
        save(context)
    }

    fun setStatus(
        context: Context,
        id: String,
        success: Boolean,
        error: String? = null,
    ): Unit = synchronized(lock) {
        val list = load(context).toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(
                lastUpdated = System.currentTimeMillis(),
                lastResult = success,
                lastError = if (success) null else error,
            )
            cache = list
            save(context)
        }
    }

    fun normalizeUrl(raw: String): String? = try {
        val uri = URI(raw.trim())
        val scheme = uri.scheme?.lowercase()
        val host = uri.host
        if (scheme == "https" && !host.isNullOrBlank() && uri.userInfo.isNullOrEmpty()) {
            raw.trim()
        } else {
            null
        }
    } catch (_: Exception) {
        null
    }

    fun displayName(url: String): String = try {
        URI(url).host ?: url
    } catch (_: Exception) {
        url
    }

    /**
     * True when [raw] is an http(s) URL with a real path — the shape of a
     * subscription link. Returns the normalized URL, or null for proxy-style
     * links (no path) and anything else.
     *
     * The clipboard/URL import flow routes such links to the subscription
     * flow instead of parsing them as share links:
     * [ShareLinkParser.parseHttpUrl] treats path>1 URLs as web pages, so a
     * pasted subscription link used to end in the "nothing to import" toast.
     */
    fun isSubscriptionUrl(raw: String): String? {
        val url = normalizeUrl(raw) ?: return null
        return try {
            val uri = URI(url)
            if (uri.userInfo.isNullOrEmpty() && (uri.path ?: "").length > 1) url else null
        } catch (_: Exception) {
            null
        }
    }

    /** Backup export: the raw subscription rows. */
    fun exportJson(context: Context): JSONArray =
        JSONArray().apply { load(context).forEach { put(it.toJson()) } }

    /**
     * Backup import: re-adds each subscription by URL (dedupe rules of
     * [add] apply), then restores the enabled/autoRefresh/interval flags.
     * Returns how many rows were imported.
     */
    fun importJson(context: Context, arr: JSONArray): Int {
        var count = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val url = o.optString("url")
            if (normalizeUrl(url) == null) continue
            try {
                val sub = add(context, url)
                val metadata = o.optJSONObject("metadata")?.let { jo: org.json.JSONObject ->
                    jo.keys().asSequence().associate { k: String -> k to jo.optString(k) }
                } ?: emptyMap()
                update(
                    context,
                    sub.copy(
                        enabled = o.optBoolean("enabled", true),
                        autoRefresh = o.optBoolean("autoRefresh", true),
                        intervalHours = o.optInt("intervalHours", 6).coerceIn(1, 30 * 24),
                        metadata = metadata,
                    ),
                )
                count++
            } catch (_: Exception) {
            }
        }
        return count
    }

    private fun fromJson(o: JSONObject): Subscription = Subscription(
        id = o.optString("id"),
        url = o.optString("url"),
        name = o.optString("name"),
        enabled = o.optBoolean("enabled", true),
        autoRefresh = o.optBoolean("autoRefresh", true),
        lastUpdated = o.optLong("lastUpdated"),
        lastResult = if (o.isNull("lastResult")) null else o.optBoolean("lastResult"),
        lastError = o.optString("lastError").ifEmpty { null },
        intervalHours = o.optInt("intervalHours", 6).coerceIn(1, 30 * 24),
        metadata = o.optJSONObject("metadata")?.let { jo: org.json.JSONObject ->
            jo.keys().asSequence().associate { k: String -> k to jo.optString(k) }
        } ?: emptyMap(),
    )

    private fun save(context: Context): Unit {
        val list = cache ?: return
        val root = JSONObject().put(
            "subscriptions",
            JSONArray().apply { list.forEach { put(it.toJson()) } },
        )
        val f = File(context.filesDir, FILE)
        val tmp = File(context.filesDir, "$FILE.tmp")
        try {
            tmp.writeText(root.toString())
            // Atomic replace only: never write directly into the target,
            // where an interrupted write would corrupt the subscriptions file.
            try {
                java.nio.file.Files.move(
                    tmp.toPath(), f.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(
                    tmp.toPath(), f.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            }
        } catch (_: Exception) {
            tmp.delete()
        }
    }
}

private fun Subscription.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("url", url)
    put("name", name)
    put("enabled", enabled)
    put("autoRefresh", autoRefresh)
    put("lastUpdated", lastUpdated)
    put("lastResult", lastResult)
    put("lastError", lastError ?: "")
    put("intervalHours", intervalHours)
    put("metadata", JSONObject(metadata))
}
