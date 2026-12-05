package io.github.yojuna.newsfeed

import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Article(
    val sourceId: String,
    val title: String,
    val link: String,
    /** Publication time in epoch millis, or null when the feed gives none we can read. */
    val published: Long?,
)

sealed interface FetchResult {
    data class Ok(val articles: List<Article>) : FetchResult
    data class Failed(val reason: String) : FetchResult
}

// A browser-like agent: several sites refuse unknown clients.
private const val USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

/** Downloads one feed. Blocking; call it off the main thread. */
fun fetchFeed(source: Source, newParser: () -> XmlPullParser): FetchResult {
    val bytes = try {
        download(source.url)
    } catch (e: HttpError) {
        return FetchResult.Failed("HTTP ${e.code}")
    } catch (_: SocketTimeoutException) {
        return FetchResult.Failed("timed out")
    } catch (_: UnknownHostException) {
        return FetchResult.Failed("no connection")
    } catch (e: Exception) {
        return FetchResult.Failed(e.javaClass.simpleName)
    }
    val zone = source.timeZone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneOffset.UTC
    val articles = parseFeed(source.id, bytes, newParser(), zone)
    return if (articles.isEmpty()) FetchResult.Failed("no articles in response") else FetchResult.Ok(articles)
}

private class HttpError(val code: Int) : Exception()

private fun download(url: String, redirectsLeft: Int = 5): ByteArray {
    val conn = URL(url).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", USER_AGENT)
        conn.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml;q=0.9, */*;q=0.8")
        val code = conn.responseCode
        // HttpURLConnection does not follow redirects that switch between http and https.
        if (code in 300..399 && redirectsLeft > 0) {
            val next = conn.getHeaderField("Location") ?: throw HttpError(code)
            return download(URL(URL(url), next).toString(), redirectsLeft - 1)
        }
        if (code != 200) throw HttpError(code)
        return conn.inputStream.use { it.readBytes() }
    } finally {
        conn.disconnect()
    }
}

/**
 * Reads RSS 2.0, RSS 1.0 (RDF) and Atom. Keeps whatever items were read before a
 * malformed spot, since one bad entity should not lose a whole feed.
 */
fun parseFeed(
    sourceId: String,
    bytes: ByteArray,
    parser: XmlPullParser,
    zone: ZoneId = ZoneOffset.UTC,
): List<Article> {
    val out = mutableListOf<Article>()
    try {
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        runCatching { parser.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
        parser.setInput(ByteArrayInputStream(stripPreamble(bytes)), null)

        var title: String? = null
        var link: String? = null
        var date: String? = null
        var inItem = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (val name = parser.name.lowercase()) {
                    "item", "entry" -> {
                        inItem = true
                        title = null; link = null; date = null
                    }
                    "title" -> if (inItem) title = readText(parser)
                    "link" -> if (inItem) {
                        // Atom puts the URL in href; prefer the rel="alternate" one.
                        val href = parser.getAttributeValue(null, "href")
                        val rel = parser.getAttributeValue(null, "rel")
                        if (href != null) {
                            if (rel == null || rel == "alternate") link = href
                        } else {
                            val text = readText(parser)
                            if (text.isNotBlank()) link = text
                        }
                    }
                    "guid" -> if (inItem) {
                        val text = readText(parser)
                        if (link == null && text.startsWith("http")) link = text
                    }
                    "pubdate", "dc:date", "published", "updated" -> if (inItem) {
                        val text = readText(parser)
                        // Atom: keep "published" over "updated" when both are there.
                        if (date == null || name == "published") date = text
                    }
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase()
                    if (name == "item" || name == "entry") {
                        inItem = false
                        val t = title?.let(::cleanText)
                        val l = link?.trim()
                        if (!t.isNullOrEmpty() && !l.isNullOrEmpty()) {
                            out += Article(sourceId, t, l, date?.let { parseDate(it, zone) })
                        }
                    }
                }
            }
            event = parser.next()
        }
    } catch (_: Exception) {
        // Return what was read so far.
    }
    return out
}

