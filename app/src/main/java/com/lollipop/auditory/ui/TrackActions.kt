package com.lollipop.auditory.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import com.lollipop.auditory.R
import com.lollipop.auditory.data.ExternalActions
import com.lollipop.auditory.data.RingtoneResult
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.MusicLibrary
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.state.EnqueuePosition
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.player.state.PlayerController
import com.lollipop.auditory.player.state.TrackClickResolver
import kotlinx.coroutines.launch

class TrackInteractionState {
    var pendingMenu by mutableStateOf<Pair<Track, PlayQueue>?>(null)
        internal set
    var pendingAddToPlaylist by mutableStateOf<Track?>(null)
        internal set
    var pendingEditTags by mutableStateOf<Track?>(null)
        internal set

    fun onClick(
        queue: PlayQueue,
        index: Int,
        controller: PlayerController,
        policy: TrackClickPolicy,
        currentTrackId: String?,
        hasActiveQueue: Boolean,
    ) {
        controller.send(
            TrackClickResolver.resolveClick(policy, queue, index, currentTrackId, hasActiveQueue),
        )
    }

    fun onLongClick(track: Track, queue: PlayQueue) {
        pendingMenu = track to queue
    }

    fun onDismissMenu() {
        pendingMenu = null
    }

    fun handleAction(action: TrackAction, controller: PlayerController) {
        val pending = pendingMenu ?: return
        onDismissMenu()
        val (track, queue) = pending
        handleAction(action, track, queue, controller)
    }

    /** 供卡片长按菜单直接触发动作，不依赖页面级 pendingMenu，避免同类曲目跨分区同时展开。 */
    fun handleAction(
        action: TrackAction,
        track: Track,
        queue: PlayQueue,
        controller: PlayerController,
    ) {
        when (action) {
            TrackAction.ADD_TO_PLAYLIST -> pendingAddToPlaylist = track
            TrackAction.FIND_SIMILAR -> Unit
            TrackAction.EDIT_TAGS -> pendingEditTags = track
            TrackAction.SET_RINGTONE -> {
                val context = AppContainer.get().appContext
                when (ExternalActions.setRingtone(context, track)) {
                    RingtoneResult.OK -> showToast(context, R.string.ringtone_set_success)
                    RingtoneResult.NEEDS_WRITE_SETTINGS -> {
                        showToast(context, R.string.ringtone_write_settings_prompt)
                        ExternalActions.requestWriteSettings(context)
                    }
                    RingtoneResult.FAILED -> showToast(context, R.string.ringtone_set_failed)
                }
            }
            TrackAction.SHARE -> {
                if (!ExternalActions.share(AppContainer.get().appContext, track)) {
                    showToast(AppContainer.get().appContext, R.string.action_unavailable)
                }
            }
            TrackAction.OPEN_WITH -> {
                if (!ExternalActions.openWith(AppContainer.get().appContext, track)) {
                    showToast(AppContainer.get().appContext, R.string.action_unavailable)
                }
            }
            TrackAction.TOGGLE_FAVORITE -> {
                AppContainer.appScope.launch {
                    AppContainer.get().favoriteRepository.toggle(track)
                }
            }
            else -> {
                val index = queue.tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                performTrackAction(action, track, queue, index, controller)
            }
        }
    }
}

