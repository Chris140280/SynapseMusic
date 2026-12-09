package com.synapsemusic.dev2.network

import android.content.Context
import android.media.MediaScannerConnection
import android.net.wifi.WifiManager
import android.os.Environment
import android.text.format.Formatter
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.*
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed class ServerState {
    object Stopped : ServerState()
    data class Running(val ipAddress: String, val port: Int) : ServerState()
    data class Error(val message: String) : ServerState()
}

class LocalMusicTransferServer(
    private val context: Context,
    private val onFilesImported: suspend () -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private val _serverState = MutableStateFlow<ServerState>(ServerState.Stopped)
    val serverState: StateFlow<ServerState> = _serverState.asStateFlow()

    private val preferredPort = 8080
    private var actualPort: Int = preferredPort
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var listenJob: Job? = null

    fun start() {
        if (_serverState.value is ServerState.Running) return

        try {
            val ip = getWifiIpAddress() ?: "127.0.0.1"
            val socket = findAvailablePort(preferredPort)
            actualPort = socket.localPort
            serverSocket = socket
            _serverState.value = ServerState.Running(ip, actualPort)

            listenJob = scope.launch {
                while (isActive) {
                    try {
                        val client = serverSocket?.accept() ?: break
                        launch { handleClient(client) }
                    } catch (_: Exception) {
                        if (!isActive) break
                    }
                }
            }
        } catch (e: Exception) {
            _serverState.value = ServerState.Error("Serverfehler: ${e.localizedMessage}")
        }
    }

    private fun findAvailablePort(startPort: Int): ServerSocket {
        var port = startPort
        while (port < startPort + 100) {
            try {
                return ServerSocket(port)
            } catch (_: Exception) {
                port++
            }
        }
        throw java.io.IOException("Kein freier Port im Bereich $startPort-${startPort + 99} verfügbar")
    }

    fun stop() {
        try {
            listenJob?.cancel()
            scope.coroutineContext.cancelChildren()
            serverSocket?.close()
            serverSocket = null
        } catch (_: Exception) {}
        _serverState.value = ServerState.Stopped
    }

    fun getWifiIpAddress(): String? {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val ipInt = wifiManager?.connectionInfo?.ipAddress ?: 0
        if (ipInt == 0) return null
        @Suppress("DEPRECATION")
        return Formatter.formatIpAddress(ipInt)
    }

    private suspend fun handleClient(socket: Socket) = withContext(Dispatchers.IO) {
        socket.use { s ->
            val input = BufferedInputStream(s.getInputStream())
            val output = BufferedOutputStream(s.getOutputStream())

            // Read HTTP request line and headers byte-by-byte so binary body bytes remain untouched in `input`
            val requestLine = readHttpLine(input) ?: return@withContext
            val parts = requestLine.split(" ")
            if (parts.size < 2) return@withContext
            val method = parts[0]
            val pathWithQuery = parts[1]

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readHttpLine(input) ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(":")
                if (idx != -1) {
                    headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                }
            }

            if (method.equals("GET", ignoreCase = true) && (pathWithQuery == "/" || pathWithQuery.startsWith("/?"))) {
                serveHtml(output)
            } else if (method.equals("POST", ignoreCase = true) && pathWithQuery.startsWith("/upload")) {
                val contentLength = headers["content-length"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                val filename = extractSafeFilename(pathWithQuery)
                saveUploadedFile(input, contentLength, filename, output)
            } else {
                sendNotFound(output)
            }
        }
    }

    private fun readHttpLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream(128)
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString(StandardCharsets.UTF_8.name())
            }
            if (b == '\n'.code) {
                val bytes = baos.toByteArray()
                val length = if (prev == '\r'.code && bytes.isNotEmpty()) bytes.size - 1 else bytes.size
                return String(bytes, 0, length, StandardCharsets.UTF_8)
            }
            baos.write(b)
            prev = b
        }
    }

    internal fun extractSafeFilename(path: String): String {
        val qIdx = path.indexOf("?")
        if (qIdx != -1) {
            val query = path.substring(qIdx + 1)
            for (param in query.split("&")) {
                val pair = param.split("=", limit = 2)
                if (pair.size == 2 && pair[0] == "filename") {
                    val decoded = try {
                        URLDecoder.decode(pair[1], "UTF-8")
                    } catch (_: Exception) {
                        pair[1]
                    }
                    val baseName = File(decoded.replace('\\', '/')).name
                        .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
                        .trim()
                    if (baseName.isNotBlank() && baseName != "." && baseName != "..") {
                        return baseName
                    }
                }
            }
        }
        return "import_${System.currentTimeMillis()}.flac"
    }

    private suspend fun saveUploadedFile(
        input: InputStream,
        contentLength: Long,
        filename: String,
        output: OutputStream
    ) {
        val musicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            "SynapseMusic"
        )
        if (!musicDir.exists()) musicDir.mkdirs()

        val targetFile = File(musicDir, filename)
        FileOutputStream(targetFile).use { fos ->
            val buffer = ByteArray(8192)
            var bytesLeft = contentLength
            while (bytesLeft > 0) {
                val toRead = if (bytesLeft > buffer.size) buffer.size else bytesLeft.toInt()
                val read = input.read(buffer, 0, toRead)
                if (read == -1) break
                fos.write(buffer, 0, read)
                bytesLeft -= read
            }
        }

        MediaScannerConnection.scanFile(
            context,
            arrayOf(targetFile.absolutePath),
            null
        ) { _, _ ->
            scope.launch {
                onFilesImported()
            }
        }

        val resBody = JSONObject()
            .put("status", "success")
            .put("file", filename)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        val response = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json\r\n" +
                "Content-Length: ${resBody.size}\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Connection: close\r\n\r\n"
        output.write(response.toByteArray(StandardCharsets.UTF_8))
        output.write(resBody)
        output.flush()
    }

    private fun serveHtml(output: OutputStream) {
        val html = """
            <!DOCTYPE html>
            <html lang="de">
            <head>
                <meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>Synapse Music - Wi-Fi Album Import</title>
                <style>
                    :root { --bg: #0F0F14; --card: #1A1A24; --primary: #9D85FF; --accent: #FFD700; --text: #F3F4F6; --dim: #9CA3AF; }
                    body { font-family: -apple-system, system-ui, sans-serif; background: var(--bg); color: var(--text); margin: 0; padding: 2rem; display: flex; flex-direction: column; align-items: center; }
                    .card { max-width: 620px; width: 100%; background: var(--card); border-radius: 16px; padding: 2.2rem; border: 1px solid #2B2B3D; box-shadow: 0 10px 40px rgba(0,0,0,0.6); }
                    h1 { color: var(--primary); margin-top: 0; display: flex; align-items: center; justify-content: space-between; font-size: 1.7rem; }
                    .badge { background: #2B2640; color: var(--accent); font-size: 0.75rem; padding: 4px 10px; border-radius: 20px; border: 1px solid rgba(255,215,0,0.3); }
                    p { color: var(--dim); line-height: 1.5; font-size: 0.95rem; }
                    .drop-zone { border: 2px dashed #3D3D54; border-radius: 12px; padding: 3rem 1.5rem; text-align: center; margin: 1.5rem 0; cursor: pointer; transition: 0.2s; }
                    .drop-zone:hover, .drop-zone.dragover { border-color: var(--primary); background: rgba(157, 133, 255, 0.08); }
                    .progress { height: 6px; background: #2A2A3A; border-radius: 3px; overflow: hidden; display: none; margin: 15px 0; }
                    .bar { height: 100%; width: 0%; background: var(--primary); transition: width 0.2s; }
                    #status { padding: 12px; border-radius: 8px; display: none; font-size: 0.9rem; }
                    .success { background: #163323; color: #6ee7b7; border: 1px solid #1f5137; }
                    .error { background: #331616; color: #fca5a5; border: 1px solid #511f1f; }
                </style>
            </head>
            <body>
                <div class="card">
                    <h1>Synapse Music <span class="badge">Hi-Res Import</span></h1>
                    <p>Lade Hi-Res Alben (FLAC, ALAC, WAV, DSD, MP3) kabellos von deinem PC/Mac direkt in deine Synapse Mediathek.</p>
                    <div class="drop-zone" id="dz">
                        <div style="font-size: 3rem; margin-bottom: 0.5rem;">🎵</div>
                        <h3>Audio-Dateien hier ablegen</h3>
                        <p>oder klicken zum Auswählen</p>
                    </div>
                    <input type="file" id="fi" multiple accept="audio/*,.flac,.wav,.dsf,.dff,.alac,.m4a,.mp3,.opus" style="display:none">
                    <div class="progress" id="pr"><div class="bar" id="pb"></div></div>
                    <div id="status"></div>
                </div>
                <script>
                    const dz = document.getElementById('dz'), fi = document.getElementById('fi'), st = document.getElementById('status'), pr = document.getElementById('pr'), pb = document.getElementById('pb');
                    dz.onclick = () => fi.click();
                    fi.onchange = () => upload(fi.files);
                    dz.ondragover = (e) => { e.preventDefault(); dz.classList.add('dragover'); };
                    dz.ondragleave = () => dz.classList.remove('dragover');
                    dz.ondrop = (e) => { e.preventDefault(); dz.classList.remove('dragover'); upload(e.dataTransfer.files); };
                    async function upload(files) {
                        if (!files.length) return;
                        st.style.display = 'block'; st.className = ''; st.innerText = 'Übertrage ' + files.length + ' Datei(en)...';
                        pr.style.display = 'block';
                        let done = 0;
                        for (let f of files) {
                            try {
                                const res = await fetch('/upload?filename=' + encodeURIComponent(f.name), { method: 'POST', body: f });
                                if (!res.ok) throw new Error();
                                done++;
                                pb.style.width = ((done / files.length) * 100) + '%';
                            } catch (e) {
                                st.className = 'error'; st.innerText = 'Fehler beim Übertragen von ' + f.name; return;
                            }
                        }
                        st.className = 'success'; st.innerText = 'Erfolgreich übertragen: ' + done + ' Datei(en)! Die Mediathek wurde aktualisiert.';
                        setTimeout(() => { pr.style.display = 'none'; pb.style.width = '0%'; }, 2500);
                    }
                </script>
            </body>
            </html>
        """.trimIndent()

        val body = html.toByteArray(StandardCharsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=UTF-8\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Connection: close\r\n\r\n"
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        output.write(body)
        output.flush()
    }

    private fun sendNotFound(output: OutputStream) {
        val msg = "404 Not Found".toByteArray(StandardCharsets.UTF_8)
        val header = "HTTP/1.1 404 Not Found\r\n" +
                "Content-Length: ${msg.size}\r\n" +
                "Connection: close\r\n\r\n"
        output.write(header.toByteArray(StandardCharsets.UTF_8))
        output.write(msg)
        output.flush()
    }
}
