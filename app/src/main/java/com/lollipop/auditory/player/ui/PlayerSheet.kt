package com.lollipop.auditory.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.anchoredDraggable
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lollipop.auditory.R
import com.lollipop.auditory.library.PlayQueue
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.PlayMode
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.player.state.PlayerController
import com.lollipop.auditory.player.state.PlayerState
import com.lollipop.auditory.state.UIStateRepository
import com.lollipop.auditory.ui.NotoVariableFontFamily
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class PlayerSheetAnchor {
    Collapsed,
    Expanded,
    QueueOpen,
}

@Composable
fun PlayerSheet(
    content: @Composable (PaddingValues) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val controller = LocalPlayerController.current
    val playerState by controller.state.collectAsStateWithLifecycle()
    val isDark by UIStateRepository.isDarkMode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var maskEnabled by remember { mutableStateOf(CoverMaskPrefs.isMaskEnabled(context)) }
    val maskKinds = remember(playerState.queue.id, playerState.queue.tracks.size, maskEnabled) {
        queueMaskKinds(
            count = playerState.queue.tracks.size,
            maskEnabled = maskEnabled,
            seed = playerState.queue.id.hashCode(),
        )
    }
    LaunchedEffect(playerState.currentTrack?.colorHash) {
        playerState.currentTrack?.let { UIStateRepository.onTrackColorChanged(it.colorHash) }
    }
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val safeStart = safeInsets.calculateStartPadding(layoutDirection)
    val safeEnd = safeInsets.calculateEndPadding(layoutDirection)
    val navigationBottom = safeInsets.calculateBottomPadding()
    val miniBarHeight = 64.dp + navigationBottom
    val queueHeightFraction = 2f / 3f

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenHeight = maxHeight
        val screenWidth = maxWidth
        val queueHeight = screenHeight * queueHeightFraction
        val miniBarPx = with(density) { miniBarHeight.toPx() }
        val screenHeightPx = with(density) { screenHeight.toPx() }
        val collapsedOffset = with(density) { (screenHeight - miniBarHeight).toPx() }
        val expandedOffset = -miniBarPx
        val queueOpenOffset = expandedOffset - with(density) { queueHeight.toPx() }

        val anchors = remember(screenHeight, miniBarHeight, density) {
            DraggableAnchors {
                PlayerSheetAnchor.Collapsed at collapsedOffset
                PlayerSheetAnchor.Expanded at expandedOffset
                PlayerSheetAnchor.QueueOpen at queueOpenOffset
            }
        }
        val sheetState = remember {
            AnchoredDraggableState(
                PlayerSheetAnchor.Collapsed,
                anchors,
                { distance -> distance * 0.3f },
                { with(density) { 360.dp.toPx() } },
                tween(),
                exponentialDecay(),
            )
        }
        LaunchedEffect(anchors) {
            sheetState.updateAnchors(anchors, PlayerSheetAnchor.Collapsed)
        }

        content(
            PaddingValues(
                start = safeStart,
                top = 0.dp,
                end = safeEnd,
                bottom = miniBarHeight,
            )
        )

        // 在内容组合之后注册，确保播放面板展开时优先于内容页返回栈处理系统返回
        BackHandler(enabled = sheetState.currentValue != PlayerSheetAnchor.Collapsed) {
            scope.launch { sheetState.animateTo(PlayerSheetAnchor.Collapsed, tween()) }
        }

        val sheetOffset = { sheetState.requireOffset() }

        MiniPlayerBar(
            height = miniBarHeight,
            state = playerState,
            controller = controller,
            navigationBottom = navigationBottom,
            startInset = safeStart,
            endInset = safeEnd,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(0, sheetOffset().roundToInt()) }
                .anchoredDraggable(sheetState, Orientation.Vertical),
        )

        QueuePanel(
            height = queueHeight,
            state = playerState,
            controller = controller,
            sheetState = sheetState,
            scope = scope,
            navigationBottom = navigationBottom,
            startInset = safeStart,
            endInset = safeEnd,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset {
                    IntOffset(0, (sheetOffset() + miniBarPx + screenHeightPx).roundToInt())
                },
        )
        FullPlayerPage(
            height = screenHeight,
            width = screenWidth,
            state = playerState,
            controller = controller,
            maskKinds = maskKinds,
            isDark = isDark,
            onCycleMask = {
                val next = !maskEnabled
                maskEnabled = next
                CoverMaskPrefs.setMaskEnabled(context, next)
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset { IntOffset(0, (sheetOffset() + miniBarPx).roundToInt()) }
                .anchoredDraggable(sheetState, Orientation.Vertical),
        )

    }
}

