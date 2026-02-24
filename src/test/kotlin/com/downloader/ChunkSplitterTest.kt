package com.downloader

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ChunkSplitterTest {

    @Test
    fun `file smaller than chunk size creates one chunk`() {
        val chunks = splitIntoChunks(500L, 1024L)
        assertEquals(1, chunks.size)
        assertEquals(0L, chunks[0].startByte)
        assertEquals(499L, chunks[0].endByte)
        assertEquals(500L, chunks[0].size)
    }

    @Test
    fun `exact multiple of chunk size creates correct number of equal chunks`() {
        val chunks = splitIntoChunks(4096L, 1024L)
        assertEquals(4, chunks.size)
        assertEquals(0L, chunks[0].startByte); assertEquals(1023L, chunks[0].endByte)
        assertEquals(1024L, chunks[1].startByte); assertEquals(2047L, chunks[1].endByte)
        assertEquals(2048L, chunks[2].startByte); assertEquals(3071L, chunks[2].endByte)
        assertEquals(3072L, chunks[3].startByte); assertEquals(4095L, chunks[3].endByte)
        chunks.forEach { assertEquals(1024L, it.size) }
    }

    @Test
    fun `last chunk is smaller`() {
        val chunks = splitIntoChunks(1500L, 1024L)
        assertEquals(2, chunks.size)
        assertEquals(1024L, chunks[1].startByte)
        assertEquals(1499L, chunks[1].endByte)
        assertEquals(476L,  chunks[1].size)
    }

    @Test
    fun `chunks cover the entire file with no gaps and no overlaps`() {
        val contentLength = 5001L
        val chunkSize = 1024L
        val chunks = splitIntoChunks(contentLength, chunkSize)
        assertEquals(0L, chunks.first().startByte)
        assertEquals(contentLength - 1L, chunks.last().endByte)
        for (i in 1 until chunks.size) {
            assertEquals(
                chunks[i - 1].endByte + 1L,
                chunks[i].startByte,
                "Gap between chunk ${i - 1} and chunk $i",
            )
        }
        assertEquals(contentLength, chunks.sumOf { it.size })
    }

    @Test
    fun `chunk indices are starting from zero and are strictly sequential`() {
        val chunks = splitIntoChunks(3000L, 1000L)
        chunks.forEachIndexed { i, chunk ->
            assertEquals(i, chunk.index, "Chunk at position $i has wrong index")
        }
    }

    @Test
    fun `one byte file produces one chunk of size one`() {
        val chunks = splitIntoChunks(1L, 1024L)
        assertEquals(1, chunks.size)
        assertEquals(0L, chunks[0].startByte)
        assertEquals(0L, chunks[0].endByte)
        assertEquals(1L, chunks[0].size)
    }

    @Test
    fun `large file with small chunk size produces many chunks`() {
        val contentLength = 100L * 1024L * 1024L
        val chunkSize = 1024L * 1024L
        val chunks = splitIntoChunks(contentLength, chunkSize)
        assertEquals(100, chunks.size)
        assertEquals(contentLength, chunks.sumOf { it.size })
    }
}
