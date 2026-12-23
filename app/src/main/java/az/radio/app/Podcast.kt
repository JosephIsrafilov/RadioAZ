package az.radio.app

import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.Reader
import java.io.StringReader
import java.util.concurrent.TimeUnit

enum class PodcastLevel(val code: String, val label: String, val hint: String) {
    A1("A1", "A1 · Начальный", "Очень простой и медленный"),
    A2("A2", "A2 · Базовый", "Простая речь, короткие выпуски"),
    B1("B1", "B1 · Средний", "Короткие выпуски, чёткая дикция"),
    B2("B2", "B2 · Выше среднего", "Финансы, новости и медицина"),
    C1("C1", "C1 · Профи", "Клиническая неврология и наука")
}

enum class PodcastTopic(val label: String) {
    MEDICINE("Медицина и неврология"),
    FINANCE("Финансы"),
    NEWS("Новости"),
    GENERAL("Разговорный")
}

data class PodcastShow(
    val id: String,
    val title: String,
    val subtitle: String,
    val feedUrl: String,
    val level: PodcastLevel,
    val topic: PodcastTopic,
    val accentHex: Long,
)

data class PodcastEpisode(
    val id: String,
    val showId: String,
    val showTitle: String,
    val title: String,
    val audioUrl: String,
    val pubDate: String,
    val durationLabel: String,
    val sizeLabel: String = "",
    val level: PodcastLevel,
    val topic: PodcastTopic,
) {
    val mediaId: String get() = "$PODCAST_MEDIA_PREFIX$id"

    fun toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setUri(audioUrl)
            .setMediaId(mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist("$showTitle · ${level.code}")
                    .setAlbumTitle(showTitle)
                    .build()
            )
            .build()

    companion object {
        const val PODCAST_MEDIA_PREFIX = "pod:"
    }
}

