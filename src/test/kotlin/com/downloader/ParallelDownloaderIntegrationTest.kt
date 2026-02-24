package com.downloader

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random

class ParallelDownloaderIntegrationTest {
    private lateinit var testServer: TestHttpServer
    private lateinit var outputFile: File

    @BeforeEach
    fun setUp() {
        outputFile = File.createTempFile("parallel-downloader-it", ".bin").also { it.delete() }
    }

    @AfterEach
    fun tearDown() {
        if (::testServer.isInitialized) testServer.stop()
        outputFile.delete()
    }

    @Test
    fun `downloads small file and the result matches each source's byte`() {
        val content = "Hello, blablabla world!".repeat(50).toByteArray()
        testServer = TestHttpServer(content)
        val config = DownloadConfig(
            url = "${testServer.baseUrl}/file",
            downloadPath = outputFile.absolutePath,
            chunkSize = 64L,
            threadCount = 4,
        )
        ParallelDownloader(config).use { it.download() }
        assertArrayEquals(content, outputFile.readBytes())
    }

    @Test
    fun `downloads some binary file and SHA-256 digest is the same`() {
        val content = ByteArray(10 * 1024).also { Random(42L).nextBytes(it) }
        testServer = TestHttpServer(content)
        val config = DownloadConfig(
            url = "${testServer.baseUrl}/file",
            downloadPath = outputFile.absolutePath,
            chunkSize = 1024L,
            threadCount = 8,
        )
        val result = ParallelDownloader(config).use { it.download() }
        assertTrue(result.wasParallel)
        assertEquals(content.size.toLong(), result.totalBytes)
        val sha256 = MessageDigest.getInstance("SHA-256")
        assertArrayEquals(
            sha256.digest(content),
            sha256.digest(outputFile.readBytes()),
            "SHA-256 digests do not match, the file's content is corrupted",
        )
    }

    @Test
    fun `falls back to sequential download when server does not advertise Accept-Ranges`() {
        val content = "Sequential fallback content".toByteArray()
        testServer = TestHttpServer(content, supportsRanges = false)
        val config = DownloadConfig(
            url = "${testServer.baseUrl}/file",
            downloadPath = outputFile.absolutePath,
        )
        val result = ParallelDownloader(config).use { it.download() }
        assertFalse(result.wasParallel)
        assertArrayEquals(content, outputFile.readBytes())
    }

    @Test
    fun `progress tracker reaches 100 percent on successful download`() {
        val content = ByteArray(5 * 1024).also { Random(0L).nextBytes(it) }
        testServer = TestHttpServer(content)
        val progressValues = mutableListOf<Double>()
        val config = DownloadConfig(
            url = "${testServer.baseUrl}/file",
            downloadPath = outputFile.absolutePath,
            chunkSize = 512L,
            threadCount = 4,
        )
        ParallelDownloader(config).use { downloader ->
            downloader.onProgress = { _, _, pct -> synchronized(progressValues) { progressValues += pct } }
            downloader.download()
        }
        assertTrue(progressValues.isNotEmpty(), "Expected at least one progress update")
        assertEquals(100.0, progressValues.last(), 0.01)
    }

    @Test
    fun `downloads a file with one byte correctly`() {
        val content = byteArrayOf(0x7F)
        testServer = TestHttpServer(content)
        val config = DownloadConfig(
            url = "${testServer.baseUrl}/file",
            downloadPath = outputFile.absolutePath,
            chunkSize = 1024L,
        )
        ParallelDownloader(config).use { it.download() }
        assertArrayEquals(content, outputFile.readBytes())
    }

    @Test
    fun `DownloadResult contains correct chunk count and byte total`() {
        val chunkSize = 512L
        val content = ByteArray(2048)
        testServer = TestHttpServer(content)
        val config = DownloadConfig(
            url = "${testServer.baseUrl}/file",
            downloadPath = outputFile.absolutePath,
            chunkSize = chunkSize,
            threadCount = 2,
        )
        val result = ParallelDownloader(config).use { it.download() }
        assertEquals(2048L, result.totalBytes)
        assertEquals(4, result.chunksDownloaded)
        assertTrue(result.wasParallel)
        assertTrue(result.spentMs >= 0L)
    }

    @Test
    fun `downloads with chunk size larger than file size`() {
        val content = "Short file".toByteArray()
        testServer = TestHttpServer(content)
        val config = DownloadConfig(
            url = "${testServer.baseUrl}/file",
            downloadPath = outputFile.absolutePath,
            chunkSize = 1024L * 1024L,
            threadCount = 4,
        )
        val result = ParallelDownloader(config).use { it.download() }
        assertEquals(1, result.chunksDownloaded)
        assertArrayEquals(content, outputFile.readBytes())
    }
}
