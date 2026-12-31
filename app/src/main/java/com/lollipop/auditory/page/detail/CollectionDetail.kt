package com.lollipop.auditory.page.detail

import com.lollipop.auditory.player.state.currentTrackIdState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.library.LocalLibraryRegistry
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.QueueRequest
import com.lollipop.auditory.player.state.LocalPlayerController

/** 通用分类/智能歌单详情：按 MusicLibrary 契约解析队列并复用统一曲目列表。 */
@Composable
fun CollectionDetail(
    innerPadding: PaddingValues,
    navController: NavController,
    sourceId: String,
    collectionType: String,
    collectionId: String,
) {
    val registry = LocalLibraryRegistry.current
    val controller = LocalPlayerController.current
    val currentTrackId by controller.currentTrackIdState()
    var queue by remember { mutableStateOf<PlayQueue?>(null) }
    LaunchedEffect(sourceId, collectionType, collectionId, registry) {
        queue = registry.get(sourceId)?.queue(QueueRequest(sourceId, collectionType, collectionId))
    }
    val resolved = queue
    TrackListColumn(
        innerPadding = innerPadding,
        title = resolved?.title ?: stringResource(R.string.section_smart_playlists),
        subtitle = resolved?.subtitle.orEmpty(),
        navController = navController,
        queue = resolved ?: PlayQueue("collection/$sourceId/$collectionId", ""),
        currentTrackId = currentTrackId,
        controller = controller,
    )
}
