package az.radio.app

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import android.net.Uri

/** Качество выбирает URL, а не перекодирует уже скачанный звук. Дефолт — ECO. */
enum class Quality(val label: String, val hint: String) {
    ECO("Эконом", "32k · ~14–16 МБ/час"),
    BALANCED("Баланс", "48–64k · ~22–30 МБ/час"),
    HIGH("Обычное", "оригинал · 60–160 МБ/час")
}

enum class Genre(val label: String) {
    POP("Поп и хиты"), CHANSON("Шансон"), RETRO("Ретро и 90-е"), ROCK("Рок"),
    DANCE("Танцевальное"), HIPHOP("Рэп и хип-хоп"), JAZZ("Джаз и фанк"),
    RELAX("Релакс"), CLASSICAL("Классика"), TALK("Новости и разговоры"),
    KIDS("Детям"), BOOKS("Аудиокниги")
}

data class Station(
    val id: String,
    val name: String,
    val sub: String,
    val url: String,
    val group: Group,
    val bitrate: Int,
    val codec: String = "MP3",
    val logo: String? = null,
    val genre: Genre = Genre.POP,
) {
    enum class Group(val label: String) { POP("Популярные"), AZ("Azərbaycan"), RU("Русские"), FAV("Избранное") }

    /** Все обложки локальные: никакого мобильного трафика. */
    val artwork: String get() = "file:///android_asset/stations/$id.webp"

    fun toMediaItem(streamUrl: String = url): MediaItem {
        val b = MediaItem.Builder()
            .setUri(streamUrl)
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(name)
                    .setArtist(sub)
                    .setAlbumTitle(sub)
                    .setArtworkUri(Uri.parse(artwork))
                    .build()
            )
        return b.build()
    }
}

/** Все потоки проверены ffprobe 29.10.2026 — отдают звук. */

/**
 * Низкобитрейтные потоки тех же станций: 31–34 kbps AAC+ вместо 128–320 kbps MP3.
 * Все проверены ffprobe 29.10.2026; реальный расход измерен curl — 17–29 МБ/час
 * против 58–86 МБ/час у основных потоков.
 */
object EcoStreams {
    /** 32 kbps AAC+ — для слабого интернета. Проверено ffprobe 29.10.2026. */
    private val eco = mapOf(
        "radio7"     to "http://radio7.hostingradio.ru:8040/radio732.aacp",
        "europa"     to "http://ep256.hostingradio.ru/europaplus32.aacp",
        "rusradio"   to "https://rusradio.hostingradio.ru/rusradio32.aacp",
        "hitfm"      to "https://hitfm.hostingradio.ru/hitfm32.aacp",
        "maximum"    to "https://maximum.hostingradio.ru/maximum32.aacp",
        "montecarlo" to "https://montecarlo.hostingradio.ru/montecarlo32.aacp",
        "nashe"      to "https://nashe1.hostingradio.ru/nashe32.aacp",
        "dorozhnoe"  to "http://dorognoe.hostingradio.ru:8000/dorognoe32.aacp",
        "retro"      to "http://retroserver.streamr.ru:8043/retro32.aacp",
        "shanson"    to "http://chanson.hostingradio.ru:8041/chanson32.aacp",
        "dfm"        to "https://dfm.hostingradio.ru/dfm32.aacp",
        "record"     to "https://radiorecord.hostingradio.ru/rr_main32.aacp",
        "mayak"      to "https://icecast-vgtrk.cdnvideo.ru/mayakfm_aac_32kbps",
        "rossii"     to "https://icecast-vgtrk.cdnvideo.ru/rrzonam_aac_32kbps",
        "vesti"      to "https://icecast-vgtrk.cdnvideo.ru/vestifm_aac_32kbps",
        "business"   to "https://bfm.hostingradio.ru:9075/bfm32.aacp",
    )

