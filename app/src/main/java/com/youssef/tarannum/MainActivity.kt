package com.youssef.tarannum

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TarannumTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Home()
                }
            }
        }
    }
}

private enum class Tab { Home, Search, Player }

@Composable
private fun Home() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(Tab.Home) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var shelves by remember { mutableStateOf<List<Shelf>>(emptyList()) }
    var loadingHome by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf<String?>(null) }
    var update by remember { mutableStateOf<Update.Info?>(null) }
    var updatePercent by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val info = withContext(Dispatchers.IO) { Update.latest() }
        if (info != null && Versions.isNewer(info.version, BuildConfig.VERSION_NAME)) update = info
    }

    LaunchedEffect(Unit) {
        val outcome = withContext(Dispatchers.IO) { runCatching { InnerTube.home() } }
        loadingHome = false
        outcome.onSuccess { shelves = it }
        outcome.onFailure { note = it.message ?: "ما قدرتش نجيب الرئيسية" }
    }

    LaunchedEffect(query) {
        val text = query.trim()
        if (text.length < 2) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(350)
        searching = true
        note = null
        val outcome = withContext(Dispatchers.IO) { runCatching { InnerTube.search(text) } }
        searching = false
        outcome.onSuccess { results = it }
        outcome.onFailure {
            results = emptyList()
            note = it.message ?: "ما قدرتش نقلب"
        }
    }

    /** Resolves a song and hands the whole stream chain to the player. */
    val playTrack: (Track) -> Unit = { track ->
        busy = true
        note = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching { track to InnerTube.resolve(track.videoId) }
            }
            busy = false
            outcome.onSuccess { (resolved, resolution) -> Playback.start(context, resolved, resolution) }
            outcome.onFailure { note = it.message ?: "ما قدرتش نشغّل" }
        }
    }

    /** A home card: a song plays, a playlist or album plays its first song. */
    val playCard: (Card) -> Unit = { card ->
        busy = true
        note = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    val track = if (card.videoId != null) {
                        Track(card.videoId, card.title, card.subtitle, "", card.art)
                    } else {
                        val id = card.browseId ?: throw PlaybackRefused("هاد الكارت ما عندوش تشغيل")
                        InnerTube.songsOf(id).firstOrNull()
                            ?: throw PlaybackRefused("ما لقيتش شي أغنية فهاد القائمة")
                    }
                    track to InnerTube.resolve(track.videoId)
                }
            }
            busy = false
            outcome.onSuccess { (track, resolution) -> Playback.start(context, track, resolution) }
            outcome.onFailure { note = it.message ?: "ما قدرتش نشغّل" }
        }
    }

    val install: () -> Unit = {
        val info = update
        if (info != null) {
            updatePercent = 0
            scope.launch {
                val file = withContext(Dispatchers.IO) {
                    Update.download(context, info.apkUrl) { percent -> updatePercent = percent }
                }
                updatePercent = null
                if (file != null) Update.install(context, file) else note = "ما قدرتش نحمّل التحديث"
            }
        }
    }

    val current = Playback.current

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.statusBarsPadding().padding(horizontal = 16.dp)) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "ترنّم",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (tab == Tab.Search) {
                    Spacer(Modifier.height(10.dp))
                    TarannumField(query, { query = it }, stringResource(R.string.search_hint))
                }
                val pending = update
                if (pending != null) {
                    Spacer(Modifier.height(10.dp))
                    UpdateRow(pending.version, updatePercent, install)
                }
            }
            Spacer(Modifier.height(8.dp))
            when (tab) {
                Tab.Home -> HomeBody(shelves, loadingHome, busy, note, playCard)
                Tab.Search -> SearchBody(query, results, searching || busy, note, playTrack)
                Tab.Player -> PlayerBody(current, note, context)
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (current != null && tab != Tab.Player) {
                MiniPlayer(current) { tab = Tab.Player }
                Spacer(Modifier.height(8.dp))
            }
            FloatingBar(tab) { tab = it }
        }
    }
}

