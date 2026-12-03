package com.example.hotspotchess.net

/** Bidirectional line-based transport abstraction (TCP sockets today, Bluetooth/P2P ready). */
interface Connection {
    fun send(line: String)
    fun listen(onLine: (String) -> Unit, onClose: () -> Unit)
    fun close()
}

/** Host-side connection listener. */
interface HostListener {
    fun start(onConn: (Connection) -> Unit, onError: (String) -> Unit)
    fun stop()
}
