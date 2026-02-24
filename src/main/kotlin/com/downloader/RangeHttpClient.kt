package com.downloader

interface RangeHttpClient : AutoCloseable {

    fun fetchMetadata(url: String): FileMetadata

    fun downloadChunk(url: String, chunk: ChunkDescriptor): ByteArray

    fun downloadFull(url: String): ByteArray
}
