package com.lollipop.auditory.page.detail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.output.OutputConnectionState
import com.lollipop.auditory.output.OutputErrorCode
import com.lollipop.auditory.output.network.CastState
import com.lollipop.auditory.output.network.DlnaDiscovery
import com.lollipop.auditory.output.network.DlnaRenderer
import com.lollipop.auditory.tool.LocalPermissionLauncher
import com.lollipop.auditory.tool.PermissionLauncher
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.magazineGutter
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val METRO_VOLUME_SEGMENTS = 40

@Composable
fun CastDetail(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    val context = LocalContext.current.applicationContext
    val castStore = AppContainer.get().castStore
    val castState by castStore.state.collectAsStateWithLifecycle()
    val selectedRenderer by castStore.selectedRenderer.collectAsStateWithLifecycle()
    val renderers = remember { mutableStateListOf<DlnaRenderer>() }
    var discovering by remember { mutableStateOf(false) }
    var discoveryFailed by remember { mutableStateOf(false) }
    var scanKey by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val permissionLauncher = LocalPermissionLauncher.current
    val localNetworkGranted by permissionLauncher.isLocalNetworkGranted

    fun startDiscovery() {
        if (discovering) return
        scope.launch {
            discovering = true
            discoveryFailed = false
            val result = runCatching { DlnaDiscovery.discover(context) }
            renderers.clear()
            renderers.addAll(result.getOrDefault(emptyList()))
            discoveryFailed = result.isFailure
            discovering = false
        }
    }

    LaunchedEffect(localNetworkGranted, scanKey) {
        if (!localNetworkGranted) {
            permissionLauncher.request(PermissionLauncher.Permission.LocalNetwork)
        } else if (renderers.isEmpty() && !discovering) {
            startDiscovery()
        }
    }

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
                    title = stringResource(R.string.cast_page_title),
                    onBack = { navController.popBackStack() },
                )
            }
            item {
                Text(
                    text = stringResource(R.string.cast_hint),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
                )
            }
            if (castState.active) {
                item {
                    CastStatusCard(
                        state = castState,
                        onStop = { castStore.stop() },
                        onVolumeChange = { castStore.requestVolume(it) },
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.cast_page_title),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(
                            when {
                                discovering -> R.string.cast_searching_action
                                renderers.isEmpty() -> R.string.cast_discover
                                else -> R.string.cast_rediscover
                            }
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .clickable {
                                scanKey++
                                startDiscovery()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    )
                }
            }
            if (!localNetworkGranted) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Text(
                            text = stringResource(R.string.cast_local_network_permission_required),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.cast_request_local_permission),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clickable {
                                    permissionLauncher.request(PermissionLauncher.Permission.LocalNetwork)
                                }
                                .padding(vertical = 8.dp),
                        )
                    }
                }
            }
            if (discovering) {
                item {
                    Text(
                        text = stringResource(R.string.cast_discovering),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
            if (discoveryFailed) {
                item {
                    Text(
                        text = stringResource(R.string.cast_discovery_failed),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
            if (!discovering && renderers.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.cast_no_devices),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
            items(renderers, key = { it.udn }) { renderer ->
                val isCurrent = selectedRenderer?.udn == renderer.udn
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { castStore.select(renderer) }
                        .padding(vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = renderer.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val detail = when {
                                renderer.manufacturer.isNotBlank() && renderer.modelName.isNotBlank() &&
                                    renderer.manufacturer != renderer.modelName ->
                                    stringResource(
                                        R.string.cast_renderer_detail,
                                        renderer.manufacturer,
                                        renderer.modelName,
                                    )
                                renderer.manufacturer.isNotBlank() -> renderer.manufacturer
                                else -> renderer.modelName
                            }
                            if (detail.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = detail,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(
                                    R.string.cast_protocol_count,
                                    renderer.protocolInfo.count { it.supportsAudio },
                                ),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = stringResource(R.string.cast_select_action),
                            fontSize = 14.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f),
                )
            }
        }
    }
}

@Composable
private fun CastStatusCard(
    state: CastState,
    onStop: () -> Unit,
    onVolumeChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 8.dp),
    ) {
        Text(
            text = stringResource(R.string.cast_current_renderer, state.rendererName.orEmpty()),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = castConnectionText(state.connectionState),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        state.negotiatedFormat?.let { format ->
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.cast_format_label, format),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        state.errorCode?.let { code ->
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(outputErrorRes(code)),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.cast_volume_title),
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MetroVolumeSlider(
                percent = state.volume,
                onPercentChange = onVolumeChange,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = state.volume.toString(),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Text(
                text = stringResource(R.string.cast_stop_action),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .clickable(onClick = onStop)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .widthIn(min = 48.dp),
            )
        }
    }
}

/** 与整体直角视觉语言一致的分段音量滑杆：无圆角裁切，支持点按与横向拖动。 */
@Composable
private fun MetroVolumeSlider(
    percent: Int,
    onPercentChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = MaterialTheme.colorScheme.onSurface
    val inactiveColor = activeColor.copy(alpha = 0.28f)
    val gapPx = with(LocalDensity.current) { 3.dp.toPx() }
    val activeHeightPx = with(LocalDensity.current) { 8.dp.toPx() }
    val inactiveHeightPx = with(LocalDensity.current) { 4.dp.toPx() }
    var dragValue by remember { mutableIntStateOf(-1) }

    fun valueAt(x: Float, width: Float): Int {
        if (width <= 0f) return 0
        return ((x / width).coerceIn(0f, 1f) * 100f).roundToInt().coerceIn(0, 100)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onPercentChange(valueAt(offset.x, size.width.toFloat()))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragValue = valueAt(offset.x, size.width.toFloat())
                        onPercentChange(dragValue)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragValue = valueAt(change.position.x, size.width.toFloat())
                        onPercentChange(dragValue)
                    },
                    onDragEnd = { dragValue = -1 },
                    onDragCancel = { dragValue = -1 },
                )
            },
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val segments = METRO_VOLUME_SEGMENTS
            val segmentWidth = (size.width - gapPx * (segments - 1)) / segments
            val activeCount = ((dragValue.takeIf { it >= 0 } ?: percent).toFloat() / 100f * segments)
                .roundToInt()
                .coerceIn(0, segments)
            val centerY = size.height / 2f
            for (i in 0 until segments) {
                val left = i * (segmentWidth + gapPx)
                val isActive = i < activeCount
                val h = if (isActive) activeHeightPx else inactiveHeightPx
                drawRect(
                    color = if (isActive) activeColor else inactiveColor,
                    topLeft = Offset(left, centerY - h / 2f),
                    size = Size(segmentWidth, h),
                )
            }
        }
    }
}

