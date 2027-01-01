package com.lollipop.auditory.page.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.library.AudioQualityTier
import com.lollipop.auditory.ui.CoverArtPattern
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.MonetColor
import com.lollipop.auditory.ui.NotoVariableFontFamily
import com.lollipop.auditory.ui.magazineGutter

private data class CoverArtGuideEntry(
    val tier: AudioQualityTier,
    val titleRes: Int,
    val specRes: Int,
    val featuresRes: Int,
    val seed: Int,
)

private val COVER_ART_GUIDE_ENTRIES = listOf(
    CoverArtGuideEntry(
        tier = AudioQualityTier.MASTER,
        titleRes = R.string.cover_tier_master_title,
        specRes = R.string.cover_tier_master_spec,
        featuresRes = R.string.cover_tier_master_features,
        seed = 37,
    ),
    CoverArtGuideEntry(
        tier = AudioQualityTier.HI_RES,
        titleRes = R.string.cover_tier_hi_res_title,
        specRes = R.string.cover_tier_hi_res_spec,
        featuresRes = R.string.cover_tier_hi_res_features,
        seed = 149,
    ),
    CoverArtGuideEntry(
        tier = AudioQualityTier.CD,
        titleRes = R.string.cover_tier_cd_title,
        specRes = R.string.cover_tier_cd_spec,
        featuresRes = R.string.cover_tier_cd_features,
        seed = 263,
    ),
    CoverArtGuideEntry(
        tier = AudioQualityTier.HIGH_LOSSY,
        titleRes = R.string.cover_tier_high_lossy_title,
        specRes = R.string.cover_tier_high_lossy_spec,
        featuresRes = R.string.cover_tier_high_lossy_features,
        seed = 401,
    ),
    CoverArtGuideEntry(
        tier = AudioQualityTier.STANDARD,
        titleRes = R.string.cover_tier_standard_title,
        specRes = R.string.cover_tier_standard_spec,
        featuresRes = R.string.cover_tier_standard_features,
        seed = 547,
    ),
)

/** 封面图形图鉴：以 1:1 矢量图案对照各音质等级，并说明对应音质特点。 */
@Composable
fun CoverArtGuideDetail(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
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
                    title = stringResource(R.string.cover_guide_page_title),
                    onBack = { navController.popBackStack() },
                )
                Text(
                    text = stringResource(R.string.cover_guide_intro),
                    fontSize = 14.sp,
                    lineHeight = 22.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            COVER_ART_GUIDE_ENTRIES.forEachIndexed { index, entry ->
                item(key = "cover-guide-${entry.tier.name}") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 20.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            val colors = MonetColor.generateMonetColors(null, entry.seed, isDark)
                            Box(
                                modifier = Modifier
                                    .size(100.dp)
                                    .aspectRatio(1f)
                                    .background(colors.primaryColor),
                            ) {
                                CoverArtPattern(
                                    tier = entry.tier,
                                    baseColor = colors.primaryColor,
                                    accentColor = colors.secondaryColor,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Spacer(modifier = Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(entry.titleRes),
                                    fontFamily = NotoVariableFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    lineHeight = 24.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(entry.specRes),
                                    fontFamily = NotoVariableFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = stringResource(entry.featuresRes),
                                    fontSize = 13.sp,
                                    lineHeight = 21.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
