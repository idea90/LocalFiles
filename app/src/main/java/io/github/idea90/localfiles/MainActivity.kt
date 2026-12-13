package io.github.idea90.localfiles

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import io.github.idea90.localfiles.music.MusicPlayer
import io.github.idea90.localfiles.ui.LocalFilesApp
import io.github.idea90.localfiles.ui.LocalFilesTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handle(intent)
        setContent {
            LocalFilesTheme {
                LocalFilesApp(vm, onExit = { finish() })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra(EXTRA_OPEN_MUSIC, false)) {
            intent.removeExtra(EXTRA_OPEN_MUSIC)
            if (vm.stack.lastOrNull() != Screen.Music) vm.push(Screen.Music)
            return
        }
        val data = intent.data
        if (intent.action == Intent.ACTION_VIEW && data != null) vm.openExternal(data, intent.type)
    }

    override fun onStart() {
        super.onStart()
        MusicPlayer.attach(this)
    }

    override fun onStop() {
        MusicPlayer.detach()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        vm.updateAccess()
    }

    companion object {
        const val EXTRA_OPEN_MUSIC = "open_music"
    }
}
