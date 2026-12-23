package az.radio.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.delay

// ---------- палитра ----------
private val Bg       = Color(0xFF080A0F)
private val Bg2      = Color(0xFF0D111A)
private val Card     = Color(0xFF141926)
private val CardHi   = Color(0xFF1D2436)
private val Accent   = Color(0xFF4C8DFF)
private val Accent2  = Color(0xFF8B5CF6)
private val Accent3  = Color(0xFF22D3EE)
private val Good     = Color(0xFF34D399)
private val TextMain = Color(0xFFF4F7FC)
private val TextDim  = Color(0xFF8791A6)
private val Danger   = Color(0xFFFF5D7A)

private enum class MainTab(val label: String) {
    POP("Популярные"),
    AZ("Azərbaycan"),
    RU("Русские"),
    PODCASTS("Подкасты"),
    FAV("Избранное"),
}

private fun MainTab.toStationGroup(): Station.Group? = when (this) {
    MainTab.POP -> Station.Group.POP
    MainTab.AZ -> Station.Group.AZ
    MainTab.RU -> Station.Group.RU
    MainTab.FAV -> Station.Group.FAV
    MainTab.PODCASTS -> null
}

private fun levelColor(level: PodcastLevel): Color = when (level) {
    PodcastLevel.A1 -> Good
    PodcastLevel.A2 -> Color(0xFF2DD4BF)
    PodcastLevel.B1 -> Accent3
    PodcastLevel.B2 -> Accent
    PodcastLevel.C1 -> Accent2
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // поднять фоновый сервис: звук должен жить при выключенном экране
        runCatching { startService(Intent(this, RadioService::class.java)) }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent, background = Bg, surface = Card,
                    surfaceVariant = CardHi, onPrimary = Color.White
                )
            ) {
                RadioApp()
            }
        }
    }
}

@Composable
private fun RadioApp() {
    val ctx = LocalContext.current
    // Настройки восстанавливаются один раз на процесс, включая системное продолжение.
    LaunchedEffect(Unit) {
        Radio.loadPrefs(ctx)
        Radio.connect(ctx)
    }
    DisposableEffect(Unit) {
        onDispose { Radio.release() }
    }

    var tab by remember { mutableStateOf(MainTab.POP) }
    var genre by remember { mutableStateOf<Genre?>(null) }
    var query by remember { mutableStateOf("") }
    var podLevel by remember { mutableStateOf<PodcastLevel?>(null) }
    var podTopic by remember { mutableStateOf<PodcastTopic?>(null) }
    var selectedShow by remember { mutableStateOf<PodcastShow?>(null) }
    var full by remember { mutableStateOf(false) }

    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Bg2, Bg)))) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Header()
            if (landscape) {
                Row(Modifier.weight(1f)) {
                    // левая колонка — сейчас играет, часы, недавние
                    Column(
                        Modifier.width(330.dp).fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NowPlayingBig(onExpand = { full = true }, compact = true)
                        ClockCard()
                        RecentCard()
                        Footer()
                        Spacer(Modifier.height(8.dp))
                    }
                    // правая — список станций или подкастов
                    Column(Modifier.weight(1f)) {
                        Tabs(tab) { newTab ->
                            tab = newTab
                            if (newTab != MainTab.PODCASTS) selectedShow = null
                        }
                        if (tab == MainTab.PODCASTS) {
                            PodcastSection(
                                level = podLevel,
                                onLevel = { podLevel = it },
                                topic = podTopic,
                                onTopic = { podTopic = it },
                                query = query,
                                onQuery = { query = it },
                                selectedShow = selectedShow,
                                onSelectShow = { selectedShow = it },
                                landscape = true
                            )
                        } else {
                            if (tab == MainTab.RU) GenreTabs(genre) { genre = it }
                            SearchBar(query, "Поиск станции") { query = it }
                            StationList(tab.toStationGroup()!!, query, genre, landscape = true)
                        }
                    }
                }
            } else {
                NowPlayingCompact(onExpand = { full = true })
                Tabs(tab) { newTab ->
                    tab = newTab
                    if (newTab != MainTab.PODCASTS) selectedShow = null
                }
                if (tab == MainTab.PODCASTS) {
                    PodcastSection(
                        level = podLevel,
                        onLevel = { podLevel = it },
                        topic = podTopic,
                        onTopic = { podTopic = it },
                        query = query,
                        onQuery = { query = it },
                        selectedShow = selectedShow,
                        onSelectShow = { selectedShow = it },
                        landscape = false
                    )
                } else {
                    if (tab == MainTab.RU) GenreTabs(genre) { genre = it }
                    SearchBar(query, "Поиск станции") { query = it }
                    StationList(tab.toStationGroup()!!, query, genre, landscape = false)
                }
            }
        }
        AnimatedVisibility(
            visible = full,
            enter = androidx.compose.animation.fadeIn(tween(180)) +
                    androidx.compose.animation.slideInVertically(initialOffsetY = { it / 6 }),
            exit = androidx.compose.animation.fadeOut(tween(150))
        ) {
            FullPlayer(onClose = { full = false })
        }
    }
}