private fun showToast(context: android.content.Context, messageRes: Int) {
    android.widget.Toast.makeText(context, context.getString(messageRes), android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
fun rememberTrackInteractionState(): TrackInteractionState = remember { TrackInteractionState() }

@Composable
fun TrackInteractionState.Render() {
    pendingAddToPlaylist?.let { track ->
        AddToPlaylistDialog(track = track, onDismiss = { pendingAddToPlaylist = null })
    }
    pendingEditTags?.let { track ->
        TagEditDialog(track = track, onDismiss = { pendingEditTags = null })
    }
}

enum class TrackAction {
    PLAY,
    PLAY_NEXT,
    ADD_TO_QUEUE,
    ADD_TO_PLAYLIST,
    TOGGLE_FAVORITE,
    FIND_SIMILAR,
    EDIT_TAGS,
    SET_RINGTONE,
    SHARE,
    OPEN_WITH,
}

/** 长按曲目后的显式动作，覆盖默认点击策略。 */
fun performTrackAction(
    action: TrackAction,
    track: Track,
    queue: PlayQueue,
    index: Int,
    controller: PlayerController,
) {
    when (action) {
        TrackAction.PLAY -> controller.send(PlayerCommand.Play(queue, index))
        TrackAction.PLAY_NEXT -> controller.send(PlayerCommand.Enqueue(track, EnqueuePosition.NEXT))
        TrackAction.ADD_TO_QUEUE -> controller.send(PlayerCommand.Enqueue(track, EnqueuePosition.END))
        TrackAction.ADD_TO_PLAYLIST, TrackAction.TOGGLE_FAVORITE, TrackAction.FIND_SIMILAR,
        TrackAction.EDIT_TAGS, TrackAction.SET_RINGTONE, TrackAction.SHARE, TrackAction.OPEN_WITH,
        -> Unit
    }
}

/** 订阅单曲收藏状态，供菜单与播放页展示当前状态。 */
@Composable
fun rememberFavoriteState(trackId: String): Boolean {
    val favoriteIds by AppContainer.get().favoriteRepository.observeAll()
        .map { records -> records.mapTo(HashSet()) { it.track.id } }
        .collectAsStateWithLifecycle(emptySet())
    return trackId in favoriteIds
}

@Composable
fun TrackActionMenuItems(
    track: Track,
    onDismiss: () -> Unit = {},
    onFindSimilar: (() -> Unit)? = null,
    onAction: (TrackAction) -> Unit,
) {
    val isFavorite = rememberFavoriteState(track.id)
    val labels = mutableListOf<Pair<TrackAction, String>>()
    labels.add(TrackAction.PLAY to stringResource(R.string.menu_play_now))
    labels.add(TrackAction.PLAY_NEXT to stringResource(R.string.menu_play_next))
    labels.add(TrackAction.ADD_TO_QUEUE to stringResource(R.string.menu_add_to_queue))
    labels.add(TrackAction.ADD_TO_PLAYLIST to stringResource(R.string.menu_add_to_playlist))
    labels.add(
        TrackAction.TOGGLE_FAVORITE to stringResource(
            if (isFavorite) R.string.menu_remove_from_favorites else R.string.menu_add_to_favorites,
        )
    )
    labels.forEachIndexed { index, (action, label) ->
        if (index > 0) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
        }
        DropdownMenuItem(
            text = {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            onClick = {
                onDismiss()
                onAction(action)
            },
        )
    }
    if (ExternalActions.supportsFileActions(track)) {
        listOf(
            TrackAction.EDIT_TAGS to stringResource(R.string.menu_edit_tags),
            TrackAction.SET_RINGTONE to stringResource(R.string.menu_set_ringtone),
            TrackAction.SHARE to stringResource(R.string.menu_share),
            TrackAction.OPEN_WITH to stringResource(R.string.menu_open_with),
        ).forEach { (action, label) ->
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
            DropdownMenuItem(
                text = {
                    Text(
                        text = label,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = {
                    onDismiss()
                    onAction(action)
                },
            )
        }
    }
    if (onFindSimilar != null) {
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(R.string.menu_find_similar),
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            onClick = {
                onDismiss()
                onFindSimilar()
            },
        )
    }
}

/** 合集方块（专辑、歌手、歌单）一致的长按动作：立即播放整组或追加到队尾。 */
@Composable
fun CollectionActionMenuItems(
    tracks: List<Track>,
    controller: PlayerController,
    onDismiss: () -> Unit = {},
    onFindSimilar: (() -> Unit)? = null,
) {
    if (tracks.isEmpty() && onFindSimilar == null) return
    val labels = mutableListOf<Pair<String, () -> Unit>>()
    if (tracks.isNotEmpty()) {
        labels.add(stringResource(R.string.menu_play_now) to {
            controller.send(PlayerCommand.Play(PlayQueue("collection/action", "", tracks = tracks), 0))
        })
        labels.add(stringResource(R.string.menu_add_to_queue) to {
            controller.send(PlayerCommand.EnqueueTracks(tracks, EnqueuePosition.END))
        })
    }
    labels.forEachIndexed { index, (label, action) ->
        if (index > 0) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
        }
        DropdownMenuItem(
            text = {
                Text(
                    text = label,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            onClick = {
                onDismiss()
                action()
            },
        )
    }
    if (onFindSimilar != null) {
        if (labels.isNotEmpty()) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
        }
        DropdownMenuItem(
            text = {
                Text(
                    text = stringResource(R.string.menu_find_similar),
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            onClick = {
                onDismiss()
                onFindSimilar()
            },
        )
    }
}

/** 分类/智能歌单方块的统一长按动作：按 MusicLibrary 契约解析队列后播放或追加。 */
@Composable
fun LibraryGroupActionMenuItems(
    group: com.lollipop.auditory.library.LibraryGroup,
    library: MusicLibrary,
    controller: PlayerController,
    onDismiss: () -> Unit = {},
) {
    val labels = listOf(
        stringResource(R.string.menu_play_now) to { queue: PlayQueue ->
            controller.send(PlayerCommand.Play(queue, 0))
        },
        stringResource(R.string.menu_add_to_queue) to { queue: PlayQueue ->
            controller.send(PlayerCommand.EnqueueTracks(queue.tracks, EnqueuePosition.END))
        },
    )
    labels.forEachIndexed { index, (label, action) ->
        if (index > 0) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
        }
        DropdownMenuItem(
            text = {
                Text(label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            },
            onClick = {
                onDismiss()
                AppContainer.appScope.launch {
                    val queue = library.queue(group.request)
                    action(queue)
                }
            },
        )
    }
}

@Composable
fun AddToPlaylistDialog(
    track: Track,
    onDismiss: () -> Unit,
) {
    val repository = AppContainer.get().playlistRepository
    val playlists by repository.observeAll().collectAsStateWithLifecycle(emptyList())
    var newName by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.playlist_dialog_title), color = MaterialTheme.colorScheme.onSurface) },
        text = {
            Column {
                if (playlists.isEmpty()) {
                    Text(
                        text = stringResource(R.string.playlist_dialog_empty),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                } else {
                    Text(
                        text = stringResource(R.string.playlist_dialog_choose),
                        fontSize = 12.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(playlists, key = { it.id }) { playlist ->
                            Text(
                                text = pluralStringResource(
                                    R.plurals.playlist_choice_with_count,
                                    playlist.size,
                                    playlist.name,
                                    playlist.size,
                                ),
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        AppContainer.appScope.launch {
                                            repository.addTracks(playlist.id, listOf(track))
                                        }
                                        onDismiss()
                                    }
                                    .padding(vertical = 12.dp),
                            )
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.playlist_create),
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(6.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.playlist_name_label), color = MaterialTheme.colorScheme.onSurface) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                val name = newName.trim()
                if (name.isNotEmpty()) {
                    AppContainer.appScope.launch { repository.create(name, listOf(track)) }
                    onDismiss()
                }
            }) {
                Text(stringResource(R.string.playlist_dialog_create_and_add), color = MaterialTheme.colorScheme.onSurface)
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.onSurface)
            }
        },
    )
}
