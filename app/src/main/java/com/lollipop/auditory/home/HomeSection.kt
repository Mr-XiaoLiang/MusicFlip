package com.lollipop.auditory.home

import android.content.Context
import androidx.compose.foundation.lazy.LazyListScope
import androidx.navigation.NavController
import com.lollipop.auditory.data.store.HomeSectionId
import com.lollipop.auditory.data.store.TrackClickPolicy
import com.lollipop.auditory.di.AppContainer
import com.lollipop.auditory.player.state.PlayerController
import com.lollipop.auditory.ui.TrackInteractionState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** 统一分区状态模型；首页只读取该接口，不区分组件的数据来源。 */
sealed interface HomeSectionState<out T> {
    data object Loading : HomeSectionState<Nothing>
    data class Content<T>(val data: T, val refreshing: Boolean = false) : HomeSectionState<T>
    data object Empty : HomeSectionState<Nothing>
    data class Error(
        val kind: HomeSectionErrorKind,
        val message: String? = null,
        val canRetry: Boolean = true,
    ) : HomeSectionState<Nothing>
}

enum class HomeSectionErrorKind {
    NETWORK,
    PERMISSION,
    TIMEOUT,
    PARSE,
    UNKNOWN,
}

/** 组件渲染所需的共享宿主；仅包含导航、播放与交互能力，不包含任何分区数据。 */
data class HomeSectionHost(
    val navController: NavController,
    val controller: PlayerController,
    val interaction: TrackInteractionState,
    val policy: TrackClickPolicy,
    val currentTrackId: String?,
    val hasActiveQueue: Boolean,
    val songColumns: Int,
)

/** 分区组件统一接口：状态、激活、重试与渲染全部按接口约定。 */
interface HomeSectionComponent {
    val id: HomeSectionId
    val state: StateFlow<HomeSectionState<*>>
    fun setActive(active: Boolean)
    fun retry()
    fun LazyListScope.render(host: HomeSectionHost, state: HomeSectionState<*>)
}

/**
 * 组件通用基类：仅在激活时订阅数据流，失活时取消订阅并保留上次状态供快速恢复；
 * 子类只提供数据流构建与渲染，不直接接触扫描任务。
 */
abstract class BaseHomeSectionComponent<T : Any>(
    override val id: HomeSectionId,
    protected val appContext: Context,
) : HomeSectionComponent {

    private val mutableState = MutableStateFlow<HomeSectionState<T>>(HomeSectionState.Loading)
    override val state: StateFlow<HomeSectionState<*>> = mutableState

    private var active = false
    private var activeJob: Job? = null

    protected val latestState: HomeSectionState<T> get() = mutableState.value

    override fun setActive(active: Boolean) {
        this.active = active
        if (active) {
            ensureCollecting()
        } else {
            activeJob?.cancel()
            activeJob = null
        }
    }

    override fun retry() {
        retryInternal()
    }

    protected open fun retryInternal() {
        restartCollection()
    }

    protected fun restartCollection() {
        activeJob?.cancel()
        activeJob = null
        if (active) {
            mutableState.value = HomeSectionState.Loading
            ensureCollecting()
        }
    }

    private fun ensureCollecting() {
        if (activeJob == null) {
            activeJob = AppContainer.appScope.launch {
                buildFlow().collect { mutableState.value = it }
            }
        }
    }

    protected abstract fun buildFlow(): Flow<HomeSectionState<T>>
}

internal fun sectionItemKey(id: HomeSectionId, suffix: String): String = "home:${id.key}:$suffix"

internal fun classifySectionError(message: String?): HomeSectionErrorKind {
    val text = message.orEmpty().lowercase()
    return when {
        text.contains("permission") || text.contains("security") || text.contains("denied") -> HomeSectionErrorKind.PERMISSION
        text.contains("timeout") || text.contains("timed out") -> HomeSectionErrorKind.TIMEOUT
        text.contains("parse") || text.contains("format") -> HomeSectionErrorKind.PARSE
        else -> HomeSectionErrorKind.UNKNOWN
    }
}
