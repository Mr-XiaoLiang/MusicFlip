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
    val queueFlow = remember(controller) { controller.state.map { it.queue }.distinctUntilChanged() }
    val queue by queueFlow.collectAsStateWithLifecycle(initialValue = controller.state.value.queue)
    val currentIndexFlow = remember(controller) { controller.state.map { it.currentIndex }.distinctUntilChanged() }
    val currentIndex by currentIndexFlow.collectAsStateWithLifecycle(initialValue = controller.state.value.currentIndex)
    val isPlayingFlow = remember(controller) { controller.state.map { it.isPlaying }.distinctUntilChanged() }
    val isPlaying by isPlayingFlow.collectAsStateWithLifecycle(initialValue = controller.state.value.isPlaying)
    val playModeFlow = remember(controller) { controller.state.map { it.playMode }.distinctUntilChanged() }
    val playMode by playModeFlow.collectAsStateWithLifecycle(initialValue = controller.state.value.playMode)
    val colorHashFlow = remember(controller) { controller.state.map { it.currentTrack?.colorHash }.distinctUntilChanged() }
    val currentColorHash by colorHashFlow.collectAsStateWithLifecycle(initialValue = controller.state.value.currentTrack?.colorHash)
    val isDark by UIStateRepository.isDarkMode.collectAsStateWithLifecycle()
    val maskEnabled by AppContainer.get().settings.maskEnabled
        .collectAsStateWithLifecycle(SettingsStore.Defaults.MASK_ENABLED)
    val maskKinds = remember(queue.id, queue.tracks.size, maskEnabled) {
        queueMaskKinds(
            count = queue.tracks.size,
            maskEnabled = maskEnabled,
            seed = queue.id.hashCode(),
        )
    }
    LaunchedEffect(currentColorHash) {
        currentColorHash?.let { UIStateRepository.onTrackColorChanged(it) }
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
            queue = queue,
            currentIndex = currentIndex,
            isPlaying = isPlaying,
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
            queue = queue,
            currentIndex = currentIndex,
            playMode = playMode,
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
            queue = queue,
            currentIndex = currentIndex,
            isPlaying = isPlaying,
            controller = controller,
            maskKinds = maskKinds,
            isDark = isDark,
            onCycleMask = {
                AppContainer.appScope.launch {
                    AppContainer.get().settings.put(SettingsStore.Keys.MASK_ENABLED, !maskEnabled)
                }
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
    queue: PlayQueue,
    currentIndex: Int,
    controller: PlayerController,
    modifier: Modifier = Modifier,
    beyondViewportPageCount: Int = 0,
    pageContent: @Composable (Track, Int) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { queue.tracks.size.coerceAtLeast(1) })
    val targetIndex = currentIndex.coerceIn(0, queue.tracks.lastIndex.coerceAtLeast(0))
    var expectedTarget by remember { mutableStateOf<Int?>(null) }

    // 播放服务索引变化时，把 Pager 动画到目标页（记录目标页，避免被误判为用户翻页）
    LaunchedEffect(targetIndex, queue.id, queue.tracks.size) {
        if (queue.tracks.isEmpty()) return@LaunchedEffect
        if (pagerState.currentPage != targetIndex && !pagerState.isScrollInProgress) {
            expectedTarget = targetIndex
            pagerState.animateScrollToPage(targetIndex)
        }
    }

    // 等整个滚动/惯性动画结束（isScrollInProgress=false）后再通知切歌，避免在动画帧中触发播放器加载与重组
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (!scrolling) {
                    val expected = expectedTarget
                    if (expected != null) {
                        expectedTarget = null
                        return@collect
                    }
                    val settled = pagerState.settledPage
                    if (queue.tracks.isNotEmpty() && settled != currentIndex) {
                        controller.send(PlayerCommand.PlayIndex(settled))
                    }
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        modifier = modifier,
        beyondViewportPageCount = beyondViewportPageCount,
    ) { page ->
        queue.tracks.getOrNull(page)?.let { track ->
            pageContent(track, page)
        }
    }
}

@Composable
private fun MiniPlayerBar(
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
                    text = "选择曲目开始播放",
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
private fun playButtonBackground(): androidx.compose.ui.graphics.Color {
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

@Composable
private fun FullPlayerPage(
    height: Dp,
    width: Dp,
    queue: PlayQueue,
    currentIndex: Int,
    isPlaying: Boolean,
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
        if (queue.tracks.isEmpty()) {
            FullPlayerEmptyHint()
        } else {
            SyncedTrackPager(
                queue = queue,
                currentIndex = currentIndex,
                controller = controller,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
            ) { track, page ->
                val kind = maskKinds.getOrNull(page) ?: CoverMaskKind.NONE
                MagazineSongPage(
                    track = track,
                    pageIndex = page,
                    totalCount = queue.tracks.size,
                    maskKind = kind,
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
            isPlaying = isPlaying,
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueuePanel(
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
                    PlayMode.SEQUENTIAL -> "顺序"
                    PlayMode.SHUFFLE -> "随机"
                    PlayMode.REPEAT_ONE -> "单曲循环"
                    PlayMode.REPEAT_ALL -> "列表循环"
                }
                Row(
                    modifier = Modifier.padding(horizontal = startInset + 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "播放队列 · ${queue.title}",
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
                    Text(
                        text = "保存",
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
                        text = "清空",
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
                )
            }
        }
        if (showSave) {
            AlertDialog(
                onDismissRequest = { showSave = false },
                title = { Text("保存当前队列为歌单", color = MaterialTheme.colorScheme.onSurface) },
                text = {
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it },
                        label = { Text("歌单名称", color = MaterialTheme.colorScheme.onSurface) },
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
                        Text("保存", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSave = false }) {
                        Text("取消", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                },
            )
        }
        if (showClearConfirm) {
            AlertDialog(
                onDismissRequest = { showClearConfirm = false },
                title = { Text("清空播放队列", color = MaterialTheme.colorScheme.onSurface) },
                text = {
                    Text(
                        text = "确定清空当前播放队列吗？歌单与本地文件不受影响，但队列顺序需要重新添加。",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        showClearConfirm = false
                        controller.send(PlayerCommand.ClearQueue)
                    }) {
                        Text("清空", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirm = false }) {
                        Text("取消", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    }
                },
            )
        }
        addTrack?.let { track ->
            AddToPlaylistDialog(track = track, onDismiss = { addTrack = null })
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QueueItemRow(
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
                text = "移除",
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
    index: Int,
    isCurrent: Boolean,
    menuExpanded: Boolean,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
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
                    text = if (isCurrent) "当前 · ${track.artist}" else track.artist,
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
                text = { Text("下一首播放", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface) },
                onClick = { onMenuDismiss(); onPlayNext() },
            )
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
            androidx.compose.material3.DropdownMenuItem(
                text = { Text("加入歌单", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface) },
                onClick = { onMenuDismiss(); onAddToPlaylist() },
            )
        }
    }
    HorizontalDivider(
        thickness = 1.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
    )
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

