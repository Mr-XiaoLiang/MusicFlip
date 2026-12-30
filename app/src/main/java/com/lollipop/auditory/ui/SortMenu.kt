package com.lollipop.auditory.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.auditory.R
import com.lollipop.auditory.data.SortOrder

@Composable
fun sortOrderLabel(order: Enum<*>): String = when (order) {
    SortOrder.Songs.BY_TITLE_ASC, SortOrder.Albums.BY_TITLE_ASC, SortOrder.Artists.BY_TITLE_ASC ->
        stringResource(R.string.sort_by_title_asc)
    SortOrder.Songs.BY_TITLE_DESC, SortOrder.Albums.BY_TITLE_DESC, SortOrder.Artists.BY_TITLE_DESC ->
        stringResource(R.string.sort_by_title_desc)
    SortOrder.Songs.BY_DATE_ADDED_ASC, SortOrder.Albums.BY_DATE_ADDED_ASC ->
        stringResource(R.string.sort_by_date_added_asc)
    SortOrder.Songs.BY_DATE_ADDED_DESC, SortOrder.Albums.BY_DATE_ADDED_DESC ->
        stringResource(R.string.sort_by_date_added_desc)
    SortOrder.Songs.BY_ARTIST_ASC -> stringResource(R.string.sort_by_artist_asc)
    SortOrder.Songs.BY_ARTIST_DESC -> stringResource(R.string.sort_by_artist_desc)
    SortOrder.Songs.BY_YEAR_ASC, SortOrder.Albums.BY_YEAR_ASC -> stringResource(R.string.sort_by_year_asc)
    SortOrder.Songs.BY_YEAR_DESC, SortOrder.Albums.BY_YEAR_DESC -> stringResource(R.string.sort_by_year_desc)
    SortOrder.Albums.BY_ALBUMS_ARTIST_ASC -> stringResource(R.string.sort_by_album_artist_asc)
    SortOrder.Albums.BY_ALBUMS_ARTIST_DESC -> stringResource(R.string.sort_by_album_artist_desc)
    SortOrder.Songs.BY_RANDOM, SortOrder.Albums.BY_RANDOM, SortOrder.Artists.BY_RANDOM ->
        stringResource(R.string.sort_by_random)
    else -> stringResource(R.string.sort_by_title_asc)
}

/** 杂志式排序入口：48dp 热区，选中项以实心方块标记。 */
@Composable
fun <T : Enum<T>> SortMenuButton(
    options: Array<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.onSurface
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clickable { expanded = true }
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.sort_action),
                fontSize = 13.sp,
                color = color,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEachIndexed { index, option ->
                if (index > 0) {
                    HorizontalDivider(thickness = 1.dp, color = color.copy(alpha = 0.2f))
                }
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (option == selected) "■" else "□",
                                fontSize = 14.sp,
                                fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal,
                                color = color,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = sortOrderLabel(option),
                                fontSize = 15.sp,
                                color = color,
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}
