# Parallel File Downloader

A parallel file downloader, which collects data from specified URL, written in Kotlin.

The key idea of this implementation is using positional writes, so that each thread writes to its own part of the file concurrently. 
Since the such parts of the file are not intersecting, the threads will not interfere with each other.

---

## Project structure

```
src/
├── main/kotlin/com/downloader/
│   ├── Models.kt               # All models used by downloader
│   ├── ProgressTracker.kt      # Thread-safe progress tracker
│   ├── RangeHttpClient.kt      # Interface for working with http 
│   ├── HttpRangeClient.kt      # Implementation for working with http
│   ├── ChunkDownloader.kt      # Downloader of a chunk of a file
│   ├── ParallelDownloader.kt   # Manages the whole process and splitting file into chunks
│   └── Main.kt                 # Starts the whole downloader
└── test/kotlin/com/downloader/ # Tests and http server for them
    ├── ProgressTrackerTest.kt
    ├── ChunkSplitterTest.kt
    ├── ChunkDownloaderTest.kt
    ├── TestHttpServer.kt
    └── ParallelDownloaderIntegrationTest.kt
```
---

**Tests and what they are checking**

| Test class                          | What it covers                                                                                         |
|-------------------------------------|--------------------------------------------------------------------------------------------------------|
| `ProgressTrackerTest`               | Atomicity, concurrency of 100 threads, callback, reset, zero and total edge case                       |
| `ChunkSplitterTest`                 | Exact-multiple, remainder chunk, no-gaps are saved, sequential indices, large file                     |
| `ChunkDownloaderTest`               | Success, one retry and then success, all retries are exhausted, correct file offset, concurrent writes |
| `ParallelDownloaderIntegrationTest` | Text file, binary and SHA-256 check, no ranges fallback, progress tracking, one byte file              |

---

## Building

```bash
./gradlew build
```

---

## Running unit tests

```bash
./gradlew test
```

---

## Usage

```bash
./gradlew run --args="<url> [download path] [options]"
```

| Option                 | Default          | Description                  |
|------------------------|------------------|------------------------------|
| `--chunk-size <bytes>` | `1048576` (1 MB) | Bytes per chunk              |
| `--threads <number>`   | `4`              | Parallel downloading threads |
| `--retries <number>`   | `3`              | Max retries per failed chunk |

**Examples of usage**

```bash
# Download the file under the name in URL 
./gradlew run --args="http://localhost:8080/my-local-file.txt"

# Download the file specifying all options
./gradlew run --args="http://localhost:8080/my-local-file.txt result.txt --threads 8 --chunk-size 123456"
```

---

## Test using Docker

### 1. Start the server

```bash
docker run --rm -p 8080:80 \
  -v /path/to/your/local/directory:/usr/local/apache2/htdocs/ \
  httpd:latest
```

### 2. Check that the server supports ranges

```bash
# HEAD request should contain 'bytes' and 'Content-Length'
curl -I http://localhost:8080/my-local-file.txt

# Range request should have http 206 and correct number of bytes
curl -v -H "Range: bytes=0-1023" http://localhost:8080/my-local-file.txt -o chunk.txt
wc -c chunk.txt
```

### 3. Download in parallel

```bash
./gradlew run --args="http://localhost:8080/my-local-file.txt downloaded.txt \
  --threads 8 --chunk-size 524288"
```

### 4. Verify that hash stayed the same

```powershell
# True if identical, False if corrupted
(Get-FileHash "my-local-file.txt" -Algorithm MD5).Hash -eq (Get-FileHash "downloaded.txt" -Algorithm MD5).Hash
```


