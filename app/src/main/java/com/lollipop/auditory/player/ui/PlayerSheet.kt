package com.lollipop.auditory.player.ui

import androidx.activity.ExperimentalActivityApi
import androidx.activity.compose.PredictiveBackHandler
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
import kotlinx.coroutines.CancellationException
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

@OptIn(ExperimentalActivityApi::class)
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

        // 在内容组合之后注册，确保播放面板展开时优先于内容页返回栈处理系统返回；
        // 返回手势进度直接驱动面板位移，手势取消时退回起始锚点
        PredictiveBackHandler(enabled = sheetState.settledValue != PlayerSheetAnchor.Collapsed) {
            progress ->
            val startAnchor = sheetState.settledValue
            val startOffset = sheetState.requireOffset()
            try {
                sheetState.anchoredDrag {
                    val collapsedOffset = anchors.positionOf(PlayerSheetAnchor.Collapsed)
                    progress.collect { backEvent ->
                        dragTo(startOffset + (collapsedOffset - startOffset) * backEvent.progress)
                    }
                }
                scope.launch { sheetState.animateTo(PlayerSheetAnchor.Collapsed, tween()) }
            } catch (e: CancellationException) {
                scope.launch { sheetState.animateTo(startAnchor, tween()) }
                throw e
            }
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
                    AppContainer.get().settings.setMaskEnabled(!maskEnabled)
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
internal fun SyncedTrackPager(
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

