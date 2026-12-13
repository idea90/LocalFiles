package io.github.idea90.localfiles.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import io.github.idea90.localfiles.AppViewModel
import io.github.idea90.localfiles.data.Names
import io.github.idea90.localfiles.music.MusicPlayer
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(vm: AppViewModel) {
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val c = MusicPlayer.controller

    LaunchedEffect(c) {
        while (c != null) {
            if (!dragging) position = c.currentPosition
            duration = c.duration.let { if (it == C.TIME_UNSET) 0L else it }
            delay(400)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.pop() }) { Icon(Icons.Default.KeyboardArrowDown, "Close player", Modifier.size(28.dp)) }
            Text(
                "Now playing",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.size(48.dp))
        }
        if (!MusicPlayer.hasMedia) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (c == null) "Loading…" else "Nothing is playing", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Column
        }
        val queueState = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize(), state = queueState, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 32.dp)) {
                    Spacer(Modifier.height(12.dp))
                    val art = MusicPlayer.artwork
                    Box(
                        Modifier.fillMaxWidth(0.86f).aspectRatio(1f).align(Alignment.CenterHorizontally)
                            .clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (art != null) {
                            Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Icon(AppIcons.Music, null, Modifier.size(96.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(
                        MusicPlayer.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (MusicPlayer.artist.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            MusicPlayer.artist,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    val total = duration.coerceAtLeast(1L)
                    Slider(
                        value = if (dragging) dragValue else (position.toFloat() / total).coerceIn(0f, 1f),
                        onValueChange = {
                            dragging = true
                            dragValue = it
                        },
                        onValueChangeFinished = {
                            MusicPlayer.seekTo((dragValue * total).toLong())
                            position = (dragValue * total).toLong()
                            dragging = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth()) {
                        val shownPos = if (dragging) (dragValue * total).toLong() else position
                        Text(Names.time(shownPos), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.weight(1f))
                        Text(Names.time(duration), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val on = MaterialTheme.colorScheme.primary
                        val off = MaterialTheme.colorScheme.onSurfaceVariant
                        IconButton(onClick = { MusicPlayer.toggleShuffle() }) {
                            Icon(AppIcons.Shuffle, if (MusicPlayer.shuffle) "Shuffle on" else "Shuffle off", tint = if (MusicPlayer.shuffle) on else off)
                        }
                        IconButton(onClick = { MusicPlayer.previous() }, modifier = Modifier.size(56.dp)) {
                            Icon(AppIcons.Previous, "Previous", Modifier.size(32.dp))
                        }
                        FilledIconButton(
                            onClick = { MusicPlayer.togglePlay() },
                            modifier = Modifier.size(76.dp),
                            shape = RoundedCornerShape(26.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(),
                        ) {
                            Icon(
                                if (MusicPlayer.isPlaying) AppIcons.Pause else AppIcons.Play,
                                if (MusicPlayer.isPlaying) "Pause" else "Play",
                                Modifier.size(34.dp),
                            )
                        }
                        IconButton(onClick = { MusicPlayer.next() }, modifier = Modifier.size(56.dp)) {
                            Icon(AppIcons.Next, "Next", Modifier.size(32.dp))
                        }
                        IconButton(onClick = { MusicPlayer.cycleRepeat() }) {
                            val r = MusicPlayer.repeat
                            Icon(
                                if (r == Player.REPEAT_MODE_ONE) AppIcons.RepeatOne else AppIcons.Repeat,
                                when (r) {
                                    Player.REPEAT_MODE_ALL -> "Repeat all"
                                    Player.REPEAT_MODE_ONE -> "Repeat one"
                                    else -> "Repeat off"
                                },
                                tint = if (r == Player.REPEAT_MODE_OFF) off else on,
                            )
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
            if (MusicPlayer.count > 1) {
                item {
                    Text(
                        "Up next  ·  ${MusicPlayer.count} songs",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp),
                    )
                }
                val version = MusicPlayer.queueVersion
                items(MusicPlayer.count, key = { "$version:$it" }) { i ->
                    val current = i == MusicPlayer.index
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { MusicPlayer.playAt(i) }
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (current) {
                                Icon(AppIcons.Music, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            MusicPlayer.titleAt(i),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