    /** 48–71 kbps — золотая середина: звук чистый, трафик ~31 МБ/час. */
    private val balanced = mapOf(
        "radio7"     to "http://radio7.hostingradio.ru:8040/radio764.aacp",
        // где 64k нет — берём 32k, это всё равно вдвое легче оригинала
        "europa"     to "http://ep256.hostingradio.ru/europaplus32.aacp",
        "rusradio"   to "https://rusradio.hostingradio.ru/rusradio32.aacp",
        "hitfm"      to "https://hitfm.hostingradio.ru/hitfm32.aacp",
        "maximum"    to "https://maximum.hostingradio.ru/maximum32.aacp",
        "montecarlo" to "https://montecarlo.hostingradio.ru/montecarlo32.aacp",
        "nashe"      to "https://nashe1.hostingradio.ru/nashe32.aacp",
        "dorozhnoe"  to "http://dorognoe.hostingradio.ru:8000/dorognoe32.aacp",
        "dfm"        to "https://dfm.hostingradio.ru/dfm32.aacp",
        "retro"      to "http://retroserver.streamr.ru:8043/retro64.aacp",
        "record"     to "http://radiorecord.hostingradio.ru/rr_main64.aacp",
        "rusmix"     to "http://radiorecord.hostingradio.ru/rus64.aacp",
        "shanson"    to "http://chanson.hostingradio.ru:8041/chanson48.aacp",
        "mayak"      to "https://icecast-vgtrk.cdnvideo.ru/mayakfm_aac_64kbps",
        "rossii"     to "https://icecast-vgtrk.cdnvideo.ru/rrzonam_aac_64kbps",
        "vesti"      to "https://icecast-vgtrk.cdnvideo.ru/vestifm_aac_64kbps",
        "business"   to "https://bfm.hostingradio.ru:9075/fm64",
        "kp"         to "http://kpradio.hostingradio.ru:8000/russia.radiokp64.mp3",
    )

    /** Поток под выбранное качество. null = играть оригинал станции. */
    fun forStation(id: String, q: Quality): String? = when (q) {
        Quality.ECO -> eco[id]
        Quality.BALANCED -> balanced[id]
        Quality.HIGH -> null
    }

    fun ecoCount(): Int = eco.size
    fun balancedCount(): Int = balanced.size
}

