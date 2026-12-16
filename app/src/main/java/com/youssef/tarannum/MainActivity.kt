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

private enum class Tab { Search, Player }

@Composable
private fun Home() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(Tab.Search) }
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searchNote by remember { mutableStateOf<String?>(null) }
    var playerNote by remember { mutableStateOf<String?>(null) }
    var update by remember { mutableStateOf<Update.Info?>(null) }
    var updatePercent by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val info = withContext(Dispatchers.IO) { Update.latest() }
        if (info != null && Versions.isNewer(info.version, BuildConfig.VERSION_NAME)) update = info
    }

    LaunchedEffect(query) {
        val text = query.trim()
        if (text.length < 2) {
            results = emptyList()
            searchNote = null
            searching = false
            return@LaunchedEffect
        }
        delay(350)
        searching = true
        searchNote = null
        val outcome = withContext(Dispatchers.IO) { runCatching { InnerTube.search(text) } }
        searching = false
        outcome.onSuccess { results = it }
        outcome.onFailure {
            results = emptyList()
            searchNote = it.message ?: "ما قدرتش نقلب"
        }
    }

    val play: (Track) -> Unit = { track ->
        busy = true
        playerNote = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) { runCatching { InnerTube.audio(track.videoId) } }
            busy = false
            outcome.onSuccess { Playback.start(context, track, it) }
            outcome.onFailure { playerNote = it.message ?: "ما قدرتش نشغّل" }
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
                if (file != null) Update.install(context, file) else playerNote = "ما قدرتش نحمّل التحديث"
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
                Spacer(Modifier.height(10.dp))
                TarannumField(query, { query = it }, stringResource(R.string.search_hint))
                val pending = update
                if (pending != null) {
                    Spacer(Modifier.height(10.dp))
                    UpdateRow(pending.version, updatePercent, install)
                }
            }
            Spacer(Modifier.height(12.dp))
            when (tab) {
                Tab.Search -> SearchBody(query, results, searching || busy, searchNote ?: playerNote, play)
                Tab.Player -> PlayerBody(current, playerNote, play)
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (current != null && tab == Tab.Search) {
                MiniPlayer(current) { tab = Tab.Player }
                Spacer(Modifier.height(8.dp))
            }
            FloatingBar(tab) { tab = it }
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
                CircularProgressIndicator(
                    color = Tokens.Red,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(22.dp)
                )
            }
            note != null -> Note(note)
            results.isEmpty() -> Note(
                if (query.isBlank()) stringResource(R.string.empty_hint) else null
            )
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
private fun PlayerBody(track: Track?, note: String?, play: (Track) -> Unit) {
    if (track == null) {
        Note(note ?: stringResource(R.string.nothing_playing))
        return
    }
    val context = LocalContext.current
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
        Spacer(Modifier.height(24.dp))
        Artwork(track.art, 268.dp, 26.dp)
        Spacer(Modifier.height(26.dp))
        Text(
            text = track.title,
            fontSize = 21.sp,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = track.artist,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.weight(1f))
        val fraction = scrub ?: if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
        Slider(
            value = fraction,
            onValueChange = { scrub = it },
            onValueChangeFinished = {
                val target = scrub
                if (target != null && duration > 0L) Playback.player(context).seekTo((target * duration).toLong())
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
        Spacer(Modifier.height(16.dp))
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
        if (note != null) {
            Spacer(Modifier.height(12.dp))
            Text(note, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(96.dp))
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
            .padding(horizontal = 22.dp, vertical = 10.dp)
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
