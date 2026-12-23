package az.radio.app

import org.junit.Assert.*
import org.junit.Test

class PodcastTest {
    @Test fun catalogHasUniqueIdsAllLevelsAndAllTopics() {
        assertEquals(PodcastCatalog.all.size, PodcastCatalog.all.map { it.id }.toSet().size)
        for (level in PodcastLevel.entries) {
            assertTrue("Missing level $level", PodcastCatalog.all.any { it.level == level })
        }
        for (topic in PodcastTopic.entries) {
            assertTrue("Missing topic $topic", PodcastCatalog.all.any { it.topic == topic })
        }
        assertTrue(PodcastCatalog.all.all { it.feedUrl.startsWith("http://") || it.feedUrl.startsWith("https://") })
        assertTrue(PodcastCatalog.all.any { it.id == "financial_audit" })
        assertTrue(PodcastCatalog.all.any { it.id == "bbc_easy" })
        assertTrue(PodcastCatalog.all.any { it.id == "huberman_lab" })
    }

    @Test fun filterRespectsLevelTopicAndQuery() {
        val a2Med = PodcastCatalog.filter(PodcastLevel.A2, PodcastTopic.MEDICINE, "")
        assertTrue(a2Med.any { it.id == "neurology_minute_a2" })
        assertTrue(a2Med.all { it.level == PodcastLevel.A2 && it.topic == PodcastTopic.MEDICINE })

        val neuro = PodcastCatalog.filter(null, null, "neurology")
        assertTrue(neuro.size >= 2)
    }

    @Test fun formatHelpersProduceCleanOutput() {
        assertEquals("21 Dec 2026", PodcastFeedRepository.formatPubDate("Mon, 21 Dec 2026 09:00:00 GMT"))
        assertEquals("6 мин", PodcastFeedRepository.formatDurationTag("00:06:15"))
        assertEquals("4 мин", PodcastFeedRepository.formatDurationTag("245"))
        assertEquals("~4.0 МБ", PodcastFeedRepository.formatSizeMb(4L * 1024 * 1024))
        assertEquals("03:05", formatMillis(185_000L))
        assertEquals("1:01:05", formatMillis(3_665_000L))
    }
}
