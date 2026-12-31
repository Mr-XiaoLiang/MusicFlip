package com.lollipop.auditory.state

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 共享内核的动作协调器：
 * 1) 后台触发按窗口防抖合并；2) 同一任务单飞执行；3) 执行期间到达的请求只保留一次补跑；
 * 4) 显式动作立即触发，但同样受单飞约束并与其他触发合并。读订阅不得调用此协调器。
 */
class SharedTaskCoordinator(
    private val scope: CoroutineScope,
    private val debounceMs: Long,
    private val task: suspend () -> Unit,
) {

    private val immediateRequests = Channel<Unit>(Channel.CONFLATED)
    private val debouncedRequests = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (ignored in debouncedRequests) {
                delay(debounceMs)
                while (debouncedRequests.tryReceive().isSuccess) {
                    // 防抖窗口内累计的重复触发全部吸收
                }
                immediateRequests.trySend(Unit)
            }
        }
        scope.launch {
            for (ignored in immediateRequests) {
                try {
                    task()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Throwable) {
                    // 任务内部负责发布失败状态，协调器只保证不中断后续请求
                }
                var hasPending = false
                while (immediateRequests.tryReceive().isSuccess) {
                    hasPending = true
                }
                if (hasPending) {
                    immediateRequests.trySend(Unit)
                }
            }
        }
    }

    fun request(debounced: Boolean) {
        if (debounced) {
            debouncedRequests.trySend(Unit)
        } else {
            immediateRequests.trySend(Unit)
        }
    }

}