object PodcastCatalog {
    val all: List<PodcastShow> = listOf(
        // ================= A1 — НАЧАЛЬНЫЙ =================
        PodcastShow(
            id = "bbc_easy",
            title = "BBC Learning Easy English",
            subtitle = "5 мин · самый простой английский от BBC",
            feedUrl = "https://podcasts.files.bbci.co.uk/p0hsrwv5.rss",
            level = PodcastLevel.A1,
            topic = PodcastTopic.GENERAL,
            accentHex = 0xFF34D399
        ),
        PodcastShow(
            id = "bbc_tews",
            title = "BBC The English We Speak",
            subtitle = "2–3 мин · повседневные фразы и диалоги",
            feedUrl = "https://podcasts.files.bbci.co.uk/p02pc9zn.rss",
            level = PodcastLevel.A1,
            topic = PodcastTopic.GENERAL,
            accentHex = 0xFF34D399
        ),

        // ================= A2 — БАЗОВЫЙ =================
        PodcastShow(
            id = "bbc_6min",
            title = "BBC 6 Minute English",
            subtitle = "6 мин · понятные темы, наука, здоровье и слова",
            feedUrl = "https://podcasts.files.bbci.co.uk/p02pc9tn.rss",
            level = PodcastLevel.A2,
            topic = PodcastTopic.GENERAL,
            accentHex = 0xFF2DD4BF
        ),
        PodcastShow(
            id = "neurology_minute_a2",
            title = "Neurology Minute (AAN)",
            subtitle = "4 мин/день · краткие сводки по неврологии (удобно на 0.85x)",
            feedUrl = "https://neurologyminute.libsyn.com/rss",
            level = PodcastLevel.A2,
            topic = PodcastTopic.MEDICINE,
            accentHex = 0xFF2DD4BF
        ),

        // ================= B1 — СРЕДНИЙ =================
        PodcastShow(
            id = "npr_indicator",
            title = "The Indicator (Planet Money)",
            subtitle = "9 мин · экономика и финансы простым языком",
            feedUrl = "https://feeds.npr.org/510325/podcast.xml",
            level = PodcastLevel.B1,
            topic = PodcastTopic.FINANCE,
            accentHex = 0xFF22D3EE
        ),
        PodcastShow(
            id = "npr_up_first",
            title = "NPR Up First",
            subtitle = "10 мин · главные новости дня",
            feedUrl = "https://feeds.npr.org/510318/podcast.xml",
            level = PodcastLevel.B1,
            topic = PodcastTopic.NEWS,
            accentHex = 0xFF22D3EE
        ),
        PodcastShow(
            id = "bbc_world_biz",
            title = "BBC World Business Report",
            subtitle = "18 мин · мировые финансы и рынки",
            feedUrl = "https://podcasts.files.bbci.co.uk/p00fvhj7.rss",
            level = PodcastLevel.B1,
            topic = PodcastTopic.FINANCE,
            accentHex = 0xFF22D3EE
        ),

        // ================= B2 — ВЫШЕ СРЕДНЕГО =================
        PodcastShow(
            id = "financial_audit",
            title = "Financial Audit (Caleb Hammer)",
            subtitle = "Жёсткие и живые разборы личных финансов и долгов",
            feedUrl = "https://feeds.megaphone.fm/ROOSTER4571910246",
            level = PodcastLevel.B2,
            topic = PodcastTopic.FINANCE,
            accentHex = 0xFF4C8DFF
        ),
        PodcastShow(
            id = "ramsey_show",
            title = "The Ramsey Show",
            subtitle = "Звонки слушателей о деньгах, долгах и инвестициях",
            feedUrl = "https://feeds.megaphone.fm/RM4031649020",
            level = PodcastLevel.B2,
            topic = PodcastTopic.FINANCE,
            accentHex = 0xFF4C8DFF
        ),
        PodcastShow(
            id = "personal_finance_pod",
            title = "The Personal Finance Podcast",
            subtitle = "Практичные стратегии накопления и инвестиций",
            feedUrl = "https://feeds.megaphone.fm/www.thepersonalfinancepodcast.com",
            level = PodcastLevel.B2,
            topic = PodcastTopic.FINANCE,
            accentHex = 0xFF4C8DFF
        ),
        PodcastShow(
            id = "freakonomics",
            title = "Freakonomics Radio",
            subtitle = "Скрытая экономика повседневной жизни",
            feedUrl = "https://feeds.simplecast.com/Y8lFbOT4",
            level = PodcastLevel.B2,
            topic = PodcastTopic.FINANCE,
            accentHex = 0xFF4C8DFF
        ),
        PodcastShow(
            id = "bbc_business_daily",
            title = "BBC Business Daily",
            subtitle = "22 мин · бизнес, рынки и мировая экономика",
            feedUrl = "https://podcasts.files.bbci.co.uk/p002vsxs.rss",
            level = PodcastLevel.B2,
            topic = PodcastTopic.FINANCE,
            accentHex = 0xFF4C8DFF
        ),
        PodcastShow(
            id = "npr_planet_money",
            title = "NPR Planet Money",
            subtitle = "Увлекательные истории о деньгах и экономике",
            feedUrl = "https://feeds.npr.org/510289/podcast.xml",
            level = PodcastLevel.B2,
            topic = PodcastTopic.FINANCE,
            accentHex = 0xFF4C8DFF
        ),
        PodcastShow(
            id = "bbc_global_news",
            title = "BBC Global News Podcast",
            subtitle = "Главные международные новости дважды в день",
            feedUrl = "https://podcasts.files.bbci.co.uk/p02nq0gn.rss",
            level = PodcastLevel.B2,
            topic = PodcastTopic.NEWS,
            accentHex = 0xFF4C8DFF
        ),
        PodcastShow(
            id = "huberman_lab",
            title = "Huberman Lab",
            subtitle = "Нейробиология, мозг, сон и здоровье (Stanford)",
            feedUrl = "https://feeds.megaphone.fm/hubermanlab",
            level = PodcastLevel.B2,
            topic = PodcastTopic.MEDICINE,
            accentHex = 0xFF4C8DFF
        ),
        PodcastShow(
            id = "bmj_talk",
            title = "BMJ Talk Medicine",
            subtitle = "Клиническая медицина от British Medical Journal",
            feedUrl = "http://feeds.bmj.com/bmjj/podcasts",
            level = PodcastLevel.B2,
            topic = PodcastTopic.MEDICINE,
            accentHex = 0xFF4C8DFF
        ),

        // ================= C1 — ПРОФИ =================
        PodcastShow(
            id = "aan_neurology",
            title = "Neurology® Podcast (AAN)",
            subtitle = "Официальный подкаст журнала Neurology для врачей",
            feedUrl = "https://neurology.libsyn.com/rss",
            level = PodcastLevel.C1,
            topic = PodcastTopic.MEDICINE,
            accentHex = 0xFF8B5CF6
        ),
        PodcastShow(
            id = "curbsiders",
            title = "The Curbsiders Internal Medicine",
            subtitle = "Клинические разборы и интервью с врачами",
            feedUrl = "https://audioboom.com/channels/5034728.rss",
            level = PodcastLevel.C1,
            topic = PodcastTopic.MEDICINE,
            accentHex = 0xFF8B5CF6
        ),
        PodcastShow(
            id = "brain_inspired",
            title = "Brain Inspired",
            subtitle = "Нейронаука, работа мозга и ИИ",
            feedUrl = "https://braininspired.co/feed/podcast/brain-inspired/",
            level = PodcastLevel.C1,
            topic = PodcastTopic.MEDICINE,
            accentHex = 0xFF8B5CF6
        ),
    )

