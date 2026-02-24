package com.downloader

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.Executors

class TestHttpServer(
    private val content: ByteArray,
    private val supportsRanges: Boolean = true,
) {
    private val server: HttpServer = HttpServer.create(InetSocketAddress(0), 0)

    val port: Int get() = (server.address as InetSocketAddress).port

    val baseUrl: String get() = "http://localhost:$port"

    init {
        server.createContext("/") { exchange -> handle(exchange) }
        server.executor = Executors.newFixedThreadPool(8)
        server.start()
    }

    private fun handle(exchange: HttpExchange) {
        try {
            when (exchange.requestMethod.uppercase()) {
                "HEAD" -> handleHead(exchange)
                "GET" -> handleGet(exchange)
                else -> { exchange.sendResponseHeaders(405, -1); exchange.close() }
            }
        } catch (e: Exception) {
            runCatching { exchange.sendResponseHeaders(500, -1); exchange.close() }
        }
    }

    private fun handleHead(exchange: HttpExchange) {
        exchange.responseHeaders.apply {
            set("Content-Length", content.size.toString())
            set("Content-Type", "application/octet-stream")
            if (supportsRanges) set("Accept-Ranges", "bytes")
        }
        exchange.sendResponseHeaders(200, -1)
        exchange.close()
    }

    private fun handleGet(exchange: HttpExchange) {
        val rangeHeader = exchange.requestHeaders.getFirst("Range")
        if (rangeHeader != null && supportsRanges && rangeHeader.startsWith("bytes=")) {
            handleRangeGet(exchange, rangeHeader)
        } else {
            exchange.responseHeaders.apply {
                set("Content-Length", content.size.toString())
                set("Content-Type", "application/octet-stream")
            }
            exchange.sendResponseHeaders(200, content.size.toLong())
            exchange.responseBody.use { it.write(content) }
            exchange.close()
        }
    }

    private fun handleRangeGet(exchange: HttpExchange, rangeHeader: String) {
        val range = rangeHeader.removePrefix("bytes=")
        val (startStr, endStr) = range.split("-")
        val start = startStr.toInt()
        val end   = endStr.toInt()
        val slice = content.sliceArray(start..end)
        exchange.responseHeaders.apply {
            set("Content-Range",  "bytes $start-$end/${content.size}")
            set("Content-Length", slice.size.toString())
            set("Content-Type",   "application/octet-stream")
        }
        exchange.sendResponseHeaders(206, slice.size.toLong())
        exchange.responseBody.use { it.write(slice) }
        exchange.close()
    }

    fun stop() = server.stop(0)
}
