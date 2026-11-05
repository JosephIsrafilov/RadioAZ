package az.radio.app

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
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
            .setUserAgent("RadioAZ/2.0")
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
            .setMediaSourceFactory(DefaultMediaSourceFactory(counting))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()

        player!!.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                // Пауза пользователя закрывает сеть; временная потеря audio focus — нет.
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                    player?.stop()
                } else if (playWhenReady && player?.playbackState == Player.STATE_IDLE &&
                    player?.mediaItemCount != 0) {
                    // Продолжение из шторки после экономной паузы (STATE_IDLE).
                    player?.prepare()
                }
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
                    val last = Radio.current.value ?: Stations.all.first()
                    val items = listOf(last.toMediaItem(Radio.streamUrl(last)))
                    return com.google.common.util.concurrent.Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(items, 0, 0L)
                    )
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
        session?.release()
        session = null
        player?.release()
        player = null
        Radio.serviceReady = false
        Radio.servicePlayer = null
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
