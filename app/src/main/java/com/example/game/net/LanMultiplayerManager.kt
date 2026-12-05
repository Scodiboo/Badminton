package com.example.game.net

import android.content.Context
import android.net.wifi.WifiManager
import com.example.game.model.BotDifficulty
import com.example.game.model.CourtTheme
import com.example.game.model.DiscoveredLanRoom
import com.example.game.model.LanLobbyPhase
import com.example.game.model.LanLobbyUiState
import com.example.game.model.LobbyPlayerSlot
import com.example.game.model.MatchConfig
import com.example.game.model.MatchMode
import com.example.game.model.NetworkRole
import com.example.game.model.ShotType
import com.example.game.model.Team
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

sealed class LanMatchEvent {
    data class MatchStarted(val config: MatchConfig, val remotePlayerIds: Set<Int>) : LanMatchEvent()
    data class RemoteInputReceived(val playerId: Int, val input: NetInputMsg) : LanMatchEvent()
    data class StateSnapshotReceived(val snapshot: NetGameStateSnap) : LanMatchEvent()
    data class PlayerBotTakeover(val playerId: Int, val playerName: String) : LanMatchEvent()
    data object HostDisconnected : LanMatchEvent()
}

/**
 * Manages same-network Wi-Fi / Hotspot discovery (UDP broadcast), room lobby state,
 * 20 Hz authoritative state snapshots, and 30-second disconnect bot takeover.
 */
class LanMultiplayerManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val clientId = UUID.randomUUID().toString().take(8)
    private var playerName: String = "Player"

    private val _lobbyState = MutableStateFlow(LanLobbyUiState(myClientId = clientId))
    val lobbyState: StateFlow<LanLobbyUiState> = _lobbyState.asStateFlow()

    private val _events = MutableSharedFlow<LanMatchEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<LanMatchEvent> = _events.asSharedFlow()

    private var discoverySocket: DatagramSocket? = null
    private var gameSocket: DatagramSocket? = null
    private var discoveryJob: Job? = null
    private var beaconJob: Job? = null
    private var gameLoopJob: Job? = null
    private var pingJob: Job? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    // Host state
    private data class RemoteClientPeer(
        val clientId: String,
        var address: InetAddress,
        var port: Int,
        var playerId: Int,
        var name: String,
        var team: Team,
        var isReady: Boolean,
        var lastHeardMs: Long,
        var botTakenOver: Boolean = false
    )

    private val peers = ConcurrentHashMap<String, RemoteClientPeer>()
    private val discoveredMap = ConcurrentHashMap<String, DiscoveredLanRoom>()

    // Client state
    private var hostAddress: InetAddress? = null
    private var hostPort: Int = NetworkProtocol.GAME_PORT
    private var localAssignedPlayerId: Int = 0
    private var localAssignedTeam: Team = Team.TEAM_A
    private var hostTeam: Team = Team.TEAM_A
    private var hostReady: Boolean = true
    private var activeBestOfThree: Boolean = true
    private var activeCourtTheme: CourtTheme = CourtTheme.EMERALD
    private var inMatch: Boolean = false
    private var inputSeq: Int = 0
    private var stateSeq: Int = 0
    private var lastHostHeardMs: Long = 0L

    fun startBrowsing(displayName: String) {
        stopAll()
        playerName = displayName.ifBlank { "Player" }
        acquireMulticastLock()
        val localIp = resolveLocalIpv4()
        _lobbyState.value = LanLobbyUiState(
            phase = LanLobbyPhase.BROWSE,
            localIp = localIp,
            myClientId = clientId,
            statusMessage = ""
        )

        discoveryJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(NetworkProtocol.DISCOVERY_PORT))
                    soTimeout = 600
                }
                discoverySocket = sock
                val buf = ByteArray(1024)
                val packet = DatagramPacket(buf, buf.size)
                while (isActive) {
                    try {
                        sock.receive(packet)
                        val msg = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val now = System.currentTimeMillis()
                        val room = NetworkProtocol.decodeBeacon(msg, packet.address.hostAddress ?: "", now)
                        if (room != null) {
                            discoveredMap[room.roomCode] = room
                            pruneAndPublishRooms(now)
                        }
                    } catch (_: java.net.SocketTimeoutException) {
                        pruneAndPublishRooms(System.currentTimeMillis())
                    }
                }
            }
        }
    }

    fun hostRoom(
        displayName: String,
        mode: MatchMode,
        difficulty: BotDifficulty,
        bestOfThree: Boolean,
        courtTheme: CourtTheme
    ) {
        stopAll()
        playerName = displayName.ifBlank { "Host" }
        acquireMulticastLock()
        peers.clear()
        hostTeam = Team.TEAM_A
        hostReady = true
        activeBestOfThree = bestOfThree
        activeCourtTheme = courtTheme
        inMatch = false

        val code = generateRoomCode()
        val localIp = resolveLocalIpv4()

        _lobbyState.value = LanLobbyUiState(
            phase = LanLobbyPhase.IN_ROOM,
            isHost = true,
            roomCode = code,
            localIp = localIp,
            selectedMode = mode,
            botDifficulty = difficulty,
            myClientId = clientId
        )
        rebuildHostSlots()

        // Bind game UDP socket
        gameLoopJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val sock = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(NetworkProtocol.GAME_PORT))
                    soTimeout = 250
                }
                gameSocket = sock
                val buf = ByteArray(2048)
                val packet = DatagramPacket(buf, buf.size)

                while (isActive) {
                    try {
                        sock.receive(packet)
                        val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        handleHostPacket(raw, packet.address, packet.port)
                    } catch (_: java.net.SocketTimeoutException) {
                        if (inMatch) checkPeerTimeouts()
                    }
                }
            }.onFailure { err ->
                _lobbyState.value = _lobbyState.value.copy(errorMessage = err.message ?: "Socket error")
            }
        }

        // Broadcast UDP discovery beacon every 650ms
        beaconJob = scope.launch(Dispatchers.IO) {
            val sock = DatagramSocket().apply { broadcast = true }
            try {
                while (isActive && !inMatch) {
                    val state = _lobbyState.value
                    val maxP = if (state.selectedMode == MatchMode.SINGLES_1V1) 2 else 4
                    val humanCount = 1 + peers.size
                    val data = NetworkProtocol.encodeBeacon(
                        roomCode = state.roomCode,
                        hostName = playerName,
                        mode = state.selectedMode,
                        playerCount = humanCount,
                        maxPlayers = maxP,
                        hostIp = state.localIp
                    )
                    val targets = resolveBroadcastAddresses()
                    for (addr in targets) {
                        runCatching {
                            sock.send(DatagramPacket(data, data.size, addr, NetworkProtocol.DISCOVERY_PORT))
                        }
                    }
                    broadcastLobbyToPeers()
                    delay(650)
                }
            } finally {
                sock.close()
            }
        }
    }

    fun joinRoom(hostIp: String, port: Int = NetworkProtocol.GAME_PORT, displayName: String) {
        val trimmedIp = hostIp.trim()
        if (trimmedIp.isEmpty()) return
        stopAll()
        playerName = displayName.ifBlank { "Player" }
        acquireMulticastLock()
        inMatch = false

        _lobbyState.value = LanLobbyUiState(
            phase = LanLobbyPhase.BROWSE,
            localIp = resolveLocalIpv4(),
            myClientId = clientId,
            isConnecting = true,
            errorMessage = ""
        )

        gameLoopJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val targetAddr = InetAddress.getByName(trimmedIp)
                hostAddress = targetAddr
                hostPort = port
                lastHostHeardMs = System.currentTimeMillis()

                val sock = DatagramSocket().apply { soTimeout = 300 }
                gameSocket = sock

                val joinBytes = NetworkProtocol.encodeJoin(clientId, playerName)
                repeat(3) {
                    sock.send(DatagramPacket(joinBytes, joinBytes.size, targetAddr, port))
                    delay(60)
                }

                val buf = ByteArray(2048)
                val packet = DatagramPacket(buf, buf.size)
                while (isActive) {
                    try {
                        sock.receive(packet)
                        lastHostHeardMs = System.currentTimeMillis()
                        val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        handleClientPacket(raw)
                    } catch (_: java.net.SocketTimeoutException) {
                        if (inMatch && System.currentTimeMillis() - lastHostHeardMs > 30_000L) {
                            _events.tryEmit(LanMatchEvent.HostDisconnected)
                            break
                        }
                    }
                }
            }.onFailure { err ->
                _lobbyState.value = _lobbyState.value.copy(
                    isConnecting = false,
                    errorMessage = err.message ?: "Failed to connect to $trimmedIp"
                )
            }
        }

        pingJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(1500)
                val addr = hostAddress ?: continue
                sendTo(NetworkProtocol.encodePing(clientId, System.currentTimeMillis()), addr, hostPort)
            }
        }
    }

    fun switchTeam() {
        val state = _lobbyState.value
        if (state.phase != LanLobbyPhase.IN_ROOM) return
        if (state.isHost) {
            hostTeam = if (hostTeam == Team.TEAM_A) Team.TEAM_B else Team.TEAM_A
            rebuildHostSlots()
            broadcastLobbyToPeers()
        } else {
            val next = if (localAssignedTeam == Team.TEAM_A) Team.TEAM_B else Team.TEAM_A
            localAssignedTeam = next
            val addr = hostAddress ?: return
            scope.launch(Dispatchers.IO) {
                sendTo(NetworkProtocol.encodeTeamChange(clientId, next), addr, hostPort)
            }
        }
    }

    fun toggleReady() {
        val state = _lobbyState.value
        if (state.phase != LanLobbyPhase.IN_ROOM) return
        if (state.isHost) {
            hostReady = !hostReady
            rebuildHostSlots()
            broadcastLobbyToPeers()
        } else {
            val currentReady = state.slots.firstOrNull { it.clientId == clientId }?.isReady ?: false
            val addr = hostAddress ?: return
            scope.launch(Dispatchers.IO) {
                sendTo(NetworkProtocol.encodeReady(clientId, !currentReady), addr, hostPort)
            }
        }
    }

    fun updateHostConfig(mode: MatchMode, difficulty: BotDifficulty, bestOfThree: Boolean, courtTheme: CourtTheme) {
        if (!_lobbyState.value.isHost) return
        activeBestOfThree = bestOfThree
        activeCourtTheme = courtTheme
        _lobbyState.value = _lobbyState.value.copy(selectedMode = mode, botDifficulty = difficulty)
        rebuildHostSlots()
        broadcastLobbyToPeers()
    }

    fun startHostMatch() {
        val state = _lobbyState.value
        if (!state.isHost) return
        inMatch = true
        val startBytes = NetworkProtocol.encodeStart(activeBestOfThree, activeCourtTheme)
        scope.launch(Dispatchers.IO) {
            repeat(3) {
                peers.values.forEach { peer ->
                    sendTo(startBytes, peer.address, peer.port)
                }
                delay(35)
            }
        }

        val remoteIds = peers.values.map { it.playerId }.toSet()
        val config = MatchConfig(
            mode = state.selectedMode,
            difficulty = state.botDifficulty,
            bestOfThree = activeBestOfThree,
            courtTheme = activeCourtTheme,
            networkRole = NetworkRole.LAN_HOST,
            localTeam = hostTeam,
            localPlayerId = state.slots.firstOrNull { it.isHost }?.playerId ?: 0
        )
        _events.tryEmit(LanMatchEvent.MatchStarted(config, remoteIds))
    }

    fun sendClientInput(moveX: Float, jump: Boolean, shot: ShotType?) {
        val addr = hostAddress ?: return
        inputSeq++
        val bytes = NetworkProtocol.encodeInput(clientId, inputSeq, moveX, jump, shot)
        scope.launch(Dispatchers.IO) {
            sendTo(bytes, addr, hostPort)
        }
    }

    fun broadcastHostState(snapshot: NetGameStateSnap) {
        if (!_lobbyState.value.isHost || peers.isEmpty()) return
        stateSeq++
        val bytes = NetworkProtocol.encodeState(snapshot.copy(seq = stateSeq))
        scope.launch(Dispatchers.IO) {
            peers.values.forEach { peer ->
                if (!peer.botTakenOver) {
                    sendTo(bytes, peer.address, peer.port)
                }
            }
        }
    }

    fun leaveRoom() {
        val addr = hostAddress
        if (!_lobbyState.value.isHost && addr != null) {
            scope.launch(Dispatchers.IO) {
                sendTo(NetworkProtocol.encodeLeave(clientId), addr, hostPort)
            }
        }
        inMatch = false
        stopAll()
    }

    fun stopAll() {
        inMatch = false
        discoveryJob?.cancel()
        beaconJob?.cancel()
        gameLoopJob?.cancel()
        pingJob?.cancel()
        runCatching { discoverySocket?.close() }
        runCatching { gameSocket?.close() }
        discoverySocket = null
        gameSocket = null
        peers.clear()
        discoveredMap.clear()
        hostAddress = null
        releaseMulticastLock()
    }

    private fun handleHostPacket(raw: String, senderAddr: InetAddress, senderPort: Int) {
        val parts = raw.split("|")
        if (parts.isEmpty()) return
        val now = System.currentTimeMillis()
        when (parts[0]) {
            "JOIN" -> {
                if (parts.size < 3) return
                val cid = parts[1]
                val name = parts[2]
                val maxHumans = if (_lobbyState.value.selectedMode == MatchMode.SINGLES_1V1) 2 else 4
                val existing = peers[cid]
                if (existing != null) {
                    existing.address = senderAddr
                    existing.port = senderPort
                    existing.lastHeardMs = now
                    existing.botTakenOver = false
                    sendWelcome(existing)
                } else if (1 + peers.size < maxHumans) {
                    val assignedTeam = assignBalancedTeam()
                    val assignedId = findFreePlayerId(assignedTeam)
                    val peer = RemoteClientPeer(
                        clientId = cid,
                        address = senderAddr,
                        port = senderPort,
                        playerId = assignedId,
                        name = name,
                        team = assignedTeam,
                        isReady = false,
                        lastHeardMs = now
                    )
                    peers[cid] = peer
                    sendWelcome(peer)
                    rebuildHostSlots()
                    broadcastLobbyToPeers()
                } else {
                    val reject = "REJECT|Room is full".toByteArray(Charsets.UTF_8)
                    sendTo(reject, senderAddr, senderPort)
                }
            }
            "TEAM" -> {
                if (parts.size < 3) return
                val peer = peers[parts[1]] ?: return
                val newTeam = runCatching { Team.valueOf(parts[2]) }.getOrNull() ?: return
                peer.team = newTeam
                peer.lastHeardMs = now
                rebuildHostSlots()
                broadcastLobbyToPeers()
            }
            "READY" -> {
                if (parts.size < 3) return
                val peer = peers[parts[1]] ?: return
                peer.isReady = parts[2] == "1"
                peer.lastHeardMs = now
                rebuildHostSlots()
                broadcastLobbyToPeers()
            }
            "LEAVE" -> {
                if (parts.size < 2) return
                val removed = peers.remove(parts[1])
                if (removed != null) {
                    if (inMatch) {
                        _events.tryEmit(LanMatchEvent.PlayerBotTakeover(removed.playerId, removed.name))
                    } else {
                        rebuildHostSlots()
                        broadcastLobbyToPeers()
                    }
                }
            }
            "PING" -> {
                if (parts.size < 3) return
                peers[parts[1]]?.let {
                    it.lastHeardMs = now
                    it.address = senderAddr
                    it.port = senderPort
                }
                val ts = parts[2].toLongOrNull() ?: now
                sendTo(NetworkProtocol.encodePong(ts), senderAddr, senderPort)
            }
            "INPUT" -> {
                val input = NetworkProtocol.decodeInput(parts) ?: return
                val peer = peers[input.clientId] ?: return
                peer.lastHeardMs = now
                peer.botTakenOver = false
                _events.tryEmit(LanMatchEvent.RemoteInputReceived(peer.playerId, input))
            }
        }
    }

    private fun handleClientPacket(raw: String) {
        val parts = raw.split("|")
        if (parts.isEmpty()) return
        when (parts[0]) {
            "WELCOME" -> {
                if (parts.size < 6) return
                localAssignedPlayerId = parts[1].toIntOrNull() ?: 1
                val code = parts[2]
                val mode = runCatching { MatchMode.valueOf(parts[3]) }.getOrDefault(MatchMode.SINGLES_1V1)
                val diff = runCatching { BotDifficulty.valueOf(parts[4]) }.getOrDefault(BotDifficulty.MEDIUM)
                activeBestOfThree = parts[5] == "1"
                _lobbyState.value = _lobbyState.value.copy(
                    phase = LanLobbyPhase.IN_ROOM,
                    isHost = false,
                    roomCode = code,
                    selectedMode = mode,
                    botDifficulty = diff,
                    isConnecting = false,
                    errorMessage = ""
                )
            }
            "REJECT" -> {
                _lobbyState.value = _lobbyState.value.copy(
                    isConnecting = false,
                    errorMessage = parts.getOrElse(1) { "Room is full" }
                )
            }
            "LOBBY" -> {
                val decoded = NetworkProtocol.decodeLobby(parts) ?: return
                val (mode, diff, slots) = decoded
                val mySlot = slots.firstOrNull { it.clientId == clientId }
                if (mySlot != null) {
                    localAssignedPlayerId = mySlot.playerId
                    localAssignedTeam = mySlot.team
                }
                _lobbyState.value = _lobbyState.value.copy(
                    phase = LanLobbyPhase.IN_ROOM,
                    selectedMode = mode,
                    botDifficulty = diff,
                    slots = slots,
                    isConnecting = false
                )
            }
            "START" -> {
                if (parts.size < 3) return
                activeBestOfThree = parts[1] == "1"
                activeCourtTheme = runCatching { CourtTheme.valueOf(parts[2]) }.getOrDefault(CourtTheme.EMERALD)
                inMatch = true
                val state = _lobbyState.value
                val config = MatchConfig(
                    mode = state.selectedMode,
                    difficulty = state.botDifficulty,
                    bestOfThree = activeBestOfThree,
                    courtTheme = activeCourtTheme,
                    networkRole = NetworkRole.LAN_CLIENT,
                    localTeam = localAssignedTeam,
                    localPlayerId = localAssignedPlayerId
                )
                _events.tryEmit(LanMatchEvent.MatchStarted(config, emptySet()))
            }
            "PONG" -> {
                val ts = parts.getOrNull(1)?.toLongOrNull() ?: return
                val rtt = (System.currentTimeMillis() - ts).toInt().coerceIn(1, 999)
                _lobbyState.value = _lobbyState.value.copy(pingMs = rtt)
            }
            "STATE" -> {
                val snap = NetworkProtocol.decodeState(parts) ?: return
                _events.tryEmit(LanMatchEvent.StateSnapshotReceived(snap))
            }
        }
    }

    private fun checkPeerTimeouts() {
        val now = System.currentTimeMillis()
        peers.values.forEach { peer ->
            if (!peer.botTakenOver && now - peer.lastHeardMs > 30_000L) {
                peer.botTakenOver = true
                _events.tryEmit(LanMatchEvent.PlayerBotTakeover(peer.playerId, peer.name))
            }
        }
    }

    private fun sendWelcome(peer: RemoteClientPeer) {
        val state = _lobbyState.value
        val bytes = NetworkProtocol.encodeWelcome(
            assignedPlayerId = peer.playerId,
            roomCode = state.roomCode,
            mode = state.selectedMode,
            difficulty = state.botDifficulty,
            bestOfThree = activeBestOfThree
        )
        sendTo(bytes, peer.address, peer.port)
    }

    private fun assignBalancedTeam(): Team {
        val aCount = (if (hostTeam == Team.TEAM_A) 1 else 0) + peers.values.count { it.team == Team.TEAM_A }
        val bCount = (if (hostTeam == Team.TEAM_B) 1 else 0) + peers.values.count { it.team == Team.TEAM_B }
        return if (bCount <= aCount) Team.TEAM_B else Team.TEAM_A
    }

    private fun findFreePlayerId(team: Team): Int {
        val mode = _lobbyState.value.selectedMode
        return if (mode == MatchMode.SINGLES_1V1) {
            if (team == Team.TEAM_A) 0 else 1
        } else {
            val candidates = if (team == Team.TEAM_A) listOf(0, 1) else listOf(2, 3)
            val used = peers.values.map { it.playerId }.toSet() + setOf(if (hostTeam == Team.TEAM_A) 0 else 2)
            candidates.firstOrNull { it !in used } ?: candidates.first()
        }
    }

    private fun rebuildHostSlots() {
        val mode = _lobbyState.value.selectedMode
        val slots = mutableListOf<LobbyPlayerSlot>()
        val hostId = if (mode == MatchMode.SINGLES_1V1) {
            if (hostTeam == Team.TEAM_A) 0 else 1
        } else {
            if (hostTeam == Team.TEAM_A) 0 else 2
        }
        slots += LobbyPlayerSlot(
            playerId = hostId,
            clientId = clientId,
            name = playerName,
            team = hostTeam,
            isHost = true,
            isReady = hostReady,
            isBot = false
        )
        peers.values.forEach { peer ->
            slots += LobbyPlayerSlot(
                playerId = peer.playerId,
                clientId = peer.clientId,
                name = peer.name,
                team = peer.team,
                isHost = false,
                isReady = peer.isReady,
                isBot = false
            )
        }

        // Fill remaining slots cleanly with AI Bots
        val allIds = if (mode == MatchMode.SINGLES_1V1) listOf(0, 1) else listOf(0, 1, 2, 3)
        val taken = slots.map { it.playerId }.toSet()
        for (id in allIds) {
            if (id !in taken) {
                val team = if (mode == MatchMode.SINGLES_1V1) {
                    if (id == 0) Team.TEAM_A else Team.TEAM_B
                } else {
                    if (id < 2) Team.TEAM_A else Team.TEAM_B
                }
                slots += LobbyPlayerSlot(
                    playerId = id,
                    clientId = "bot_$id",
                    name = "AI Bot",
                    team = team,
                    isHost = false,
                    isReady = true,
                    isBot = true
                )
            }
        }
        _lobbyState.value = _lobbyState.value.copy(slots = slots.sortedBy { it.playerId })
    }

    private fun broadcastLobbyToPeers() {
        val state = _lobbyState.value
        val bytes = NetworkProtocol.encodeLobby(
            roomCode = state.roomCode,
            mode = state.selectedMode,
            difficulty = state.botDifficulty,
            slots = state.slots
        )
        peers.values.forEach { peer ->
            sendTo(bytes, peer.address, peer.port)
        }
    }

    private fun pruneAndPublishRooms(nowMs: Long) {
        val active = discoveredMap.values.filter { nowMs - it.lastSeenMs < 4000L }.sortedBy { it.roomCode }
        discoveredMap.entries.removeIf { nowMs - it.value.lastSeenMs >= 4000L }
        _lobbyState.value = _lobbyState.value.copy(discoveredRooms = active)
    }

    private fun sendTo(data: ByteArray, address: InetAddress, port: Int) {
        runCatching {
            val sock = gameSocket ?: return
            sock.send(DatagramPacket(data, data.size, address, port))
        }
    }

    private fun resolveLocalIpv4(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces().toList()
            val candidates = mutableListOf<Pair<Int, String>>()
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                val priority = when {
                    ni.name.startsWith("wlan") || ni.name.startsWith("ap") || ni.name.startsWith("swlan") -> 0
                    else -> 1
                }
                for (addr in ni.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        candidates += priority to (addr.hostAddress ?: "")
                    }
                }
            }
            candidates.sortedBy { it.first }.firstOrNull()?.second?.ifBlank { "127.0.0.1" } ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    private fun resolveBroadcastAddresses(): List<InetAddress> {
        val out = LinkedHashSet<InetAddress>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces().toList()
            for (ni in interfaces) {
                if (!ni.isUp || ni.isLoopback) continue
                for (ia in ni.interfaceAddresses) {
                    ia.broadcast?.let { out += it }
                }
            }
            out += InetAddress.getByName("255.255.255.255")
        }
        return out.toList()
    }

    private fun acquireMulticastLock() {
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            if (multicastLock == null) {
                multicastLock = wm.createMulticastLock("SmashCourtLan").apply { setReferenceCounted(false) }
            }
            if (multicastLock?.isHeld == false) multicastLock?.acquire()
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
    }

    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return buildString(6) {
            repeat(6) { append(chars[Random.nextInt(chars.length)]) }
        }
    }
}
