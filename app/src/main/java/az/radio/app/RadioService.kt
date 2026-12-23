@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package az.radio.app

import android.app.PendingIntent
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Фоновое воспроизведение. Плеер живёт ЗДЕСЬ, а не в Activity —
 * иначе Android убивает звук, как только экран гаснет или приложение уходит в фон.
 * UI подключается к этому сервису через MediaController.
 */
class RadioService : MediaSessionService() {

    private var session: MediaSession? = null
    private var player: ExoPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var retry: Runnable? = null
    private var retryAttempt = 0
    private var readySince = 0L
    private var requestGeneration = 0L
    private var keepErrorOnStop = false
    private var metadataStream: Pair<String, android.net.Uri?>? = null
    private val streamMetadata = StreamMetadataListener(
        stationName = { Stations.find(player?.currentMediaItem?.mediaId)?.name },
        isActive = { player?.let { it.playbackState != Player.STATE_IDLE && !isPodcastItem(it.currentMediaItem) } == true },
        publish = ::publishTrack,
    )

    private fun isPodcastItem(item: MediaItem?): Boolean =
        item?.mediaId?.startsWith(PodcastEpisode.PODCAST_MEDIA_PREFIX) == true

    private fun publishTrack(track: NowPlayingTrack?) {
        val p = player ?: return
        val item = p.currentMediaItem ?: return
        if (isPodcastItem(item)) return
        Radio.nowPlaying.value = track
        val station = Stations.find(item.mediaId) ?: return
        val metadata = station.toMediaItem().mediaMetadata.buildUpon()
            .setTitle(track?.title ?: station.name)
            .setArtist(track?.artist ?: if (track == null) station.sub else station.name)
            .setStation(station.name)
            .build()
        if (item.mediaMetadata != metadata) {
            // Media3 updates metadata in-place for an unchanged URI: no stream restart.
            p.replaceMediaItem(p.currentMediaItemIndex, item.buildUpon().setMediaMetadata(metadata).build())
        }
    }

    private fun cancelRetry() {
        retry?.let { handler.removeCallbacks(it) }
        retry = null
    }

    private fun retryStream(error: PlaybackException) {
        cancelRetry()
        // Ошибки формата, декодера, 4xx не лечим повторными загрузками.
        if (error.errorCode !in setOf(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED)) {
            keepErrorOnStop = true
            player?.playWhenReady = false
            keepErrorOnStop = false
            Radio.error.value = "Ошибка потока: ${error.errorCodeName}"
            return
        }
        val p = player ?: return
        if (!p.playWhenReady) return
        if (readySince > 0 && SystemClock.elapsedRealtime() - readySince >= 60_000) retryAttempt = 0
        readySince = 0
        val delay = RetryPolicy.delayMs(retryAttempt++) ?: run {
            keepErrorOnStop = true
            p.playWhenReady = false
            keepErrorOnStop = false
            Radio.error.value = "Поток недоступен. Нажмите ▶ для повтора"
            return
        }
        Radio.error.value = "Повтор подключения через ${delay / 1000} с"
        val item = p.currentMediaItem
        retry = Runnable {
            retry = null
            if (p.playWhenReady && p.currentMediaItem == item) p.prepare()
        }.also { handler.postDelayed(it, delay) }
    }

    override fun onCreate() {
        super.onCreate()

        val http = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS) // обрыв сети не должен зависать навсегда
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val raw = OkHttpDataSource.Factory(http)
            .setUserAgent("RadioAZ/2.9")
            .setDefaultRequestProperties(mapOf("Icy-MetaData" to "1"))

        val counting = CountingFactory(DefaultDataSource.Factory(this, raw))

