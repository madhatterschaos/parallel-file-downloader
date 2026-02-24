package com.downloader

import kotlin.system.exitProcess

fun main(args: Array<String>) {
    if (args.isEmpty()) {
        printUsage()
        return
    }
    val url = args[0]
    val downloadPath = if (args.size > 1 && !args[1].startsWith("--")) args[1] else getFilename(url)
    val optionArgs = if (args.size > 1 && !args[1].startsWith("--")) args.drop(2) else args.drop(1)
    val config = parseConfig(url, downloadPath, optionArgs)

    println("Parallel File Downloader")
    println("URL: ${config.url}")
    println("Download path: ${config.downloadPath}")
    println("Chunk size: ${config.chunkSize / 1024} KB")
    println("Threads number: ${config.threadCount}")
    println("Max number of retries: ${config.maxRetries}\n")

    ParallelDownloader(config).use { downloader ->
        var lastPct = -1
        downloader.onProgress = { downloaded, total, percent ->
            val pct = percent.toInt()
            if (pct > lastPct) {
                lastPct = pct
                val bar = "#".repeat(pct / 2).padEnd(50)
                print("\r[$bar] $pct% (${downloaded / 1024}/${total / 1024} KB)")
                System.out.flush()
            }
        }
        try {
            val result = downloader.download()
            println()
            println()
            print(result)
        } catch (e: Exception) {
            println()
            System.err.println("Error: ${e.message}")
            exitProcess(1)
        }
    }
}

private fun parseConfig(url: String, downloadPath: String, args: List<String>): DownloadConfig {
    var chunkSize = 1024L * 1024
    var threadCount = 4
    var maxRetries = 3
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--chunk-size" -> chunkSize = args[++i].toLong()
            "--threads" -> threadCount = args[++i].toInt()
            "--retries" -> maxRetries = args[++i].toInt()
            else -> System.err.println("Warning: unknown option name '${args[i]}'")
        }
        i++
    }
    return DownloadConfig(
        url = url,
        downloadPath = downloadPath,
        chunkSize = chunkSize,
        threadCount = threadCount,
        maxRetries = maxRetries,
    )
}

private fun getFilename(url: String): String =
    url.substringAfterLast('/').takeIf { it.isNotBlank() } ?: "downloaded_file"

private fun printUsage() {
    println(
        """
        Usage: downloader <url> [download path] [options]

        Options:
          --chunk-size <bytes>  Size of a chunk in bytes (by default: 1048576 = 1 MB)
          --threads <number>    Number of downloading threads (by default: 4)
          --retries <number>    Number of max retries per chunk (by default: 3)

        Usage examples:
          downloader http://localhost:8080/my-local-file.txt
          downloader http://localhost:8080/my-local-file.txt result.txt --threads 5 --chunk-size 1234567
        """
    )
}