// ---------- шапка ----------
@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                .background(Brush.linearGradient(listOf(Accent, Accent2))),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.Radio, null, tint = Color.White, modifier = Modifier.size(22.dp)) }

        Spacer(Modifier.width(12.dp))
        Column {
            Text("Radio AZ", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = TextMain)
            Text(
                if (Radio.measuredMbh.value > 0.1)
                    "аудио ≈ %.1f МиБ/час".format(Radio.measuredMbh.value)
                else "${Stations.all.size} станций · ${PodcastCatalog.all.size} подкастов",
                fontSize = 11.sp, color = if (Radio.measuredMbh.value > 0.1) Good.copy(alpha = .8f) else TextDim
            )
        }
        Spacer(Modifier.weight(1f))

        // счётчик трафика
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Card)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.DataUsage, null, tint = Good, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                Radio.appMegabytes.value?.let { "%.1f МБ всего".format(it) } ?: "счётчик недоступен",
                fontSize = 12.sp, color = TextMain, fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(
                        when {
                            Radio.isPodcastMode -> Accent2.copy(alpha = .22f)
                            Radio.quality.value == Quality.ECO -> Good.copy(alpha = .18f)
                            Radio.quality.value == Quality.BALANCED -> Accent3.copy(alpha = .18f)
                            else -> TextDim.copy(alpha = .15f)
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    when {
                        Radio.isPodcastMode -> Radio.currentEpisode.value?.level?.code ?: "POD"
                        Radio.quality.value == Quality.ECO -> if (Radio.current.value?.let { Radio.hasAlt(it) } == false) "ОРИГ" else "ECO"
                        Radio.quality.value == Quality.BALANCED -> if (Radio.current.value?.let { Radio.hasAlt(it) } == false) "ОРИГ" else "BAL"
                        else -> "HQ"
                    },
                    color = when {
                        Radio.isPodcastMode -> Accent2
                        Radio.quality.value == Quality.ECO -> Good
                        Radio.quality.value == Quality.BALANCED -> Accent3
                        else -> TextDim
                    },
                    fontSize = 9.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** Три режима качества: Эконом 32k / Баланс 64k / Оригинал. */
@Composable
private fun QualitySwitch(st: Station) {
    val modes = Radio.availableModes(st)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0C1017))
            .padding(3.dp)
    ) {
        modes.forEach { q ->
            val sel = Radio.quality.value == q
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(
                        if (sel) Brush.linearGradient(listOf(Good.copy(alpha = .3f), Accent.copy(alpha = .22f)))
                        else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                    )
                    .clickable { Radio.setQuality(q) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    q.label,
                    color = if (sel) Good else TextDim,
                    fontSize = 11.sp,
                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
    Spacer(Modifier.height(3.dp))
    Text(
        when {
            Radio.quality.value != Quality.HIGH && !Radio.hasAlt(st) ->
                "Нет экономного потока · оригинал ~${(st.bitrate * 0.45).toInt()} МБ/час"
            Radio.measuredMbh.value > 0.1 -> "аудио ≈ %.1f МиБ/час".format(Radio.measuredMbh.value)
            else -> Radio.quality.value.hint
        },
        color = if (Radio.measuredMbh.value > 0.1) Good.copy(alpha = .7f) else TextDim.copy(alpha = .6f),
        fontSize = 9.sp,
        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
    )
}

// ---------- часы ----------
@Composable
private fun ClockCard() {
    var now by remember { mutableStateOf(java.util.Calendar.getInstance()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = java.util.Calendar.getInstance()
                delay(60_000 - System.currentTimeMillis() % 60_000)
            }
        }
    }
    val hh = now.get(java.util.Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
    val mm = now.get(java.util.Calendar.MINUTE).toString().padStart(2, '0')
    val days = arrayOf("воскресенье","понедельник","вторник","среда","четверг","пятница","суббота")
    val months = arrayOf("января","февраля","марта","апреля","мая","июня","июля","августа","сентября","октября","ноября","декабря")
    // Calendar.SUNDAY == 1 .. Calendar.SATURDAY == 7
    val dow = days[(now.get(java.util.Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)]
    val date = "${now.get(java.util.Calendar.DAY_OF_MONTH)} ${months[now.get(java.util.Calendar.MONTH)]}"

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$hh:$mm", color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(dow.replaceFirstChar { it.uppercase() }, color = TextDim, fontSize = 12.sp)
            Text(date, color = TextDim.copy(alpha = .7f), fontSize = 11.sp)
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(34.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Accent3.copy(alpha = .25f), Accent.copy(alpha = .15f)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.WbSunny, null, tint = Accent3, modifier = Modifier.size(18.dp))
        }
    }
}

// ---------- недавние ----------
@Composable
private fun RecentCard() {
    if (Radio.recent.isEmpty()) return
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Card).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.History, null, tint = TextDim, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(6.dp))
            Text("Недавние", color = TextDim, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(8.dp))
        Radio.recent.take(4).forEach { id ->
            Stations.find(id)?.let { st ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .clickable { Radio.play(st) }
                        .padding(vertical = 5.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LogoBox(st, Radio.current.value?.id == st.id, 28.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(st.name, color = TextMain.copy(alpha = .85f), fontSize = 12.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${st.bitrate}", color = TextDim.copy(alpha = .6f), fontSize = 10.sp)
                }
            }
        }
    }
}

