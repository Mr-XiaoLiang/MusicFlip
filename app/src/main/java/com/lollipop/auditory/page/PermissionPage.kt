package com.lollipop.auditory.page

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lollipop.auditory.R
import com.lollipop.auditory.tool.LocalPermissionLauncher
import com.lollipop.auditory.ui.ContentColumn
import com.lollipop.auditory.ui.PreferencesDivider
import com.lollipop.auditory.ui.PreferencesGroupLazy
import com.lollipop.auditory.ui.PreferencesInfo
import com.lollipop.auditory.ui.PreferencesIntent

@Composable
fun PermissionPage(
    innerPadding: PaddingValues,
    onBack: (() -> Unit)? = null,
) {
    val permission = LocalPermissionLauncher.current
    val stateList = permission.stateList
    val context = LocalContext.current
    ContentColumn(
        innerPadding = innerPadding,
        showBack = onBack != null,
        onBack = { onBack?.invoke() },
    ) {
        item {
            Text(
                text = stringResource(R.string.permission_page_title),
                fontSize = 22.sp,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        PreferencesGroupLazy {
            Text(
                text = stringResource(R.string.permission_optional_summary),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            )
        }
        PreferencesGroupLazy {
            stateList.forEachIndexed { index, result ->
                if (index > 0) {
                    PreferencesDivider()
                }
                val granted = result.isGranted
                PreferencesInfo(
                    icon = {
                        Icon(
                            modifier = Modifier
                                .size(28.dp)
                                .padding(2.dp),
                            imageVector = if (granted) Icons.Default.Check else Icons.Default.Warning,
                            contentDescription = null,
                        )
                    },
                    title = stringResource(result.permission.labelRes),
                    info = stringResource(result.permission.explanationRes) + "\n" + stringResource(
                        if (granted) R.string.permission_status_granted else R.string.permission_status_not_granted
                    ),
                ) {
                    if (granted) {
                        result.permission.settingsPage(context)
                    } else {
                        permission.request(result.permission)
                    }
                }
            }
        }

        PreferencesGroupLazy {
            PreferencesIntent(
                name = stringResource(R.string.label_request_permission_audio),
                summary = stringResource(R.string.summary_request_permission_audio),
            ) {
                permission.launch()
            }
        }
    }
}