/** Collects all text inside the current element, including text of any child tags. */
private fun readText(parser: XmlPullParser): String {
    val sb = StringBuilder()
    var depth = 1
    while (depth > 0) {
        when (parser.next()) {
            XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> parser.text?.let(sb::append)
            XmlPullParser.START_TAG -> depth++
            XmlPullParser.END_TAG -> depth--
            XmlPullParser.END_DOCUMENT -> return sb.toString()
        }
    }
    return sb.toString().trim()
}

/** Drops a byte-order mark and leading whitespace, which some feeds send before <?xml. */
private fun stripPreamble(bytes: ByteArray): ByteArray {
    var i = 0
    if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) i = 3
    while (i < bytes.size && bytes[i].toInt().toChar().isWhitespace()) i++
    return if (i == 0) bytes else bytes.copyOfRange(i, bytes.size)
}

private val TAG = Regex("<[^>]+>")
private val ENTITY = Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);")
private val NAMED = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“",
    "ndash" to "–", "mdash" to "—", "hellip" to "…",
)

/** Titles sometimes arrive with HTML tags or still-escaped entities; this makes them plain text. */
fun cleanText(s: String): String {
    var t = s
    // Twice, for feeds that escape their entities a second time (&amp;#8217;).
    repeat(2) {
        t = ENTITY.replace(t) { m ->
            val e = m.groupValues[1]
            when {
                e.startsWith("#x") -> e.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) }
                e.startsWith("#") -> e.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) }
                else -> NAMED[e]
            } ?: m.value
        }
    }
    return TAG.replace(t, "").replace(Regex("\\s+"), " ").trim()
}

private val RFC822 = listOf(
    "d MMM yyyy HH:mm:ss Z",
    "d MMM yyyy HH:mm:ss zzz",
    "d MMM yyyy HH:mm Z",
    "d MMM yyyy HH:mm zzz",
).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

// Formats seen in the wild that carry no zone; read in the feed's own zone.
private val LOCAL_DATE_TIMES = listOf(
    "d MMM yyyy HH:mm:ss", // RBI
    "yy-MM-dd HH:mm", // IAEA
).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }
private val LOCAL_DATES = listOf(
    "MMMM d, yyyy", // Hoover
    "d MMM, yyyy", // SEBI, after its offset is dropped
).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

/**
 * Parses RFC 822 dates (RSS), ISO 8601 dates (Atom, Dublin Core) and a few
 * site-specific formats. [zone] applies when the date itself has no zone.
 */
fun parseDate(raw: String, zone: ZoneId = ZoneOffset.UTC): Long? {
    val s = raw.trim().replace(Regex("\\s+"), " ")
    runCatching { return OffsetDateTime.parse(s).toInstant().toEpochMilli() }
    runCatching { return Instant.parse(s).toEpochMilli() }
    // Skip the weekday, which feeds sometimes get wrong, and spell out zones Java won't read.
    var t = s.replace(Regex("^[A-Za-z]{3,9}, "), "")
    t = t.replace(Regex(" (Z|UT)$"), " +0000")
    for (f in RFC822) {
        runCatching { return ZonedDateTime.parse(t, f).toInstant().toEpochMilli() }
    }
    for (f in LOCAL_DATE_TIMES) {
        runCatching { return LocalDateTime.parse(t, f).atZone(zone).toInstant().toEpochMilli() }
    }
    // A date with only an offset after it, e.g. "04 Dec, 2026 +0530".
    val offset = Regex(" ([+-]\\d{4})$").find(t)?.groupValues?.get(1)
    val dateZone = offset?.let { runCatching { ZoneOffset.of(it.substring(0, 3) + ":" + it.substring(3)) }.getOrNull() } ?: zone
    val dateOnly = if (offset != null) t.removeSuffix(" $offset") else t
    for (f in LOCAL_DATES) {
        runCatching { return LocalDate.parse(dateOnly, f).atStartOfDay(dateZone).toInstant().toEpochMilli() }
    }
    return null
}
