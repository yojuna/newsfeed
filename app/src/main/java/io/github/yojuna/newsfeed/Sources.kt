package io.github.yojuna.newsfeed

data class Source(
    val id: String,
    val name: String,
    val url: String,
    val group: String,
    val onByDefault: Boolean = true,
    val note: String? = null,
)

// Every feed here was checked on 2026-12-05: it answered, and its newest item was fresh.
// AP, Reuters and AFP have no free feeds at all, so they are not listed.
val SOURCES = listOf(
    // Public broadcasters with their own correspondents
    Source("bbc", "BBC News", "https://feeds.bbci.co.uk/news/world/rss.xml", "Broadcasters"),
    Source("npr", "NPR", "https://feeds.npr.org/1001/rss.xml", "Broadcasters"),
    Source("pbs", "PBS NewsHour", "https://www.pbs.org/newshour/feeds/rss/headlines", "Broadcasters"),
    Source("dw", "DW", "https://rss.dw.com/rdf/rss-en-all", "Broadcasters"),
    Source("france24", "France 24", "https://www.france24.com/en/rss", "Broadcasters"),
    Source("abc", "ABC Australia", "https://www.abc.net.au/news/feed/51120/rss.xml", "Broadcasters"),
    Source("cbc", "CBC", "https://www.cbc.ca/webfeed/rss/rss-topstories", "Broadcasters"),
    Source("aljazeera", "Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml", "Broadcasters"),
    Source("rnz", "RNZ", "https://www.rnz.co.nz/rss/world.xml", "Broadcasters", onByDefault = false),
    Source("euronews", "Euronews", "https://www.euronews.com/rss", "Broadcasters", onByDefault = false),

    // National news agencies
    Source("yonhap", "Yonhap", "https://en.yna.co.kr/RSS/news.xml", "Agencies"),
    Source("ansa", "ANSA", "https://www.ansa.it/english/news/english_nr_rss.xml", "Agencies"),

    // Newspapers and investigative outlets
    Source("nyt", "New York Times", "https://rss.nytimes.com/services/xml/rss/nyt/World.xml", "Papers", note = "Paywalled"),
    Source("wapo", "Washington Post", "https://feeds.washingtonpost.com/rss/world", "Papers", note = "Paywalled"),
    Source("csm", "Christian Science Monitor", "https://rss.csmonitor.com/feeds/world", "Papers"),
    Source("propublica", "ProPublica", "https://feeds.propublica.org/propublica/main", "Papers"),
    Source("bellingcat", "Bellingcat", "https://www.bellingcat.com/feed/", "Papers"),
    Source("conversation", "The Conversation", "https://theconversation.com/global/articles.atom", "Papers", onByDefault = false),

    // Primary sources
    Source("un", "UN News", "https://news.un.org/feed/subscribe/en/news/all/rss.xml", "Primary"),
    Source("fed", "Federal Reserve", "https://www.federalreserve.gov/feeds/press_all.xml", "Primary", onByDefault = false),

    // Regional
    Source("indianexpress", "Indian Express", "https://indianexpress.com/section/world/feed/", "Regional", onByDefault = false),
    Source("scroll", "Scroll.in", "https://feeds.feedburner.com/ScrollinArticles.rss", "Regional", onByDefault = false),
    Source("tagesschau", "Tagesschau", "https://www.tagesschau.de/index~rss2.xml", "Regional", onByDefault = false, note = "German"),

    // Blocked the Hetzner server; they may load from a phone's own connection.
    Source("guardian", "The Guardian", "https://www.theguardian.com/world/rss", "Experimental", note = "Blocked servers; may work from a phone"),
    Source("hindu", "The Hindu", "https://www.thehindu.com/news/international/feeder/default.rss", "Experimental", note = "Blocked servers; may work from a phone"),
)
