package com.synapsemusic.dev2.network

import android.content.Context
import com.synapsemusic.dev2.data.repository.MusicRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

enum class NetworkProtocol(val displayName: String, val defaultPort: Int) {
    SMB("SMB / Windows Share (NAS)", 445),
    NFS("NFS Share", 2049)
}

sealed class NetworkImportState {
    object Idle : NetworkImportState()
    data class Connecting(val server: String) : NetworkImportState()
    data class Importing(val currentFileName: String, val count: Int) : NetworkImportState()
    data class Done(val importedCount: Int) : NetworkImportState()
    data class Error(val message: String) : NetworkImportState()
}

data class NetworkShareConfig(
    val protocol: NetworkProtocol = NetworkProtocol.SMB,
    val host: String = "",
    val shareName: String = "",
    val username: String = "",
    val password: String = "",
    val remotePath: String = "",
    val port: Int = protocol.defaultPort
)

class NetworkImportManager(
    @Suppress("UNUSED_PARAMETER") private val context: Context,
    @Suppress("UNUSED_PARAMETER") private val repository: MusicRepository
) {
    private val _importState = MutableStateFlow<NetworkImportState>(NetworkImportState.Idle)
    val importState: StateFlow<NetworkImportState> = _importState.asStateFlow()

    suspend fun startImport(config: NetworkShareConfig) = withContext(Dispatchers.IO) {
        val cleanHost = config.host.trim()
        if (cleanHost.isBlank()) {
            _importState.value = NetworkImportState.Error("Bitte gib eine gültige IP-Adresse oder Servernamen ein.")
            return@withContext
        }
        if (config.shareName.isBlank()) {
            _importState.value = NetworkImportState.Error("Bitte gib einen Freigabenamen (Share) ein.")
            return@withContext
        }

        _importState.value = NetworkImportState.Connecting("${config.protocol.name}://$cleanHost:${config.port}/${config.shareName}")

        try {
            // Verify TCP reachability to the NAS/Share port instead of creating invalid dummy files
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, config.port), 4000)
            }
            _importState.value = NetworkImportState.Error(
                "${config.protocol.name}-Server unter $cleanHost:${config.port} ist erreichbar, aber ein nativer ${config.protocol.name}-Dateitransfer-Client ist noch nicht integriert. Bitte nutze aktuell den Wi-Fi Browser-Import."
            )
        } catch (e: Exception) {
            _importState.value = NetworkImportState.Error(
                "Verbindung zu $cleanHost:${config.port} fehlgeschlagen: ${e.localizedMessage ?: "Server nicht erreichbar"}"
            )
        }
    }

    fun resetState() {
        _importState.value = NetworkImportState.Idle
    }
}
