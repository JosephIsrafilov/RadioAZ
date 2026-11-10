@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package az.radio.app

import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import org.junit.Assert.*
import org.junit.Test

class NowPlayingTrackTest {
    @Test fun media3IcyMetadataProducesTheBroadcastSong() {
        val fields = MediaMetadata.Builder().populateFromMetadata(
            Metadata(IcyInfo(byteArrayOf(), "Artist - Song", null))).build()
        assertEquals(NowPlayingTrack("Song", "Artist"), NowPlayingTrack.fromBroadcast(
            fields.title?.toString(), fields.artist?.toString(), "Radio"))
    }

    @Test fun media3Id3MetadataPreservesSeparateTitleAndArtist() {
        val fields = MediaMetadata.Builder().populateFromMetadata(Metadata(
            TextInformationFrame("TIT2", null, listOf("Song")),
            TextInformationFrame("TPE1", null, listOf("Artist")))).build()
        assertEquals(NowPlayingTrack("Song", "Artist"), NowPlayingTrack.fromBroadcast(
            fields.title?.toString(), fields.artist?.toString(), "Radio"))
    }

    @Test fun splitsIcyTitleAtFirstSpacedDash() {
        for (dash in listOf("-", "–", "—")) {
            assertEquals(NowPlayingTrack("Song - Live", "Artist"),
                NowPlayingTrack.fromBroadcast("Artist $dash Song - Live", null, "Radio"))
        }
    }

    @Test fun preservesStructuredArtistAndTitle() {
        assertEquals(NowPlayingTrack("Song - Live", "Artist"),
            NowPlayingTrack.fromBroadcast("Song - Live", "Artist", "Radio"))
    }

    @Test fun titleOnlyDoesNotInventAnArtist() {
        assertEquals(NowPlayingTrack("Песня"), NowPlayingTrack.fromBroadcast("Песня", null, "Радио"))
        assertEquals(NowPlayingTrack("AC/DC-Track"), NowPlayingTrack.fromBroadcast("AC/DC-Track", null, null))
    }

    @Test fun emptyAndStationOnlyUpdatesClearThePreviousSong() {
        for (title in listOf(null, "", "  \u0000 ", " RADIO ")) {
            assertNull(NowPlayingTrack.fromBroadcast(title, null, "Radio"))
        }
    }

    @Test fun cleansBroadcastWhitespace() {
        val track = NowPlayingTrack.fromBroadcast("  Müğənni\t—  Mahnı\n ", null, "Radio")!!
        assertEquals("Müğənni — Mahnı", track.displayText)
    }
}
