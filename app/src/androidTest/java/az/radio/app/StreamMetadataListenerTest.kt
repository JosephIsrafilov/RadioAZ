@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package az.radio.app

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import org.junit.Assert.*
import org.junit.Test
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StreamMetadataListenerTest {
    private fun staticTracks(title: String?, selected: Boolean = true,
                             mime: String = MimeTypes.AUDIO_MPEG): Tracks {
        val tags = title?.let { Metadata(
            TextInformationFrame("TIT2", null, listOf(it)),
            TextInformationFrame("TPE1", null, listOf("Static artist"))) }
        val format = Format.Builder().setSampleMimeType(mime).setMetadata(tags).build()
        return Tracks(listOf(Tracks.Group(TrackGroup(format), false,
            intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(selected))))
    }

    @Test fun selectedAudioFormatPublishesStaticId3WithoutTimedCallback() {
        val updates = mutableListOf<NowPlayingTrack?>()
        val listener = StreamMetadataListener({ "Radio" }, { true }, updates::add)
        listener.onTracksChanged(staticTracks("Initial title"))
        assertEquals(listOf(NowPlayingTrack("Initial title", "Static artist")), updates)
    }

    @Test fun ignoresUnselectedTracksAndVideoTags() {
        val updates = mutableListOf<NowPlayingTrack?>()
        val listener = StreamMetadataListener({ "Radio" }, { true }, updates::add)
        listener.onTracksChanged(staticTracks("Unselected title", selected = false))
        listener.onTracksChanged(staticTracks("Video title", mime = MimeTypes.VIDEO_H264))
        assertTrue(updates.isEmpty())
    }

    @Test fun newerTimedTitleIsNotReplacedByInitialId3() {
        val updates = mutableListOf<NowPlayingTrack?>()
        val listener = StreamMetadataListener({ "Radio" }, { true }, updates::add)
        listener.onTracksChanged(staticTracks("Initial title"))
        listener.onMetadata(Metadata(IcyInfo(byteArrayOf(), "New artist - New song", null)))
        listener.onTracksChanged(staticTracks("Initial title"))
        assertEquals(2, updates.size)
        assertEquals(NowPlayingTrack("New song", "New artist"), updates.last())
    }

    @Test fun clearedTimedTitleDoesNotResurrectInitialId3() {
        val updates = mutableListOf<NowPlayingTrack?>()
        val listener = StreamMetadataListener({ "Radio" }, { true }, updates::add)
        listener.onTracksChanged(staticTracks("Initial title"))
        listener.onMetadata(Metadata(IcyInfo(byteArrayOf(), "", null)))
        listener.onTracksChanged(staticTracks("Initial title"))
        assertEquals(2, updates.size)
        assertNull(updates.last())
    }

    @Test fun resetAllowsTheNextStreamsInitialTags() {
        val updates = mutableListOf<NowPlayingTrack?>()
        val listener = StreamMetadataListener({ "Radio" }, { true }, updates::add)
        listener.onMetadata(Metadata(IcyInfo(byteArrayOf(), "Artist - Previous song", null)))
        listener.reset()
        listener.onTracksChanged(staticTracks("Next stream title"))
        assertEquals(NowPlayingTrack("Next stream title", "Static artist"), updates.last())
    }

    @Test fun stoppedPlayerIgnoresBothMetadataPaths() {
        val updates = mutableListOf<NowPlayingTrack?>()
        val listener = StreamMetadataListener({ "Radio" }, { false }, updates::add)
        listener.onTracksChanged(staticTracks("Initial title"))
        listener.onMetadata(Metadata(IcyInfo(byteArrayOf(), "Artist - Song", null)))
        assertTrue(updates.isEmpty())
    }
}
