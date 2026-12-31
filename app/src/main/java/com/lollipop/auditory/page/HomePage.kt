package com.lollipop.auditory.page

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.lollipop.auditory.R
import com.lollipop.auditory.data.store.HomeSectionId
import com.lollipop.auditory.data.store.HomeSectionOrder
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.home.HomeSectionHost
import com.lollipop.auditory.home.HomeSectionRegistry
import com.lollipop.auditory.home.HomeSectionState
import com.lollipop.auditory.player.state.LocalPlayerController
import com.lollipop.auditory.player.state.currentTrackIdState
import com.lollipop.auditory.player.state.hasActiveQueueState
import com.lollipop.auditory.router.AppRoute
import com.lollipop.auditory.state.AudioRepository
import com.lollipop.auditory.tool.LocalPermissionLauncher
import com.lollipop.auditory.ui.MagazineMasthead
import com.lollipop.auditory.ui.Render
import com.lollipop.auditory.ui.magazineGutter
import com.lollipop.auditory.ui.metroSongColumns
import com.lollipop.auditory.ui.rememberTrackInteractionState
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 首页只负责：读取显隐与顺序配置、渲染固定头部、按接口挂载已注册分区组件、
 * 按可见性与前台状态激活组件。首页不包含任何分区的业务逻辑或来源判断。
 */
@Composable
fun HomePage(
    innerPadding: PaddingValues,
    navController: NavController,
) {
    val context = LocalContext.current
    val registry = remember(context) { HomeSectionRegistry(context) }
    val controller = LocalPlayerController.current
    val interaction = rememberTrackInteractionState()
    val songCount by remember {
        AudioRepository.audioList.map { it.size }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = AudioRepository.audioList.value.size)
    val currentTrackId by controller.currentTrackIdState()
    val hasActiveQueue by controller.hasActiveQueueState()
    val policy by AppContainer.get().settings.trackClickPolicy
        .collectAsStateWithLifecycle(TrackClickPolicy.REPLACE)
    val hiddenSections by AppContainer.get().settings.homeHiddenSections
        .collectAsStateWithLifecycle(emptySet())
    val sectionOrder by AppContainer.get().settings.homeSectionOrder
        .collectAsStateWithLifecycle(HomeSectionId.entries.toList())
    val videoGranted by LocalPermissionLauncher.current.isVideoGranted
    val visibleSections = remember(sectionOrder, hiddenSections, videoGranted) {
        HomeSectionOrder.visibleSections(sectionOrder, hiddenSections)
            .filterNot { it == HomeSectionId.VIDEOS && !videoGranted }
    }
    val listState = rememberLazyListState()
    var foreground by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        foreground = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> foreground = true
                Lifecycle.Event.ON_STOP -> foreground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            registry.all.forEach { it.setActive(false) }
        }
    }
    var visibleIds by remember { mutableStateOf(emptySet<HomeSectionId>()) }
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .mapNotNull { item -> (item.key as? String)?.let(::sectionIdOfKey) }
                .toSet()
        }.distinctUntilChanged().collect { visibleIds = it }
    }
    LaunchedEffect(foreground, visibleIds, visibleSections) {
        val visibleSet = visibleSections.toSet()
        registry.all.forEach { component ->
            component.setActive(foreground && component.id in visibleSet && component.id in visibleIds)
        }
    }
    val sectionStates = collectSectionStates(registry, visibleSections)
    val host = HomeSectionHost(
        navController = navController,
        controller = controller,
        interaction = interaction,
        policy = policy,
        currentTrackId = currentTrackId,
        hasActiveQueue = hasActiveQueue,
        songColumns = 2,
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gutter = magazineGutter(maxWidth)
        val songColumns = metroSongColumns(maxWidth)
        val layoutDirection = LocalLayoutDirection.current
        val sectionHost = host.copy(songColumns = songColumns)
        LazyColumn(
            state = listState,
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
            item(key = "home:masthead") {
                MagazineMasthead(
                    title = stringResource(R.string.home_title),
                    subtitle = pluralStringResource(R.plurals.home_subtitle, songCount, songCount),
                    onAction = { navController.navigate(AppRoute.SETTINGS) },
                    extraAction = {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable { navController.navigate(AppRoute.SEARCH) }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.search_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    },
                )
            }

            visibleSections.forEach { section ->
                val component = registry.get(section) ?: return@forEach
                val state = sectionStates[section] ?: HomeSectionState.Loading
                with(component) {
                    this@LazyColumn.render(sectionHost, state)
                }
            }
        }
        interaction.Render()
    }
}

@Composable
private fun collectSectionStates(
    registry: HomeSectionRegistry,
    sections: List<HomeSectionId>,
): Map<HomeSectionId, HomeSectionState<*>> {
    val result = LinkedHashMap<HomeSectionId, HomeSectionState<*>>()
    sections.forEach { id ->
        val component = registry.get(id) ?: return@forEach
        val state by component.state.collectAsStateWithLifecycle(initialValue = HomeSectionState.Loading)
        result[id] = state
    }
    return result
}

private fun sectionIdOfKey(key: String): HomeSectionId? {
    if (!key.startsWith("home:")) return null
    val raw = key.removePrefix("home:").substringBefore(':')
    return HomeSectionId.fromKey(raw)
}
