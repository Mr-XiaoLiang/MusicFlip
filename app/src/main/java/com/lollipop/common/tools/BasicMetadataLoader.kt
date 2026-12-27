package com.lollipop.common.tools

import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

abstract class BasicMetadataLoader<I : Any, T : Any> {

    private val scope by lazy {
        CoroutineScope(Dispatchers.IO + SupervisorJob())
    }

    /**
     * 任务集合
     * 流被关闭，任务也不关闭，直到执行完
     */
    private val taskMap = ConcurrentHashMap<String, Deferred<T>>()

    /**
     * 缓存正在进行的流，利用 ConcurrentHashMap 保证线程安全
     */
    private val activeFlows = ConcurrentHashMap<String, Flow<T>>()

    /**
     * 缓存最近的结果，利用 LruCache 保证内存占用
     */
    private val cache = LruCache<String, T>(100)

    /**
     * 发起加载
     */
    fun load(input: I): Flow<T> {
        val key = inputKey(input)
        val cached = cache.get(key)
        if (cached != null) {
            return flowOf(cached)
        }
        return activeFlows.computeIfAbsent(key) { id ->
            flow {
                // 加载数据
                val result = executePhysicalLoad(input, id)
                // 缓存数据
                cache.put(id, result)
                // 发射数据
                emit(result)
            }.shareIn(
                scope = scope,
                // WhileSubscribed(0) 表示只要订阅者人数归零，立刻释放底层资源，不留尾巴
                started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5000),
                replay = 1 // 缓存最新结果，确保后进来的组件能立刻拿到数据
            ).onCompletion {
                // 当这个 Flow 的所有订阅者都断开时（比如页面退出了、列表划走了），自动从 Map 中移除
                activeFlows.remove(id)
            }
        }
    }

    /**
     * 底层物理加载：绝对单例、绝对不可打断、必须死等成功
     */
    private suspend fun executePhysicalLoad(input: I, key: String): T {
        // 利用 ioScope.async 加上 computeIfAbsent，实现全应用进程级别的“唯一任务锁”
        val deferredTask = taskMap.computeIfAbsent(key) { itemId ->
            scope.async {
                try {
                    return@async loadMetadata(input)
                } finally {
                    val ignored = taskMap.remove(itemId)
                }
            }
        }
        // 使用 NonCancellable 保证：哪怕外部页面划走了、协程取消了，这里也会死等底层把文件写完，绝不半途撤销
        return withContext(NonCancellable) {
            deferredTask.await()
        }
    }

    protected abstract fun loadMetadata(input: I): T

    protected abstract fun inputKey(input: I): String

}