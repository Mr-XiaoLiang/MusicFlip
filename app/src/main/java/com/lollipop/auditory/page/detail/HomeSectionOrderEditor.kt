package com.lollipop.auditory.page.detail

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.HomeSectionId
import com.lollipop.auditory.data.store.HomeSectionOrder
import com.lollipop.auditory.data.store.HomeSectionVisibility
import com.lollipop.auditory.ui.NotoVariableFontFamily
import com.lollipop.auditory.ui.PreferencesToggle

@Composable
internal fun HomeSectionId.title(): String = when (this) {
    HomeSectionId.FAVORITES -> stringResource(R.string.section_favorites)
    HomeSectionId.RECENT -> stringResource(R.string.section_recent)
    HomeSectionId.ALBUMS -> stringResource(R.string.section_albums)
    HomeSectionId.ARTISTS -> stringResource(R.string.section_artists)
    HomeSectionId.PLAYLISTS -> stringResource(R.string.section_playlists)
    HomeSectionId.FOLDERS -> stringResource(R.string.section_folders)
    HomeSectionId.GENRES -> stringResource(R.string.section_genres)
    HomeSectionId.YEARS -> stringResource(R.string.section_years)
    HomeSectionId.SMART -> stringResource(R.string.section_smart_playlists)
    HomeSectionId.VIDEOS -> stringResource(R.string.section_videos)
    HomeSectionId.TODAY_DISCOVERY -> stringResource(R.string.section_today_discovery)
    HomeSectionId.SONGS -> stringResource(R.string.section_songs)
}

/**
 * 首页分区拖拽排序与显隐编辑器。
 * 拖拽逻辑与播放队列面板一致：行内局部 dragY 逐帧跟手，父级只记录拖拽/目标索引并计算其余行让位偏移；
 * 松手时提交新顺序并立即重排，其余行让位偏移在落位时回到 0。
 */
@Composable
fun HomeSectionOrderEditor(
    order: List<HomeSectionId>,
    hidden: Set<HomeSectionId>,
    onMove: (List<HomeSectionId>) -> Unit,
    onToggleVisible: (HomeSectionId, Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val defaultRowHeightPx = with(density) { 56.dp.toPx() }
    val itemHeights = remember { mutableStateMapOf<Int, Float>() }
    var displayOrder by remember { mutableStateOf(order) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragTargetIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(order) {
        if (order != displayOrder) displayOrder = order
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        displayOrder.forEachIndexed { index, section ->
            val draggingHeight = itemHeights[draggingIndex] ?: defaultRowHeightPx
            val shiftOffsetY = when {
                draggingIndex < 0 || dragTargetIndex < 0 || index == draggingIndex -> 0f
                index in minOf(draggingIndex, dragTargetIndex)..maxOf(draggingIndex, dragTargetIndex) ->
                    if (dragTargetIndex > draggingIndex) -draggingHeight else draggingHeight
                else -> 0f
            }
            key(index, section) {
                HomeSectionOrderRow(
                    section = section,
                    index = index,
                    size = displayOrder.size,
                    maxTarget = HomeSectionOrder.maxTargetIndex(displayOrder, index),
                    isVisible = HomeSectionVisibility.isVisible(hidden, section),
                    isDragging = draggingIndex == index,
                    shiftOffsetY = shiftOffsetY,
                    onMeasured = { heightPx -> itemHeights[index] = heightPx },
                    onToggleVisible = { visible -> onToggleVisible(section, visible) },
                    onDragStart = { draggedIndex ->
                        draggingIndex = draggedIndex
                        dragTargetIndex = draggedIndex
                    },
                    onDragTarget = { target -> dragTargetIndex = target },
                    onDragEnd = { from, target ->
                        draggingIndex = -1
                        dragTargetIndex = -1
                        if (target != from) {
                            val nextOrder = HomeSectionOrder.move(displayOrder, from, target)
                            displayOrder = nextOrder
                            onMove(nextOrder)
                        }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeSectionOrderRow(
    section: HomeSectionId,
    index: Int,
    size: Int,
    maxTarget: Int,
    isVisible: Boolean,
    isDragging: Boolean,
    shiftOffsetY: Float,
    onMeasured: (Float) -> Unit,
    onToggleVisible: (Boolean) -> Unit,
    onDragStart: (Int) -> Unit,
    onDragTarget: (Int) -> Unit,
    onDragEnd: (Int, Int) -> Unit,
) {
    val density = LocalDensity.current
    val color = MaterialTheme.colorScheme.onSurface
    val background = MaterialTheme.colorScheme.background
    var dragY by remember { mutableFloatStateOf(0f) }
    var rowHeightPx by remember { mutableFloatStateOf(with(density) { 56.dp.toPx() }) }
    val animatedShift by animateFloatAsState(
        targetValue = if (isDragging) 0f else shiftOffsetY,
        label = "homeSectionShift",
    )
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragTarget by rememberUpdatedState(onDragTarget)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentMaxTarget by rememberUpdatedState(maxTarget)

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
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = if (isDragging) dragY else animatedShift
                }
                .background(if (isDragging) background else Color.Transparent)
                .then(
                    if (isDragging) Modifier.border(1.5.dp, color.copy(alpha = 0.65f), RectangleShape)
                    else Modifier
                )
                // 与播放队列一致：长按后纵向拖动，dragY 为本行局部状态逐帧跟手，目标变化通知父级让其他行让位
                .pointerInput(index, size) {
                    if (maxTarget < 0) return@pointerInput
                    var total = 0f
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            total = 0f
                            dragY = 0f
                            currentOnDragStart(index)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            total += dragAmount.y
                            dragY = total
                            currentOnDragTarget(
                                HomeSectionOrder.dragTargetIndex(index, total, rowHeightPx, currentMaxTarget),
                            )
                        },
                        onDragEnd = {
                            val target = HomeSectionOrder.dragTargetIndex(
                                index,
                                total,
                                rowHeightPx,
                                currentMaxTarget,
                            )
                            dragY = 0f
                            currentOnDragEnd(index, target)
                        },
                        onDragCancel = {
                            dragY = 0f
                            currentOnDragEnd(index, index)
                        },
                    )
                }
                .padding(horizontal = 4.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier.size(width = 40.dp, height = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (maxTarget >= 0) DragHandle(color = color)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = section.title(),
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = color,
                    modifier = Modifier.weight(1f),
                )
                if (maxTarget < 0) {
                    Text(
                        text = stringResource(R.string.home_section_pinned_last),
                        fontSize = 12.sp,
                        color = color,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                PreferencesToggle(
                    isChecked = isVisible,
                    onCheckedChange = onToggleVisible,
                )
            }
            HorizontalDivider(thickness = 1.dp, color = color.copy(alpha = 0.2f))
        }
    }
}

@Composable
private fun DragHandle(color: Color) {
    Canvas(modifier = Modifier.size(width = 18.dp, height = 16.dp)) {
        val stroke = 1.5.dp.toPx()
        val inset = stroke / 2f
        val extent = size.width
        val gap = (size.height - stroke * 3) / 2f
        for (line in 0..2) {
            val y = inset + line * (stroke + gap)
            drawLine(
                color = color,
                start = Offset(inset, y),
                end = Offset(extent - inset, y),
                strokeWidth = stroke,
                cap = StrokeCap.Square,
            )
        }
    }
}
