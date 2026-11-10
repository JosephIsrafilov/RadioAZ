@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package az.radio.app

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.net.TrafficStats
import android.os.Process
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicLong
import java.io.IOException

/**
 * Мост между UI и фоновым сервисом.
 * Плеер принадлежит RadioService, здесь — только MediaController и состояние для Compose.
 */
object Radio {
    var appContext: Context? = null
    var serviceReady = false
    var servicePlayer: Player? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var controller: MediaController? = null
        private set

    val current = mutableStateOf<Station?>(null)
    /** Updated by the service from timed stream metadata, including while the UI is closed. */
    val nowPlaying = mutableStateOf<NowPlayingTrack?>(null)
    val playing = mutableStateOf(false)
    val buffering = mutableStateOf(false)
    val error = mutableStateOf<String?>(null)
    val quality = mutableStateOf(Quality.ECO)
    val favs = mutableStateListOf<String>()
    val megabytes = mutableStateOf(0.0)
    /** Весь RX+TX UID приложения с начала процесса, включая изображения. */
    val appMegabytes = mutableStateOf<Double?>(null)
    private fun uidBytes(): Long? {
        val rx = TrafficStats.getUidRxBytes(Process.myUid())
        val tx = TrafficStats.getUidTxBytes(Process.myUid())
        return if (rx < 0 || tx < 0) null else rx + tx
    }
    private var uidBaseline = uidBytes()
    val sleepMinutes = mutableStateOf(0)
    val connected = mutableStateOf(false)
    /** Реальный битрейт играющего потока, kbps. */
    val actualKbps = mutableStateOf(0)

    /** История прослушивания — последние 6 станций, свежие сверху. */
    val recent = mutableStateListOf<String>()

    private val traffic = TrafficMeter()
    private val pendingTraffic = AtomicLong()
    private var sleepJob: Job? = null
    /** Оценка скорости загрузки аудиопотока, МиБ/час; не счёт оператора. */
    val measuredMbh = mutableStateOf(0.0)

    init {
        mainScope.launch {
            while (true) {
                delay(4_000)
                val sample = traffic.record(pendingTraffic.getAndSet(0), SystemClock.elapsedRealtime())
                uidBytes()?.let { total ->
                    val baseline = uidBaseline ?: total.also { uidBaseline = it }
                    appMegabytes.value = (total - baseline).coerceAtLeast(0) / 1_000_000.0
                }
                megabytes.value = sample.megabytes
                measuredMbh.value = sample.mebibytesPerHour
            }
        }
    }

    /** Вызывается с потока загрузки; Compose обновляется только на main. */
    fun addTraffic(n: Long) {
        pendingTraffic.addAndGet(n)
    }

    fun resetTraffic() {
        pendingTraffic.set(0)
        traffic.reset(SystemClock.elapsedRealtime())
        uidBaseline = uidBytes()
        appMegabytes.value = null
        megabytes.value = 0.0
        measuredMbh.value = 0.0
    }

