package com.downloader

import java.util.concurrent.atomic.AtomicLong

class ProgressTracker(val totalBytes: Long) {

    private val downloadedBytes = AtomicLong(0L)

    @Volatile
    var onProgress: ((downloaded: Long, total: Long, percent: Double) -> Unit)? = null

    fun update(bytesRead: Long) {
        val current = downloadedBytes.addAndGet(bytesRead)
        val percent = if (totalBytes > 0L) current.toDouble() / totalBytes * 100.0 else 0.0
        onProgress?.invoke(current, totalBytes, percent)
    }

    fun getDownloadedBytes(): Long = downloadedBytes.get()

    fun getPercentage(): Double =
        if (totalBytes > 0L) downloadedBytes.get().toDouble() / totalBytes * 100.0 else 0.0

    fun reset() = downloadedBytes.set(0L)
}
