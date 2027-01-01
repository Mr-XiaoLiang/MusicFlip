package com.lollipop.auditory.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lollipop.auditory.R
import com.lollipop.auditory.data.CoverRepository
import com.lollipop.auditory.library.AudioQualityTier
import com.lollipop.auditory.library.Track
import com.lollipop.auditory.ui.MonetColor.getOnColor

fun magazineColumns(maxWidth: Dp): Int = when {
    maxWidth >= 840.dp -> 3
    maxWidth >= 600.dp -> 2
    else -> 1
}

fun metroSongColumns(maxWidth: Dp): Int = when {
    maxWidth >= 840.dp -> 4
    maxWidth >= 600.dp -> 3
    else -> 2
}

fun magazineGutter(maxWidth: Dp): Dp = when {
    maxWidth >= 840.dp -> 40.dp
    maxWidth >= 600.dp -> 28.dp
    else -> 16.dp
}

@Composable
fun MagazineMasthead(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onAction: (() -> Unit)? = null,
    actionLabel: String = stringResource(R.string.action_settings),
    extraAction: (@Composable () -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                MagazineBackArrow(
                    onClick = onBack,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = NotoVariableFontFamily,
                    fontStyle = FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (extraAction != null) {
                extraAction()
            }
            if (onAction != null) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable(onClick = onAction)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = actionLabel,
                        fontFamily = NotoVariableFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}


/**
 * 装饰性大返回箭头：不显示文字，绘制粗线箭头作为版面元素与大标题呼应
 */
@Composable
private fun MagazineBackArrow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(width = 22.dp, height = 36.dp)) {
            val w = size.width
            val h = size.height
            val stroke = 3.dp.toPx()
            val inset = stroke / 2f
            // 折线「<」形返回箭头：两段连续斜线，圆头圆角
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(w - inset, inset)
                lineTo(inset, h / 2f)
                lineTo(w - inset, h - inset)
            }
            drawPath(
                path = path,
                color = color,
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = stroke,
                    cap = StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ),
            )
        }
    }
}

/**
 * 首页分区标题：标题右侧到内容右边缘画一条连续直线；
 * 传入 onClick 表示有详情页可跳转，此时右端带箭头且整行可点击。
 */
@Composable
fun MagazineLineSectionTitle(
    title: String,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val color = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontFamily = NotoVariableFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(color.copy(alpha = 0.8f)),
        )
        if (onClick != null) {
            Spacer(modifier = Modifier.width(6.dp))
            SectionChevron(color = color)
        }
    }
}

