package io.github.yojuna.newsfeed

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One article as the list shows it. [time] is the publication time, or when it was first seen. */
data class Item(
    val sourceId: String,
    val title: String,
    val link: String,
    val time: Long,
    val dated: Boolean,
)

data class Snapshot(
    val items: List<Item> = emptyList(),
    /** Source id -> what the last refresh got, e.g. "25 articles" or "HTTP 403". */
    val status: Map<String, String> = emptyMap(),
    val failed: Set<String> = emptySet(),
    val updatedAt: Long = 0,
)

/** The last fetched list, kept on the phone so the app opens instantly and works offline. */
class Store(context: Context) {
    private val file = File(context.filesDir, "snapshot.json")
    private val prefs = context.getSharedPreferences("newsfeed", Context.MODE_PRIVATE)

    fun load(): Snapshot = runCatching {
        val o = JSONObject(file.readText())
        val items = o.getJSONArray("items").let { a ->
            (0 until a.length()).map { i ->
                val it = a.getJSONObject(i)
                Item(it.getString("s"), it.getString("t"), it.getString("l"), it.getLong("ts"), it.optBoolean("d", true))
            }
        }
        val status = o.getJSONObject("status").let { s -> s.keys().asSequence().associateWith { s.getString(it) } }
        val failed = o.getJSONArray("failed").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
        Snapshot(items, status, failed, o.getLong("updatedAt"))
    }.getOrDefault(Snapshot())

    fun save(s: Snapshot) {
        val items = JSONArray()
        s.items.forEach {
            items.put(JSONObject().put("s", it.sourceId).put("t", it.title).put("l", it.link).put("ts", it.time).put("d", it.dated))
        }
        val o = JSONObject()
            .put("items", items)
            .put("status", JSONObject(s.status))
            .put("failed", JSONArray(s.failed.toList()))
            .put("updatedAt", s.updatedAt)
        val tmp = File(file.path + ".tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(file)
    }

    /**
     * The sources switched on. Sources added to the list since the last launch start
     * in their default state; the ones the person already toggled keep their choice.
     */
    fun enabled(sources: List<Source>): Set<String> {
        val saved = prefs.getStringSet("enabled", null)
        val known = prefs.getStringSet("known", null) ?: if (saved != null) {
            // Installs from before "known" existed had every source in the original list.
            ORIGINAL_IDS
        } else {
            emptySet()
        }
        val added = sources.filter { it.id !in known && it.onByDefault }.map { it.id }
        val result = (saved.orEmpty() + added).filter { id -> sources.any { it.id == id } }.toSet()
        prefs.edit()
            .putStringSet("enabled", result)
            .putStringSet("known", sources.map { it.id }.toSet())
            .apply()
        return result
    }

    fun setEnabled(value: Set<String>) = prefs.edit().putStringSet("enabled", value).apply()

    var read: Set<String>
        get() = prefs.getStringSet("read", emptySet())!!
        set(value) = prefs.edit().putStringSet("read", value).apply()
}

// The ids in v0.1.x, before sources.json, so upgrades don't re-enable what was switched off.
private val ORIGINAL_IDS = setOf(
    "bbc", "npr", "pbs", "dw", "france24", "abc", "cbc", "aljazeera", "rnz", "euronews", "yonhap", "ansa",
    "nyt", "wapo", "csm", "propublica", "bellingcat", "conversation", "un", "fed", "indianexpress", "scroll",
    "tagesschau", "guardian", "hindu",
)