object Stations {
    val all: List<Station> = listOf(
        // ================= AZƏRBAYCAN (26) =================
        Station("araz", "Araz FM", "103.3 · Bakı", "http://s39.myradiostream.com/5458/listen.mp3", Station.Group.AZ, 128),
        Station("yurd", "Yurd FM", "Bakı", "https://icecast.livetv.az/yurdfm", Station.Group.AZ, 192),
        Station("media", "Media FM", "105.5 · Bakı", "https://icecast.livetv.az/mediafm", Station.Group.AZ, 192, logo = "https://mediafm.az/wp-content/uploads/2026/03/Media_Classic_309x309.png"),
        Station("xezer", "Xəzər FM", "Bakı", "https://s40.myradiostream.com/:22546/listen.mp3", Station.Group.AZ, 192),
        Station("asan", "ASAN Radio", "Bakı", "http://94.20.74.206:4448/stream1", Station.Group.AZ, 112, genre = Genre.TALK),
        Station("avto", "AVTO FM", "Bakı", "http://5.191.241.101:8000/avtofm", Station.Group.AZ, 128),
        Station("dalga", "Dalğa FM", "92.5 · Bakı", "https://live.dinle.az/dalgafm", Station.Group.AZ, 128),
        Station("planet", "Planet FM", "88.7 · Bakı", "https://live.dinle.az/planetfm", Station.Group.AZ, 128),
        Station("naz", "NAZ Radio", "Bakı", "https://s2.myradiostream.com/5286/listen.mp3", Station.Group.AZ, 192),
        Station("realfm", "Real FM", "107 · Bakı", "http://94.20.137.130:8995/realfm", Station.Group.AZ, 256),
        Station("kepez", "Kepez FM", "Gəncə", "http://85.132.78.122:3344/now", Station.Group.AZ, 247, "AAC"),
        Station("enerji", "Radio Enerji", "101.1 · Bakı", "https://icecast.livetv.az/antennfm", Station.Group.AZ, 128),
        Station("ictimai", "İctimai Radio", "90 FM · Bakı", "https://stream.itv.az/rtmp:/radio/playlist.m3u8", Station.Group.AZ, 322, "AAC"),
        Station("fm106", "106.3 FM AZ", "106.3 · Bakı", "https://audiostr.atv.az/106.3fm", Station.Group.AZ, 192),
        Station("antira", "Anti Radio", "Bakı", "https://stream.antiradio.net/radio/8000/mp3", Station.Group.AZ, 128, logo = "https://antiradio.net/favicon.ico"),
        Station("autolife", "AutoLife Radio", "Bakı", "http://radio.autoliferadio.com:8090/radio", Station.Group.AZ, 192),
        Station("vintage", "Vintage Radio AZ", "Retro · Bakı", "https://trucker.autoliferadio.com:1045/stream", Station.Group.AZ, 320, logo = "https://streamurl.link/logos/uFZrTYg4pHL.webp?t=79QtremmSSt_F6a2IqItVA&e=1790024400"),
        Station("saglam", "Sağlam Radio", "Bakı", "https://s24.myradiostream.com/:17446/listen.mp3", Station.Group.AZ, 192),
        Station("boss", "Caspian Business", "BOSS · Bakı", "https://myradio24.org/bosscomaz", Station.Group.AZ, 128, logo = "https://boss.com.az/wp-content/uploads/2018/04/BOSS-MAGAZINE-LOGO.png", genre = Genre.TALK),
        Station("bakujazz", "Baku Jazz", "Bakı", "https://a9.asurahosting.com/listen/bakujazzredio/radio.mp3", Station.Group.AZ, 192, logo = "https://cdn-profiles.tunein.com/s354857/images/logod.jpg?t=639109095420000000", genre = Genre.JAZZ),
        Station("mugam", "Media FM Muğam", "Bakı", "http://icecast.livetv.az/mediamugam", Station.Group.AZ, 128, logo = "https://mediafm.az/wp-content/uploads/2026/02/Media_MugamLogo309x309.png"),
        Station("mediajazz", "Media FM Jazz", "Bakı", "http://icecast.livetv.az/mediajazz", Station.Group.AZ, 128, genre = Genre.JAZZ),
        Station("mediarelax", "Media FM Relax", "Bakı", "http://icecast.livetv.az/mediarelax", Station.Group.AZ, 128, logo = "https://mediafm.az/wp-content/uploads/2026/03/Media_Reax_309x309.png", genre = Genre.RELAX),
        Station("bravo", "Bravo Radio", "Supermarket", "http://5.191.241.101:8000/bravo", Station.Group.AZ, 64),
        Station("arazm", "Araz Market Radio", "Supermarket", "http://5.191.241.101:8000/arazmarket", Station.Group.AZ, 64),
        Station("rahatm", "Rahat Market Radio", "Supermarket", "http://5.191.241.101:8000/rahatmarket", Station.Group.AZ, 64),
        // ================= РУССКИЕ (50) ===================
        Station("radio7", "Радио 7", "Москва", "http://radio7server.streamr.ru:8040/radio7256.mp3", Station.Group.RU, 128),
        Station("europa", "Европа Плюс", "Москва", "http://ep128server.streamr.ru:8030/ep128", Station.Group.RU, 128),
        Station("avtoradio", "Авторадио", "Москва", "https://cast.mediaonline.net.ua/avtoradio", Station.Group.RU, 128),
        Station("dorozhnoe", "Дорожное радио", "Москва", "http://dorognoe.hostingradio.ru:8000/radio", Station.Group.RU, 320, logo = "https://dorognoe.ru/assets/default/i/fav_114x114.png"),
        Station("rusradio", "Русское Радио", "Москва", "https://rusradio.hostingradio.ru/rusradio96.aacp", Station.Group.RU, 101, "AAC+", logo = "https://cdn.onlineradiobox.com/img/l/8/248.v10.png"),
        Station("shanson", "Радио Шансон", "Москва", "http://chanson.hostingradio.ru:8041/chanson128.mp3", Station.Group.RU, 128, genre = Genre.CHANSON),
        Station("hitfm", "Хит FM", "Москва", "https://hitfm.hostingradio.ru/hitfm128.mp3", Station.Group.RU, 128),
        Station("nashe", "Наше Радио", "Москва", "http://nashe.streamr.ru/nashe-128.mp3", Station.Group.RU, 128, logo = "https://upload.wikimedia.org/wikipedia/commons/7/76/%D0%9D%D0%90%D0%A8%D0%95_%D0%A0%D0%90%D0%94%D0%98%D0%9E.jpg", genre = Genre.ROCK),
        Station("maximum", "Радио Maximum", "Москва", "https://maximum.hostingradio.ru/maximum128.mp3", Station.Group.RU, 128, logo = "http://maximum.ru/favicon.ico", genre = Genre.ROCK),
        Station("montecarlo", "Радио Монте-Карло", "Москва", "https://montecarlo.hostingradio.ru/montecarlo128.mp3", Station.Group.RU, 128),
        Station("silver", "Серебряный дождь", "Москва", "http://213.59.4.27:8000/silver128.mp3", Station.Group.RU, 128, logo = "http://www.silver.ru/favicon.ico"),
        Station("kommersant", "Коммерсантъ FM", "93.6 · Москва", "https://kommersant77.hostingradio.ru:8085/kommersant128.mp3", Station.Group.RU, 128, logo = "https://im.kommersant.ru/contentflex/images/favicons2020/apple-touch-icon-120.png", genre = Genre.TALK),
        Station("govmoskva", "Говорит Москва", "Москва", "http://media.govoritmoskva.ru:8880/ru64.mp3", Station.Group.RU, 64, logo = "https://upload.wikimedia.org/wikipedia/ru/thumb/2/26/Govoritmsk_radio.jpeg/200px-Govoritmsk_radio.jpeg", genre = Genre.TALK),
        Station("zvezda", "Радио Звезда", "Москва", "https://icecast-zvezda.mediacdn.ru/radio/zvezda/zvezda_128", Station.Group.RU, 128, genre = Genre.TALK),
        Station("rossii", "Радио России", "Москва", "http://icecast.vgtrk.cdnvideo.ru/rrzonam_mp3_128kbps", Station.Group.RU, 128, genre = Genre.TALK),
        Station("mayak", "Радио Маяк", "Москва", "http://icecast.vgtrk.cdnvideo.ru/mayakfm_mp3_128kbps", Station.Group.RU, 128, genre = Genre.TALK),
        Station("vesti", "Вести FM", "Москва", "https://icecast-vgtrk.cdnvideo.ru/vestifm_mp3_64kbps", Station.Group.RU, 64, logo = "https://cdn-st1.smotrim.ru/smotrimru/i/favicon/apple-touch-icon-120x120.png", genre = Genre.TALK),
        Station("kniga", "Радио Книга", "Москва", "http://bookradio.hostingradio.ru:8069/fm", Station.Group.RU, 128, logo = "https://radiokniga.com/rk.ico", genre = Genre.BOOKS),
        Station("dacha", "Радио Дача", "Москва", "http://listen13.vdfm.ru:8000/dacha", Station.Group.RU, 128),
        Station("pioner", "Пионер FM", "Москва", "https://myradio24.org/pionerfm_256", Station.Group.RU, 256, "AAC", genre = Genre.RETRO),
        Station("taxi", "Такси FM", "Москва", "https://stream2.n340.com/13_taxi_28?type=.aac", Station.Group.RU, 56, "AAC"),
        Station("mir", "Радио Мир", "Москва", "https://icecast-mirtv.cdnvideo.ru/radio_mir_256", Station.Group.RU, 323, "AAC", logo = "https://i.ibb.co/ygdPW3d/image.png"),
        Station("studio21", "Studio 21", "Москва", "http://icecast-studio21.cdnvideo.ru/S21cl_1r", Station.Group.RU, 256, logo = "https://studio21.ru/favicon.png", genre = Genre.HIPHOP),
        Station("ultra", "Радио Ultra", "Москва", "http://nashe1.hostingradio.ru/ultra-192.mp3", Station.Group.RU, 192, logo = "https://radioultra.ru/favicons/apple-touch-icon.png", genre = Genre.ROCK),
        Station("record", "Радио Рекорд", "Санкт-Петербург", "https://radiorecord.hostingradio.ru/rr_main96.aacp", Station.Group.RU, 95, "AAC+", genre = Genre.DANCE),
        Station("dfm", "DFM", "Москва", "https://dfm.hostingradio.ru/dfm96.aacp", Station.Group.RU, 101, "AAC+", genre = Genre.DANCE),
        Station("retro", "Ретро FM", "Москва", "http://retroserver.streamr.ru:8043/retro128", Station.Group.RU, 128, genre = Genre.RETRO),
        Station("retro90", "Ретро FM 90-х", "Москва", "http://retro90.hostingradio.ru:8025/retro90-128.mp3", Station.Group.RU, 128, genre = Genre.RETRO),
        Station("retro70", "Ретро FM 70-х", "Москва", "http://retro70.hostingradio.ru:8025/retro70-128.mp3", Station.Group.RU, 128, genre = Genre.RETRO),
        Station("retroclub", "Радио Ретроклуб", "Москва", "http://retroclub.hostingradio.ru/retroclub128.aacp", Station.Group.RU, 130, "AAC", logo = "http://retroclub.online/images/apple-touch-icon.png", genre = Genre.RETRO),
        Station("relax", "Relax FM", "Москва", "https://pub0201.101.ru/stream/trust/mp3/128/24", Station.Group.RU, 128, genre = Genre.RELAX),
        Station("relaxjazz", "Relax Smooth Jazz", "Москва", "https://pub0201.101.ru/stream/trust/mp3/128/31", Station.Group.RU, 128, genre = Genre.JAZZ),
        Station("business", "Business FM", "Москва", "https://bfm.hostingradio.ru:9075/fm", Station.Group.RU, 256, logo = "https://s.bfm.ru/images/popup/logo.png", genre = Genre.TALK),
        Station("vanya", "Радио Ваня", "Россия", "https://icecast-radiovanya.cdnvideo.ru/radiovanya", Station.Group.RU, 62, "AAC+"),
        Station("kp", "КП Радио", "Россия", "http://kpradio.hostingradio.ru:8000/russia.radiokp128.mp3", Station.Group.RU, 128, genre = Genre.TALK),
        Station("sputnik", "Спутник", "Россия", "https://icecast-rian.cdnvideo.ru/voicerus", Station.Group.RU, 128, logo = "https://cdnn21.img.ria.ru/i/favicons/radiosputnik/apple-touch-icon.png", genre = Genre.TALK),
        Station("choco", "Радио Шоколад", "Москва", "https://choco.hostingradio.ru:10010/fm", Station.Group.RU, 256, logo = "https://chocoradio.ru/favicon.ico"),
        Station("nostalgy", "Ностальжи", "Россия", "https://listen7.myradio24.com/alexx333", Station.Group.RU, 320, logo = "https://sun9-27.userapi.com/impf/c841322/v841322516/5f256/VE9h-yZqVmE.jpg?size=478x477&quality=96&sign=7e93962ff9959abc16c587e11ff34a34&type=album", genre = Genre.RETRO),
        Station("rusrock", "Русский Рок", "Россия", "https://rr-russkijrok.hostingradio.ru/russkijrok96.aacp", Station.Group.RU, 94, "AAC+", logo = "https://topradio.mobi/screen/1630414047_russkii_rok_moskva_rossiya.jpg", genre = Genre.ROCK),
        Station("humor", "Юмор FM", "Москва", "https://fed.fmplay.ru:8000/humor-32.aac", Station.Group.RU, 31, "AAC+"),
        Station("dance90", "Дискотека 90-х", "Radio Record", "https://radiorecord.hostingradio.ru/sd9096.aacp", Station.Group.RU, 96, "AAC+", genre = Genre.RETRO),
        Station("disc90", "DFM Дискач 90-х", "Москва", "https://dfm-disc90.hostingradio.ru/disc9096.aacp", Station.Group.RU, 96, "AAC+", genre = Genre.RETRO),
        Station("deep", "Radio Record Deep", "Санкт-Петербург", "http://radiorecord.hostingradio.ru/deep96.aacp", Station.Group.RU, 95, "AAC+", logo = "https://www.radiorecord.ru/icons/apple-touch-icon.png", genre = Genre.DANCE),
        Station("rusmix", "Record Russian Mix", "Санкт-Петербург", "https://radiorecord.hostingradio.ru/rus96.aacp", Station.Group.RU, 95, "AAC+", genre = Genre.DANCE),
        Station("soloviev", "Соловьёв LIVE", "Москва", "https://solovievfm.hostingradio.ru/solovievfm128.aacp", Station.Group.RU, 128, "AAC", logo = "https://top-radio.ru/assets/image/radio/180/soloviev-fm.jpg", genre = Genre.TALK),
        Station("mixadance", "Mixadance FM", "Россия", "https://stream.mixadance.fm/mixadance", Station.Group.RU, 192, logo = "http://www.mixadance.fm/apple-touch-icon.png", genre = Genre.DANCE),
        Station("zaycev", "Zaycev.FM Relax", "Россия", "https://abs.zaycev.fm/relax128k", Station.Group.RU, 128, logo = "https://pcradio.ru/images/stations/61b09c6e8cebd.jpg", genre = Genre.RELAX),
        Station("detskoe", "Детское радио", "Москва", "http://a5.radioheart.ru:8012/nonstop", Station.Group.RU, 128, genre = Genre.KIDS),
        Station("knigavsluh", "Радио Книга Вслух", "Россия", "https://radio-soyuz.ru:1045/stream", Station.Group.RU, 128, logo = "https://www.soyuz.ru/public/images/front/favicon-touch.png", genre = Genre.BOOKS),
        Station("lofi", "Lo-Fi Radio", "24/7", "https://live.lofiradio.ru/lofi_mp3_128", Station.Group.RU, 128, logo = "https://lofiradio.ru/img/logo1.png", genre = Genre.RELAX),
    ) + ExtraStations.all

    fun byGroup(g: Station.Group): List<Station> = when (g) {
        Station.Group.POP -> popular()
        Station.Group.AZ -> all.filter { it.group == Station.Group.AZ }
        Station.Group.RU -> all.filter { it.group == Station.Group.RU }
        Station.Group.FAV -> emptyList()
    }

    fun filter(stations: List<Station>, query: String, genre: Genre?): List<Station> =
        stations.filter { (genre == null || it.genre == genre) &&
            (query.isBlank() || it.name.contains(query.trim(), true) || it.sub.contains(query.trim(), true)) }

    fun find(id: String?): Station? = all.find { it.id == id }

    fun popular(): List<Station> = listOf(
        "radio7", "europa", "dorozhnoe", "rusradio", "record", "dfm",
        "media", "araz", "xezer", "dalga", "realfm", "retro", "hitfm", "nashe"
    ).mapNotNull { id -> all.find { it.id == id } }

    /** Самые экономные по трафику. */
    fun eco(): List<Station> = all.filter { it.bitrate <= 96 }.sortedBy { it.bitrate }
}
