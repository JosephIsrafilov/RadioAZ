package az.radio.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.CachePolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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

    var tab by remember { mutableStateOf(Station.Group.POP) }
    var genre by remember { mutableStateOf<Genre?>(null) }
    var query by remember { mutableStateOf("") }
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
                    // правая — список
                    Column(Modifier.weight(1f)) {
                        Tabs(tab) { tab = it }
                        if (tab == Station.Group.RU) GenreTabs(genre) { genre = it }
                        SearchBar(query) { query = it }
                        StationList(tab, query, genre, landscape = true)
                    }
                }
            } else {
                NowPlayingCompact(onExpand = { full = true })
                Tabs(tab) { tab = it }
                if (tab == Station.Group.RU) GenreTabs(genre) { genre = it }
                SearchBar(query) { query = it }
                StationList(tab, query, genre, landscape = false)
            }
        }
        AnimatedVisibility(
            visible = full,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) +
                    androidx.compose.animation.slideInVertically(initialOffsetY = { it / 6 }),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150))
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
            else "${Stations.all.size} станций · экономия трафика",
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
                        when (Radio.quality.value) {
                            Quality.ECO -> Good.copy(alpha = .18f)
                            Quality.BALANCED -> Accent3.copy(alpha = .18f)
                            Quality.HIGH -> TextDim.copy(alpha = .15f)
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    when (Radio.quality.value) {
                        Quality.ECO -> if (Radio.current.value?.let { Radio.hasAlt(it) } == false) "ОРИГ" else "ECO"
                        Quality.BALANCED -> if (Radio.current.value?.let { Radio.hasAlt(it) } == false) "ОРИГ" else "BAL"
                        Quality.HIGH -> "HQ"
                    },
                    color = when (Radio.quality.value) {
                        Quality.ECO -> Good
                        Quality.BALANCED -> Accent3
                        Quality.HIGH -> TextDim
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
    val dow = days[(now.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7]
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
            "v" + (androidx.compose.ui.platform.LocalContext.current.packageManager
                .getPackageInfo(androidx.compose.ui.platform.LocalContext.current.packageName, 0).versionName ?: ""),
            color = TextDim.copy(alpha = .4f), fontSize = 10.sp
        )
    }
}

// ---------- вкладки ----------
@Composable
private fun Tabs(sel: Station.Group, onSel: (Station.Group) -> Unit) {
    val tabs = listOf(Station.Group.POP, Station.Group.AZ, Station.Group.RU, Station.Group.FAV)
    LazyRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tabs) { g ->
            val active = g == sel
            val label = when (g) {
                Station.Group.POP -> "Популярные"
                Station.Group.AZ -> "Azərbaycan"
                Station.Group.RU -> "Русские"
                Station.Group.FAV -> "Избранное"
            }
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
                Text(
                    label,
                    color = if (active) Color.White else TextDim,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 14.sp
                )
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

// ---------- поиск ----------
@Composable
private fun SearchBar(q: String, onQ: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        OutlinedTextField(
            value = q, onValueChange = onQ,
            placeholder = { Text("Поиск станции", color = TextDim, fontSize = 14.sp) },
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

// ---------- список ----------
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
    val st = Radio.current.value ?: return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1B2438), Color(0xFF111622))))
            .clickable { onExpand() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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

@Composable
private fun NowPlayingBig(onExpand: () -> Unit, compact: Boolean = false) {
    val st = Radio.current.value
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF1B2438), Color(0xFF0F1420))))
            .clickable { onExpand() }
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (st == null) {
            Icon(Icons.Rounded.Radio, null, tint = TextDim, modifier = Modifier.size(60.dp))
            Spacer(Modifier.height(14.dp))
            Text("Выбери станцию →", color = TextDim, fontSize = 14.sp)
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
    val st = Radio.current.value ?: return
    val landscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp

    Box(
        Modifier.fillMaxSize()
            .background(Bg)   // сначала непрозрачный слой, иначе видно главный экран
            .background(Brush.radialGradient(listOf(Accent.copy(alpha = .28f), Color.Transparent), radius = 1600f))
    ) {
        Row(
            Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // обложка
            Box(
                Modifier.size(if (landscape) 260.dp else 200.dp).clip(RoundedCornerShape(32.dp))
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
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f)) {
                Text(st.name, color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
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
        // закрыть
        Box(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)
                .size(42.dp).clip(CircleShape).background(Card)
                .clickable { onClose() },
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.KeyboardArrowDown, null, tint = TextMain, modifier = Modifier.size(26.dp)) }
    }
}
