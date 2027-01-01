package com.nuri.tv

import com.nuri.tv.data.CategoryFilter
import com.nuri.tv.data.Channel
import com.nuri.tv.data.EpgLogic
import com.nuri.tv.data.EpgMatch
import com.nuri.tv.data.QualityLogic
import com.nuri.tv.data.UpdateLogic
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
    fun epgMatchingToleratesIdVariants() {
        val programs = listOf(
            EpgProgram("Sport-1.HD", "Match", "", 0, 10),
            EpgProgram("other", "Show", "", 0, 10)
        )
        val grouped = EpgMatch.groupByChannel(programs)
        val channel = Channel("live-1", "Sport 1", "c", epgId = "sport_1 hd")
        assertEquals("Match", EpgMatch.programsFor(grouped, channel).first().title)
        val noId = Channel("live-2", "Sport 1", "c", epgId = "")
        assertTrue(EpgMatch.programsFor(grouped, noId).isEmpty())
    }

    @Test
    fun qualityVariantMatching() {
        val hd = Channel("1", "Sport 1 HD", "c")
        val fhd = Channel("2", "Sport 1 FHD", "c")
        val other = Channel("3", "Sport 2 4K", "c")
        val plain = Channel("4", "Sport 1", "c")
        assertEquals("2", QualityLogic.higherQualityVariant(hd, listOf(hd, fhd, other))?.id)
        assertEquals("2", QualityLogic.higherQualityVariant(plain, listOf(plain, fhd, other))?.id)
        // No sideways suggestion from plain to HD only.
        assertEquals(null, QualityLogic.higherQualityVariant(plain, listOf(plain, hd, other)))
        assertEquals("sport 1", QualityLogic.baseName("IL | Sport 1 [FHD]".replace("IL | ", "")))
    }

    @Test
    fun vodHebrewFirstKeepsEverything() {
        val names = listOf("FR | Movies", "Hebrew | Movies", "UK | Series")
        val ordered = CategoryFilter.hebrewFirst(names) { it }
        assertEquals(3, ordered.size)
        assertEquals("Hebrew | Movies", ordered.first())
    }

    @Test
    fun updateVersionParsing() {
        val info = UpdateLogic.parse(
            """{"versionCode": 3, "versionName": "1.2.0", "apkUrl": "https://example.com/a.apk"}"""
        )
        assertEquals(3, info?.versionCode)
        assertEquals("1.2.0", info?.versionName)
        val parsed = info!!
        assertTrue(UpdateLogic.isNewer(parsed, 2))
        assertFalse(UpdateLogic.isNewer(parsed, 3))
        assertEquals(null, UpdateLogic.parse("not json"))
    }

    @Test
    fun sportsDetection() {
        assertTrue(CategoryFilter.isSports("Sport 1", "Hebrew | Sport"))
        assertTrue(CategoryFilter.isSports("ערוץ הספורט", "Hebrew"))
        assertFalse(CategoryFilter.isSports("News 12", "Hebrew | General"))
    }
}
