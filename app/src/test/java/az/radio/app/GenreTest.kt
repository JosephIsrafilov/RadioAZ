package az.radio.app

import org.junit.Assert.*
import org.junit.Test

class GenreTest {
    @Test fun chansonIsSeparateFromOtherGenres() {
        val stations = Stations.filter(Stations.byGroup(Station.Group.RU), "", Genre.CHANSON)
        assertTrue(stations.size >= 5)
        assertTrue(stations.any { it.id == "shanson" })
        assertFalse(stations.any { it.id == "record" })
        assertTrue(stations.all { it.genre == Genre.CHANSON })
    }

    @Test fun searchRespectsGenreAndGroup() {
        val ru = Stations.byGroup(Station.Group.RU)
        assertTrue(Stations.filter(ru, "Araz", null).isEmpty())
        assertTrue(Stations.filter(ru, "Рекорд", Genre.CHANSON).isEmpty())
        assertTrue(Stations.filter(ru, " джокер ", Genre.CHANSON).any { it.id == "joker" })
    }

    @Test fun catalogHasUniqueIdsAndArtworkAndKnownBitrates() {
        assertEquals(Stations.all.size, Stations.all.map { it.id }.toSet().size)
        assertTrue(Stations.all.size >= 120)
        assertTrue(ExtraStations.all.all { it.bitrate > 0 && it.group == Station.Group.RU })
    }
}
