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
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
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
        if (action == TrackAction.ADD_TO_PLAYLIST) {
            pendingAddToPlaylist = track
        } else {
            val index = queue.tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            performTrackAction(action, track, queue, index, controller)
        }
    }
}

@Composable
fun rememberTrackInteractionState(): TrackInteractionState = remember { TrackInteractionState() }

@Composable
fun TrackInteractionState.Render() {
    pendingAddToPlaylist?.let { track ->
        AddToPlaylistDialog(track = track, onDismiss = { pendingAddToPlaylist = null })
    }
}

enum class TrackAction {
    PLAY,
    PLAY_NEXT,
    ADD_TO_QUEUE,
    ADD_TO_PLAYLIST,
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
        TrackAction.ADD_TO_PLAYLIST -> Unit
    }
}

@Composable
fun TrackActionMenuItems(onAction: (TrackAction) -> Unit) {
    val labels = listOf(
        TrackAction.PLAY to stringResource(R.string.menu_play_now),
        TrackAction.PLAY_NEXT to stringResource(R.string.menu_play_next),
        TrackAction.ADD_TO_QUEUE to stringResource(R.string.menu_add_to_queue),
        TrackAction.ADD_TO_PLAYLIST to stringResource(R.string.menu_add_to_playlist),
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
            onClick = { onAction(action) },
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
