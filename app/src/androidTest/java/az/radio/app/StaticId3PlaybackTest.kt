@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package az.radio.app

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.AssetDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Regression: Mp3Extractor delivers initial ID3 via Format.metadata, not onMetadata. */
@RunWith(AndroidJUnit4::class)
class StaticId3PlaybackTest {
    @Test fun initialMp3TagsReachThePublishingListenerThroughSelectedTracks() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val published = AtomicReference<NowPlayingTrack?>()
        val error = AtomicReference<PlaybackException?>()
        val staticTitle = AtomicReference<String?>()
        val timedEvents = AtomicInteger()
        val ready = CountDownLatch(1)
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            val assets = DataSource.Factory { AssetDataSource(instrumentation.context) }
            player = ExoPlayer.Builder(instrumentation.targetContext)
                .setMediaSourceFactory(DefaultMediaSourceFactory(assets)).build()
            player.addListener(StreamMetadataListener({ "Radio" },
                { player.playbackState != Player.STATE_IDLE }, {
                    if (it != null) {
                        published.set(it)
                        ready.countDown()
                    }
                }))
            player.addListener(object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    for (group in tracks.groups) {
                        if (group.type != C.TRACK_TYPE_AUDIO) continue
                        for (index in 0 until group.length) {
                            if (!group.isTrackSelected(index)) continue
                            val tags = group.getTrackFormat(index).metadata ?: continue
                            val fields = androidx.media3.common.MediaMetadata.Builder()
                                .populateFromMetadata(tags).build()
                            staticTitle.set(fields.title?.toString())
                        }
                    }
                }
                override fun onMetadata(metadata: Metadata) {
                    timedEvents.incrementAndGet()
                }
                override fun onPlayerError(failure: PlaybackException) {
                    error.set(failure)
                    ready.countDown()
                }
            })
            player.setMediaItem(MediaItem.fromUri("asset:///initial-id3.mp3"))
            player.prepare()
        }
        try {
            assertTrue("Initial MP3 metadata was never published", ready.await(60, TimeUnit.SECONDS))
            assertNull("Player failed to extract the MP3", error.get())
            // A main-thread barrier lets all listeners finish processing the tracks event.
            instrumentation.runOnMainSync { }
            assertEquals("Initial MP3 title", staticTitle.get())
            assertEquals(NowPlayingTrack("Initial MP3 title", "ID3 performer"), published.get())
            assertEquals("This fixture must exercise static tags only", 0, timedEvents.get())
        } finally {
            instrumentation.runOnMainSync { player.release() }
        }
    }
}
