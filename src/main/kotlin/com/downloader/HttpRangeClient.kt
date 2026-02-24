package com.downloader

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

class HttpRangeClient(
    private val connectTimeoutMs: Long = 5000L,
    private val readTimeoutMs: Long = 30000L,
) : RangeHttpClient {

    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(connectTimeoutMs))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    override fun fetchMetadata(url: String): FileMetadata {
        val request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .method("HEAD", HttpRequest.BodyPublishers.noBody())
            .timeout(Duration.ofMillis(readTimeoutMs))
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.discarding())
        check(response.statusCode() in 200..299) {
            "HEAD request failed: http is ${response.statusCode()} for $url"
        }
        val contentLength = response.headers().firstValueAsLong("content-length").orElse(-1L)
        val acceptsRanges = response.headers()
            .firstValue("accept-ranges")
            .map { it.equals("bytes", ignoreCase = true) }
            .orElse(false)
        return FileMetadata(contentLength = contentLength, acceptsRanges = acceptsRanges)
    }

    override fun downloadChunk(url: String, chunk: ChunkDescriptor): ByteArray {
        val request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .header("Range", "bytes=${chunk.startByte}-${chunk.endByte}")
            .GET()
            .timeout(Duration.ofMillis(readTimeoutMs))
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
        check(response.statusCode() == 206) {
            "Expected code 206 for chunk ${chunk.index} " +
                "(bytes ${chunk.startByte}-${chunk.endByte}), have ${response.statusCode()}"
        }
        return response.body()
    }

    override fun downloadFull(url: String): ByteArray {
        val request = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .GET()
            .timeout(Duration.ofMillis(readTimeoutMs))
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
        check(response.statusCode() in 200..299) {
            "Full download failed: http is ${response.statusCode()} for $url"
        }
        return response.body()
    }

    override fun close() = client.close()
}
