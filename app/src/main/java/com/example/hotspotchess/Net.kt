package com.example.hotspotchess

import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors

const val PORT = 8765

/** Line-based text connection. Messages: START w|b, MOVE e2e4, RESIGN, DRAW, ACCEPT. */
class Conn(private val s: Socket) {
    private val ex = Executors.newSingleThreadExecutor()
    private val out = s.getOutputStream().bufferedWriter()

    fun send(line: String) {
        ex.execute {
            try { out.write(line); out.write("\n"); out.flush() } catch (_: Exception) {}
        }
    }

    fun listen(onLine: (String) -> Unit, onClose: () -> Unit) {
        Thread {
            try { s.getInputStream().bufferedReader().forEachLine(onLine) } catch (_: Exception) {}
            onClose()
        }.start()
    }

    fun close() {
        ex.execute { try { s.close() } catch (_: Exception) {} }
        ex.shutdown()
    }
}

/** Host side: wait for exactly one guest. */
class Server {
    // Publish the socket before bind/accept so Cancel can close it even when
    // the UI is stopped while the listener thread is starting up.
    @Volatile private var ss: ServerSocket? = null
    @Volatile private var stopped = false

    fun start(onConn: (Conn) -> Unit, onError: (String) -> Unit) {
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
                if (stopped) { c.close(); return@Thread }
                onConn(Conn(c))
            } catch (e: Exception) {
                if (!stopped) onError(e.message ?: "network error")
            } finally {
                try { server.close() } catch (_: Exception) {}
                if (ss === server) ss = null
            }
        }.start()
    }

    fun stop() {
        stopped = true
        try { ss?.close() } catch (_: Exception) {}
    }
}

/** Guest side: connect to the host's address. */
fun connectTo(ip: String, onOk: (Conn) -> Unit, onError: (String) -> Unit) {
    Thread {
        try {
            val s = Socket()
            s.connect(InetSocketAddress(ip, PORT), 15000)
            s.tcpNoDelay = true
            onOk(Conn(s))
        } catch (e: Exception) {
            onError(e.message ?: "could not connect")
        }
    }.start()
}

/** This phone's IPv4 addresses on non-mobile-data interfaces (hotspot/Wi-Fi). */
fun localIps(): List<String> = try {
    NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        .filter { it.isUp && !it.isLoopback && !it.name.startsWith("rmnet") }
        .flatMap { it.inetAddresses.toList() }
        .filter { it is Inet4Address && !it.isLoopbackAddress }
        .map { it.hostAddress ?: "" }
        .filter { it.isNotEmpty() }
} catch (_: Exception) {
    emptyList()
}
