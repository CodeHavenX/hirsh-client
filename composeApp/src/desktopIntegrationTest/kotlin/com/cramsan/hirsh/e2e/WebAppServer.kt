package com.cramsan.hirsh.e2e

import com.cramsan.hirsh.TEST_SERVER
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/**
 * The port the web app is served from. The backend must be started with this origin allowed
 * (`CORS_ALLOWED_ORIGIN=http://localhost:3000`), and nothing else may be using it.
 */
private val PORT = System.getenv("E2E_WEB_PORT")?.toInt() ?: 3000

/** Serves the built web app, pointed at [TEST_SERVER] the way a deployed one is: in its page. */
object WebAppServer {

    val ORIGIN = "http://localhost:$PORT"

    private val app = File(checkNotNull(System.getProperty("e2e.webApp")) { "Run through the desktopIntegrationTest task" })

    private val server by lazy {
        HttpServer.create(InetSocketAddress("localhost", PORT), 0).apply {
            executor = Executors.newCachedThreadPool { task -> Thread(task).apply { isDaemon = true } }
            createContext("/") { exchange ->
                exchange.use {
                    val content = file(exchange.requestURI.path)
                    if (content == null) {
                        exchange.sendResponseHeaders(404, -1)
                    } else {
                        exchange.responseHeaders.add("Content-Type", contentType(exchange.requestURI.path))
                        exchange.sendResponseHeaders(200, content.size.toLong())
                        exchange.responseBody.write(content)
                    }
                }
            }
            start()
        }
    }

    /** Starts serving, unless it already is, and returns the app's address. */
    fun start(): String {
        server
        return "$ORIGIN/"
    }

    /** The file of the app at [path], or null if there is none. */
    fun file(path: String): ByteArray? {
        val name = path.trimStart('/').ifEmpty { INDEX }
        val file = File(app, name)
        return when {
            !file.isFile -> null
            name == INDEX ->
                file.readText().replace("<head>", "<head><meta name=\"hiss-api-base-url\" content=\"$TEST_SERVER\">").encodeToByteArray()
            else -> file.readBytes()
        }
    }

    // Browsers refuse to run a script or a wasm module served as anything else.
    fun contentType(path: String): String = when (path.substringAfterLast('.', "html")) {
        "html" -> "text/html"
        "js", "mjs" -> "text/javascript"
        "wasm" -> "application/wasm"
        "css" -> "text/css"
        else -> "application/octet-stream"
    }

    private const val INDEX = "index.html"
}
