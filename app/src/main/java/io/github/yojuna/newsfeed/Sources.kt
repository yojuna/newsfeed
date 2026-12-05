package io.github.yojuna.newsfeed

import android.content.Context
import org.json.JSONArray

enum class SourceType(val label: String) {
    NEWS("News"),
    PRIMARY("Primary"),
    POLICY("Policy"),
}

data class Source(
    val id: String,
    val name: String,
    val url: String,
    val type: SourceType,
    /** Where the source is based, e.g. "India", or "World" for international bodies. */
    val region: String,
    val onByDefault: Boolean,
    val note: String? = null,
    /** Zone for feeds whose dates carry none, e.g. "Asia/Kolkata". UTC when unset. */
    val timeZone: String? = null,
)

/** Regions in display order; any region not listed here sorts after these. */
val REGION_ORDER = listOf("World", "India", "US", "Europe", "Asia-Pacific", "Middle East", "Americas")

/**
 * The curated list lives in assets/sources.json, so adding a source is a one-line
 * change that CI's feed check (scripts/feedcheck.py) verifies.
 */
fun loadSources(context: Context): List<Source> {
    val a = JSONArray(context.assets.open("sources.json").bufferedReader().use { it.readText() })
    return (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        Source(
            id = o.getString("id"),
            name = o.getString("name"),
            url = o.getString("url"),
            type = SourceType.valueOf(o.getString("type").uppercase()),
            region = o.getString("region"),
            onByDefault = o.optBoolean("on", true),
            note = o.optString("note").takeIf { it.isNotEmpty() },
            timeZone = o.optString("tz").takeIf { it.isNotEmpty() },
        )
    }
}
