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
internal fun QueueItemRow(
    track: Track,
    index: Int,
    size: Int,
    isCurrent: Boolean,
    isDragging: Boolean,
    shiftOffsetY: Float,
    startInset: Dp,
    endInset: Dp,
    onMeasured: (Float) -> Unit,
    onDragStart: () -> Unit,
    onDragTarget: (Int) -> Unit,
    onDragEnd: (Int, Int) -> Unit,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val density = LocalDensity.current
    val dismissThreshold = QueuePanelEditing.dismissThresholdPx(density.density)
    var swipeX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(with(density) { 64.dp.toPx() }) }
    var menuExpanded by remember { mutableStateOf(false) }
    val animatedShift by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isDragging) 0f else shiftOffsetY,
        label = "queueRowShift",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 10f else 0f)
            .onGloballyPositioned { coordinates ->
                val heightPx = coordinates.size.height.toFloat()
                if (heightPx > 0f && heightPx != rowHeightPx) {
                    rowHeightPx = heightPx
                    onMeasured(heightPx)
                }
            },
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(start = startInset, end = endInset)
                .graphicsLayer { alpha = if (swipeX < -1f) 1f else 0f },
            contentAlignment = Alignment.CenterEnd,
        ) {
            Text(
                text = stringResource(R.string.action_remove),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(end = 16.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = swipeX
                    translationY = if (isDragging) dragY else animatedShift
                }
                .background(MaterialTheme.colorScheme.background)
                .clickable(onClick = onClick)
                // 水平拖动只负责移除当前行，与外层播放面板的纵向锚点完全分离
                .pointerInput(index, dismissThreshold) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            if (total <= -dismissThreshold) onRemove()
                            swipeX = 0f
                        },
                        onDragCancel = { swipeX = 0f },
                    ) { change, dragAmount ->
                        change.consume()
                        total = (total + dragAmount).coerceAtMost(0f)
                        swipeX = total
                    }
                }
                // 长按后纵向拖动，dragY 为本行局部状态逐帧跟手；目标变化通知父级让其他行让位
                .pointerInput(index, size) {
                    var total = 0f
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            total = 0f
                            dragY = 0f
                            onDragStart()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            total += dragAmount.y
                            dragY = total
                            onDragTarget(QueuePanelEditing.targetIndex(index, total, rowHeightPx, size))
                        },
                        onDragEnd = {
                            val target = QueuePanelEditing.targetIndex(index, total, rowHeightPx, size)
                            dragY = 0f
                            onDragEnd(index, target)
                        },
                        onDragCancel = {
                            dragY = 0f
                            onDragEnd(index, index)
                        },
                    )
                }
                // 水平内边距放在 item 内部，拖拽位移不会把内容裁到列表边缘外
                .padding(start = startInset + 16.dp, end = endInset + 16.dp),
        ) {
            TrackRow(
                track = track,
                index = index,
                isCurrent = isCurrent,
                menuExpanded = menuExpanded,
                onMenuOpen = { menuExpanded = true },
                onMenuDismiss = { menuExpanded = false },
                onPlayNext = onPlayNext,
                onAddToPlaylist = onAddToPlaylist,
                onToggleFavorite = onToggleFavorite,
            )
        }
    }
}

@Composable
internal fun TrackRow(
    track: Track,
    index: Int,
    isCurrent: Boolean,
    menuExpanded: Boolean,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val isFavorite = com.lollipop.auditory.ui.rememberFavoriteState(track.id)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${index + 1}. ${track.displayName}",
                    fontSize = 16.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (isCurrent) {
                        stringResource(R.string.queue_current_prefix, track.artist)
                    } else {
                        track.artist
                    },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "⋯",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable(onClick = onMenuOpen)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        androidx.compose.material3.DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = onMenuDismiss,
        ) {
            androidx.compose.material3.DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.menu_play_next),
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = { onMenuDismiss(); onPlayNext() },
            )
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
            androidx.compose.material3.DropdownMenuItem(
                text = {
                    Text(
                        stringResource(R.string.menu_add_to_playlist),
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = { onMenuDismiss(); onAddToPlaylist() },
            )
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
            androidx.compose.material3.DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (isFavorite) R.string.menu_remove_from_favorites else R.string.menu_add_to_favorites
                        ),
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                onClick = { onMenuDismiss(); onToggleFavorite() },
            )
        }
    }
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
    )
}

@Composable
internal fun PlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(68.dp)
            .shadow(elevation = 8.dp, shape = CircleShape, clip = false)
            .clip(CircleShape)
            .background(playButtonBackground())
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(
                if (isPlaying) R.drawable.pause_24 else R.drawable.play_arrow_24
            ),
            contentDescription = null,
            modifier = Modifier.size(36.dp),
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.surface),
        )
    }
}

