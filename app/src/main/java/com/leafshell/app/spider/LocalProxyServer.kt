package com.leafshell.app.spider

import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight 127.0.0.1 HTTP server exposing /proxy?do=... for CatVod/XY/PG/ZX spiders.
 */
object LocalProxyServer {
    private val started = AtomicBoolean(false)
    private val pool = Executors.newCachedThreadPool()
    @Volatile
    private var serverPort: Int = 9978

    fun getPort(): Int {
        ensureStarted()
        return serverPort
    }

    fun ensureStarted() {
        if (!started.compareAndSet(false, true)) return
        pool.execute {
            runCatching {
                val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
                serverPort = ss.localPort
                while (!ss.isClosed) {
                    val client = ss.accept()
                    pool.execute { handleClient(client) }
                }
            }.onFailure {
                started.set(false)
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            runCatching {
                val reader = BufferedReader(InputStreamReader(BufferedInputStream(s.getInputStream())))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                val rawPath = parts.getOrNull(1) ?: return
                val headers = LinkedHashMap<String, String>()
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    val idx = line.indexOf(':')
                    if (idx > 0) {
                        headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                    }
                }
                val params = parseQuery(rawPath)
                headers["range"]?.let { params["range"] = it }
                val res = SpiderEngine.dispatchProxy(params)
                val out = s.getOutputStream()
                if (res == null || res.size < 3) {
                    out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    out.flush()
                    return
                }
                val code = (res[0] as? Int) ?: 200
                val mime = (res[1] as? String) ?: "application/octet-stream"
                val stream: InputStream = when (val body = res[2]) {
                    is InputStream -> body
                    is ByteArray -> ByteArrayInputStream(body)
                    is String -> ByteArrayInputStream(body.toByteArray())
                    else -> ByteArrayInputStream(ByteArray(0))
                }
                val extraHeaders = (res.getOrNull(3) as? Map<*, *>)?.entries
                    ?.joinToString("") { "${it.key}: ${it.value}\r\n" }
                    .orEmpty()
                val statusText = when (code) {
                    206 -> "Partial Content"
                    302 -> "Found"
                    else -> "OK"
                }
                val head = "HTTP/1.1 $code $statusText\r\nContent-Type: $mime\r\n${extraHeaders}Connection: close\r\n\r\n"
                out.write(head.toByteArray())
                stream.use { it.copyTo(out, 32 * 1024) }
                out.flush()
            }
        }
    }

    private fun parseQuery(path: String): MutableMap<String, String> {
        val map = LinkedHashMap<String, String>()
        val qIdx = path.indexOf('?')
        if (qIdx < 0) return map
        val query = path.substring(qIdx + 1)
        for (pair in query.split("&")) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                map[k] = v
            }
        }
        return map
    }
}