// ---------- подвал ----------
@Composable
private fun Footer() {
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Wifi, null, tint = if (Radio.error.value == null) Good.copy(alpha = .7f) else Danger, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            if (Radio.error.value != null) "Нет связи" else if (Radio.connected.value) "Подключено" else "Соединение…",
            color = TextDim.copy(alpha = .6f), fontSize = 10.sp
        )
        Spacer(Modifier.weight(1f))
        Text(
            "v" + (LocalContext.current.packageManager
                .getPackageInfo(LocalContext.current.packageName, 0).versionName ?: ""),
            color = TextDim.copy(alpha = .4f), fontSize = 10.sp
        )
    }
}

// ---------- вкладки ----------
@Composable
private fun Tabs(sel: MainTab, onSel: (MainTab) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(MainTab.entries) { g ->
            val active = g == sel
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) Brush.linearGradient(listOf(Accent, Accent2))
                        else Brush.linearGradient(listOf(Card, Card))
                    )
                    .clickable { onSel(g) }
                    .padding(horizontal = 18.dp, vertical = 9.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (g == MainTab.PODCASTS) {
                        Icon(
                            Icons.Rounded.Podcasts, null,
                            tint = if (active) Color.White else Accent3,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        g.label,
                        color = if (active) Color.White else TextDim,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

/** Жанры применяются только к русскому каталогу; поиск не сбрасывает фильтр. */
@Composable
private fun GenreTabs(selected: Genre?, onSelect: (Genre?) -> Unit) {
    LazyRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(selected = selected == null, onClick = { onSelect(null) },
                label = { Text("Все") })
        }
        items(Genre.entries.filter { g -> Stations.all.any { it.group == Station.Group.RU && it.genre == g } }) { g ->
            FilterChip(selected = selected == g, onClick = { onSelect(g) },
                label = { Text(g.label) })
        }
    }
}

// ---------- подкасты ----------
@Composable
private fun PodcastSection(
    level: PodcastLevel?,
    onLevel: (PodcastLevel?) -> Unit,
    topic: PodcastTopic?,
    onTopic: (PodcastTopic?) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    selectedShow: PodcastShow?,
    onSelectShow: (PodcastShow?) -> Unit,
    landscape: Boolean,
) {
    if (selectedShow != null) {
        PodcastEpisodesView(show = selectedShow, onBack = { onSelectShow(null) })
        return
    }

    // Фильтр по уровню CEFR (A1..C1)
    LazyRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = level == null,
                onClick = { onLevel(null) },
                label = { Text("Все уровни") }
            )
        }
        items(PodcastLevel.entries) { lv ->
            FilterChip(
                selected = level == lv,
                onClick = { onLevel(if (level == lv) null else lv) },
                label = { Text(lv.code) }
            )
        }
    }

    // Фильтр по тематике (Медицина и неврология, Новости, Финансы, Разговорный)
    LazyRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            FilterChip(
                selected = topic == null,
                onClick = { onTopic(null) },
                label = { Text("Все темы") }
            )
        }
        items(PodcastTopic.entries) { tp ->
            FilterChip(
                selected = topic == tp,
                onClick = { onTopic(if (topic == tp) null else tp) },
                label = { Text(tp.label) }
            )
        }
    }

    SearchBar(query, "Поиск подкаста (A1, A2, неврология…)") { onQuery(it) }

    val shows = remember(level, topic, query) {
        PodcastCatalog.filter(level, topic, query)
    }

    if (shows.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Podcasts, null, tint = TextDim, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(10.dp))
                Text("Подкасты не найдены", color = TextDim, fontSize = 14.sp)
            }
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (landscape) 260.dp else 165.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(shows, key = { it.id }) { show ->
            PodcastShowTile(show = show, onClick = { onSelectShow(show) })
        }
    }
}

