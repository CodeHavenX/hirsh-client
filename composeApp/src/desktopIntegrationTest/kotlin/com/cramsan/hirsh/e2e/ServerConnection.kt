package com.cramsan.hirsh.e2e

import com.cramsan.hirsh.TEST_SERVER
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** The app under test runs in a process of its own, so both sides have to know the port beforehand. */
private val PORT = System.getenv("E2E_CONNECTION_PORT")?.toInt() ?: 8081

/**
 * What the app under test takes for its server: it passes everything on to [TEST_SERVER], until a
 * test cuts the connection. [ServerFixtures] talk to the server directly, so they work either way.
 */
object ServerConnection {

    val ADDRESS = "http://localhost:$PORT"

    private val server = URI(TEST_SERVER)
    private val open = ConcurrentHashMap.newKeySet<Socket>()
    private var listener: ServerSocket? = null

    /** Connects the app to the server, unless it already is. */
    @Synchronized
    fun connect() {
        if (listener != null) return
        val accepting = ServerSocket(PORT, 50, InetAddress.getByName("localhost"))
        listener = accepting
        thread(isDaemon = true) {
            try {
                while (true) passOn(accepting.accept())
            } catch (_: IOException) {
                // Cut.
            }
        }
    }

    /** Breaks what is in progress and refuses anything new, as when the server is switched off. */
    @Synchronized
    fun cut() {
        listener?.close()
        listener = null
        open.forEach { it.close() }
        open.clear()
    }

    private fun passOn(app: Socket) {
        val backend = Socket(server.host, server.port)
        open += listOf(app, backend)
        // Accepted just before a cut: it wasn't in the list to be closed then.
        if (listener == null) close(app, backend)
        copy(app, backend)
        copy(backend, app)
    }

    private fun copy(from: Socket, to: Socket) = thread(isDaemon = true) {
        try {
            from.getInputStream().copyTo(to.getOutputStream())
        } catch (_: IOException) {
            // Either side is gone, so the other is of no use.
        } finally {
            close(from, to)
        }
    }

    private fun close(vararg sockets: Socket) = sockets.forEach {
        it.close()
        open -= it
    }
}
