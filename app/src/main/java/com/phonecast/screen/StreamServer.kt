package com.phonecast.screen

import android.util.Base64
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Tiny HTTP server.
 *  "/"       viewer page
 *  "/stream" MJPEG video
 *  "/ws"     WebSocket carrying touch / key / text input from the browser
 */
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

    private fun readLine(inp: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = inp.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == 10) break
            if (b != 13) sb.append(b.toChar())
            if (sb.length > 8192) return null
        }
        return sb.toString()
    }

    private fun handle(sock: Socket) {
        sockets.add(sock)
        try {
            sock.soTimeout = 5000
            sock.tcpNoDelay = true
            val inp = BufferedInputStream(sock.getInputStream(), 4096)
            val requestLine = readLine(inp) ?: return
            val headers = HashMap<String, String>()
            while (true) {
                val line = readLine(inp) ?: break
                if (line.isEmpty()) break
                val i = line.indexOf(':')
                if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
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
                "/stream" -> {
                    try {
                        sock.sendBufferSize = 64 * 1024
                    } catch (_: Exception) {
                    }
                    stream(os)
                }
                "/ws" -> websocket(os, inp, headers["sec-websocket-key"])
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

    // ---------- WebSocket (input channel) ----------

    private fun websocket(os: OutputStream, inp: InputStream, wsKey: String?) {
        if (wsKey == null) return
        val digest = MessageDigest.getInstance("SHA-1")
            .digest((wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
        val accept = Base64.encodeToString(digest, Base64.NO_WRAP)
        os.write(
            ("HTTP/1.1 101 Switching Protocols\r\n" +
                "Upgrade: websocket\r\n" +
                "Connection: Upgrade\r\n" +
                "Sec-WebSocket-Accept: " + accept + "\r\n\r\n").toByteArray()
        )
        os.flush()
        sendFrame(os, 1, (if (ControlService.available()) "c1" else "c0").toByteArray())

        val din = DataInputStream(inp)
        try {
            while (running) {
                val b0 = din.read()
                if (b0 < 0) break
                val b1 = din.read()
                if (b1 < 0) break
                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                var len = (b1 and 0x7F).toLong()
                if (len == 126L) len = din.readUnsignedShort().toLong()
                else if (len == 127L) len = din.readLong()
                if (len < 0 || len > 1_000_000) break
                val mask = ByteArray(4)
                if (masked) din.readFully(mask)
                val payload = ByteArray(len.toInt())
                din.readFully(payload)
                if (masked) {
                    for (i in payload.indices) {
                        payload[i] = (payload[i].toInt() xor mask[i and 3].toInt()).toByte()
                    }
                }
                if (opcode == 8) break
                if (opcode == 9) {
                    sendFrame(os, 10, payload)
                } else if (opcode == 1) {
                    val msg = String(payload, Charsets.UTF_8)
                    if (msg == "?") {
                        sendFrame(os, 1, (if (ControlService.available()) "c1" else "c0").toByteArray())
                    } else {
                        ControlService.handle(msg)
                    }
                }
            }
        } finally {
            ControlService.handle("x")
        }
    }

    private fun sendFrame(os: OutputStream, opcode: Int, data: ByteArray) {
        val n = data.size
        val header = when {
            n < 126 -> byteArrayOf((0x80 or opcode).toByte(), n.toByte())
            n < 65536 -> byteArrayOf((0x80 or opcode).toByte(), 126.toByte(), (n shr 8).toByte(), (n and 0xFF).toByte())
            else -> {
                val h = ByteArray(10)
                h[0] = (0x80 or opcode).toByte()
                h[1] = 127.toByte()
                for (i in 0..7) h[2 + i] = ((n.toLong() shr (8 * (7 - i))) and 0xFF).toByte()
                h
            }
        }
        val buf = ByteArray(header.size + n)
        System.arraycopy(header, 0, buf, 0, header.size)
        System.arraycopy(data, 0, buf, header.size, n)
        synchronized(os) {
            os.write(buf)
            os.flush()
        }
    }
}
