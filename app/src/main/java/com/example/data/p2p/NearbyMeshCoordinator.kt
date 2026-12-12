package com.example.data.p2p

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

data class RadioStatus(
    val bluetoothEnabled: Boolean = true,
    val wifiEnabled: Boolean = true,
)

class NearbyMeshCoordinator(private val context: Context) {

    companion object {
        private const val TAG = "NearbyMesh"
        const val SERVICE_ID = "com.aistudio.nearchat.xkqmpw.mesh"
        private val STRATEGY = Strategy.P2P_CLUSTER

        fun requiredPermissions(): Array<String> {
            return when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                    Manifest.permission.NEARBY_WIFI_DEVICES,
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT,
                )
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                )
                else -> arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                )
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val connectionsClient: ConnectionsClient by lazy { Nearby.getConnectionsClient(context) }

    private val _isAdvertising = MutableStateFlow(false)
    val isAdvertising: StateFlow<Boolean> = _isAdvertising.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<DiscoveredPeer>>(emptyList())
    val discoveredPeers: StateFlow<List<DiscoveredPeer>> = _discoveredPeers.asStateFlow()

    private val _pendingConnections = MutableStateFlow<List<PendingConnection>>(emptyList())
    val pendingConnections: StateFlow<List<PendingConnection>> = _pendingConnections.asStateFlow()

    private val _connectedSessions = MutableStateFlow<Map<String, ConnectedPeerSession>>(emptyMap())
    val connectedSessions: StateFlow<Map<String, ConnectedPeerSession>> = _connectedSessions.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _events = MutableSharedFlow<MeshEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<MeshEvent> = _events.asSharedFlow()

    private val incomingFilePayloads = mutableMapOf<Long, Payload>()
    private val endpointNames = mutableMapOf<String, String>()
    private val outgoingPayloadIds = mutableSetOf<Long>()

    fun hasRequiredPermissions(): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun checkRadioStatus(): RadioStatus {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btEnabled = btManager?.adapter?.isEnabled ?: false
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiEnabled = wifiManager?.isWifiEnabled ?: false
        return RadioStatus(bluetoothEnabled = btEnabled, wifiEnabled = wifiEnabled)
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun startMesh(localDisplayName: String) {
        if (!hasRequiredPermissions()) {
            _statusMessage.value = "Nearby permissions are required to scan and advertise."
            return
        }
        val cleanName = localDisplayName.ifBlank { "NearChat Peer" }
        startAdvertising(cleanName)
        startDiscovery()
    }

    fun stopMesh() {
        runCatching {
            connectionsClient.stopAdvertising()
            connectionsClient.stopDiscovery()
        }
        _isAdvertising.value = false
        _isDiscovering.value = false
        _discoveredPeers.value = emptyList()
    }

    private fun startAdvertising(localName: String) {
        if (_isAdvertising.value) return
        val options = AdvertisingOptions.Builder()
            .setStrategy(STRATEGY)
            .build()
        connectionsClient
            .startAdvertising(localName, SERVICE_ID, connectionLifecycleCallback, options)
            .addOnSuccessListener {
                _isAdvertising.value = true
                _statusMessage.value = null
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "startAdvertising failed", e)
                _isAdvertising.value = false
                _statusMessage.value = e.localizedMessage ?: "Unable to start advertising"
            }
    }

    private fun startDiscovery() {
        if (_isDiscovering.value) return
        val options = DiscoveryOptions.Builder()
            .setStrategy(STRATEGY)
            .build()
        connectionsClient
            .startDiscovery(SERVICE_ID, endpointDiscoveryCallback, options)
            .addOnSuccessListener {
                _isDiscovering.value = true
                _statusMessage.value = null
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "startDiscovery failed", e)
                _isDiscovering.value = false
                _statusMessage.value = e.localizedMessage ?: "Unable to start discovery"
            }
    }

    fun requestConnection(endpointId: String, localDisplayName: String) {
        val cleanName = localDisplayName.ifBlank { "NearChat Peer" }
        connectionsClient
            .requestConnection(cleanName, endpointId, connectionLifecycleCallback)
            .addOnFailureListener { e ->
                Log.w(TAG, "requestConnection failed", e)
                _statusMessage.value = e.localizedMessage ?: "Connection request failed"
            }
    }

    fun acceptConnection(endpointId: String) {
        connectionsClient.acceptConnection(endpointId, payloadCallback)
            .addOnFailureListener { e ->
                Log.w(TAG, "acceptConnection failed", e)
                _statusMessage.value = e.localizedMessage ?: "Failed to accept connection"
            }
    }

    fun rejectConnection(endpointId: String) {
        connectionsClient.rejectConnection(endpointId)
        _pendingConnections.update { list -> list.filterNot { it.endpointId == endpointId } }
    }

    fun disconnectEndpoint(endpointId: String) {
        connectionsClient.disconnectFromEndpoint(endpointId)
        handleDisconnected(endpointId)
    }

    fun disconnectAll() {
        connectionsClient.stopAllEndpoints()
        val existingIds = _connectedSessions.value.keys.toList()
        existingIds.forEach { handleDisconnected(it) }
        _isAdvertising.value = false
        _isDiscovering.value = false
    }

    fun updateSessionFromHandshake(endpointId: String, packet: P2pPacket) {
        _connectedSessions.update { current ->
            val existing = current[endpointId] ?: ConnectedPeerSession(
                endpointId = endpointId,
                endpointName = packet.senderNickname,
            )
            current + (
                endpointId to existing.copy(
                    peerUuid = packet.senderPeerUuid,
                    userNumber = packet.senderUserNumber ?: existing.userNumber,
                    nickname = packet.senderNickname,
                    avatarEmoji = packet.senderAvatarEmoji,
                    avatarColorIndex = packet.senderAvatarColorIndex,
                    avatarBorderId = com.example.data.preferences.BorderIds.sanitize(packet.senderBorderId),
                    avatarBase64 = packet.senderAvatarBase64 ?: existing.avatarBase64,
                    bannerBase64 = packet.senderBannerBase64 ?: existing.bannerBase64,
                    publicKeyBase64 = packet.senderPublicKeyBase64 ?: existing.publicKeyBase64,
                    hostedRooms = packet.hostedRooms,
                )
            )
        }
    }

    fun updateSessionRooms(endpointId: String, rooms: List<HostedRoomInfo>) {
        _connectedSessions.update { current ->
            val existing = current[endpointId] ?: return@update current
            current + (endpointId to existing.copy(hostedRooms = rooms))
        }
    }

    fun sendPacketBytes(endpointIds: List<String>, packet: P2pPacket) {
        if (endpointIds.isEmpty()) return
        val bytes = json.encodeToString(packet).toByteArray(StandardCharsets.UTF_8)
        val payload = Payload.fromBytes(bytes)
        connectionsClient.sendPayload(endpointIds, payload)
            .addOnFailureListener { e ->
                Log.w(TAG, "sendPacketBytes failed", e)
            }
    }

    fun sendFilePayload(
        endpointIds: List<String>,
        file: File,
        headerPacketBuilder: (payloadId: Long) -> P2pPacket,
    ): Long? {
        if (endpointIds.isEmpty() || !file.exists()) return null
        val filePayload = Payload.fromFile(file)
        val payloadId = filePayload.id
        outgoingPayloadIds.add(payloadId)
        val headerPacket = headerPacketBuilder(payloadId)
        sendPacketBytes(endpointIds, headerPacket)
        connectionsClient.sendPayload(endpointIds, filePayload)
            .addOnFailureListener { e ->
                Log.w(TAG, "sendFilePayload failed", e)
                outgoingPayloadIds.remove(payloadId)
                scope.launch { _events.emit(MeshEvent.FileTransferFailed(payloadId)) }
            }
        return payloadId
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            endpointNames[endpointId] = info.endpointName
            _discoveredPeers.update { current ->
                val filtered = current.filterNot { it.endpointId == endpointId }
                filtered + DiscoveredPeer(endpointId = endpointId, endpointName = info.endpointName)
            }
        }

        override fun onEndpointLost(endpointId: String) {
            _discoveredPeers.update { current ->
                current.filterNot { it.endpointId == endpointId }
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            endpointNames[endpointId] = info.endpointName
            val pending = PendingConnection(
                endpointId = endpointId,
                endpointName = info.endpointName,
                authDigits = info.authenticationDigits,
                isIncoming = info.isIncomingConnection,
            )
            _pendingConnections.update { current ->
                val filtered = current.filterNot { it.endpointId == endpointId }
                filtered + pending
            }
            if (info.isIncomingConnection) {
                scope.launch { _events.emit(MeshEvent.PairingRequested(pending)) }
            }
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            _pendingConnections.update { current ->
                current.filterNot { it.endpointId == endpointId }
            }
            when (resolution.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    val name = endpointNames[endpointId] ?: "Nearby Peer"
                    _connectedSessions.update { current ->
                        current + (
                            endpointId to ConnectedPeerSession(
                                endpointId = endpointId,
                                endpointName = name,
                            )
                        )
                    }
                    _discoveredPeers.update { list -> list.filterNot { it.endpointId == endpointId } }
                    scope.launch { _events.emit(MeshEvent.HandshakeReady(endpointId)) }
                }
                ConnectionsStatusCodes.STATUS_CONNECTION_REJECTED -> {
                    _statusMessage.value = "Connection declined."
                }
                else -> {
                    _statusMessage.value = "Could not connect (code ${resolution.status.statusCode})."
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            handleDisconnected(endpointId)
        }
    }

    private fun handleDisconnected(endpointId: String) {
        val removed = _connectedSessions.value[endpointId]
        _connectedSessions.update { current -> current - endpointId }
        _pendingConnections.update { list -> list.filterNot { it.endpointId == endpointId } }
        scope.launch {
            _events.emit(MeshEvent.EndpointDisconnected(endpointId, removed?.peerUuid))
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    val raw = payload.asBytes()?.toString(StandardCharsets.UTF_8) ?: return
                    runCatching { json.decodeFromString<P2pPacket>(raw) }
                        .onSuccess { packet ->
                            scope.launch { _events.emit(MeshEvent.PacketReceived(endpointId, packet)) }
                        }
                        .onFailure { Log.w(TAG, "Malformed packet", it) }
                }
                Payload.Type.FILE -> {
                    incomingFilePayloads[payload.id] = payload
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val payloadId = update.payloadId
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    if (update.totalBytes > 0L) {
                        scope.launch {
                            _events.emit(
                                MeshEvent.FileTransferProgress(
                                    payloadId = payloadId,
                                    bytesTransferred = update.bytesTransferred,
                                    totalBytes = update.totalBytes,
                                )
                            )
                        }
                    }
                }
                PayloadTransferUpdate.Status.SUCCESS -> {
                    val incoming = incomingFilePayloads.remove(payloadId)
                    if (incoming != null) {
                        scope.launch {
                            val savedPath = persistIncomingPayloadFile(incoming)
                            if (savedPath != null) {
                                _events.emit(MeshEvent.FileReceived(payloadId, savedPath))
                            } else {
                                _events.emit(MeshEvent.FileTransferFailed(payloadId))
                            }
                        }
                    } else if (outgoingPayloadIds.remove(payloadId)) {
                        scope.launch {
                            _events.emit(
                                MeshEvent.FileTransferProgress(
                                    payloadId = payloadId,
                                    bytesTransferred = update.totalBytes.coerceAtLeast(1L),
                                    totalBytes = update.totalBytes.coerceAtLeast(1L),
                                )
                            )
                        }
                    }
                }
                PayloadTransferUpdate.Status.FAILURE,
                PayloadTransferUpdate.Status.CANCELED -> {
                    incomingFilePayloads.remove(payloadId)
                    outgoingPayloadIds.remove(payloadId)
                    scope.launch { _events.emit(MeshEvent.FileTransferFailed(payloadId)) }
                }
            }
        }
    }

    private fun persistIncomingPayloadFile(payload: Payload): String? {
        val mediaDir = File(context.filesDir, "chat_media").apply { mkdirs() }
        val target = File(mediaDir, "rx_${payload.id}_${System.currentTimeMillis()}")
        val payloadFile = payload.asFile() ?: return null
        return runCatching {
            val uri = payloadFile.asUri()
            if (uri != null) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                } ?: return null
            } else {
                val pfd = payloadFile.asParcelFileDescriptor() ?: return null
                ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
            }
            payload.close()
            target.absolutePath
        }.onFailure {
            Log.w(TAG, "Failed saving incoming file payload", it)
        }.getOrNull()
    }
}
