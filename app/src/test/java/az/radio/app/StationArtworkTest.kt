package az.radio.app

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class StationArtworkTest {
    @Test fun everyStationHasBundledArtwork() {
        for (station in Stations.all) {
            val file = File("src/main/assets/stations/${station.id}.webp")
            assertTrue("Missing artwork: ${station.id}", file.isFile)
            assertTrue(file.length() > 0)
            assertEquals("file:///android_asset/stations/${station.id}.webp", station.artwork)
        }
    }
}
