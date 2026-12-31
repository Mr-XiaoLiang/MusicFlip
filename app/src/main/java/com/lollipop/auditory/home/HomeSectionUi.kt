package com.lollipop.auditory.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.auditory.R
import com.lollipop.auditory.ui.MagazineLineSectionTitle

/** 分区外壳：统一处理标题、加载占位、空态折叠与局部错误重试。 */
@Composable
internal fun HomeSectionShell(
    title: String,
    state: HomeSectionState<*>,
    headerAction: (() -> Unit)? = null,
    onRetry: () -> Unit,
    skeletonHeight: androidx.compose.ui.unit.Dp = 164.dp,
    content: @Composable (HomeSectionState.Content<*>) -> Unit,
) {
    when (state) {
        is HomeSectionState.Empty -> Unit
        is HomeSectionState.Loading -> Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(24.dp))
            if (headerAction != null) {
                MagazineLineSectionTitle(title = title, onClick = headerAction)
            } else {
                MagazineLineSectionTitle(title = title)
            }
            HomeSectionSkeleton(height = skeletonHeight)
        }
        is HomeSectionState.Error -> Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(24.dp))
            if (headerAction != null) {
                MagazineLineSectionTitle(title = title, onClick = headerAction)
            } else {
                MagazineLineSectionTitle(title = title)
            }
            HomeSectionErrorRow(onRetry = onRetry)
        }
        is HomeSectionState.Content -> Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(24.dp))
            if (headerAction != null) {
                MagazineLineSectionTitle(title = title, onClick = headerAction)
            } else {
                MagazineLineSectionTitle(title = title)
            }
            content(state)
        }
    }
}

@Composable
internal fun HomeSectionSkeleton(height: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .height(height)
            .background(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                shape = RectangleShape,
            ),
    )
}

@Composable
internal fun HomeSectionErrorRow(onRetry: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.library_scan_failed_title),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.library_scan_failed_summary),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clickable(onClick = onRetry),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.action_retry),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
