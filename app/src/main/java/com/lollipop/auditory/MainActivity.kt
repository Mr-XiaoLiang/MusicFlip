package com.lollipop.auditory

import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.lollipop.auditory.audio.AudioControllerDelegate
import com.lollipop.auditory.audio.LocalAudioController
import com.lollipop.auditory.base.AuditoryBasicActivity
import com.lollipop.auditory.data.store.AppLanguage
import com.lollipop.auditory.data.store.AppLocaleResolver
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.LibraryRegistry
import com.lollipop.auditory.library.LocalLibraryRegistry
import com.lollipop.auditory.model.LocalAudioViewModel
import com.lollipop.auditory.model.ViewModelGroup
import com.lollipop.auditory.page.MusicFlipNavHost
import com.lollipop.auditory.page.PermissionPage
import com.lollipop.auditory.player.audio.AudioOutputMonitor
import com.lollipop.auditory.player.audio.LocalAudioOutputMonitor
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.ui.PlayerSheet
import com.lollipop.auditory.state.LibraryBootstrap
import com.lollipop.auditory.tool.LocalPermissionLauncher
import com.lollipop.auditory.tool.PermissionLauncher
import com.lollipop.auditory.ui.MediaFlowTheme
import kotlinx.coroutines.launch

class MainActivity : AuditoryBasicActivity() {

    private val permissionLauncher by lazy {
        PermissionLauncher(this, ::onPermissionResult)
    }

    private val audioController by lazy {
        AudioControllerDelegate(this)
    }

    private val model = ViewModelGroup(this)

    private val audioOutputMonitor by lazy { AudioOutputMonitor(this) }

    private val observerHandler = Handler(Looper.getMainLooper())
    private val rescanRunnable = Runnable {
        LibraryBootstrap.requestRefreshIfPermitted(applicationContext)
    }
    private var mediaObserver: ContentObserver? = null
    private var lastPermissionSignature: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionLauncher.onCreate()
        setContent {
            val language by AppContainer.get().locale.language
                .collectAsStateWithLifecycle(initialValue = AppLanguage.SYSTEM)
            val baseContext = LocalContext.current
            val localizedContext = remember(baseContext, language) {
                AppLocaleResolver.wrap(baseContext, language)
            }
            val localizedConfiguration = remember(localizedContext) {
                localizedContext.resources.configuration
            }
            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfiguration,
                LocalResources provides localizedContext.resources,
                LocalActivityResultRegistryOwner provides this@MainActivity,
            ) {
                val registry = remember(localizedContext) { LibraryRegistry(localizedContext) }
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
    }

    private fun onPermissionResult(stateMap: PermissionLauncher.StateMap) {
        val signature = listOf(
            PermissionLauncher.Permission.ReadMedia,
            PermissionLauncher.Permission.ReadVideo,
            PermissionLauncher.Permission.Notification,
        ).joinToString(",") { permission -> permission.isGranted(stateMap).toString() }
        val previous = lastPermissionSignature
        lastPermissionSignature = signature
        when {
            previous == null -> LibraryBootstrap.ensureLoadedIfPermitted(applicationContext)
            previous != signature -> LibraryBootstrap.requestRefreshIfPermitted(applicationContext)
        }
    }

    @Composable
    private fun Content() {
        val audioGranted by LocalPermissionLauncher.current.isAudioGranted
        if (!audioGranted) {
            PermissionPage(PaddingValues())
            return
        }
        val navController = rememberNavController()
        val statusBarTop = WindowInsets.statusBars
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
        if (mediaObserver == null) {
            val observer = object : ContentObserver(observerHandler) {
                override fun onChange(selfChange: Boolean) {
                    observerHandler.removeCallbacks(rescanRunnable)
                    observerHandler.postDelayed(rescanRunnable, 600L)
                }
            }
            mediaObserver = observer
            runCatching {
                contentResolver.registerContentObserver(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer,
                )
                contentResolver.registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        permissionLauncher.onResume()
    }

    override fun onStop() {
        super.onStop()
        mediaObserver?.let { runCatching { contentResolver.unregisterContentObserver(it) } }
        mediaObserver = null
        observerHandler.removeCallbacks(rescanRunnable)
        audioOutputMonitor.stop()
        audioController.onStop()
    }

}
