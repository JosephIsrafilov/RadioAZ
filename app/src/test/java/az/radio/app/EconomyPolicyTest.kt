package az.radio.app

import org.junit.Assert.*
import org.junit.Test

class EconomyPolicyTest {
    @Test fun retriesAreBoundedAndBackOff() {
        assertEquals(listOf(2_000L, 5_000L, 15_000L, 30_000L),
            (0..3).map { RetryPolicy.delayMs(it) })
        assertNull(RetryPolicy.delayMs(4))
        assertNull(RetryPolicy.delayMs(100))
    }

    @Test fun economicUrlsNeverResolveToOriginalForRecord() {
        assertTrue(EcoStreams.forStation("record", Quality.ECO)!!.contains("32"))
        assertTrue(EcoStreams.forStation("record", Quality.BALANCED)!!.contains("64"))
        assertNull(EcoStreams.forStation("record", Quality.HIGH))
    }

    @Test fun stationWithoutAlternativeIsExplicitlyDetectable() {
        assertNull(EcoStreams.forStation("araz", Quality.ECO))
        assertNull(EcoStreams.forStation("araz", Quality.BALANCED))
    }

    @Test fun allAlternativeIdsBelongToCatalogAndUseHttp() {
        assertEquals(Stations.all.size, Stations.all.map { it.id }.toSet().size)
        for (station in Stations.all) {
            for (quality in Quality.entries) {
                EcoStreams.forStation(station.id, quality)?.let {
                    assertTrue(it.startsWith("https://") || it.startsWith("http://"))
                    assertNotEquals(station.url, it)
                }
            }
        }
    }
}