@Composable
private fun castConnectionText(state: OutputConnectionState): String = when (state) {    OutputConnectionState.DISCOVERING -> stringResource(R.string.output_connection_discovering)
    OutputConnectionState.CONNECTING -> stringResource(R.string.cast_state_connecting)
    OutputConnectionState.CONNECTED -> stringResource(R.string.cast_state_connected)
    OutputConnectionState.PAUSED -> stringResource(R.string.cast_state_paused)
    OutputConnectionState.STREAMING -> stringResource(R.string.cast_state_streaming)
    OutputConnectionState.ERROR -> stringResource(R.string.cast_state_error)
    else -> stringResource(R.string.cast_state_connected)
}

internal fun outputErrorRes(code: OutputErrorCode): Int = when (code) {
    OutputErrorCode.UNSUPPORTED_ROUTE -> R.string.output_error_unsupported_route
    OutputErrorCode.DEVICE_UNAVAILABLE -> R.string.output_error_device_unavailable
    OutputErrorCode.FORMAT_UNSUPPORTED -> R.string.output_error_format_unsupported
    OutputErrorCode.BIT_PERFECT_REJECTED -> R.string.output_error_bit_perfect_rejected
    OutputErrorCode.BIT_PERFECT_REVOKED -> R.string.output_error_bit_perfect_revoked
    OutputErrorCode.OFFLOAD_UNAVAILABLE -> R.string.output_error_offload_unavailable
    OutputErrorCode.NETWORK_PERMISSION_DENIED -> R.string.output_error_network_permission_denied
    OutputErrorCode.DISCOVERY_TIMEOUT -> R.string.output_error_discovery_timeout
    OutputErrorCode.RENDERER_REJECTED -> R.string.output_error_renderer_rejected
    OutputErrorCode.RENDERER_LOST -> R.string.output_error_renderer_lost
    OutputErrorCode.STREAM_SERVER_FAILED -> R.string.output_error_stream_server_failed
    OutputErrorCode.TRANSCODE_FAILED -> R.string.output_error_transcode_failed
    OutputErrorCode.FOCUS_LOST -> R.string.output_error_focus_lost
    OutputErrorCode.UNKNOWN -> R.string.output_error_unknown
}
