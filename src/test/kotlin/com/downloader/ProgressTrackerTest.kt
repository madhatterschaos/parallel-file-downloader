package com.downloader

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ProgressTrackerTest {
    @Test
    fun `initial state is zero bytes and zero percent`() {
        val tracker = ProgressTracker(1000L)
        assertEquals(0L, tracker.getDownloadedBytes())
        assertEquals(0.0, tracker.getPercentage(), 0.001)
    }

    @Test
    fun `update stores bytes correctly`() {
        val tracker = ProgressTracker(1000L)
        tracker.update(100L)
        tracker.update(200L)
        assertEquals(300L, tracker.getDownloadedBytes())
        assertEquals(30.0, tracker.getPercentage(), 0.001)
    }

    @Test
    fun `concurrent updates from 100 threads are all counted`() {
        val totalBytes = 10000L
        val tracker = ProgressTracker(totalBytes)
        val threadCount = 100
        val bytesPerThread = totalBytes / threadCount
        val latch = CountDownLatch(threadCount)
        val pool = Executors.newFixedThreadPool(threadCount)
        repeat(threadCount) {
            pool.submit {
                tracker.update(bytesPerThread)
                latch.countDown()
            }
        }
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Threads did not finish in time")
        pool.shutdown()
        assertEquals(totalBytes, tracker.getDownloadedBytes())
        assertEquals(100.0, tracker.getPercentage(), 0.001)
    }

    @Test
    fun `onProgress callback gets correct downloaded, total and percent values`() {
        val tracker = ProgressTracker(1000L)
        var capturedDownloaded = 0L
        var capturedTotal = 0L
        var capturedPercent = 0.0
        tracker.onProgress = { d, t, p ->
            capturedDownloaded = d
            capturedTotal = t
            capturedPercent = p
        }
        tracker.update(500L)
        assertEquals(500L, capturedDownloaded)
        assertEquals(1000L, capturedTotal)
        assertEquals(50.0, capturedPercent, 0.001)
    }

    @Test
    fun `percentage is zero when totalBytes is zero`() {
        val tracker = ProgressTracker(0L)
        tracker.update(100L)
        assertEquals(0.0, tracker.getPercentage(), 0.001)
    }

    @Test
    fun `reset clears downloaded bytes back to zero`() {
        val tracker = ProgressTracker(1000L)
        tracker.update(600L)
        tracker.reset()
        assertEquals(0L, tracker.getDownloadedBytes())
        assertEquals(0.0, tracker.getPercentage(), 0.001)
    }

    @Test
    fun `callback is not invoked when onProgress is null`() {
        val tracker = ProgressTracker(1000L)
        assertDoesNotThrow { tracker.update(100L) }
    }
}
