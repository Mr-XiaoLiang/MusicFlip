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

@Composable
internal fun MiniPlayerBar(
    height: Dp,
    queue: PlayQueue,
    currentIndex: Int,
    isPlaying: Boolean,
    controller: PlayerController,
    navigationBottom: Dp,
    startInset: Dp,
    endInset: Dp,
    modifier: Modifier = Modifier,
) {
    val trackTheme = LocalTrackTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .shadow(elevation = 4.dp, shape = RectangleShape, clip = false)
            .background(MaterialTheme.colorScheme.primary)
            .padding(start = startInset, end = endInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(bottom = navigationBottom),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (queue.tracks.isEmpty()) {
                Text(
                    text = stringResource(R.string.player_empty_hint),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    color = trackTheme.onPrimary,
                )
            } else {
                SyncedTrackPager(
                    queue = queue,
                    currentIndex = currentIndex,
                    controller = controller,
                    modifier = Modifier.fillMaxSize(),
                ) { track, _ ->
                    Text(
                        text = track.displayName,
                        modifier = Modifier.padding(horizontal = 16.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = trackTheme.onPrimary,
                    )
                }
            }
        }
        MiniPlayButton(
            isPlaying = isPlaying,
            onClick = { controller.send(PlayerCommand.TogglePlay) },
            bottomInset = navigationBottom,
            modifier = Modifier.fillMaxHeight(),
        )
    }
}

@Composable
internal fun playButtonBackground(): androidx.compose.ui.graphics.Color {
    // 直接使用文字色作为按钮底色，保证干净通透（深色模式下不再混出灰暗色）
    return MaterialTheme.colorScheme.onSurface
}

@Composable
private fun MiniPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    val iconColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.onPrimary
    Box(
        modifier = modifier
            .width(68.dp)
            .background(bgColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .padding(bottom = bottomInset)
                .padding(horizontal = 12.dp)
                .size(38.dp),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
                val horizontalArm = 12.dp.toPx()
                val verticalArm = 7.dp.toPx()
                val strokeWidth = 1.2.dp.toPx()
                val w = size.width
                val h = size.height
                val path = androidx.compose.ui.graphics.Path().apply {
                    // 左上角「：横向更长，转角为连续折线
                    moveTo(0f, verticalArm)
                    lineTo(0f, 0f)
                    lineTo(horizontalArm, 0f)
                    // 右下角」：横向更长，转角为连续折线
                    moveTo(w - horizontalArm, h)
                    lineTo(w, h)
                    lineTo(w, h - verticalArm)
                }
                drawPath(
                    path = path,
                    color = iconColor,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = strokeWidth,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Miter,
                    ),
                )
            }
            androidx.compose.foundation.Image(
                painter = painterResource(
                    if (isPlaying) R.drawable.pause_24 else R.drawable.play_arrow_24
                ),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(iconColor),
            )
        }
    }
}

