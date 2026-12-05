package com.example.game.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.audio.SoundAndHapticsManager
import com.example.game.data.PreferencesRepository
import com.example.game.engine.BadmintonGameEngine
import com.example.game.model.AppLanguage
import com.example.game.model.AppSettings
import com.example.game.model.BotDifficulty
import com.example.game.model.CareerProfile
import com.example.game.model.ControlScheme
import com.example.game.model.CourtTheme
import com.example.game.model.LanLobbyUiState
import com.example.game.model.MatchConfig
import com.example.game.model.MatchHudState
import com.example.game.model.MatchMode
import com.example.game.model.NetworkRole
import com.example.game.model.ProfilerMetrics
import com.example.game.model.QualityPreset
import com.example.game.model.RallyPhase
import com.example.game.model.ShotType
import com.example.game.net.LanMatchEvent
import com.example.game.net.LanMultiplayerManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GameViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = PreferencesRepository(application)
    val audioManager = SoundAndHapticsManager(application)
    val engine = BadmintonGameEngine(audioManager)
    private val lanManager = LanMultiplayerManager(application, viewModelScope)

    val settings: StateFlow<AppSettings> = prefsRepo.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppSettings()
    )

    val careerProfile: StateFlow<CareerProfile> = prefsRepo.profileFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CareerProfile()
    )

    val lanLobbyState: StateFlow<LanLobbyUiState> = lanManager.lobbyState

    private val _navigateToGameplay = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val navigateToGameplay: SharedFlow<Unit> = _navigateToGameplay.asSharedFlow()

    private val _lanDisconnectNotice = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val lanDisconnectNotice: SharedFlow<Unit> = _lanDisconnectNotice.asSharedFlow()

    private val _matchConfig = MutableStateFlow(MatchConfig())
    val matchConfig: StateFlow<MatchConfig> = _matchConfig.asStateFlow()

    private val _hudState = MutableStateFlow(MatchHudState())
    val hudState: StateFlow<MatchHudState> = _hudState.asStateFlow()

    private val _profiler = MutableStateFlow(ProfilerMetrics())
    val profiler: StateFlow<ProfilerMetrics> = _profiler.asStateFlow()

    private val _renderTick = MutableStateFlow(0L)
    val renderTick: StateFlow<Long> = _renderTick.asStateFlow()

    private val detectedAutoQuality: QualityPreset = prefsRepo.detectDeviceQuality()
    private var matchResultRecorded = false

    // Frame pacing, networking sync & profiling accumulators
    private var frameCount = 0
    private var profilerWindowSec = 0f
    private var physicsTimeAccumMs = 0f
    private var lastFrameStepAccum = 0f
    private var hostSyncAccum = 0f
    private var clientSyncAccum = 0f
    private var latestMoveX = 0f
    private var lastBroadcastHits = -1
    private var lastBroadcastPoints = -1

    init {
        viewModelScope.launch {
            settings.collect { s ->
                audioManager.soundEnabled = s.soundEnabled
                audioManager.hapticsEnabled = s.hapticsEnabled
                _matchConfig.value = _matchConfig.value.copy(courtTheme = s.courtTheme)
            }
        }

        viewModelScope.launch {
            lanManager.events.collect { event ->
                when (event) {
                    is LanMatchEvent.MatchStarted -> {
                        _matchConfig.value = event.config
                        matchResultRecorded = false
                        lastBroadcastHits = -1
                        lastBroadcastPoints = -1
                        engine.startMatch(event.config, event.remotePlayerIds)
                        _hudState.value = engine.snapshotHudState()
                        _navigateToGameplay.tryEmit(Unit)
                    }
                    is LanMatchEvent.RemoteInputReceived -> {
                        engine.setRemoteInput(
                            playerId = event.playerId,
                            moveX = event.input.moveX,
                            jump = event.input.jumpPressed,
                            shot = event.input.shot
                        )
                    }
                    is LanMatchEvent.StateSnapshotReceived -> {
                        engine.applyNetworkSnapshot(event.snapshot)
                        _hudState.value = engine.snapshotHudState()
                    }
                    is LanMatchEvent.PlayerBotTakeover -> {
                        engine.convertRemoteToBot(event.playerId, event.playerName)
                    }
                    LanMatchEvent.HostDisconnected -> {
                        lanManager.stopAll()
                        _lanDisconnectNotice.tryEmit(Unit)
                    }
                }
            }
        }
    }

    fun updateMatchConfig(transform: (MatchConfig) -> MatchConfig) {
        _matchConfig.value = transform(_matchConfig.value)
    }

    fun startNewOfflineMatch(modeOverride: MatchMode? = null) {
        lanManager.stopAll()
        val current = _matchConfig.value
        val finalConfig = current.copy(
            mode = modeOverride ?: current.mode,
            courtTheme = settings.value.courtTheme,
            networkRole = NetworkRole.OFFLINE,
            localTeam = com.example.game.model.Team.TEAM_A,
            localPlayerId = 0
        )
        _matchConfig.value = finalConfig
        matchResultRecorded = false
        engine.startMatch(finalConfig)
        _hudState.value = engine.snapshotHudState()
    }

    // --- LAN Lobby Actions ---
    fun openLanLobby() {
        lanManager.startBrowsing(careerProfile.value.playerName)
    }

    fun hostLanRoom(mode: MatchMode, difficulty: BotDifficulty) {
        lanManager.hostRoom(
            displayName = careerProfile.value.playerName,
            mode = mode,
            difficulty = difficulty,
            bestOfThree = _matchConfig.value.bestOfThree,
            courtTheme = settings.value.courtTheme
        )
    }

    fun joinLanRoom(hostIp: String, port: Int = com.example.game.net.NetworkProtocol.GAME_PORT) {
        lanManager.joinRoom(hostIp = hostIp, port = port, displayName = careerProfile.value.playerName)
    }

    fun switchLanTeam() {
        lanManager.switchTeam()
    }

    fun toggleLanReady() {
        lanManager.toggleReady()
    }

    fun startLanMatch() {
        lanManager.startHostMatch()
    }

    fun leaveLanLobby() {
        lanManager.leaveRoom()
    }

    fun togglePause(paused: Boolean) {
        engine.setPaused(paused)
        _hudState.value = engine.snapshotHudState()
    }

    fun setMoveInput(moveX: Float) {
        latestMoveX = moveX
        engine.setMoveInput(moveX)
    }

    fun triggerJump() {
        engine.triggerJump()
        if (_matchConfig.value.networkRole == NetworkRole.LAN_CLIENT) {
            lanManager.sendClientInput(latestMoveX, jump = true, shot = null)
        }
    }

    fun triggerShot(shotType: ShotType) {
        engine.triggerShot(shotType)
        if (_matchConfig.value.networkRole == NetworkRole.LAN_CLIENT) {
            lanManager.sendClientInput(latestMoveX, jump = false, shot = shotType)
        }
    }

    /**
     * Advances simulation with FPS cap / battery-saver pacing, 20Hz LAN state broadcast,
     * 25Hz client input streaming, and CPU/RAM profiler sampling.
     */
    fun onAnimationFrame(deltaSec: Float, frameNanos: Long) {
        val s = settings.value
        val targetFps = if (s.batterySaver) 30 else s.fpsCap
        val minInterval = 1f / targetFps.toFloat()

        lastFrameStepAccum += deltaSec
        if (lastFrameStepAccum < minInterval * 0.88f) {
            return
        }
        val stepDt = lastFrameStepAccum.coerceAtMost(0.05f)
        lastFrameStepAccum = 0f

        val t0 = System.nanoTime()
        engine.stepFrame(stepDt)
        val t1 = System.nanoTime()

        engine.setPingMs(lanLobbyState.value.pingMs)
        val snapshot = engine.snapshotHudState()
        _hudState.value = snapshot
        _renderTick.value = frameNanos

        // Network synchronization at minimal bandwidth (20Hz host state / 25Hz client input)
        when (_matchConfig.value.networkRole) {
            NetworkRole.LAN_HOST -> {
                hostSyncAccum += stepDt
                val totalPoints = snapshot.teamAPoints + snapshot.teamBPoints
                val eventChanged = snapshot.rallyHits != lastBroadcastHits || totalPoints != lastBroadcastPoints
                if (hostSyncAccum >= 0.05f || eventChanged) {
                    hostSyncAccum = 0f
                    lastBroadcastHits = snapshot.rallyHits
                    lastBroadcastPoints = totalPoints
                    lanManager.broadcastHostState(engine.exportNetworkSnapshot())
                }
            }
            NetworkRole.LAN_CLIENT -> {
                clientSyncAccum += stepDt
                if (clientSyncAccum >= 0.04f) {
                    clientSyncAccum = 0f
                    lanManager.sendClientInput(latestMoveX, jump = false, shot = null)
                }
            }
            NetworkRole.OFFLINE -> Unit
        }

        if (snapshot.phase == RallyPhase.MATCH_OVER && !matchResultRecorded) {
            matchResultRecorded = true
            viewModelScope.launch {
                prefsRepo.recordMatchResult(
                    won = snapshot.winnerTeam == snapshot.localTeam,
                    perfectHits = snapshot.perfectHitCount,
                    maxSmashKmh = snapshot.maxShotSpeedKmh,
                    longestRally = snapshot.longestRally
                )
            }
        }

        frameCount++
        profilerWindowSec += stepDt
        physicsTimeAccumMs += (t1 - t0) / 1_000_000f
        if (profilerWindowSec >= 0.5f) {
            val fps = (frameCount / profilerWindowSec).toInt().coerceAtLeast(1)
            val avgFrameMs = (profilerWindowSec * 1000f) / frameCount
            val avgPhysMs = physicsTimeAccumMs / frameCount
            val runtime = Runtime.getRuntime()
            val usedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).toInt()
            val effQuality = resolveEffectiveQuality(s)
            _profiler.value = ProfilerMetrics(
                fps = fps,
                frameTimeMs = avgFrameMs,
                physicsTimeMs = avgPhysMs,
                usedHeapMb = usedMb,
                effectiveQuality = effQuality
            )
            frameCount = 0
            profilerWindowSec = 0f
            physicsTimeAccumMs = 0f
        }
    }

    fun resolveEffectiveQuality(s: AppSettings = settings.value): QualityPreset {
        if (s.batterySaver) return QualityPreset.LOW
        return if (s.qualityPreset == QualityPreset.AUTO) detectedAutoQuality else s.qualityPreset
    }

    fun setSoundEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(soundEnabled = enabled) } }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(hapticsEnabled = enabled) } }
    }

    fun setControlScheme(scheme: ControlScheme) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(controlScheme = scheme) } }
    }

    fun setQualityPreset(preset: QualityPreset) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(qualityPreset = preset) } }
    }

    fun setFpsCap(fps: Int) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(fpsCap = fps) } }
    }

    fun setBatterySaver(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(batterySaver = enabled) } }
    }

    fun setShowProfiler(show: Boolean) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(showProfiler = show) } }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(language = lang) } }
    }

    fun setCourtTheme(theme: CourtTheme) {
        viewModelScope.launch { prefsRepo.updateSettings { it.copy(courtTheme = theme) } }
    }

    fun resetCareerStats() {
        viewModelScope.launch { prefsRepo.resetCareerStats() }
    }

    override fun onCleared() {
        super.onCleared()
        lanManager.stopAll()
        audioManager.release()
    }
}
