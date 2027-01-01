package com.lollipop.auditory.page.detail

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.NotoVariableFontFamily
import com.lollipop.auditory.ui.magazineGutter

private data class OutputInfoSection(
    val titleRes: Int,
    val featuresRes: Int,
)

private val OUTPUT_INFO_SECTIONS = listOf(
    OutputInfoSection(R.string.output_mode_standard_title, R.string.output_mode_standard_features),
    OutputInfoSection(R.string.output_mode_bit_perfect_title, R.string.output_mode_bit_perfect_features),
    OutputInfoSection(R.string.output_mode_offload_title, R.string.output_mode_offload_features),
    OutputInfoSection(R.string.output_mode_network_title, R.string.output_mode_network_features),
)

/** 输出模式说明独立页面：按顺序展示各输出模式的特性与限制。 */
@Composable
fun OutputInfoDetail(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
        val layoutDirection = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = gutter + innerPadding.calculateStartPadding(layoutDirection),
                    end = gutter + innerPadding.calculateEndPadding(layoutDirection),
                ),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 24.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
        ) {
            item {
                MagazineMasthead(
                    title = stringResource(R.string.output_info_page_title),
                    onBack = { navController.popBackStack() },
                )
            }
            OUTPUT_INFO_SECTIONS.forEachIndexed { index, section ->
                item(key = "output-info-$index") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 18.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                            )
                        } else {
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                        Text(
                            text = stringResource(section.titleRes),
                            fontFamily = NotoVariableFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(section.featuresRes),
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
