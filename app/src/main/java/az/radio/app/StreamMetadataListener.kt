@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package az.radio.app

import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.extractor.metadata.icy.IcyInfo

/** Reads both initial audio-format tags and timed broadcaster updates. */
class StreamMetadataListener(
    private val stationName: () -> String?,
    private val isActive: () -> Boolean,
    private val publish: (NowPlayingTrack?) -> Unit,
) : Player.Listener {
    private var receivedTimedTitle = false

    fun reset() {
        receivedTimedTitle = false
    }

    private fun publishFields(fields: MediaMetadata) {
        publish(NowPlayingTrack.fromBroadcast(
            fields.title?.toString(), fields.artist?.toString(), stationName()))
    }

    override fun onMetadata(metadata: Metadata) {
        if (!isActive()) return
        val fields = MediaMetadata.Builder().populateFromMetadata(metadata).build()
        val hasIcy = (0 until metadata.length()).any { metadata[it] is IcyInfo }
        // Unrelated timed tags must not erase a song; an empty ICY title does clear it.
        if (!hasIcy && fields.title == null) return
        receivedTimedTitle = true
        publishFields(fields)
    }

    override fun onTracksChanged(tracks: Tracks) {
        if (!isActive() || receivedTimedTitle) return
        val fields = MediaMetadata.Builder()
        var hasSelectedAudio = false
        for (group in tracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (index in 0 until group.length) {
                if (!group.isTrackSelected(index)) continue
                hasSelectedAudio = true
                group.getTrackFormat(index).metadata?.let { fields.populateFromMetadata(it) }
            }
        }
        if (hasSelectedAudio) publishFields(fields.build())
    }
}
