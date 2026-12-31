package com.lollipop.auditory.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class SharedTaskCoordinatorTest {

    @Test
    fun debouncedRequestsWithinWindowRunOnce() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val runs = AtomicInteger()
        try {
            val coordinator = SharedTaskCoordinator(scope, debounceMs = 120L) {
                runs.incrementAndGet()
            }
            repeat(5) {
                coordinator.request(debounced = true)
                delay(10)
            }
            delay(350)
            assertEquals(1, runs.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun immediateRequestsDuringExecutionCollapseIntoOneRerun() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val runs = AtomicInteger()
        try {
            val coordinator = SharedTaskCoordinator(scope, debounceMs = 120L) {
                runs.incrementAndGet()
                delay(80)
            }
            coordinator.request(debounced = false)
            delay(15)
            repeat(5) { coordinator.request(debounced = false) }
            delay(400)
            assertEquals(2, runs.get())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun explicitRequestSkipsDebounceWindow() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val runs = AtomicInteger()
        try {
            val coordinator = SharedTaskCoordinator(scope, debounceMs = 1_000L) {
                runs.incrementAndGet()
            }
            coordinator.request(debounced = false)
            delay(200)
            assertEquals(1, runs.get())
        } finally {
            scope.cancel()
        }
    }

}
