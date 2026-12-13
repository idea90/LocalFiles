package io.github.idea90.localfiles.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.idea90.localfiles.AppViewModel
import io.github.idea90.localfiles.Screen
import io.github.idea90.localfiles.music.MusicPlayer

/** The bar at the bottom of the browsing screens: Home, Files and Music. */
@Composable
fun BottomNav(vm: AppViewModel) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
        NavigationBar(containerColor = MaterialTheme.colorScheme.background, tonalElevation = 0.dp) {
            val colors = NavigationBarItemDefaults.colors(
                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val tab = vm.tab
            NavItem(tab == AppViewModel.Tab.Home, AppIcons.HomeOutline, "Home", colors) { vm.goHome() }
            NavItem(tab == AppViewModel.Tab.Files, AppIcons.FolderOutline, "Files", colors) { vm.openFilesTab() }
            NavItem(tab == AppViewModel.Tab.Music, AppIcons.Music, "Music", colors) { vm.openMusicTab() }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    selected: Boolean,
    icon: ImageVector,
    label: String,
    colors: androidx.compose.material3.NavigationBarItemColors,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(icon, null) },
        label = { Text(label, fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal) },
        colors = colors,
    )
}

/** Small card with the current song, shown above the bottom bar while music is loaded. */
@Composable
fun MiniPlayer(vm: AppViewModel) {
    if (!MusicPlayer.hasMedia) return
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { vm.push(Screen.Music) }.padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val art = MusicPlayer.artwork
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) {
                    Image(art, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Icon(AppIcons.Music, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(MusicPlayer.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
                if (MusicPlayer.artist.isNotEmpty()) {
                    Text(
                        MusicPlayer.artist,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = { MusicPlayer.next() }) { Icon(AppIcons.Next, "Next") }
            FilledIconButton(onClick = { MusicPlayer.togglePlay() }) {
                Icon(if (MusicPlayer.isPlaying) AppIcons.Pause else AppIcons.Play, if (MusicPlayer.isPlaying) "Pause" else "Play")
            }
        }
    }
}
