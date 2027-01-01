package com.lollipop.auditory.player.ui

import com.lollipop.auditory.player.state.progressState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import com.lollipop.auditory.R
import com.lollipop.auditory.data.CoverRepository
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.player.state.PlayerCommand
import com.lollipop.auditory.player.state.PlayerController
import com.lollipop.auditory.player.state.PlayerState
import com.lollipop.auditory.player.state.PlaybackSpeed
import com.lollipop.auditory.player.state.playbackSpeedState
import com.lollipop.auditory.state.UIStateRepository
import com.lollipop.auditory.ui.MonetColor
import com.lollipop.auditory.ui.MonetColor.getOnColor
import com.lollipop.auditory.ui.NotoVariableFontFamily
import com.lollipop.auditory.ui.rememberFavoriteState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun MagazineSongPage(
    track: Track,
    pageIndex: Int,
    totalCount: Int,
    maskKind: CoverMaskKind,
    controller: PlayerController,
    isDark: Boolean,
    onCycleMask: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val coverFlow = remember(track.id, track.artworkKey) { CoverRepository.cover(context, track) }
    val bitmap by coverFlow.collectAsStateWithLifecycle(initialValue = null)
    LaunchedEffect(bitmap, track.id) {
        val current = bitmap
        if (controller.state.value.currentTrack?.id != track.id) return@LaunchedEffect
        if (current == null) {
            UIStateRepository.onTrackPaletteChanged(track.colorHash, null)
            return@LaunchedEffect
        }
        val generated = withContext(Dispatchers.Default) { Palette.from(current).generate() }
        if (controller.state.value.currentTrack?.id == track.id) {
            UIStateRepository.onTrackPaletteChanged(track.colorHash, generated)
        }
    }

    val palette = remember(track.colorHash, isDark) {
        MonetColor.generateMonetColors(null, track.colorHash, isDark)
    }
    val secondary = if (isDark) {
        androidx.compose.ui.graphics.lerp(palette.secondaryColor, Color.Black, 0.30f)
    } else {
        palette.secondaryColor
    }
    val pageStart = if (isDark) {
        androidx.compose.ui.graphics.lerp(palette.primaryColor, Color.Black, 0.30f)
    } else {
        palette.primaryColor
    }
    val onColor = if (isDark) Color(0xFFC6C2BA) else palette.primaryColor.getOnColor()
    val safeInsets = WindowInsets.safeDrawing.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current
    val statusTop = safeInsets.calculateTopPadding()
    val navigationBottom = safeInsets.calculateBottomPadding()
    val safeStart = safeInsets.calculateStartPadding(layoutDirection)
    val safeEnd = safeInsets.calculateEndPadding(layoutDirection)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        pageStart,
                        secondary,
                    ),
                ),
            )
            .padding(
                start = safeStart + 20.dp,
                end = safeEnd + 20.dp,
                top = statusTop + 16.dp,
                bottom = navigationBottom + 16.dp,
            ),
    ) {
        val isLandscape = maxWidth > maxHeight
        val contentHeight = maxHeight

        @Composable
        fun TopMetaRow() {
            val isFavorite = rememberFavoriteState(track.id)
            val speed by controller.playbackSpeedState()
            var speedMenuOpen by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AudioFlagBadges(track = track, color = onColor, modifier = Modifier.weight(1f))
                Box {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable(onClick = { speedMenuOpen = true })
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.player_speed_label, PlaybackSpeed.label(speed)),
                            fontFamily = NotoVariableFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = onColor,
                            maxLines = 1,
                        )
                    }
                    DropdownMenu(
                        expanded = speedMenuOpen,
                        onDismissRequest = { speedMenuOpen = false },
                    ) {
                        PlaybackSpeed.options.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(
                                            R.string.player_speed_label,
                                            PlaybackSpeed.label(option),
                                        ),
                                        fontSize = 15.sp,
                                        fontWeight = if (speed == option) FontWeight.Bold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                },
                                onClick = {
                                    speedMenuOpen = false
                                    controller.send(PlayerCommand.SetPlaybackSpeed(option))
                                },
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable {
                            AppContainer.appScope.launch {
                                AppContainer.get().favoriteRepository.toggle(track)
                            }
                        }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            if (isFavorite) R.string.favorite_state_on else R.string.favorite_state_off
                        ),
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = onColor,
                        maxLines = 1,
                    )
                }
                Text(
                    text = "%02d/%02d".format(pageIndex + 1, totalCount.coerceAtLeast(1)),
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = onColor,
                )
            }
        }

        @Composable
        fun CoverBox(size: Dp) {
            Box(
                modifier = Modifier
                    .width(size)
                    .aspectRatio(1f)
                    .graphicsLayer { }
                    .clip(maskKind.toShape())
                    .background(onColor.copy(alpha = 0.10f))
                    .clickable(onClick = onCycleMask),
            ) {
                val cover = bitmap
                if (cover != null) {
                    Image(
                        bitmap = cover.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    CoverArtworkPlaceholder(
                        seed = track.colorHash,
                        color = onColor,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        @Composable
        fun ProgressRow() {
            val progress by controller.progressState()
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatTrackTime(progress.first),
                    fontSize = 12.sp,
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Medium,
                    color = onColor,
                )
                Spacer(modifier = Modifier.width(8.dp))
                SegmentedProgress(
                    positionMs = progress.first,
                    durationMs = progress.second,
                    controller = controller,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatTrackTime(progress.second),
                    fontSize = 12.sp,
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Medium,
                    color = onColor,
                )
                // 为右下角悬浮播放按钮预留空间，避免遮挡时长
                Spacer(modifier = Modifier.width(88.dp))
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            TopMetaRow()

            if (isLandscape) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val coverSize = minOf(contentHeight * 0.58f, 200.dp)
                    CoverBox(coverSize)
                    Spacer(modifier = Modifier.width(24.dp))
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize(),
                    ) {
                        val fontSize = rememberAutoFitFontSize(
                            text = track.displayName,
                            availableWidth = maxWidth * 0.86f,
                            availableHeight = maxHeight * 0.86f,
                            maxSp = 120f,
                        )
                        TitleCanvas(
                            text = track.displayName,
                            fontSize = fontSize,
                            color = onColor,
                            rotation = -15f,
                            layoutWidth = maxWidth,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        RotatedSmallText(
                            text = track.artist.ifBlank { "—" },
                            style = TextStyle(
                                fontFamily = NotoVariableFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = onColor,
                            ),
                            rotation = -90f,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            } else {
                Spacer(modifier = Modifier.height(16.dp))

                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val coverWidth = minOf(maxWidth * 0.34f, if (maxWidth >= 600.dp) 240.dp else 180.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        CoverBox(coverWidth)
                        Spacer(modifier = Modifier.weight(1f))
                        RotatedSmallText(
                            text = track.artist.ifBlank { "—" },
                            style = TextStyle(
                                fontFamily = NotoVariableFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = onColor,
                            ),
                            rotation = -90f,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = 72.dp),
                ) {
                    val fontSize = rememberAutoFitFontSize(
                        text = track.displayName,
                        availableWidth = maxWidth * 0.62f,
                        availableHeight = maxHeight * 0.66f,
                        maxSp = if (maxWidth >= 600.dp) 160f else 120f,
                    )
                    TitleCanvas(
                        text = track.displayName,
                        fontSize = fontSize,
                        color = onColor,
                        rotation = -15f,
                        layoutWidth = maxWidth,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            LyricsLineView(
                track = track,
                controller = controller,
                color = onColor,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            ProgressRow()
        }
    }
}

@Composable
private fun TitleCanvas(
    text: String,
    fontSize: Float,
    color: Color,
    rotation: Float,
    layoutWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layout = remember(text, fontSize, density, layoutWidth) {
        val widthPx = with(density) { layoutWidth.toPx() }.roundToInt().coerceAtLeast(1)
        val key = "$text|${fontSize.toBits()}|$widthPx"
        AutoFitSizeCache.getLayout(key) ?: measurer.measure(
            text = text,
            style = TextStyle(
                fontFamily = NotoVariableFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize.sp,
                lineHeight = fontSize.sp * 0.84f,
                letterSpacing = (-0.02).sp,
            ),
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
            constraints = Constraints(maxWidth = widthPx),
        ).also { AutoFitSizeCache.putLayout(key, it) }
    }
    Canvas(modifier = modifier.graphicsLayer { }) {
        val pivot = Offset(layout.size.width / 2f, size.height / 2f)
        rotate(degrees = rotation, pivot = pivot) {
            drawText(
                textLayoutResult = layout,
                color = color,
                topLeft = Offset(0f, (size.height - layout.size.height) / 2f),
            )
        }
    }
}

@Composable
private fun RotatedSmallText(
    text: String,
    style: TextStyle,
    rotation: Float,
    modifier: Modifier = Modifier,
    softWrap: Boolean = false,
    maxLines: Int = 1,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layout = remember(text, style, density, softWrap, maxLines) {
        measurer.measure(
            text = text,
            style = style,
            maxLines = maxLines,
            softWrap = softWrap,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val width = with(density) { layout.size.width.toDp() }
    val height = with(density) { layout.size.height.toDp() }
    Canvas(modifier = modifier.size(width, height).graphicsLayer { }) {
        rotate(rotation, pivot = Offset(size.width / 2f, size.height / 2f)) {
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(
                    (size.width - layout.size.width) / 2f,
                    (size.height - layout.size.height) / 2f,
                ),
            )
        }
    }
}

private object AutoFitSizeCache {
    private val cache = android.util.LruCache<String, Float>(128)
    private val layouts = android.util.LruCache<String, androidx.compose.ui.text.TextLayoutResult>(96)
    fun get(key: String): Float? = cache.get(key)
    fun put(key: String, value: Float) {
        cache.put(key, value)
    }
    fun getLayout(key: String): androidx.compose.ui.text.TextLayoutResult? = layouts.get(key)
    fun putLayout(key: String, value: androidx.compose.ui.text.TextLayoutResult) {
        layouts.put(key, value)
    }
}

@Composable
private fun rememberAutoFitFontSize(
    text: String,
    availableWidth: Dp,
    availableHeight: Dp,
    maxSp: Float = 120f,
    minSp: Float = 12f,
): Float {
    val density = LocalDensity.current
    val measurer: TextMeasurer = rememberTextMeasurer()
    return remember(text, availableWidth, availableHeight, density, maxSp, minSp) {
        val cacheKey = "$text|${availableWidth.value}|${availableHeight.value}|${density.density}|$maxSp|$minSp"
        AutoFitSizeCache.get(cacheKey)?.let { return@remember it }
        val widthPx = with(density) { availableWidth.toPx() }.roundToInt().coerceAtLeast(1)
        val heightPx = with(density) { availableHeight.toPx() }.roundToInt().coerceAtLeast(1)
        fun fits(size: Float): Boolean {
            val layout = measurer.measure(
                text = text,
                style = TextStyle(
                    fontFamily = NotoVariableFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = size.sp,
                    lineHeight = size.sp * 0.84f,
                ),
                constraints = Constraints(maxWidth = widthPx),
            )
            return layout.size.width <= widthPx && layout.size.height <= heightPx
        }
        val best = com.lollipop.auditory.data.AutoFitFontSize.solve(
            minSp = minSp,
            maxSp = maxSp,
            fits = ::fits,
        )
        AutoFitSizeCache.put(cacheKey, best)
        best
    }
}

@Composable
private fun CoverArtworkPlaceholder(
    seed: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 2f)
        val lines = 3 + (kotlin.math.abs(seed) % 3)
        for (i in 0 until lines) {
            val offset = (i + 1f) / (lines + 1f)
            drawArc(
                color = color.copy(alpha = 0.55f),
                startAngle = 200f + i * 18f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * (0.1f + offset * 0.2f), h * (0.1f + offset * 0.15f)),
                size = Size(w * (0.8f - offset * 0.25f), h * (0.8f - offset * 0.25f)),
                style = stroke,
            )
        }
        drawLine(
            color = color.copy(alpha = 0.25f),
            start = Offset(0f, h * 0.78f),
            end = Offset(w, h * 0.32f),
            strokeWidth = 2f,
        )
    }
}

private fun formatTrackTime(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    return "%02d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
}