@Composable
private fun PodcastShowTile(show: PodcastShow, onClick: () -> Unit) {
    val active = Radio.currentEpisode.value?.showId == show.id
    val lvColor = levelColor(show.level)
    val topicIcon = when (show.topic) {
        PodcastTopic.MEDICINE -> Icons.Rounded.MedicalServices
        PodcastTopic.NEWS -> Icons.Rounded.Newspaper
        PodcastTopic.FINANCE -> Icons.Rounded.AccountBalance
        PodcastTopic.GENERAL -> Icons.Rounded.RecordVoiceOver
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (active) Brush.linearGradient(listOf(lvColor.copy(alpha = .24f), Accent2.copy(alpha = .12f)))
                else Brush.linearGradient(listOf(Card, Card))
            )
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                .background(lvColor.copy(alpha = .18f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(topicIcon, null, tint = lvColor, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(6.dp))
                        .background(lvColor.copy(alpha = .20f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(show.level.code, color = lvColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    show.topic.label,
                    color = TextDim,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                show.title,
                color = TextMain,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                show.subtitle,
                color = TextDim,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PodcastEpisodesView(show: PodcastShow, onBack: () -> Unit) {
    var episodes by remember(show.id) { mutableStateOf<List<PodcastEpisode>>(emptyList()) }
    var loading by remember(show.id) { mutableStateOf(true) }
    var errorMsg by remember(show.id) { mutableStateOf<String?>(null) }
    var reloadKey by remember(show.id) { mutableStateOf(0) }
    val lvColor = levelColor(show.level)

    LaunchedEffect(show.id, reloadKey) {
        loading = true
        errorMsg = null
        val result = PodcastFeedRepository.loadEpisodes(show, forceRefresh = reloadKey > 0)
        result.onSuccess {
            episodes = it
            if (it.isEmpty()) errorMsg = "В ленте пока нет аудиовыпусков"
        }.onFailure {
            errorMsg = "Не удалось загрузить выпуски (${it.message ?: "нет сети"})"
        }
        loading = false
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, null, tint = TextMain)
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.clip(RoundedCornerShape(6.dp))
                            .background(lvColor.copy(alpha = .20f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(show.level.label, color = lvColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(show.topic.label, color = TextDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(2.dp))
                Text(show.title, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = { reloadKey++ }) {
                Icon(Icons.Rounded.Refresh, null, tint = TextDim)
            }
        }

        when {
            loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Accent)
                        Spacer(Modifier.height(10.dp))
                        Text("Загрузка выпусков…", color = TextDim, fontSize = 13.sp)
                    }
                }
            }
            errorMsg != null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text(errorMsg!!, color = TextDim, fontSize = 14.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { reloadKey++ }) {
                            Text("Повторить")
                        }
                    }
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(episodes, key = { it.id }) { ep ->
                        val active = Radio.currentEpisode.value?.id == ep.id
                        val playing = active && Radio.playing.value
                        val savedMs = Radio.podcastPositions[ep.id] ?: 0L

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) Brush.linearGradient(listOf(lvColor.copy(alpha = .24f), Accent2.copy(alpha = .12f)))
                                    else Brush.linearGradient(listOf(Card, Card))
                                )
                                .clickable {
                                    if (active) Radio.toggle() else Radio.playEpisode(ep, episodes)
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(38.dp).clip(CircleShape)
                                    .background(if (active) lvColor else CardHi),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    null,
                                    tint = if (active) Bg else TextMain,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    ep.title,
                                    color = TextMain,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (ep.pubDate.isNotEmpty()) {
                                        Text(ep.pubDate, color = TextDim, fontSize = 11.sp)
                                    }
                                    if (ep.durationLabel.isNotEmpty()) {
                                        Text("· ${ep.durationLabel}", color = Accent3, fontSize = 11.sp)
                                    }
                                    if (ep.sizeLabel.isNotEmpty()) {
                                        Text("· ${ep.sizeLabel}", color = TextDim, fontSize = 11.sp)
                                    }
                                    if (savedMs > 3_000L) {
                                        Text("· с ${formatMillis(savedMs)}", color = Good, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- поиск ----------
@Composable
private fun SearchBar(q: String, placeholder: String, onQ: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = q, onValueChange = onQ,
            placeholder = { Text(placeholder, color = TextDim, fontSize = 14.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TextDim, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                if (q.isNotEmpty()) IconButton(onClick = { onQ("") }) {
                    Icon(Icons.Rounded.Close, null, tint = TextDim, modifier = Modifier.size(18.dp))
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Card, unfocusedContainerColor = Card,
                focusedBorderColor = Accent.copy(alpha = .6f), unfocusedBorderColor = Color.Transparent,
                focusedTextColor = TextMain, unfocusedTextColor = TextMain
            )
        )
    }
}

// ---------- список станций ----------
@Composable
private fun StationList(tab: Station.Group, query: String, genre: Genre?, landscape: Boolean) {
    val items = remember(tab, query, genre, Radio.favs.toList()) {
        val base = when (tab) {
            Station.Group.FAV -> Radio.favs.mapNotNull { Stations.find(it) }
            else -> Stations.byGroup(tab)
        }
        Stations.filter(base, query, if (tab == Station.Group.RU) genre else null)
    }

    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.RadioButtonUnchecked, null, tint = TextDim, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(10.dp))
                Text(
                    if (tab == Station.Group.FAV) "Пока ничего не добавлено" else "Ничего не найдено",
                    color = TextDim, fontSize = 14.sp
                )
            }
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (landscape) 260.dp else 150.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items, key = { it.id }) { st -> StationTile(st) }
    }
}

@Composable
private fun StationTile(st: Station) {
    val cur = Radio.current.value
    val active = cur?.id == st.id
    val playing = active && Radio.playing.value
    val fav = Radio.favs.contains(st.id)

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) Brush.linearGradient(listOf(Accent.copy(alpha = .22f), Accent2.copy(alpha = .12f))) else Brush.linearGradient(listOf(Card, Card)))
            .clickable { if (active) Radio.toggle() else Radio.play(st) }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LogoBox(st, active)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                st.name, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${st.bitrate} kbps", color = if (st.bitrate <= 96) Good else TextDim, fontSize = 11.sp)
                Text(" · ${st.codec}", color = TextDim, fontSize = 11.sp)
            }
        }
        if (playing) EqBars() else if (active) {
            Icon(Icons.Rounded.Pause, null, tint = Accent, modifier = Modifier.size(18.dp))
        }
        Box(
            Modifier.size(32.dp).clip(CircleShape)
                .clickable { Radio.toggleFav(st.id) },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, null,
                tint = if (fav) Danger else TextDim.copy(alpha = .5f),
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
private fun LogoBox(st: Station, active: Boolean, size: androidx.compose.ui.unit.Dp = 42.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(if (size < 36.dp) 8.dp else 12.dp))
            .background(
                if (active) Brush.linearGradient(listOf(Accent, Accent2))
                else Brush.linearGradient(listOf(CardHi, Color(0xFF232C40)))
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(st.name.filter { it.isLetter() }.take(2).uppercase(),
            color = if (active) Color.White else TextDim,
            fontSize = if (size < 36.dp) 10.sp else 14.sp, fontWeight = FontWeight.Bold)
        AsyncImage(
            model = stationImage(st.artwork), contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Fit
        )
    }
}