@Composable
private fun SyncedTrackPager(
    state: PlayerState,
    controller: PlayerController,
    modifier: Modifier = Modifier,
    pageContent: @Composable (Track) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { state.queue.tracks.size.coerceAtLeast(1) })
    val targetIndex = state.currentIndex.coerceIn(0, state.queue.tracks.lastIndex.coerceAtLeast(0))
    var expectedTarget by remember { mutableStateOf<Int?>(null) }
    var lastSettledPage by remember { mutableIntStateOf(pagerState.settledPage) }

    // 播放服务索引变化时，把 Pager 动画到目标页（记录目标页，避免被误判为用户翻页）
    LaunchedEffect(targetIndex, state.queue.id, state.queue.tracks.size) {
        if (state.queue.tracks.isEmpty()) return@LaunchedEffect
        if (pagerState.currentPage != targetIndex && !pagerState.isScrollInProgress) {
            expectedTarget = targetIndex
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    // 只有用户主动滑动到新页时才向服务发送切歌命令
    LaunchedEffect(pagerState.settledPage) {
        val settled = pagerState.settledPage
        if (settled == lastSettledPage) return@LaunchedEffect
        lastSettledPage = settled
        val expected = expectedTarget
        if (expected != null) {
            if (settled == expected) {
                expectedTarget = null
            }
            return@LaunchedEffect
        }
        if (state.queue.tracks.isNotEmpty() && settled != state.currentIndex) {
            controller.send(PlayerCommand.PlayIndex(settled))
        }
    }

    HorizontalPager(state = pagerState, modifier = modifier) { page ->
        state.queue.tracks.getOrNull(page)?.let { pageContent(it) }
    }
}

@Composable
private fun MiniPlayerBar(
    height: Dp,
    state: PlayerState,
    controller: PlayerController,
    navigationBottom: Dp,
    startInset: Dp,
    endInset: Dp,
    modifier: Modifier = Modifier,
) {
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
            if (state.queue.tracks.isEmpty()) {
                Text(
                    text = "选择曲目开始播放",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                SyncedTrackPager(
                    state = state,
                    controller = controller,
                    modifier = Modifier.fillMaxSize(),
                ) { track ->
                    Text(
                        text = track.displayName,
                        modifier = Modifier.padding(horizontal = 16.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
        MiniPlayButton(
            isPlaying = state.isPlaying,
            onClick = { controller.send(PlayerCommand.TogglePlay) },
            bottomInset = navigationBottom,
            modifier = Modifier.fillMaxHeight(),
        )
    }
}

@Composable
private fun playButtonBackground(): androidx.compose.ui.graphics.Color {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    return if (isDark) {
        androidx.compose.ui.graphics.lerp(scheme.background, scheme.onBackground, 0.72f)
    } else {
        scheme.onBackground
    }
}

@Composable
private fun MiniPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    bottomInset: Dp,
    modifier: Modifier = Modifier,
) {
    val iconColor = MaterialTheme.colorScheme.primary
    val bgColor = playButtonBackground()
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

@Composable
private fun FullPlayerPage(
    height: Dp,
    width: Dp,
    state: PlayerState,
    controller: PlayerController,
    maskKinds: List<CoverMaskKind>,
    isDark: Boolean,
    onCycleMask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .requiredHeight(height)
            .shadow(elevation = 4.dp, shape = RectangleShape, clip = false)
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (state.queue.tracks.isEmpty()) {
            FullPlayerEmptyHint()
        } else {
            SyncedTrackPager(
                state = state,
                controller = controller,
                modifier = Modifier.fillMaxSize(),
            ) { track ->
                val page = state.queue.tracks.indexOfFirst { it.id == track.id }
                val kind = maskKinds.getOrNull(page) ?: CoverMaskKind.NONE
                MagazineSongPage(
                    track = track,
                    pageIndex = page.coerceAtLeast(0),
                    totalCount = state.queue.tracks.size,
                    maskKind = kind,
                    state = state,
                    controller = controller,
                    isDark = isDark,
                    onCycleMask = onCycleMask,
                )
            }
        }
        val wide = width >= 600.dp
        val compactHeight = height < 480.dp
        val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
        val safeBottom = safeInsets.calculateBottomPadding()
        val safeEnd = safeInsets.calculateEndPadding(LocalLayoutDirection.current)
        PlayPauseButton(
            isPlaying = state.isPlaying,
            onClick = { controller.send(PlayerCommand.TogglePlay) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    bottom = safeBottom + if (compactHeight) 24.dp else 72.dp,
                    end = safeEnd + if (wide) 40.dp else 24.dp,
                ),
        )
    }
}

@Composable
private fun FullPlayerEmptyHint() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "选择一首歌曲开始播放",
            fontFamily = NotoVariableFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun QueuePanel(
    height: Dp,
    state: PlayerState,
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
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .requiredHeight(height)
            .shadow(elevation = 2.dp, shape = RectangleShape, clip = false)
            .background(MaterialTheme.colorScheme.background)
            .nestedScroll(connection),
        contentPadding = PaddingValues(
            start = startInset + 16.dp,
            end = endInset + 16.dp,
            top = 16.dp,
            bottom = navigationBottom + 16.dp,
        ),
    ) {
        item {
            val modeLabel = when (state.playMode) {
                PlayMode.SEQUENTIAL -> "顺序"
                PlayMode.SHUFFLE -> "随机"
                PlayMode.REPEAT_ONE -> "单曲循环"
                PlayMode.REPEAT_ALL -> "列表循环"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "播放队列 · ${state.queue.title}",
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = modeLabel,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            val modes = PlayMode.entries
                            val next = modes[(modes.indexOf(state.playMode) + 1) % modes.size]
                            controller.send(PlayerCommand.SetPlayMode(next))
                        }
                        .padding(8.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
        itemsIndexed(state.queue.tracks, key = { _, track -> track.id }) { index, track ->
            TrackRow(
                track = track,
                isCurrent = index == state.currentIndex,
                onClick = { controller.send(PlayerCommand.PlayIndex(index)) },
            )
        }
    }
}

private fun sheetNestedScrollConnection(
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

@Composable
private fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Text(
            text = track.displayName,
            fontSize = 16.sp,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = track.artist,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlayPauseButton(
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

