package com.example.hotspotchess.net

import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

const val PORT = 8765

/** Line-based TCP socket connection. */
class Conn(private val s: Socket) : Connection {
    private val ex = Executors.newSingleThreadExecutor()
    private val out = s.getOutputStream().bufferedWriter()

    override fun send(line: String) {
        ex.execute {
            try {
                out.write(line)
                out.write("\n")
                out.flush()
            } catch (_: Exception) {}
        }
    }

    override fun listen(onLine: (String) -> Unit, onClose: () -> Unit) {
        Thread {
            try {
                s.getInputStream().bufferedReader().forEachLine(onLine)
            } catch (_: Exception) {}
            onClose()
        }.apply { name = "tcp-listen"; isDaemon = true; start() }
    }

    override fun close() {
        ex.execute { try { s.close() } catch (_: Exception) {} }
        ex.shutdown()
    }
}

/** Host side: wait for exactly one guest on TCP [PORT]. */
class Server : HostListener {
    // Publish the socket before bind/accept so Cancel can close it even while starting up.
    @Volatile private var ss: ServerSocket? = null
    @Volatile private var stopped = false

    override fun start(onConn: (Connection) -> Unit, onError: (String) -> Unit) {
        Thread {
            val server = ServerSocket()
            ss = server
            try {
                server.reuseAddress = true
                server.bind(InetSocketAddress(PORT))
                val c = server.accept()
                server.close()
                ss = null
                c.tcpNoDelay = true
                if (stopped) {
                    c.close()
                    return@Thread
                }
                onConn(Conn(c))
            } catch (e: Exception) {
                if (!stopped) onError(e.message ?: "network error")
            } finally {
                try { server.close() } catch (_: Exception) {}
                if (ss === server) ss = null
            }
        }.apply { name = "tcp-server"; isDaemon = true; start() }
    }

    override fun stop() {
        stopped = true
        try { ss?.close() } catch (_: Exception) {}
    }
}

/** Guest side: connect to the host's IP address on TCP [PORT]. */
fun connectTo(ip: String, onOk: (Connection) -> Unit, onError: (String) -> Unit) {
    Thread {
        try {
            val s = Socket()
            s.connect(InetSocketAddress(ip, PORT), 15_000)
            s.tcpNoDelay = true
            onOk(Conn(s))
        } catch (e: Exception) {
            onError(e.message ?: "could not connect")
        }
    }.apply { name = "tcp-connect"; isDaemon = true; start() }
}
