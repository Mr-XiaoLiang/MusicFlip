package com.lollipop.auditory

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.lollipop.auditory.audio.AudioControllerDelegate
import com.lollipop.auditory.audio.LocalAudioController
import com.lollipop.auditory.base.AuditoryBasicActivity
import com.lollipop.auditory.library.LocalLibraryRegistry
import com.lollipop.auditory.library.LibraryRegistry
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.asVideoTrack
import com.lollipop.auditory.model.LocalAudioViewModel
import com.lollipop.auditory.model.ViewModelGroup
import com.lollipop.auditory.page.MusicFlipNavHost
import com.lollipop.auditory.page.PermissionPage
import com.lollipop.auditory.player.audio.AudioOutputMonitor
import com.lollipop.auditory.player.audio.LocalAudioOutputMonitor
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlayerStateRepository
import com.lollipop.auditory.player.ui.PlayerSheet
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.state.VideoRepository
import com.lollipop.auditory.tool.LocalPermissionLauncher
import com.lollipop.auditory.tool.PermissionLauncher
import com.lollipop.auditory.ui.MediaFlowTheme

class MainActivity : AuditoryBasicActivity() {

    private val permissionLauncher by lazy {
        PermissionLauncher(this, ::onPermissionResult)
    }

    private val audioController by lazy {
        AudioControllerDelegate(this)
    }

    private val model = ViewModelGroup(this)

    private val audioOutputMonitor by lazy { AudioOutputMonitor(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionLauncher.onCreate()
        setContent {
            val registry = remember { LibraryRegistry() }
            MediaFlowTheme {
                CompositionLocalProvider(
                    LocalAudioViewModel provides model.audio,
                    LocalPermissionLauncher provides permissionLauncher.delegate,
                    LocalAudioController provides audioController.controller,
                    LocalPlayerController provides audioController.controller,
                    LocalLibraryRegistry provides registry,
                    LocalAudioOutputMonitor provides audioOutputMonitor,
                ) {
                    Content()
                }
            }
        }
    }

    private fun onPermissionResult(stateMap: PermissionLauncher.StateMap) {
        if (PermissionLauncher.Permission.ReadMedia.isGranted(stateMap) && model.audio.songs.value.isEmpty()) {
            model.audio.refresh(this)
        }
    }

    @Composable
    private fun Content() {
        val permissionState by LocalPermissionLauncher.current.isAllGranted
        if (!permissionState) {
            PermissionPage(PaddingValues())
            return
        }
        val songs by AudioRepository.audioList.collectAsStateWithLifecycle()
        val videos by VideoRepository.videos.collectAsStateWithLifecycle()
        val localLibrary = LocalLibraryRegistry.current.get("local")
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.runtime.LaunchedEffect(Unit) {
            VideoRepository.refresh(context.applicationContext)
        }
        androidx.compose.runtime.LaunchedEffect(songs, videos, localLibrary) {
            val nextQueue = localLibrary?.queue(
                com.lollipop.auditory.library.QueueRequest("local", "all")
            ) ?: PlayQueue("local/all", "Local")
            PlayerStateRepository.publishCatalog(
                nextQueue.tracks + videos.map { it.asVideoTrack() }
            )
        }
        val navController = rememberNavController()
        val statusBarTop = androidx.compose.foundation.layout.WindowInsets.statusBars
            .asPaddingValues()
            .calculateTopPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            PlayerSheet { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = statusBarTop)
                ) {
                    MusicFlipNavHost(navController = navController, innerPadding = innerPadding)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        audioOutputMonitor.start()
        audioController.onStart()
    }

    override fun onResume() {
        super.onResume()
        permissionLauncher.onResume()
    }

    override fun onStop() {
        super.onStop()
        audioOutputMonitor.stop()
        audioController.onStop()
    }

}
