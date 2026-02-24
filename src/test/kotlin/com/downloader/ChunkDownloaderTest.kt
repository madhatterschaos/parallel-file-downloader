package com.downloader

import io.mockk.clearAllMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

class ChunkDownloaderTest {
    private val mockHttpClient = mockk<RangeHttpClient>()
    private lateinit var tempFile: File
    private lateinit var raf: RandomAccessFile
    private lateinit var channel: FileChannel

    @BeforeEach
    fun setUp() {
        tempFile = File.createTempFile("chunk-downloader-test", ".bin")
        raf = RandomAccessFile(tempFile, "rw")
        raf.setLength(4096)
        channel = raf.channel
    }

    @AfterEach
    fun tearDown() {
        channel.close()
        raf.close()
        tempFile.delete()
        clearAllMocks()
    }

    @Test
    fun `succeeds on first attempt and reports progress`() {
        val chunk = ChunkDescriptor(0, 0L, 9L)
        val data = "0123456789".toByteArray()
        val tracker = ProgressTracker(10L)
        every { mockHttpClient.downloadChunk(any(), chunk) } returns data
        ChunkDownloader(
            url = "http://test/file",
            chunk = chunk,
            httpClient = mockHttpClient,
            channel = channel,
            progressTracker = tracker,
            maxRetries = 3,
        ).call()
        assertEquals(10L, tracker.getDownloadedBytes())
        verify(exactly = 1) { mockHttpClient.downloadChunk(any(), chunk) }
    }

    @Test
    fun `retries once after a transient failure and then succeeds`() {
        val chunk = ChunkDescriptor(0, 0L, 9L)
        val data = "0123456789".toByteArray()
        val tracker = ProgressTracker(10L)
        every { mockHttpClient.downloadChunk(any(), chunk) }
            .throws(IOException("Connection reset"))
            .andThen(data)
        ChunkDownloader(
            url = "http://test/file",
            chunk = chunk,
            httpClient = mockHttpClient,
            channel = channel,
            progressTracker = tracker,
            maxRetries = 3,
            retryBaseDelayMs = 0L,
        ).call()
        assertEquals(10L, tracker.getDownloadedBytes())
        verify(exactly = 2) { mockHttpClient.downloadChunk(any(), chunk) }
    }

    @Test
    fun `throws IOException after all retries are exhausted`() {
        val chunk = ChunkDescriptor(1, 10L, 19L)
        val tracker = ProgressTracker(100L)
        every { mockHttpClient.downloadChunk(any(), chunk) }
            .throws(IOException("Server unavailable"))
        val downloader = ChunkDownloader(
            url = "http://test/file",
            chunk = chunk,
            httpClient = mockHttpClient,
            channel = channel,
            progressTracker = tracker,
            maxRetries = 3,
            retryBaseDelayMs = 0L,
        )
        assertThrows<IOException> { downloader.call() }
        verify(exactly = 3) { mockHttpClient.downloadChunk(any(), chunk) }
        assertEquals(0L, tracker.getDownloadedBytes())
    }

    @Test
    fun `writes bytes to the correct offset`() {
        val offset = 200L
        val data = "HelloChunk".toByteArray()
        val chunk = ChunkDescriptor(0, offset, offset + data.size - 1)
        val tracker = ProgressTracker(4096L)
        every { mockHttpClient.downloadChunk(any(), chunk) } returns data
        ChunkDownloader(
            url = "http://test/file",
            chunk = chunk,
            httpClient = mockHttpClient,
            channel = channel,
            progressTracker = tracker,
            maxRetries = 1,
        ).call()
        val buf = ByteBuffer.allocate(data.size)
        channel.read(buf, offset)
        assertArrayEquals(data, buf.array())
    }

    @Test
    fun `returned ChunkDescriptor is the same object`() {
        val chunk = ChunkDescriptor(7, 512L, 1023L)
        val data = ByteArray(512) { 0xAB.toByte() }
        val tracker = ProgressTracker(4096L)
        every { mockHttpClient.downloadChunk(any(), chunk) } returns data
        val result = ChunkDownloader(
            url = "http://test/file",
            chunk = chunk,
            httpClient = mockHttpClient,
            channel = channel,
            progressTracker = tracker,
            maxRetries = 1,
        ).call()
        assertEquals(chunk, result)
    }

    @Test
    fun `two chunks written concurrently do not interfere with each other`() {
        val data0 = ByteArray(512) { 0xAA.toByte() }
        val data1 = ByteArray(512) { 0xBB.toByte() }
        val chunk0 = ChunkDescriptor(0, 0L, 511L)
        val chunk1 = ChunkDescriptor(1, 512L, 1023L)
        val tracker = ProgressTracker(1024L)
        every { mockHttpClient.downloadChunk(any(), chunk0) } returns data0
        every { mockHttpClient.downloadChunk(any(), chunk1) } returns data1
        val t0 = Thread {
            ChunkDownloader("http://test/file", chunk0, mockHttpClient, channel, tracker, 1).call()
        }
        val t1 = Thread {
            ChunkDownloader("http://test/file", chunk1, mockHttpClient, channel, tracker, 1).call()
        }
        t0.start(); t1.start()
        t0.join();  t1.join()
        assertEquals(1024L, tracker.getDownloadedBytes())
        val buf0 = ByteBuffer.allocate(512); channel.read(buf0, 0L)
        val buf1 = ByteBuffer.allocate(512); channel.read(buf1, 512L)
        assertTrue(buf0.array().all { it == 0xAA.toByte() }, "Chunk 0 data corrupted")
        assertTrue(buf1.array().all { it == 0xBB.toByte() }, "Chunk 1 data corrupted")
    }
}