    fun filter(
        level: PodcastLevel?,
        topic: PodcastTopic?,
        query: String,
    ): List<PodcastShow> {
        val q = query.trim()
        return all.filter { show ->
            (level == null || show.level == level) &&
                (topic == null || show.topic == topic) &&
                (q.isEmpty() ||
                    show.title.contains(q, ignoreCase = true) ||
                    show.subtitle.contains(q, ignoreCase = true) ||
                    show.level.code.equals(q, ignoreCase = true) ||
                    show.topic.label.contains(q, ignoreCase = true))
        }
    }

    fun find(id: String?): PodcastShow? = all.find { it.id == id }
}

/**
 * Экономная загрузка RSS:
 * - потоковый разбор (останавливает чтение сразу после 15 свежих выпусков, не качая весь многомегабайтный архив XML);
 * - кэш в памяти на 60 минут;
 * - без загрузки тяжёлых обложек из сети;
 * - показывает размер выпуска в МБ из enclosure@length до запуска.
 */
object PodcastFeedRepository {
    private const val CACHE_TTL_MS = 60 * 60_000L
    private const val MAX_EPISODES = 15

    private data class CacheEntry(val fetchedAt: Long, val episodes: List<PodcastEpisode>)

    private val cache = mutableMapOf<String, CacheEntry>()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun loadEpisodes(show: PodcastShow, forceRefresh: Boolean = false): Result<List<PodcastEpisode>> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            if (!forceRefresh) {
                synchronized(cache) {
                    cache[show.id]?.takeIf { now - it.fetchedAt < CACHE_TTL_MS }?.let {
                        return@withContext Result.success(it.episodes)
                    }
                }
            }
            runCatching {
                val request = Request.Builder()
                    .url(show.feedUrl)
                    .header("User-Agent", "RadioAZ/2.9")
                    .header("Accept", "application/rss+xml, application/xml, text/xml, */*")
                    .build()
                val call = client.newCall(request)
                val parsed = call.execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val body = resp.body ?: error("Пустой ответ RSS")
                    body.charStream().use { reader ->
                        val items = parseRss(reader, show)
                        call.cancel()
                        items
                    }
                }
                synchronized(cache) {
                    cache[show.id] = CacheEntry(now, parsed)
                }
                parsed
            }
        }

    fun parseRss(xml: String, show: PodcastShow): List<PodcastEpisode> =
        parseRss(StringReader(xml), show)

    fun parseRss(reader: Reader, show: PodcastShow): List<PodcastEpisode> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(reader)

        val episodes = mutableListOf<PodcastEpisode>()
        var inItem = false
        var title = ""
        var audioUrl = ""
        var pubDate = ""
        var duration = ""
        var lengthBytes = 0L
        var guid = ""
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && episodes.size < MAX_EPISODES) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.orEmpty().lowercase()
                    currentTag = tag
                    if (tag == "item") {
                        inItem = true
                        title = ""
                        audioUrl = ""
                        pubDate = ""
                        duration = ""
                        lengthBytes = 0L
                        guid = ""
                    } else if (inItem && tag == "enclosure") {
                        val url = parser.getAttributeValue(null, "url").orEmpty().trim()
                        val type = parser.getAttributeValue(null, "type").orEmpty().lowercase()
                        val len = parser.getAttributeValue(null, "length")?.trim()?.toLongOrNull() ?: 0L
                        if (url.isNotEmpty() && (type.isEmpty() || type.startsWith("audio") || url.contains(".mp3", true) || url.contains(".m4a", true))) {
                            audioUrl = url
                            if (len > 0L) lengthBytes = len
                        }
                    } else if (inItem && tag == "media:content" && audioUrl.isEmpty()) {
                        val url = parser.getAttributeValue(null, "url").orEmpty().trim()
                        val type = parser.getAttributeValue(null, "type").orEmpty().lowercase()
                        val len = parser.getAttributeValue(null, "fileSize")?.trim()?.toLongOrNull() ?: 0L
                        if (url.isNotEmpty() && (type.startsWith("audio") || url.contains(".mp3", true))) {
                            audioUrl = url
                            if (len > 0L) lengthBytes = len
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inItem) {
                        val text = parser.text.orEmpty()
                        when (currentTag) {
                            "title" -> title += text
                            "pubdate" -> pubDate += text
                            "itunes:duration", "duration" -> duration += text
                            "guid" -> guid += text
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.orEmpty().lowercase()
                    if (tag == "item" && inItem) {
                        val cleanUrl = audioUrl.trim()
                        val cleanTitle = title.trim().replace(Regex("\\s+"), " ")
                        if (cleanUrl.isNotEmpty() && cleanTitle.isNotEmpty()) {
                            val rawKey = guid.trim().ifEmpty { cleanUrl }
                            val epId = "${show.id}_${rawKey.hashCode().toUInt().toString(16)}"
                            episodes.add(
                                PodcastEpisode(
                                    id = epId,
                                    showId = show.id,
                                    showTitle = show.title,
                                    title = cleanTitle,
                                    audioUrl = cleanUrl,
                                    pubDate = formatPubDate(pubDate.trim()),
                                    durationLabel = formatDurationTag(duration.trim()),
                                    sizeLabel = formatSizeMb(lengthBytes),
                                    level = show.level,
                                    topic = show.topic,
                                )
                            )
                        }
                        inItem = false
                    }
                    currentTag = ""
                }
            }
            if (episodes.size >= MAX_EPISODES) break
            event = parser.next()
        }
        return episodes
    }

    internal fun formatSizeMb(bytes: Long): String {
        if (bytes < 100_000L) return ""
        val mb = bytes / 1_048_576.0
        return if (mb >= 10.0) "~%.0f МБ".format(mb) else "~%.1f МБ".format(mb)
    }

    internal fun formatPubDate(raw: String): String {
        if (raw.isBlank()) return ""
        val afterComma = raw.substringAfter(",", raw).trim()
        val parts = afterComma.split(Regex("\\s+"))
        return if (parts.size >= 3) "${parts[0]} ${parts[1]} ${parts[2]}" else raw.take(16)
    }

    internal fun formatDurationTag(raw: String): String {
        if (raw.isBlank()) return ""
        if (raw.contains(":")) {
            val parts = raw.split(":").mapNotNull { it.trim().toIntOrNull() }
            return when (parts.size) {
                3 -> {
                    val totalMin = parts[0] * 60 + parts[1]
                    if (totalMin > 0) "$totalMin мин" else "${parts[2]} сек"
                }
                2 -> if (parts[0] > 0) "${parts[0]} мин" else "${parts[1]} сек"
                else -> raw
            }
        }
        val seconds = raw.toIntOrNull() ?: return raw
        val mins = seconds / 60
        return if (mins > 0) "$mins мин" else "$seconds сек"
    }
}

fun formatMillis(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