@Composable
private fun SectionChevron(color: Color) {
    Canvas(modifier = Modifier.size(width = 9.dp, height = 14.dp)) {
        val stroke = 1.4.dp.toPx()
        val inset = stroke / 2f
        val w = size.width
        val h = size.height
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(inset, inset)
            lineTo(w - inset, h / 2f)
            lineTo(inset, h - inset)
        }
        drawPath(
            path = path,
            color = color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun MagazineSectionTitle(
    title: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    extraAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            fontFamily = NotoVariableFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (extraAction != null) {
            extraAction()
        }
        if (actionLabel != null) {
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(10.dp))
}

/** 杂志卡片模型；menuItems 非空时长按弹出对应类型的动作气泡，回调参数用于关闭气泡。 */
data class MagazineCardItem(
    val key: String,
    val title: String,
    val subtitle: String = "",
    val seed: Int = key.hashCode(),
    val track: Track? = null,
    val isAddAction: Boolean = false,
    val menuItems: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
)

@Composable
fun MagazineCardRail(
    items: List<MagazineCardItem>,
    onClick: (MagazineCardItem) -> Unit,
) {
    if (items.isEmpty()) return
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(items, key = { it.key }) { item ->
            TextCoverCard(item = item, onClick = { onClick(item) })
        }
    }
}

/**
 * 文字封面卡片：背景色 -> 封面图（压暗）-> 右上角大标题 -> 左下角小副标题
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun TextCoverCard(
    item: MagazineCardItem,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val cover by if (item.track != null) {
        CoverRepository.cover(context, item.track).collectAsStateWithLifecycle(initialValue = null)
    } else {
        remember { mutableStateOf<Bitmap?>(null) }
    }
    var menuExpanded by remember { mutableStateOf(false) }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = MonetColor.generateMonetColors(null, item.seed, isDark)
    val bgColor = colors.primaryColor
    val hasCover = cover != null
    val qualityTier = remember(item.track) {
        item.track?.let(AudioQualityTier::of) ?: AudioQualityTier.STANDARD
    }
    val contentColor = if (hasCover) (if (isDark) Color(0xFFD2CEC6) else Color(0xFFF6F3EC)) else bgColor.getOnColor()

    Box(
        modifier = Modifier
            .width(156.dp)
            .aspectRatio(1f)
            .background(bgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = { if (item.menuItems != null) menuExpanded = true },
            ),
    ) {
        cover?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // 仅做轻度压暗，并在上下文字区域叠加渐变遮罩，保留封面中间画面
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isDark) 0.16f else 0.12f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.52f),
                            0.46f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.58f),
                        )
                    ),
            )
        }
        if (!hasCover && !item.isAddAction) {
            CoverArtPattern(
                tier = qualityTier,
                baseColor = bgColor,
                accentColor = colors.secondaryColor,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // 右上角：普通卡片为大标题，添加卡片为绘制加号图标
        if (item.isAddAction) {
            AddPlusIcon(
                color = contentColor,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(14.dp),
                iconSize = 30.dp,
            )
        } else {
            Text(
                text = item.title.ifBlank { stringResource(R.string.placeholder_untitled) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                fontFamily = NotoVariableFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 21.sp,
                letterSpacing = (-0.03).sp,
                color = contentColor,
                textAlign = TextAlign.End,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // 左下角副标题
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
                fontFamily = NotoVariableFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                letterSpacing = (-0.01).sp,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.menuItems != null) {
            androidx.compose.material3.DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                item.menuItems.invoke { menuExpanded = false }
            }
        }
    }
}

/**
 * Windows 8 风格的大字歌曲卡片：无封面时为歌曲专属色块，有封面时以封面铺底并压暗
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MetroSongTile(
    track: Track,
    isCurrent: Boolean = false,
    badge: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    menuExpanded: Boolean = false,
    onMenuDismiss: (() -> Unit)? = null,
    menuItems: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val cover by CoverRepository.cover(context, track).collectAsStateWithLifecycle(initialValue = null)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val colors = MonetColor.generateMonetColors(null, track.colorHash, isDark)
    val bgColor = colors.primaryColor
    val hasCover = cover != null
    val qualityTier = remember(track) { AudioQualityTier.of(track) }
    val contentColor = if (hasCover) (if (isDark) Color(0xFFD2CEC6) else Color(0xFFF6F3EC)) else bgColor.getOnColor()
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .background(bgColor)
            .then(
                if (isCurrent) {
                    Modifier.border(2.dp, contentColor, RectangleShape)
                } else {
                    Modifier
                }
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        cover?.let { bitmap ->
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isDark) 0.10f else 0.06f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.44f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.68f),
                        )
                    ),
            )
        }
        if (!hasCover) {
            CoverArtPattern(
                tier = qualityTier,
                baseColor = bgColor,
                accentColor = colors.secondaryColor,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
                fontFamily = NotoVariableFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp),
        ) {
            Text(
                text = track.displayName,
                fontFamily = NotoVariableFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 21.sp,
                lineHeight = 22.sp,
                letterSpacing = (-0.03).sp,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                fontFamily = NotoVariableFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (menuItems != null) {
            androidx.compose.material3.DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onMenuDismiss?.invoke() },
            ) {
                menuItems()
            }
        }
    }
}

/** 绘制的加号图标，与杂志式直角线条语言一致。 */
@Composable
fun AddPlusIcon(
    color: Color,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
) {
    Canvas(modifier = modifier.size(iconSize)) {
        val stroke = 3.dp.toPx()
        val inset = stroke / 2f
        val extent = size.minDimension
        drawLine(
            color = color,
            start = Offset(inset, extent / 2f),
            end = Offset(extent - inset, extent / 2f),
            strokeWidth = stroke,
            cap = StrokeCap.Square,
        )
        drawLine(
            color = color,
            start = Offset(extent / 2f, inset),
            end = Offset(extent / 2f, extent - inset),
            strokeWidth = stroke,
            cap = StrokeCap.Square,
        )
    }
}