        player = ExoPlayer.Builder(this)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(5_000, 15_000, 1_000, 2_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setMediaSourceFactory(DefaultMediaSourceFactory(counting).setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(0)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        // ~2 dB headroom for codec overshoot; no extra network traffic or boosting.
        player!!.volume = 0.8f
        player!!.addListener(streamMetadata)
        player!!.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) {
                    requestGeneration++
                    cancelRetry()
                }
                val isPodcast = isPodcastItem(player?.currentMediaItem)
                // Экономная пауза: закрывает сеть и для радио, и для подкастов (позиция подкаста сохраняется).
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    retryAttempt = 0
                    if (!keepErrorOnStop) Radio.error.value = null
                    if (isPodcast) {
                        Radio.saveCurrentPodcastPosition(player?.currentPosition ?: 0L)
                    }
                    player?.stop()
                } else if (playWhenReady && player?.playbackState == Player.STATE_IDLE &&
                    player?.mediaItemCount != 0) {
                    // Продолжение из шторки или UI после экономной паузы (STATE_IDLE).
                    retryAttempt = 0
                    if (isPodcast) {
                        val saved = Radio.currentEpisode.value?.let { Radio.podcastPositions[it.id] } ?: 0L
                        player?.setPlaybackSpeed(Radio.podcastSpeed.value)
                        player?.prepare()
                        if (saved > 3_000L) player?.seekTo(saved)
                    } else {
                        player?.prepare()
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val stream = mediaItem?.let { it.mediaId to it.localConfiguration?.uri }
                if (stream != metadataStream) {
                    metadataStream = stream
                    streamMetadata.reset()
                    Radio.nowPlaying.value = null
                }
                requestGeneration++
                cancelRetry()
                retryAttempt = 0
                readySince = 0
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                android.util.Log.i("RadioAZ", "playback_state=$playbackState item=${player?.currentMediaItem?.mediaId}")
                if (playbackState != Player.STATE_READY && playbackState != Player.STATE_IDLE) readySince = 0L
                if (playbackState == Player.STATE_READY && readySince == 0L) {
                    readySince = SystemClock.elapsedRealtime()
                }
                if (playbackState == Player.STATE_ENDED && isPodcastItem(player?.currentMediaItem)) {
                    Radio.clearCurrentPodcastPosition()
                }
                if (playbackState == Player.STATE_IDLE) {
                    cancelRetry()
                    streamMetadata.reset()
                    if (!isPodcastItem(player?.currentMediaItem)) publishTrack(null)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                // Post: STATE_IDLE notification from the same failure must not cancel the new retry.
                val generation = requestGeneration
                handler.post {
                    if (player != null && generation == requestGeneration) retryStream(error)
                }
                android.util.Log.w("RadioAZ", "stream_error code=${error.errorCodeName}")
            }
        })
        player!!.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioDecoderInitialized(eventTime: AnalyticsListener.EventTime,
                decoderName: String, initializedTimestampMs: Long, initializationDurationMs: Long) {
                android.util.Log.i("RadioAZ", "audio_decoder=$decoderName initMs=$initializationDurationMs")
            }

            override fun onAudioSinkError(eventTime: AnalyticsListener.EventTime, audioSinkError: Exception) {
                android.util.Log.w("RadioAZ", "audio_sink_error", audioSinkError)
            }

            override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime,
                bufferSize: Int, bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) {
                android.util.Log.w("RadioAZ", "audio_underrun bufferMs=$bufferSizeMs gapMs=$elapsedSinceLastFeedMs")
            }
        })

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        session = MediaSession.Builder(this, player!!)
            .setSessionActivity(open)
            .setCallback(object : MediaSession.Callback {
                /** Продолжение после перезапуска приложения: система спрашивает,
                 *  что играть. Возвращаем последнюю станцию. */
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): com.google.common.util.concurrent.ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                    serviceScope.launch {
                        try {
                            Radio.loadPrefs(this@RadioService)
                            val last = Radio.current.value ?: Stations.all.first()
                            future.set(MediaSession.MediaItemsWithStartPosition(
                                listOf(last.toMediaItem(Radio.streamUrl(last))), 0, 0L))
                        } catch (e: Exception) {
                            future.setException(e)
                        }
                    }
                    return future
                }
            })
            .build()

        Radio.serviceReady = true
        Radio.servicePlayer = player
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady) stopSelf()
    }

    override fun onDestroy() {
        cancelRetry()
        handler.removeCallbacksAndMessages(null)
        serviceScope.cancel()
        session?.release()
        session = null
        player?.release()
        player = null
        Radio.serviceReady = false
        Radio.servicePlayer = null
        Radio.nowPlaying.value = null
        super.onDestroy()
    }
}

/**
 * Считает реально принятые байты: icecast отдаёт chunked-поток без Content-Length,
 * поэтому штатный EventListener OkHttp размер тела не знает.
 */
class CountingDataSource(private val upstream: DataSource) : DataSource {
    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
        upstream.addTransferListener(transferListener)
    }
    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long = upstream.open(dataSpec)
    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val n = upstream.read(buffer, offset, length)
        if (n > 0) Radio.addTraffic(n.toLong())
        return n
    }
    override fun getUri(): android.net.Uri? = upstream.uri
    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders
    override fun close() = upstream.close()
}

class CountingFactory(private val upstream: DataSource.Factory) : DataSource.Factory {
    override fun createDataSource(): DataSource = CountingDataSource(upstream.createDataSource())
}
