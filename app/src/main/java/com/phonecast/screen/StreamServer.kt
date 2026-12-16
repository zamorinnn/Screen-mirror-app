package com.phonecast.screen

import java.io.IOException
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Tiny HTTP server: "/" serves the viewer page, "/stream" serves MJPEG. */
class StreamServer(
    private val key: String,
    private val onClients: (Int) -> Unit
) {
    var port = 0
        private set

    private var serverSocket: ServerSocket? = null
    private val lock = ReentrantLock()
    private val cond = lock.newCondition()
    private var jpeg: ByteArray? = null
    private var seq = 0L
    @Volatile
    private var running = false
    private val pool = Executors.newCachedThreadPool()
    private val sockets = Collections.synchronizedSet(mutableSetOf<Socket>())
    private val clients = AtomicInteger(0)

    fun start(): Boolean {
        for (p in 8080..8090) {
            try {
                serverSocket = ServerSocket(p)
                port = p
                break
            } catch (_: IOException) {
            }
        }
        val s = serverSocket ?: return false
        running = true
        val t = Thread { acceptLoop(s) }
        t.isDaemon = true
        t.start()
        return true
    }

    fun publish(bytes: ByteArray) {
        lock.withLock {
            jpeg = bytes
            seq++
            cond.signalAll()
        }
    }

    fun stop() {
        running = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        synchronized(sockets) {
            for (s in sockets) {
                try {
                    s.close()
                } catch (_: Exception) {
                }
            }
        }
        lock.withLock { cond.signalAll() }
        pool.shutdownNow()
    }

    private fun acceptLoop(s: ServerSocket) {
        while (running) {
            val c = try {
                s.accept()
            } catch (_: Exception) {
                break
            }
            try {
                pool.execute { handle(c) }
            } catch (_: Exception) {
                try {
                    c.close()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun handle(sock: Socket) {
        sockets.add(sock)
        try {
            sock.soTimeout = 5000
            sock.tcpNoDelay = true
            val reader = sock.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            val requestLine = reader.readLine() ?: return
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }
            sock.soTimeout = 0

            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val target = parts[1]
            val path = target.substringBefore('?')
            val query = target.substringAfter('?', "")
            val k = query.split('&').firstOrNull { it.startsWith("k=") }?.substring(2)
            val os = sock.getOutputStream()

            if (path == "/favicon.ico") {
                respond(os, 204, "No Content", "text/plain", ByteArray(0))
                return
            }
            if (k != key) {
                respond(
                    os, 403, "Forbidden", "text/plain; charset=utf-8",
                    "Open the full link shown on your phone. It ends with ?k=CODE".toByteArray()
                )
                return
            }
            when (path) {
                "/" -> respond(os, 200, "OK", "text/html; charset=utf-8", Viewer.HTML.toByteArray())
                "/stream" -> stream(os)
                "/snapshot" -> {
                    val f = jpeg
                    if (f == null) respond(os, 404, "Not Found", "text/plain", "No frame yet".toByteArray())
                    else respond(os, 200, "OK", "image/jpeg", f)
                }
                else -> respond(os, 404, "Not Found", "text/plain", "Not found".toByteArray())
            }
        } catch (_: Exception) {
        } finally {
            sockets.remove(sock)
            try {
                sock.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun respond(os: OutputStream, code: Int, msg: String, type: String, body: ByteArray) {
        val head = "HTTP/1.1 $code $msg\r\n" +
            "Content-Type: $type\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Cache-Control: no-store\r\n" +
            "Connection: close\r\n\r\n"
        os.write(head.toByteArray())
        os.write(body)
        os.flush()
    }

    private fun stream(os: OutputStream) {
        onClients(clients.incrementAndGet())
        try {
            os.write(
                ("HTTP/1.1 200 OK\r\n" +
                    "Content-Type: multipart/x-mixed-replace; boundary=frame\r\n" +
                    "Cache-Control: no-store\r\n" +
                    "Pragma: no-cache\r\n" +
                    "Connection: close\r\n\r\n").toByteArray()
            )
            var last = -1L
            while (running) {
                var frame: ByteArray? = null
                lock.withLock {
                    if (seq == last) cond.await(1, TimeUnit.SECONDS)
                    frame = jpeg
                    last = seq
                }
                val f = frame ?: continue
                os.write(
                    ("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: " + f.size + "\r\n\r\n").toByteArray()
                )
                os.write(f)
                os.write("\r\n".toByteArray())
                os.flush()
            }
        } finally {
            onClients(clients.decrementAndGet())
        }
    }
}
