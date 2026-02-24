package com.downloader

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Callable

class ChunkDownloader(
    private val url: String,
    private val chunk: ChunkDescriptor,
    private val httpClient: RangeHttpClient,
    private val channel: FileChannel,
    private val progressTracker: ProgressTracker,
    private val maxRetries: Int = 3,
    private val retryBaseDelayMs: Long = 500L,
) : Callable<ChunkDescriptor> {

    override fun call(): ChunkDescriptor {
        var lastException: Exception? = null
        for (attempt in 1..maxRetries) {
            try {
                val bytes = httpClient.downloadChunk(url, chunk)
                writeToChannel(bytes)
                progressTracker.update(bytes.size.toLong())
                return chunk
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                throw e
            } catch (e: Exception) {
                lastException = e
                if (attempt < maxRetries) {
                    Thread.sleep(retryBaseDelayMs * attempt)
                }
            }
        }
        throw IOException(
            "Chunk ${chunk.index} (bytes range ${chunk.startByte}-${chunk.endByte}) " +
                    "failed after $maxRetries attempt(s)",
            lastException
        )
    }

    private fun writeToChannel(bytes: ByteArray) {
        val buffer = ByteBuffer.wrap(bytes)
        var position = chunk.startByte
        while (buffer.hasRemaining()) {
            val written = channel.write(buffer, position)
            position += written
        }
    }
}
