package com.nuri.tv

import com.nuri.tv.data.CategoryFilter
import com.nuri.tv.data.EpgLogic
import com.nuri.tv.data.EpgProgram
import com.nuri.tv.data.M3uParser
import com.nuri.tv.data.XmltvParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {

    @Test
    fun m3uParsesChannelsAndEpgUrl() {
        val text = """
            #EXTM3U x-tvg-url="http://example.com/epg.xml"
            #EXTINF:-1 tvg-id="sport1" tvg-logo="http://example.com/logo.png" group-title="Hebrew | Sport",Sport One
            http://example.com/live/1.m3u8
            #EXTINF:-1 group-title="UK | Sport",UK Sport
            http://example.com/live/2.m3u8
        """.trimIndent()
        val result = M3uParser.parse(text)
        assertEquals(2, result.channels.size)
        assertEquals("Sport One", result.channels[0].name)
        assertEquals("Hebrew | Sport", result.channels[0].categoryName)
        assertEquals("sport1", result.channels[0].epgId)
        assertEquals("http://example.com/epg.xml", result.epgUrl)
        assertEquals(2, result.categories.size)
    }

    @Test
    fun hebrewFilterKeepsOnlyHebrewByDefault() {
        val names = listOf("Hebrew | Sport", "UK | Sport", "Israel News", "FR | Movies")
        val filtered = CategoryFilter.filterByCategoryName(names, showAll = false) { it }
        assertEquals(listOf("Hebrew | Sport", "Israel News"), filtered)
        val all = CategoryFilter.filterByCategoryName(names, showAll = true) { it }
        assertEquals(4, all.size)
    }

    @Test
    fun hebrewFilterFallsBackWhenNothingMatches() {
        val names = listOf("UK | Sport", "FR | Movies")
        val filtered = CategoryFilter.filterByCategoryName(names, showAll = false) { it }
        assertEquals(2, filtered.size)
    }

    @Test
    fun epgNowAndNext() {
        val now = 1_000_000L
        val programs = listOf(
            EpgProgram("c1", "Past", "", now - 7200_000, now - 3600_000),
            EpgProgram("c1", "Current match", "", now - 1800_000, now + 3600_000),
            EpgProgram("c1", "Studio", "", now + 3600_000, now + 7200_000)
        )
        val (current, next) = EpgLogic.nowAndNext(programs, now)
        assertEquals("Current match", current?.title)
        assertEquals("Studio", next?.title)
    }

    @Test
    fun xmltvTimeParses() {
        val t = XmltvParser.parseXmltvTime("20270101193000 +0200")
        assertTrue(t > 0)
        assertEquals(0L, XmltvParser.parseXmltvTime("bad"))
    }

    @Test
    fun sportsDetection() {
        assertTrue(CategoryFilter.isSports("Sport 1", "Hebrew | Sport"))
        assertTrue(CategoryFilter.isSports("ערוץ הספורט", "Hebrew"))
        assertFalse(CategoryFilter.isSports("News 12", "Hebrew | General"))
    }
}