@Composable
private fun EqBars() {
    // Статичный индикатор: не запускает layout/анимации каждый кадр.
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(7, 15, 10).forEach { h ->
            Box(Modifier.width(3.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(Accent))
        }
    }
}

/** Только встроенные обложки из assets, без сетевых запросов. */
@Composable
private fun stationImage(url: String): ImageRequest {
    val ctx = LocalContext.current
    return remember(url, ctx) {
        ImageRequest.Builder(ctx).data(url)
            .networkCachePolicy(CachePolicy.DISABLED)
            .size(320).crossfade(false).build()
    }
}

// ---------- элементы плеера подкастов ----------
@Composable
private fun PodcastProgressBar() {
    val pos = Radio.podcastPositionMs.value
    val dur = Radio.podcastDurationMs.value
    Column(Modifier.fillMaxWidth()) {
        if (dur > 0L) {
            Slider(
                value = pos.coerceIn(0L, dur).toFloat(),
                onValueChange = { Radio.seekTo(it.toLong()) },
                valueRange = 0f..dur.toFloat(),
                modifier = Modifier.fillMaxWidth().height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Accent3,
                    activeTrackColor = Accent3,
                    inactiveTrackColor = CardHi
                )
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatMillis(pos), color = TextDim, fontSize = 10.sp)
                Text(formatMillis(dur), color = TextDim, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun SpeedChip() {
    val speeds = listOf(0.75f, 0.85f, 1.0f, 1.25f)
    val current = Radio.podcastSpeed.value
    val nextSpeed = speeds[(speeds.indexOfFirst { kotlin.math.abs(it - current) < 0.03f }.let { if (it < 0) 2 else (it + 1) % speeds.size })]
    Row(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (current != 1.0f) Good.copy(alpha = .22f) else Card)
            .clickable { Radio.setPodcastSpeed(nextSpeed) }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Speed, null, tint = if (current != 1.0f) Good else TextDim, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            "%.2gx".format(current),
            color = if (current != 1.0f) Good else TextDim,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

// ---------- «сейчас играет» ----------
@Composable
private fun BroadcastTrackDetails() {
    val track = Radio.nowPlaying.value
    val showUnavailable = Radio.playing.value && Radio.error.value == null && !Radio.buffering.value
    if (track == null && !showUnavailable) return
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .clip(RoundedCornerShape(14.dp)).background(Accent.copy(alpha = .10f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("СЕЙЧАС ИГРАЕТ", color = TextDim, fontSize = 10.sp,
            fontWeight = FontWeight.Medium, letterSpacing = 1.sp)
        Spacer(Modifier.height(5.dp))
        if (track != null) {
            Text(track.title, color = Accent3, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            track.artist?.let {
                Text(it, color = TextMain, fontSize = 14.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        } else {
            Text("Название трека пока недоступно", color = TextDim, fontSize = 12.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun NowPlayingCompact(onExpand: () -> Unit) {
    val ep = Radio.currentEpisode.value
    val st = Radio.current.value
    if (ep == null && st == null) return

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1B2438), Color(0xFF111622))))
            .clickable { onExpand() }
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (ep != null) {
                val lvColor = levelColor(ep.level)
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
                        .background(lvColor.copy(alpha = .22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(ep.level.code, color = lvColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(ep.title, color = TextMain, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            Radio.buffering.value -> "Загрузка…"
                            Radio.error.value != null -> Radio.error.value!!
                            else -> "${ep.showTitle} · ${formatMillis(Radio.podcastPositionMs.value)}"
                        },
                        color = if (Radio.playing.value) Accent3 else TextDim, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { Radio.seekRelative(-15_000L) }) {
                    Icon(Icons.Rounded.Replay10, null, tint = TextMain, modifier = Modifier.size(24.dp))
                }
                PlayPauseButton(44.dp)
                IconButton(onClick = { Radio.seekRelative(15_000L) }) {
                    Icon(Icons.Rounded.Forward10, null, tint = TextMain, modifier = Modifier.size(24.dp))
                }
            } else if (st != null) {
                LogoBox(st, true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(st.name, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when {
                            Radio.buffering.value -> "Загрузка…"
                            Radio.error.value != null -> Radio.error.value!!
                            Radio.playing.value -> Radio.nowPlaying.value?.displayText ?: "Название трека пока недоступно"
                            else -> "Пауза"
                        },
                        color = if (Radio.playing.value) Accent3 else TextDim, fontSize = 11.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { Radio.prev() }) {
                    Icon(Icons.Rounded.SkipPrevious, null, tint = TextMain, modifier = Modifier.size(26.dp))
                }
                PlayPauseButton(46.dp)
                IconButton(onClick = { Radio.next() }) {
                    Icon(Icons.Rounded.SkipNext, null, tint = TextMain, modifier = Modifier.size(26.dp))
                }
            }
        }
    }
}

@Composable
private fun NowPlayingBig(onExpand: () -> Unit, compact: Boolean = false) {
    val ep = Radio.currentEpisode.value
    val st = Radio.current.value

    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1B2438), Color(0xFF0F1420))))
            .clickable { if (ep != null || st != null) onExpand() }
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (ep != null) {
            val lvColor = levelColor(ep.level)
            Box(
                Modifier.size(if (compact) 96.dp else 130.dp).clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(lvColor.copy(alpha = .35f), Accent2.copy(alpha = .28f)))),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Podcasts, null, tint = lvColor, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(ep.level.code, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(ep.title, color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            Text("${ep.showTitle} · ${ep.topic.label}", color = TextDim, fontSize = 11.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            PodcastProgressBar()
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { Radio.seekRelative(-15_000L) }) {
                    Icon(Icons.Rounded.Replay10, null, tint = TextMain, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.width(10.dp))
                PlayPauseButton(if (compact) 54.dp else 64.dp)
                Spacer(Modifier.width(10.dp))
                IconButton(onClick = { Radio.seekRelative(15_000L) }) {
                    Icon(Icons.Rounded.Forward10, null, tint = TextMain, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SpeedChip()
                SleepChip()
            }
            return@Column
        }

        if (st == null) {
            Icon(Icons.Rounded.Radio, null, tint = TextDim, modifier = Modifier.size(60.dp))
            Spacer(Modifier.height(14.dp))
            Text("Выбери станцию или подкаст →", color = TextDim, fontSize = 14.sp, textAlign = TextAlign.Center)
            return@Column
        }

        Box(
            Modifier.size(if (compact) 118.dp else 150.dp).clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Accent, Accent2))),
            contentAlignment = Alignment.Center
        ) {
            Text(st.name.filter { it.isLetter() }.take(2).uppercase(),
                color = TextDim, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            AsyncImage(
                model = stationImage(st.artwork), contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit
            )
        }
        Spacer(Modifier.height(if (compact) 12.dp else 16.dp))
        Text(st.name, color = TextMain, fontSize = 21.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(st.sub, color = TextDim, fontSize = 12.sp)
        BroadcastTrackDetails()
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (Radio.playing.value) { EqBars(); Spacer(Modifier.width(8.dp)) }
            Text(
                when {
                    Radio.buffering.value -> "Загрузка…"
                    Radio.error.value != null -> Radio.error.value!!
                    Radio.playing.value -> "В эфире"
                    else -> "Пауза"
                },
                color = if (Radio.playing.value) Accent3 else TextDim, fontSize = 12.sp
            )
        }
        Spacer(Modifier.height(if (compact) 12.dp else 18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { Radio.prev() }) {
                Icon(Icons.Rounded.SkipPrevious, null, tint = TextMain, modifier = Modifier.size(32.dp))
            }
            Spacer(Modifier.width(10.dp))
            PlayPauseButton(if (compact) 56.dp else 64.dp)
            Spacer(Modifier.width(10.dp))
            IconButton(onClick = { Radio.next() }) {
                Icon(Icons.Rounded.SkipNext, null, tint = TextMain, modifier = Modifier.size(32.dp))
            }
        }
        Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { Radio.toggleFav(st.id) }) {
                Icon(
                    if (Radio.favs.contains(st.id)) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    null, tint = if (Radio.favs.contains(st.id)) Danger else TextDim,
                    modifier = Modifier.size(24.dp)
                )
            }
            SleepChip()
            IconButton(onClick = { Radio.resetTraffic() }) {
                Icon(Icons.Rounded.RestartAlt, null, tint = TextDim, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        QualitySwitch(st)
    }
}

@Composable
private fun PlayPauseButton(size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Accent, Accent2)))
            .clickable { Radio.toggle() },
        contentAlignment = Alignment.Center
    ) {
        if (Radio.buffering.value) {
            CircularProgressIndicator(
                modifier = Modifier.size(size * .55f),
                color = Color.White, strokeWidth = 2.5.dp
            )
        } else {
            Icon(
                if (Radio.playing.value) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null,
                tint = Color.White, modifier = Modifier.size(size * .55f)
            )
        }
    }
}

@Composable
private fun SleepChip() {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(50))
                .background(if (Radio.sleepMinutes.value > 0) Accent.copy(alpha = .22f) else Card)
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Bedtime, null, tint = if (Radio.sleepMinutes.value > 0) Accent else TextDim, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (Radio.sleepMinutes.value > 0) "${Radio.sleepMinutes.value} мин" else "Сон",
                color = if (Radio.sleepMinutes.value > 0) Accent else TextDim, fontSize = 12.sp
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(0, 15, 30, 60, 90, 120).forEach { m ->
                DropdownMenuItem(
                    text = { Text(if (m == 0) "Выключить" else "$m минут", color = TextMain) },
                    onClick = { Radio.setSleepTimer(m); open = false }
                )
            }
        }
    }
}

