package io.github.yojuna.newsfeed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.kxml2.io.KXmlParser
import java.time.Instant

// Fixtures copy the shapes the real feeds used on 2026-12-05.
class FeedTest {
    private fun parse(xml: String) = parseFeed("x", xml.toByteArray(), KXmlParser())
    private fun parse(bytes: ByteArray) = parseFeed("x", bytes, KXmlParser())
    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test fun rss2_withCdataAndGmt() {
        val a = parse(
            """<?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"><channel><title>BBC News</title><link>https://www.bbc.co.uk/news</link>
            <item><title><![CDATA[Leaders meet in Brussels]]></title>
              <link>https://www.bbc.com/news/articles/abc</link>
              <pubDate>Sat, 05 Dec 2026 19:42:19 GMT</pubDate></item>
            <item><title>Second</title><link>https://www.bbc.com/news/articles/def</link>
              <pubDate>Sat, 05 Dec 2026 13:33:26 EST</pubDate></item>
            </channel></rss>""",
        )
        assertEquals(2, a.size)
        assertEquals("Leaders meet in Brussels", a[0].title)
        assertEquals("https://www.bbc.com/news/articles/abc", a[0].link)
        assertEquals(at("2026-12-05T19:42:19Z"), a[0].published)
        assertEquals(at("2026-12-05T18:33:26Z"), a[1].published)
    }

    @Test fun rss2_withBomAndCdataLink() {
        // Federal Reserve: byte-order mark, indented declaration, link and date in CDATA.
        val xml = "﻿<?xml version=\"1.0\" encoding=\"utf-8\" ?>\n<rss version=\"2.0\"><channel>" +
            "<item><title>Board approves application</title>" +
            "<link><![CDATA[https://www.federalreserve.gov/a.htm]]></link>" +
            "<pubDate><![CDATA[Fri, 4 Dec 2026 21:30:00 GMT]]></pubDate></item></channel></rss>"
        val a = parse(xml.toByteArray(Charsets.UTF_8))
        assertEquals(1, a.size)
        assertEquals("https://www.federalreserve.gov/a.htm", a[0].link)
        assertEquals(at("2026-12-04T21:30:00Z"), a[0].published)
    }

    @Test fun rdf_withDcDate() {
        // DW: RSS 1.0, items outside <channel>, dates in dc:date.
        val a = parse(
            """<?xml version="1.0" encoding="UTF-8"?>
            <rdf:RDF xmlns:rdf="http://www.w3.org/1999/02/22-rdf-syntax-ns#" xmlns="http://purl.org/rss/1.0/" xmlns:dc="http://purl.org/dc/elements/1.1/">
            <channel rdf:about="https://www.dw.com"><title>DW</title><link>https://www.dw.com</link></channel>
            <item rdf:about="https://www.dw.com/en/a/1"><title>Story one</title><link>https://www.dw.com/en/a/1</link>
              <dc:date>2026-12-05T19:51:31Z</dc:date></item>
            </rdf:RDF>""",
        )
        assertEquals(1, a.size)
        assertEquals(at("2026-12-05T19:51:31Z"), a[0].published)
    }

    @Test fun atom_prefersAlternateLinkAndPublished() {
        val a = parse(
            """<?xml version="1.0" encoding="UTF-8"?>
            <feed xmlns="http://www.w3.org/2005/Atom"><title>The Conversation</title>
            <link rel="self" href="https://theconversation.com/feed.atom"/>
            <entry><title>Why it matters</title>
              <link rel="enclosure" href="https://img.example/x.jpg"/>
              <link rel="alternate" type="text/html" href="https://theconversation.com/why-123"/>
              <updated>2026-12-05T12:32:36Z</updated>
              <published>2026-12-05T10:00:00+01:00</published></entry>
            </feed>""",
        )
        assertEquals(1, a.size)
        assertEquals("https://theconversation.com/why-123", a[0].link)
        assertEquals(at("2026-12-05T09:00:00Z"), a[0].published)
    }

    @Test fun undatedItemAndGuidLink() {
        val a = parse(
            """<rss><channel><item><title>No date</title><guid>https://pib.gov.in/x?PRID=1</guid></item></channel></rss>""",
        )
        assertEquals("https://pib.gov.in/x?PRID=1", a[0].link)
        assertNull(a[0].published)
    }

    @Test fun keepsItemsBeforeBrokenMarkup() {
        val a = parse(
            """<rss><channel><item><title>Good</title><link>https://a/1</link></item>
            <item><title>Cut off mid-download""",
        )
        assertEquals(listOf("Good"), a.map { it.title })
    }

    @Test fun cleansTitles() {
        assertEquals("It’s & done", cleanText("It&amp;#8217;s &lt;b&gt; &amp; done"))
        assertEquals("Bold title", cleanText("<b>Bold</b>\n  title"))
    }

    @Test fun parsesDateVariants() {
        assertEquals(at("2026-12-05T12:38:31Z"), parseDate("Sat, 5 Dec 2026 21:38:31 +0900"))
        assertEquals(at("2026-10-10T07:49:45Z"), parseDate("Sat, 10 Oct 2026 07:49:45 Z"))
        // Wrong weekday still parses.
        assertEquals(at("2026-12-05T10:00:00Z"), parseDate("Mon, 05 Dec 2026 10:00:00 +0000"))
        assertNull(parseDate("yesterday"))
    }

    @Test fun parsesSiteSpecificDates() {
        val ist = java.time.ZoneId.of("Asia/Kolkata")
        // RBI: no zone, India time.
        assertEquals(at("2026-12-04T13:50:00Z"), parseDate("Fri, 04 Dec 2026 19:20:00", ist))
        // IAEA: two-digit year and a double space.
        assertEquals(at("2026-12-05T07:57:00Z"), parseDate("26-12-05  07:57"))
        // SEBI: date with an offset.
        assertEquals(at("2026-12-03T18:30:00Z"), parseDate("04 Dec, 2026 +0530"))
        // Hoover: date only.
        assertEquals(at("2026-12-04T00:00:00Z"), parseDate("December 4, 2026"))
    }
}