    /** Таймер принадлежит процессу воспроизведения, не композиции экрана. */
    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        sleepMinutes.value = minutes
        if (minutes <= 0) return
        sleepJob = mainScope.launch {
            delay(minutes * 60_000L)
            servicePlayer?.let { it.playWhenReady = false; it.stop() }
            sleepMinutes.value = 0
        }
    }

    /** Подключиться к сервису. Вызывается из Activity. */
    private var connection: ListenableFuture<MediaController>? = null
    private val prefsMutex = Mutex()
    private var prefsLoaded = false

    suspend fun loadPrefs(ctx: Context) = prefsMutex.withLock {
        if (prefsLoaded) return@withLock
        favs.clear()
        favs.addAll(Prefs.favs(ctx))
        quality.value = Prefs.quality(ctx)?.let { runCatching { Quality.valueOf(it) }.getOrNull() }
            ?: Quality.ECO
        if (current.value == null) current.value = Stations.find(Prefs.lastStation(ctx))
        prefsLoaded = true
    }

    fun connect(ctx: Context, onState: () -> Unit = {}) {
        if (controller != null || connection != null) return
        val token = SessionToken(ctx, ComponentName(ctx, RadioService::class.java))
        val future = MediaController.Builder(ctx.applicationContext, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(disconnected: MediaController) {
                    if (controller === disconnected) {
                        controller = null
                        connected.value = false
                        playing.value = false
                        buffering.value = false
                        nowPlaying.value = null
                        error.value = "Плеер отключён. Откройте приложение заново"
                    }
                }
            }).buildAsync()
        connection = future
        future.addListener({
            if (connection !== future) return@addListener
            runCatching {
                val c = future.get()
                connection = null
                controller = c
                connected.value = true
                c.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        playing.value = isPlaying
                    }
                    override fun onPlaybackStateChanged(state: Int) {
                        buffering.value = state == Player.STATE_BUFFERING
                        if (state == Player.STATE_READY) error.value = null
                        readBitrate(c)
                    }

                    override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                        readBitrate(c)
                    }
                    override fun onPlayerError(err: androidx.media3.common.PlaybackException) {
                        error.value = "Нет связи с потоком"
                        buffering.value = false
                    }
                    override fun onMediaItemTransition(item: MediaItem?, reason: Int) {
                        Stations.find(item?.mediaId)?.let { current.value = it }
                    }
                })
                // восстановить последнюю станцию в плеер, но не включать звук
                if (c.mediaItemCount == 0) {
                    Stations.find(current.value?.id)?.let { st ->
                        c.setMediaItem(st.toMediaItem(streamUrl(st)))
                        c.playWhenReady = false
                    }
                }
                current.value = Stations.find(c.currentMediaItem?.mediaId) ?: current.value
                playing.value = c.isPlaying
                buffering.value = c.playbackState == Player.STATE_BUFFERING
                readBitrate(c)
                onState()
            }.onFailure {
                connection = null
                connected.value = false
                error.value = "Не удалось подключиться к плееру"
            }
        }, MoreExecutors.directExecutor())
    }

    /** Фактический битрейт играющего потока — по данным декодера, а не по нашим записям. */
    private fun readBitrate(p: Player) {
        runCatching {
            var br = 0
            val groups = p.currentTracks.groups
            for (i in 0 until groups.size) {
                val g = groups.get(i)
                if (g.length > 0 && br == 0) br = g.getTrackFormat(0).bitrate
            }
            actualKbps.value = if (br > 0) br / 1000 else 0
        }
    }

    fun release() {
        val pending = connection
        connection = null
        pending?.let { MediaController.releaseFuture(it) }
        controller?.release()
        controller = null
        connected.value = false
    }

    /** URL потока под выбранное качество. Оригинал, если для станции нет подходящего варианта. */
    fun streamUrl(station: Station, q: Quality = quality.value): String =
        EcoStreams.forStation(station.id, q) ?: station.url

    /** Есть ли у станции альтернативный поток под это качество. */
    fun hasAlt(station: Station, q: Quality = quality.value): Boolean =
        EcoStreams.forStation(station.id, q) != null

    /** Какие режимы вообще доступны для этой станции (Эконом / Баланс). */
    fun availableModes(station: Station): List<Quality> =
        Quality.entries.filter { it == Quality.HIGH || EcoStreams.forStation(station.id, it) != null }

    fun play(station: Station) {
        val c = controller ?: return
        nowPlaying.value = null
        error.value = null
        current.value = station
        val u = streamUrl(station)
        android.util.Log.i("RadioAZ", "PLAY ${station.id} q=${quality.value} url=$u")
        c.stop()
        c.setMediaItem(station.toMediaItem(u))
        c.prepare()
        c.playWhenReady = true
        recent.remove(station.id)
        recent.add(0, station.id)
        while (recent.size > 6) recent.removeAt(recent.size - 1)
        appContext?.let { ctx -> scope.launch { savePrefs { Prefs.saveLast(ctx, station.id) } } }
    }

    fun toggle() {
        val c = controller ?: return
        if (c.playWhenReady) {
            c.pause()
            return
        }
        // плеер мог остаться пустым (после перезапуска приложения) — грузим выбранную станцию
        if (c.mediaItemCount == 0) {
            current.value?.let { play(it) } ?: Stations.all.firstOrNull()?.let { play(it) }
            return
        }
        if (c.playbackState == Player.STATE_IDLE) c.prepare()
        c.play()
    }

    fun stop() {
        nowPlaying.value = null
        controller?.playWhenReady = false
        controller?.stop()
        playing.value = false
    }

    private fun playlist(): List<Station> {
        val c = current.value
        return when (c?.group) {
            Station.Group.AZ -> Stations.all.filter { it.group == Station.Group.AZ }
            Station.Group.RU -> Stations.all.filter { it.group == Station.Group.RU }
            else -> Stations.all
        }
    }

    fun next() {
        val l = playlist()
        if (l.isEmpty()) return
        val i = l.indexOfFirst { it.id == current.value?.id }
        play(l[if (i < 0) 0 else (i + 1) % l.size])
    }

    fun prev() {
        val l = playlist()
        if (l.isEmpty()) return
        val i = l.indexOfFirst { it.id == current.value?.id }
        play(l[if (i < 0) 0 else (i - 1 + l.size) % l.size])
    }

    /** Сменить качество. Если станция играет — перезапускаем на новом потоке с той же позиции эфира. */
    fun setQuality(q: Quality) {
        if (quality.value == q) return
        val st = current.value
        val oldUrl = st?.let { streamUrl(it) }
        quality.value = q
        appContext?.let { ctx -> scope.launch { savePrefs { Prefs.saveQuality(ctx, q.name) } } }
        if (st == null || oldUrl == streamUrl(st, q)) return
        val c = controller ?: return
        val resume = c.playWhenReady
        nowPlaying.value = null
        c.stop()
        c.setMediaItem(st.toMediaItem(streamUrl(st, q)))
        actualKbps.value = 0
        if (resume) c.prepare()
        c.playWhenReady = resume
    }

    private suspend fun savePrefs(save: suspend () -> Unit) {
        try {
            save()
        } catch (e: IOException) {
            android.util.Log.w("RadioAZ", "Preferences could not be saved", e)
        }
    }

    fun toggleFav(id: String) {
        if (favs.contains(id)) favs.remove(id) else favs.add(id)
        val snapshot = favs.toSet()
        appContext?.let { ctx -> scope.launch { savePrefs { Prefs.saveFavs(ctx, snapshot) } } }
    }
}
