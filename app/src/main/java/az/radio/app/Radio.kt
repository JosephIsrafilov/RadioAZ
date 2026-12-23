@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package az.radio.app

import android.content.ComponentName
import android.content.Context
import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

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
    val currentEpisode = mutableStateOf<PodcastEpisode?>(null)
    val isPodcastMode: Boolean get() = currentEpisode.value != null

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

    /** Состояние подкаст-плеера. */
    val podcastSpeed = mutableStateOf(1.0f)
    val podcastPositionMs = mutableStateOf(0L)
    val podcastDurationMs = mutableStateOf(0L)
    val podcastPositions = mutableStateMapOf<String, Long>()
    private var podcastQueue: List<PodcastEpisode> = emptyList()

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
        mainScope.launch {
            var ticks = 0
            while (true) {
                delay(1_000)
                val c = controller
                val ep = currentEpisode.value
                if (c != null && ep != null) {
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val dur = c.duration.coerceAtLeast(0L)
                    podcastPositionMs.value = pos
                    if (dur > 0L) podcastDurationMs.value = dur
                    if (c.isPlaying) {
                        ticks++
                        if (ticks >= 10) {
                            ticks = 0
                            saveCurrentPodcastPosition(pos)
                        }
                    }
                }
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

    /** Таймер принадлежит процессу воспроизведения и обновляет оставшиеся минуты. */
    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        sleepMinutes.value = minutes
        if (minutes <= 0) return
        sleepJob = mainScope.launch {
            var remaining = minutes
            while (remaining > 0) {
                delay(60_000L)
                remaining--
                sleepMinutes.value = remaining
            }
            if (isPodcastMode) {
                saveCurrentPodcastPosition(controller?.currentPosition ?: podcastPositionMs.value)
                servicePlayer?.playWhenReady = false
            } else {
                servicePlayer?.let { it.playWhenReady = false; it.stop() }
            }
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
        recent.clear()
        recent.addAll(Prefs.recent(ctx).filter { Stations.find(it) != null })
        quality.value = Prefs.quality(ctx)?.let { runCatching { Quality.valueOf(it) }.getOrNull() }
            ?: Quality.ECO
        podcastSpeed.value = Prefs.podcastSpeed(ctx).coerceIn(0.75f, 1.5f)
        podcastPositions.clear()
        podcastPositions.putAll(Prefs.podcastPositions(ctx))
        if (current.value == null && currentEpisode.value == null) {
            current.value = Stations.find(Prefs.lastStation(ctx))
        }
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
                        if (state == Player.STATE_READY) {
                            error.value = null
                            if (isPodcastMode && c.duration > 0L) {
                                podcastDurationMs.value = c.duration
                            }
                        }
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
                        val id = item?.mediaId
                        if (id != null && !id.startsWith(PodcastEpisode.PODCAST_MEDIA_PREFIX)) {
                            Stations.find(id)?.let {
                                currentEpisode.value = null
                                current.value = it
                            }
                        }
                    }
                })
                // восстановить последнюю станцию в плеер, но не включать звук
                if (c.mediaItemCount == 0 && currentEpisode.value == null) {
                    Stations.find(current.value?.id)?.let { st ->
                        c.setMediaItem(st.toMediaItem(streamUrl(st)))
                        c.playWhenReady = false
                    }
                }
                val activeId = c.currentMediaItem?.mediaId
                if (activeId == null || !activeId.startsWith(PodcastEpisode.PODCAST_MEDIA_PREFIX)) {
                    current.value = Stations.find(activeId) ?: current.value
                }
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
        if (isPodcastMode) {
            saveCurrentPodcastPosition(c.currentPosition)
        }
        currentEpisode.value = null
        podcastPositionMs.value = 0L
        podcastDurationMs.value = 0L
        nowPlaying.value = null
        error.value = null
        current.value = station
        val u = streamUrl(station)
        android.util.Log.i("RadioAZ", "PLAY ${station.id} q=${quality.value} url=$u")
        c.stop()
        c.setPlaybackSpeed(1.0f)
        c.setMediaItem(station.toMediaItem(u))
        c.prepare()
        c.playWhenReady = true
        recent.remove(station.id)
        recent.add(0, station.id)
        while (recent.size > 6) recent.removeAt(recent.size - 1)
        val recentSnapshot = recent.toList()
        appContext?.let { ctx ->
            scope.launch {
                savePrefs {
                    Prefs.saveLast(ctx, station.id)
                    Prefs.saveRecent(ctx, recentSnapshot)
                }
            }
        }
    }

    fun playEpisode(episode: PodcastEpisode, queue: List<PodcastEpisode> = emptyList()) {
        val c = controller ?: return
        if (currentEpisode.value != null && currentEpisode.value?.id != episode.id) {
            saveCurrentPodcastPosition(c.currentPosition)
        }
        if (queue.isNotEmpty()) podcastQueue = queue
        current.value = null
        currentEpisode.value = episode
        nowPlaying.value = null
        error.value = null
        val savedPos = podcastPositions[episode.id] ?: 0L
        podcastPositionMs.value = savedPos
        podcastDurationMs.value = 0L
        android.util.Log.i("RadioAZ", "PLAY_PODCAST ${episode.id} speed=${podcastSpeed.value} resumeMs=$savedPos")
        c.stop()
        c.setMediaItem(episode.toMediaItem())
        c.setPlaybackSpeed(podcastSpeed.value)
        c.prepare()
        if (savedPos > 3_000L) c.seekTo(savedPos)
        c.playWhenReady = true
    }

    fun seekRelative(deltaMs: Long) {
        val c = controller ?: return
        if (!isPodcastMode) return
        val dur = c.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        val target = (c.currentPosition + deltaMs).coerceIn(0L, dur)
        c.seekTo(target)
        podcastPositionMs.value = target
        saveCurrentPodcastPosition(target)
    }

    fun seekTo(posMs: Long) {
        val c = controller ?: return
        if (!isPodcastMode) return
        val target = posMs.coerceAtLeast(0L)
        c.seekTo(target)
        podcastPositionMs.value = target
        saveCurrentPodcastPosition(target)
    }

    fun setPodcastSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.75f, 1.5f)
        podcastSpeed.value = clamped
        if (isPodcastMode) {
            controller?.setPlaybackSpeed(clamped)
        }
        appContext?.let { ctx -> scope.launch { savePrefs { Prefs.savePodcastSpeed(ctx, clamped) } } }
    }

    fun saveCurrentPodcastPosition(posMs: Long) {
        val ep = currentEpisode.value ?: return
        if (posMs < 3_000L) return
        podcastPositions[ep.id] = posMs
        val snapshot = podcastPositions.toMap()
        appContext?.let { ctx -> scope.launch { savePrefs { Prefs.savePodcastPositions(ctx, snapshot) } } }
    }

    fun clearCurrentPodcastPosition() {
        val ep = currentEpisode.value ?: return
        podcastPositions.remove(ep.id)
        val snapshot = podcastPositions.toMap()
        appContext?.let { ctx -> scope.launch { savePrefs { Prefs.savePodcastPositions(ctx, snapshot) } } }
    }

    fun toggle() {
        val c = controller ?: return
        if (c.playWhenReady) {
            if (isPodcastMode) saveCurrentPodcastPosition(c.currentPosition)
            c.pause()
            return
        }
        // плеер мог остаться пустым (после перезапуска приложения) — грузим выбранную станцию
        if (c.mediaItemCount == 0) {
            currentEpisode.value?.let { playEpisode(it, podcastQueue) }
                ?: current.value?.let { play(it) }
                ?: Stations.all.firstOrNull()?.let { play(it) }
            return
        }
        if (c.playbackState == Player.STATE_IDLE) {
            if (isPodcastMode) {
                val saved = currentEpisode.value?.let { podcastPositions[it.id] } ?: 0L
                c.setPlaybackSpeed(podcastSpeed.value)
                c.prepare()
                if (saved > 3_000L) c.seekTo(saved)
            } else {
                c.prepare()
            }
        }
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
        val ep = currentEpisode.value
        if (ep != null) {
            val idx = podcastQueue.indexOfFirst { it.id == ep.id }
            if (idx >= 0 && idx + 1 < podcastQueue.size) {
                playEpisode(podcastQueue[idx + 1], podcastQueue)
            } else {
                seekRelative(15_000L)
            }
            return
        }
        val l = playlist()
        if (l.isEmpty()) return
        val i = l.indexOfFirst { it.id == current.value?.id }
        play(l[if (i < 0) 0 else (i + 1) % l.size])
    }

    fun prev() {
        val ep = currentEpisode.value
        if (ep != null) {
            val idx = podcastQueue.indexOfFirst { it.id == ep.id }
            if (idx > 0) {
                playEpisode(podcastQueue[idx - 1], podcastQueue)
            } else {
                seekRelative(-15_000L)
            }
            return
        }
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