// ---------- полноэкранный плеер ----------
@Composable
private fun FullPlayer(onClose: () -> Unit) {
    val ep = Radio.currentEpisode.value
    val st = Radio.current.value
    if (ep == null && st == null) return
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp

    Box(
        Modifier.fillMaxSize()
            .background(Bg) // сначала непрозрачный слой, иначе видно главный экран
            .background(Brush.radialGradient(listOf(Accent.copy(alpha = .28f), Color.Transparent), radius = 1600f))
    ) {
        val cover: @Composable () -> Unit = {
            if (ep != null) {
                val lvColor = levelColor(ep.level)
                Box(
                    Modifier.size(if (landscape) 240.dp else 180.dp).clip(RoundedCornerShape(32.dp))
                        .background(Brush.linearGradient(listOf(lvColor.copy(alpha = .35f), Accent2.copy(alpha = .3f)))),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.Podcasts, null, tint = lvColor, modifier = Modifier.size(64.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(ep.level.label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else if (st != null) {
                Box(
                    Modifier.size(if (landscape) 250.dp else 200.dp).clip(RoundedCornerShape(32.dp))
                        .background(Brush.linearGradient(listOf(Accent, Accent2))),
                    contentAlignment = Alignment.Center
                ) {
                    Text(st.name.filter { it.isLetter() }.take(2).uppercase(),
                        color = TextDim, fontSize = 60.sp, fontWeight = FontWeight.Bold)
                    AsyncImage(
                        model = stationImage(st.artwork), contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = androidx.compose.ui.layout.ContentScale.Fit
                    )
                }
            }
        }

        val controls: @Composable (Modifier) -> Unit = { mod ->
            Column(
                mod,
                horizontalAlignment = if (landscape) Alignment.Start else Alignment.CenterHorizontally
            ) {
                if (ep != null) {
                    Text(ep.title, color = TextMain, fontSize = if (landscape) 26.sp else 22.sp, fontWeight = FontWeight.Bold,
                        maxLines = 3, overflow = TextOverflow.Ellipsis,
                        textAlign = if (landscape) TextAlign.Start else TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text("${ep.showTitle} · ${ep.topic.label}", color = TextDim, fontSize = 14.sp,
                        textAlign = if (landscape) TextAlign.Start else TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    PodcastProgressBar()
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { Radio.seekRelative(-15_000L) }, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Rounded.Replay10, null, tint = TextMain, modifier = Modifier.size(38.dp))
                        }
                        Spacer(Modifier.width(16.dp))
                        PlayPauseButton(80.dp)
                        Spacer(Modifier.width(16.dp))
                        IconButton(onClick = { Radio.seekRelative(15_000L) }, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Rounded.Forward10, null, tint = TextMain, modifier = Modifier.size(38.dp))
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        SpeedChip()
                        SleepChip()
                    }
                } else if (st != null) {
                    Text(st.name, color = TextMain, fontSize = if (landscape) 30.sp else 24.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textAlign = if (landscape) TextAlign.Start else TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text("${st.sub} · ${st.bitrate} kbps ${st.codec}", color = TextDim, fontSize = 14.sp)
                    Spacer(Modifier.height(8.dp))
                    BroadcastTrackDetails()
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { Radio.prev() }, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Rounded.SkipPrevious, null, tint = TextMain, modifier = Modifier.size(38.dp))
                        }
                        Spacer(Modifier.width(16.dp))
                        PlayPauseButton(80.dp)
                        Spacer(Modifier.width(16.dp))
                        IconButton(onClick = { Radio.next() }, modifier = Modifier.size(56.dp)) {
                            Icon(Icons.Rounded.SkipNext, null, tint = TextMain, modifier = Modifier.size(38.dp))
                        }
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Трафик: %.1f МБ".format(Radio.megabytes.value), color = TextDim, fontSize = 13.sp)
                        Spacer(Modifier.width(16.dp))
                        SleepChip()
                    }
                }
            }
        }

        if (landscape) {
            Row(
                Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                cover()
                Spacer(Modifier.width(32.dp))
                controls(Modifier.weight(1f))
            }
        } else {
            Column(
                Modifier.fillMaxSize().statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                cover()
                Spacer(Modifier.height(24.dp))
                controls(Modifier.fillMaxWidth())
            }
        }

        // закрыть
        Box(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)
                .size(42.dp).clip(CircleShape).background(Card)
                .clickable { onClose() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.KeyboardArrowDown, null, tint = TextMain, modifier = Modifier.size(26.dp)) }
    }
}
