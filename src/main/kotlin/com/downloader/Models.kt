package com.downloader


data class DownloadConfig(
    val url: String,
    val downloadPath: String,
    val chunkSize: Long = 1024L * 1024,
    val threadCount: Int = 4,
    val maxRetries: Int = 3,
    val retryBaseDelayMs: Long = 500L,
    val connectTimeoutMs: Long = 5000L,
    val readTimeoutMs: Long = 30000L,
)

data class FileMetadata(
    val contentLength: Long,
    val acceptsRanges: Boolean,
)

data class ChunkDescriptor(
    val index: Int,
    val startByte: Long,
    val endByte: Long,
) {
    val size: Long
        get() = endByte - startByte + 1L
}

data class DownloadResult(
    val downloadPath: String,
    val totalBytes: Long,
    val chunksDownloaded: Int,
    val spentMs: Long,
    val wasParallel: Boolean,
) {
    val throughputMBps: Double
        get() = if (spentMs > 0L) totalBytes.toDouble() / (1024.0 * 1024.0) / (spentMs / 1000.0) else 0.0

    override fun toString(): String = buildString {
        appendLine("Download is completed.")
        appendLine("Download path: $downloadPath")
        appendLine("Size: ${totalBytes / 1024} KB ($totalBytes bytes)")
        appendLine("Chunks number: $chunksDownloaded")
        appendLine("Whether was parallel: $wasParallel")
        appendLine("Time: $spentMs ms")
        appendLine("Speed: ${"%.2f".format(throughputMBps)} MB/s")
    }
}