@Composable
private fun HomeBody(
    shelves: List<Shelf>,
    loading: Boolean,
    busy: Boolean,
    note: String?,
    onCard: (Card) -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        when {
            loading || busy -> Box(
                modifier = Modifier.fillMaxSize().padding(bottom = 150.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Tokens.Red, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
            shelves.isEmpty() -> Note(note ?: "ما لقيتش شي حاجة فالرئيسية دابا")
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 160.dp)) {
                shelves.forEach { shelf ->
                    item(key = shelf.title) {
                        Text(
                            text = shelf.title,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 22.dp, top = 14.dp, bottom = 10.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(shelf.cards) { card ->
                                CardItem(card) { onCard(card) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardItem(card: Card, onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(132.dp).clickable { onClick() }
    ) {
        Artwork(card.art, 132.dp, 16.dp)
        Spacer(Modifier.height(8.dp))
        Text(
            text = card.title,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (card.subtitle.isNotEmpty()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = card.subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SearchBody(
    query: String,
    results: List<Track>,
    busy: Boolean,
    note: String?,
    play: (Track) -> Unit
) {
    Box(Modifier.fillMaxSize()) {
        when {
            busy -> Box(
                modifier = Modifier.fillMaxSize().padding(bottom = 150.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = Tokens.Red, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
            note != null -> Note(note)
            results.isEmpty() -> Note(if (query.isBlank()) stringResource(R.string.empty_hint) else null)
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 160.dp)) {
                item {
                    TarannumCard {
                        results.forEachIndexed { index, track ->
                            TrackRow(track) { play(track) }
                            if (index != results.lastIndex) RowDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerBody(track: Track?, note: String?, context: android.content.Context) {
    if (track == null) {
        Note(note ?: stringResource(R.string.nothing_playing))
        return
    }
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var scrub by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(track) {
        while (true) {
            position = Playback.positionMs()
            duration = Playback.durationMs()
            delay(400)
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(18.dp))
        Artwork(track.art, 236.dp, 26.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            text = track.title,
            fontSize = 19.sp,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = track.artist,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(14.dp))
        // What the player is doing, in one small block: the stream it is on, and the last error.
        val status = Playback.status
        val problem = Playback.problem
        if (status != null) {
            Text(
                text = status,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (problem != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = problem,
                fontSize = 11.sp,
                color = Tokens.Red,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Pill("جرّب من جديد", filled = false) { Playback.retry(context) }
        }
        Spacer(Modifier.weight(1f))
        val fraction = scrub ?: if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        Slider(
            value = fraction,
            onValueChange = { scrub = it },
            onValueChangeFinished = {
                val target = scrub
                if (target != null && duration > 0L) Playback.seekTo(context, (target * duration).toLong())
                scrub = null
            },
            colors = SliderDefaults.colors(
                thumbColor = Tokens.Red,
                activeTrackColor = Tokens.Red,
                inactiveTrackColor = Tokens.FieldDark
            )
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(formatTime(duration), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Tokens.Red)
                .clickable { Playback.toggle(context) },
            contentAlignment = Alignment.Center
        ) {
            if (Playback.playing) PauseIcon(26.dp) else PlayIcon(26.dp)
        }
        Spacer(Modifier.height(92.dp))
    }
}

@Composable
private fun MiniPlayer(track: Track, onOpen: () -> Unit) {
    val context = LocalContext.current
    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    LaunchedEffect(track) {
        while (true) {
            position = Playback.positionMs()
            duration = Playback.durationMs()
            delay(400)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Tokens.FloatDark)
            .clickable { onOpen() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Artwork(track.art, 40.dp, 9.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (track.artist.isNotEmpty()) track.artist else track.duration,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            CircleControlButton(size = 36.dp, backgroundAlpha = 0f, onClick = { Playback.toggle(context) }) {
                if (Playback.playing) PauseIcon(20.dp) else PlayIcon(20.dp)
            }
        }
        Box(Modifier.fillMaxWidth().height(2.dp).background(Tokens.FieldDark)) {
            val fraction = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(Tokens.Red))
        }
    }
}

@Composable
private fun FloatingBar(tab: Tab, onSelect: (Tab) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(28.dp))
            .background(Tokens.FloatDark)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BarItem("الرئيسية", tab == Tab.Home) { onSelect(Tab.Home) }
        BarItem(stringResource(R.string.tab_search), tab == Tab.Search) { onSelect(Tab.Search) }
        BarItem(stringResource(R.string.tab_player), tab == Tab.Player) { onSelect(Tab.Player) }
    }
}

@Composable
private fun BarItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun UpdateRow(version: String, percent: Int?, install: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Tokens.Green.copy(alpha = 0.16f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.update_ready) + " " + version,
            fontSize = 14.sp,
            color = Tokens.Green,
            modifier = Modifier.weight(1f)
        )
        if (percent == null) {
            Pill(stringResource(R.string.update_action), onClick = install)
        } else {
            Text(
                text = stringResource(R.string.update_downloading) + " " + percent + "%",
                fontSize = 13.sp,
                color = Tokens.Green
            )
        }
    }
}

@Composable
private fun TrackRow(track: Track, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Artwork(track.art, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (track.artist.isNotEmpty()) {
                Text(
                    text = track.artist,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(track.duration, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Note(text: String?) {
    Box(
        modifier = Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 34.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        if (text != null) {
            Text(
                text = text,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
