package com.lollipop.auditory.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lollipop.auditory.R
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.data.store.SettingsStore
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.EnqueuePosition
import com.lollipop.auditory.player.state.PlayMode
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.player.state.PlayerController
import com.lollipop.auditory.player.state.PlayerState
import com.lollipop.auditory.player.state.QueuePanelEditing
import com.lollipop.auditory.state.UIStateRepository
import com.lollipop.auditory.ui.AddToPlaylistDialog
import com.lollipop.auditory.ui.LocalTrackTheme
import com.lollipop.auditory.ui.NotoVariableFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun QueuePanel(
    height: Dp,
    queue: PlayQueue,
    currentIndex: Int,
    playMode: PlayMode,
    controller: PlayerController,
    sheetState: AnchoredDraggableState<PlayerSheetAnchor>,
    scope: CoroutineScope,
    navigationBottom: Dp,
    startInset: Dp,
    endInset: Dp,
    modifier: Modifier = Modifier,
) {
    val connection = remember(sheetState, scope) {
        sheetNestedScrollConnection(sheetState, scope)
    }
    val repository = AppContainer.get().playlistRepository
    var showSave by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var showSleepMenu by remember { mutableStateOf(false) }
    val endAt by remember(controller) {
        controller.state.map { it.sleepTimerEndAt }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = 0L)
    var saveName by remember { mutableStateOf("") }
    var addTrack by remember { mutableStateOf<Track?>(null) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }
    val itemHeights = remember { mutableStateMapOf<Int, Float>() }
    val density = LocalDensity.current
    val defaultRowHeightPx = with(density) { 64.dp.toPx() }

    Box(modifier = modifier) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .requiredHeight(height)
                .shadow(elevation = 2.dp, shape = RectangleShape, clip = false)
                .background(MaterialTheme.colorScheme.background)
                .nestedScroll(connection),
            contentPadding = PaddingValues(
                top = 16.dp,
                bottom = navigationBottom + 16.dp,
            ),
        ) {
            item {
                val modeLabel = when (playMode) {
                    PlayMode.SEQUENTIAL -> stringResource(R.string.play_mode_sequential)
                    PlayMode.SHUFFLE -> stringResource(R.string.play_mode_shuffle)
                    PlayMode.REPEAT_ONE -> stringResource(R.string.play_mode_repeat_one)
                    PlayMode.REPEAT_ALL -> stringResource(R.string.play_mode_repeat_all)
                }
                val queueTitle = queue.title.ifBlank { stringResource(R.string.queue_empty_title) }
                Row(
                    modifier = Modifier.padding(horizontal = startInset + 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.queue_title_format, queueTitle),
                            fontFamily = NotoVariableFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (queue.subtitle.isNotBlank()) {
                            Text(
                                text = queue.subtitle,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                    Text(
                        text = modeLabel,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                val modes = PlayMode.entries
                                val next = modes[(modes.indexOf(playMode) + 1) % modes.size]
                                controller.send(PlayerCommand.SetPlayMode(next))
                            }
                            .padding(8.dp),
                    )
                    Box {
                        val remainingMinutes = if (endAt > System.currentTimeMillis()) {
                            ((endAt - System.currentTimeMillis()) / 60_000L).toInt().coerceAtLeast(1)
                        } else 0
                        Text(
                            text = if (remainingMinutes > 0) {
                                stringResource(R.string.sleep_timer_status, remainingMinutes)
                            } else {
                                stringResource(R.string.sleep_timer_action)
                            },
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clickable { showSleepMenu = true }
                                .padding(8.dp),
                        )
                        androidx.compose.material3.DropdownMenu(
                            expanded = showSleepMenu,
                            onDismissRequest = { showSleepMenu = false },
                        ) {
                            listOf(0L, 15L, 30L, 60L, 90L).forEachIndexed { index, minutes ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        thickness = 1.dp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                                    )
                                }
                                androidx.compose.material3.DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (minutes == 0L) {
                                                stringResource(R.string.sleep_timer_off)
                                            } else {
                                                stringResource(R.string.sleep_timer_minutes, minutes.toInt())
                                            },
                                            fontSize = 15.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    },
                                    onClick = {
                                        showSleepMenu = false
                                        controller.send(
                                            PlayerCommand.SetSleepTimer(
                                                if (minutes == 0L) 0L else System.currentTimeMillis() + minutes * 60_000L
                                            )
                                        )
                                    },
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.action_save),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clickable {
                                saveName = queue.title
                                showSave = true
                            }
                            .padding(8.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_clear),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clickable { showClearConfirm = true }
                            .padding(8.dp),
                    )
                }
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
            itemsIndexed(queue.tracks, key = { index, track -> "$index-${track.id}" }) { index, track ->
                val draggingHeight = itemHeights[draggingIndex] ?: defaultRowHeightPx
                val shiftOffset = when {
                    draggingIndex < 0 || dragTargetIndex < 0 || index == draggingIndex -> 0f
                    index in minOf(draggingIndex, dragTargetIndex)..maxOf(draggingIndex, dragTargetIndex) ->
                        if (dragTargetIndex > draggingIndex) -draggingHeight else draggingHeight
                    else -> 0f
                }
                QueueItemRow(
                    track = track,
                    index = index,
                    size = queue.tracks.size,
                    isCurrent = index == currentIndex,
                    isDragging = draggingIndex == index,
                    shiftOffsetY = shiftOffset,
                    startInset = startInset,
                    endInset = endInset,
                    onMeasured = { heightPx -> itemHeights[index] = heightPx },
                    onDragStart = {
                        draggingIndex = index
                        dragTargetIndex = index
                    },
                    onDragTarget = { target -> dragTargetIndex = target },
                    onDragEnd = { from, target ->
                        draggingIndex = -1
                        dragTargetIndex = -1
                        if (target != from) controller.send(PlayerCommand.MoveQueueItem(from, target))
                    },
                    onClick = { controller.send(PlayerCommand.PlayIndex(index)) },
                    onRemove = { controller.send(PlayerCommand.RemoveQueueItem(index)) },
                    onPlayNext = { controller.send(PlayerCommand.Enqueue(track, EnqueuePosition.NEXT)) },
                    onAddToPlaylist = { addTrack = track },
                    onToggleFavorite = {
                        AppContainer.appScope.launch { AppContainer.get().favoriteRepository.toggle(track) }
                    },
                )
            }
        }
        if (showSave) {
            AlertDialog(
                onDismissRequest = { showSave = false },
                title = { Text(stringResource(R.string.queue_save_dialog_title), color = MaterialTheme.colorScheme.onSurface) },
                text = {
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it },
                        label = { Text(stringResource(R.string.playlist_name_label), color = MaterialTheme.colorScheme.onSurface) },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        val name = saveName.trim()
                        if (name.isNotEmpty()) {
                            AppContainer.appScope.launch { repository.create(name, queue.tracks) }
                        }
                        showSave = false
                    }) {
                        Text(
                            stringResource(R.string.action_save),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSave = false }) {
                        Text(
                            stringResource(R.string.action_cancel),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                },
            )
        }
        if (showClearConfirm) {
            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                title = { Text(stringResource(R.string.queue_clear_dialog_title), color = MaterialTheme.colorScheme.onSurface) },
                text = {
                    Text(
                        text = stringResource(R.string.queue_clear_dialog_message),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showClearConfirm = false
                        controller.send(PlayerCommand.ClearQueue)
                    }) {
                        Text(
                            stringResource(R.string.action_clear),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirm = false }) {
                        Text(
                            stringResource(R.string.action_cancel),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                },
            )
        }
        addTrack?.let { track ->
            AddToPlaylistDialog(track = track, onDismiss = { addTrack = null })
        }
    }
}

internal fun sheetNestedScrollConnection(
    state: AnchoredDraggableState<PlayerSheetAnchor>,
    scope: CoroutineScope,
): NestedScrollConnection = object : NestedScrollConnection {
    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        if (source == NestedScrollSource.Drag && available.y > 0f) {
            state.dispatchRawDelta(available.y)
            return Offset(0f, available.y)
        }
        return Offset.Zero
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val targetOffset = state.anchors.positionOf(state.currentValue)
        if (state.requireOffset() != targetOffset) {
            scope.launch { state.settle(tween()) }
            return Velocity(0f, 0f)
        }
        return Velocity.Zero
    }
}

