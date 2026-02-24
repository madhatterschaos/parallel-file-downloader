package com.downloader

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit


class ParallelDownloader(
    private val config: DownloadConfig,
    private val httpClient: RangeHttpClient = HttpRangeClient(
        connectTimeoutMs = config.connectTimeoutMs,
        readTimeoutMs = config.readTimeoutMs,
    ),
) : AutoCloseable {

    private val executor: ExecutorService = Executors.newFixedThreadPool(config.threadCount)

    var onProgress: ((downloaded: Long, total: Long, percent: Double) -> Unit)? = null

    fun download(): DownloadResult {
        val startTime = System.currentTimeMillis()
        val metadata = httpClient.fetchMetadata(config.url)
        return if (metadata.acceptsRanges && metadata.contentLength > 0L) {
            downloadParallel(metadata, startTime)
        } else {
            downloadSequential(metadata, startTime)
        }
    }

    private fun downloadParallel(metadata: FileMetadata, startTime: Long): DownloadResult {
        val chunks = splitIntoChunks(metadata.contentLength, config.chunkSize)
        val progressTracker = ProgressTracker(metadata.contentLength).apply {
            onProgress = this@ParallelDownloader.onProgress
        }
        val downloadFile = File(config.downloadPath)
        downloadFile.parentFile?.mkdirs()

        RandomAccessFile(downloadFile, "rw").use { raf ->
            raf.setLength(metadata.contentLength)
            raf.channel.use { channel ->
                val futures = chunks.map { chunk ->
                    executor.submit(
                        ChunkDownloader(
                            url = config.url,
                            chunk = chunk,
                            httpClient = httpClient,
                            channel = channel,
                            progressTracker = progressTracker,
                            maxRetries = config.maxRetries,
                            retryBaseDelayMs = config.retryBaseDelayMs
                        )
                    )
                }
                val errors = mutableListOf<String>()
                futures.forEachIndexed { i, future ->
                    try {
                        future.get()
                    } catch (e: ExecutionException) {
                        errors += "  Chunk $i: ${e.cause?.message ?: e.message}"
                    }
                }
                if (errors.isNotEmpty()) {
                    throw IOException(
                        "${errors.size}/${chunks.size} chunk(s) failed:\n${errors.joinToString("\n")}"
                    )
                }
            }
        }
        return DownloadResult(
            downloadPath = config.downloadPath,
            totalBytes = metadata.contentLength,
            chunksDownloaded = chunks.size,
            spentMs = System.currentTimeMillis() - startTime,
            wasParallel = true,
        )
    }

    private fun downloadSequential(metadata: FileMetadata, startTime: Long): DownloadResult {
        val effectiveTotal = if (metadata.contentLength > 0L) metadata.contentLength else -1L
        val progressTracker = ProgressTracker(effectiveTotal).apply {
            onProgress = this@ParallelDownloader.onProgress
        }
        val bytes = httpClient.downloadFull(config.url)
        val downloadFile = File(config.downloadPath)
        downloadFile.parentFile?.mkdirs()
        downloadFile.writeBytes(bytes)
        progressTracker.update(bytes.size.toLong())
        return DownloadResult(
            downloadPath = config.downloadPath,
            totalBytes = bytes.size.toLong(),
            chunksDownloaded = 1,
            spentMs = System.currentTimeMillis() - startTime,
            wasParallel = false,
        )
    }

    override fun close() {
        executor.shutdown()
        try {
            if (!executor.awaitTermination(30L, TimeUnit.SECONDS)) {
                executor.shutdownNow()
            }
        } catch (e: InterruptedException) {
            executor.shutdownNow()
            Thread.currentThread().interrupt()
        }
        httpClient.close()
    }
}

internal fun splitIntoChunks(contentLength: Long, chunkSize: Long): List<ChunkDescriptor> {
    require(contentLength > 0L) { "contentLength must be positive, not $contentLength" }
    require(chunkSize > 0L) { "chunkSize must be positive, not $chunkSize" }

    val chunks = mutableListOf<ChunkDescriptor>()
    var start = 0L
    var index = 0
    while (start < contentLength) {
        val end = minOf(start + chunkSize - 1L, contentLength - 1L)
        chunks += ChunkDescriptor(index = index++, startByte = start, endByte = end)
        start = end + 1L
    }
    return chunks
}
