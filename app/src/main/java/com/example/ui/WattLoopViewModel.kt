package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.RaceSoundtrackEngine
import com.example.audio.SoundtrackTheme
import com.example.ble.BleConnectionState
import com.example.ble.BleTrainerManager
import com.example.ble.BleUiState
import com.example.ble.ScannedTrainerDevice
import com.example.data.RaceRecordEntity
import com.example.data.RaceRecordRepository
import com.example.data.RiderProfile
import com.example.data.RiderProfileStore
import com.example.data.WattLoopDatabase
import com.example.firebase.AnalyticsTracker
import com.example.firebase.CloudLeague
import com.example.firebase.CloudRaceRecord
import com.example.firebase.CloudRaceRoom
import com.example.firebase.RaceRoomPlayer
import com.example.firebase.WattLoopCloudRepository
import com.example.game.CircuitBiome
import com.example.game.CircuitGenerator
import com.example.game.CircuitTrack
import com.example.game.RaceCommentary
import com.example.game.RaceEngine
import com.example.game.RaceMode
import com.example.game.RaceSnapshot
import com.example.game.RampTestEngine
import com.example.game.RampTestState
import com.example.game.StandardLap
import com.example.game.VirtualDrivetrain
import com.example.sensor.SteeringSensorManager
import com.example.share.RacePosterSharer
import com.example.strava.StravaConnectionState
import com.example.strava.StravaManager
import com.example.strava.StravaUploadQueue
import com.example.strava.TcxWorkoutBuilder
import com.example.strava.WorkoutTrackpoint
import com.example.ui.screens.OverallFinishRecord
import com.example.training.AiWorkoutGenerator
import com.example.running.RunWorkout
import com.example.running.RunningController
import com.example.training.StructuredWorkout
import com.example.training.TrainingEngine
import com.example.training.TrainingSessionState
import com.example.training.WorkoutStore
import com.example.BuildConfig
import com.example.update.AppUpdateChecker
import com.example.update.AvailableAppUpdate
import com.example.voice.VoiceChatManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

enum class AppScreen {
    PADDOCK,
    RACE,
    RAMP_TEST,
    TRAINING_SESSION,
    RUN_SESSION
}

enum class PaddockTab(val label: String) {
    RACE("Solo & Laps"),
    TRAIN("Train"),
    RUN("Run"),
    LEAGUES("Leagues"),
    GROUP("Group (5)")
}

sealed class CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>()
    data class Success<T>(val data: T) : CloudUiState<T>()
    data class Error(val message: String) : CloudUiState<Nothing>()
}

data class ManualPedalInput(
    val targetPowerWatts: Int = 215,
    val cadenceRpm: Int = 86,
    val boostActiveUntilMs: Long = 0L
)

@OptIn(ExperimentalCoroutinesApi::class)
class WattLoopViewModel(
    application: Application,
    private val cloudRepo: WattLoopCloudRepository,
    val currentUserId: String
) : AndroidViewModel(application) {

    val bleManager = BleTrainerManager(application.applicationContext, viewModelScope)
    val runController = RunningController(application.applicationContext, bleManager, viewModelScope)
    val voiceManager = VoiceChatManager(application.applicationContext, viewModelScope)
    val soundtrackEngine = RaceSoundtrackEngine(viewModelScope)
    private val repository = RaceRecordRepository(
        WattLoopDatabase.getInstance(application.applicationContext).raceRecordDao()
    )
    private val profileStore = RiderProfileStore(application.applicationContext)
    private val workoutStore = WorkoutStore(application.applicationContext)

    val customWorkouts: StateFlow<List<StructuredWorkout>> = workoutStore.customWorkoutsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val bleState: StateFlow<BleUiState> = bleManager.uiState
    val isVoiceMuted: StateFlow<Boolean> = voiceManager.isMuted
    val isVoiceSpeaking: StateFlow<Boolean> = voiceManager.isSpeaking
    val isAudioEnabled: StateFlow<Boolean> = soundtrackEngine.isAudioEnabled
    val soundtrackTheme: StateFlow<SoundtrackTheme> = soundtrackEngine.selectedTheme
    val customPlaylistUrl: StateFlow<String> = profileStore.playlistUrlFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ""
        )

    val stravaQueue = StravaUploadQueue(application.applicationContext)
    val pendingStravaCount: StateFlow<Int> = stravaQueue.pendingUploads
        .map { it.size }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = stravaQueue.pendingUploads.value.size
        )

    val topRecords: StateFlow<List<RaceRecordEntity>> = repository.topRecords
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val riderProfile: StateFlow<RiderProfile> = profileStore.profileFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = RiderProfile()
        )

    val myLeaguesState: StateFlow<CloudUiState<List<CloudLeague>>> =
        cloudRepo.observeMyLeagues(currentUserId)
            .map<List<CloudLeague>, CloudUiState<List<CloudLeague>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "Failed to load leagues"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    val overallFinishRecords: StateFlow<List<OverallFinishRecord>> =
        combine(topRecords, myLeaguesState, riderProfile) { local, leaguesUi, profile ->
            val combined = mutableListOf<OverallFinishRecord>()
            local.forEach { r ->
                combined += OverallFinishRecord(
                    riderName = profile.nickname.ifBlank { "You" },
                    courseLabel = r.biomeName,
                    raceMode = r.raceMode,
                    distanceKm = r.distanceKm,
                    finishTimeMs = r.finishTimeMs,
                    avgWatts = r.avgWatts,
                    isCurrentUser = true
                )
            }
            val leagues = (leaguesUi as? CloudUiState.Success)?.data.orEmpty()
            val seenLeagueEntries = mutableSetOf<String>()
            leagues.forEach { league ->
                league.standings.forEach { (uid, m) ->
                    if (uid == currentUserId) return@forEach
                    val course = m.lastLapName.ifBlank { "All Courses" }
                    val watts = if (m.bestWatts > 0) m.bestWatts else m.ftpWatts
                    if (m.best5kmMs > 0L && seenLeagueEntries.add("${uid}_5k_${m.best5kmMs}")) {
                        combined += OverallFinishRecord(
                            riderName = m.nickname.ifBlank { "Rider" },
                            courseLabel = course,
                            raceMode = RaceMode.CIRCUIT_5KM.name,
                            distanceKm = 5,
                            finishTimeMs = m.best5kmMs,
                            avgWatts = watts,
                            isCurrentUser = false
                        )
                    }
                    if (m.best20kmMs > 0L && seenLeagueEntries.add("${uid}_20k_${m.best20kmMs}")) {
                        combined += OverallFinishRecord(
                            riderName = m.nickname.ifBlank { "Rider" },
                            courseLabel = course,
                            raceMode = RaceMode.TIME_TRIAL_20KM.name,
                            distanceKm = 20,
                            finishTimeMs = m.best20kmMs,
                            avgWatts = watts,
                            isCurrentUser = false
                        )
                    }
                }
            }
            combined.sortedBy { it.finishTimeMs }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val cloudHistoryState: StateFlow<CloudUiState<List<CloudRaceRecord>>> =
        cloudRepo.observeRaceHistory(currentUserId)
            .map<List<CloudRaceRecord>, CloudUiState<List<CloudRaceRecord>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "Failed to load cloud history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    private val _activeRoomCode = MutableStateFlow<String?>(null)
    val activeRoomCode: StateFlow<String?> = _activeRoomCode.asStateFlow()

    val activeRoomState: StateFlow<CloudUiState<CloudRaceRoom?>> = _activeRoomCode
        .flatMapLatest { code ->
            if (code.isNullOrBlank()) {
                flowOf<CloudUiState<CloudRaceRoom?>>(CloudUiState.Success(null))
            } else {
                cloudRepo.observeRaceRoom(code)
                    .map<CloudRaceRoom?, CloudUiState<CloudRaceRoom?>> { CloudUiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        emit(CloudUiState.Error(rootError.message ?: "Lost connection to race room"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudUiState.Success(null)
        )

    private val _currentScreen = MutableStateFlow(AppScreen.PADDOCK)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedTab = MutableStateFlow(PaddockTab.RACE)
    val selectedTab: StateFlow<PaddockTab> = _selectedTab.asStateFlow()

    private val _selectedLap = MutableStateFlow(StandardLap.PANCAKE_ALLEY)
    val selectedLap: StateFlow<StandardLap> = _selectedLap.asStateFlow()

    private val _selectedBiome = MutableStateFlow(CircuitBiome.SUNNY_TOYBOX)
    val selectedBiome: StateFlow<CircuitBiome> = _selectedBiome.asStateFlow()

    private val _selectedRaceMode = MutableStateFlow(RaceMode.CIRCUIT_5KM)
    val selectedRaceMode: StateFlow<RaceMode> = _selectedRaceMode.asStateFlow()

    private val _trackSeed = MutableStateFlow(StandardLap.PANCAKE_ALLEY.canonicalSeed)
    val trackSeed: StateFlow<Long> = _trackSeed.asStateFlow()

    private val _previewCircuit = MutableStateFlow(
        CircuitGenerator.generate(_trackSeed.value, _selectedBiome.value, _selectedLap.value)
    )
    val previewCircuit: StateFlow<CircuitTrack> = _previewCircuit.asStateFlow()

    private val _isHandicapEnabled = MutableStateFlow(false)
    val isHandicapEnabled: StateFlow<Boolean> = _isHandicapEnabled.asStateFlow()

    private val _isChaseCam = MutableStateFlow(true)
    val isChaseCam: StateFlow<Boolean> = _isChaseCam.asStateFlow()

    val steeringManager = SteeringSensorManager(application)
    val isSteeringSensorAvailable: Boolean = steeringManager.isSensorAvailable

    private val _isSteeringEnabled = MutableStateFlow(false)
    val isSteeringEnabled: StateFlow<Boolean> = _isSteeringEnabled.asStateFlow()

    val stravaManager = StravaManager(application)
    val stravaState: StateFlow<StravaConnectionState> = stravaManager.connectionStateFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = StravaConnectionState(isConfigured = stravaManager.isConfigured)
        )

    private val _isStravaUploading = MutableStateFlow(false)
    val isStravaUploading: StateFlow<Boolean> = _isStravaUploading.asStateFlow()

    private val _stravaUploadedForRace = MutableStateFlow(false)
    val stravaUploadedForRace: StateFlow<Boolean> = _stravaUploadedForRace.asStateFlow()

    private val _stravaUploadFeedback = MutableStateFlow<String?>(null)
    val stravaUploadFeedback: StateFlow<String?> = _stravaUploadFeedback.asStateFlow()

    private val _availableUpdate = MutableStateFlow<AvailableAppUpdate?>(null)
    val availableUpdate: StateFlow<AvailableAppUpdate?> = _availableUpdate.asStateFlow()

    private var raceStartEpochMs = 0L
    private val workoutTrackpoints = mutableListOf<WorkoutTrackpoint>()
    private var pendingStravaUploadAfterAuth = false

    private val _raceSnapshot = MutableStateFlow(
        RaceEngine.createInitialRace(
            circuit = _previewCircuit.value,
            isHandicapEnabled = _isHandicapEnabled.value,
            isChaseCam = _isChaseCam.value
        )
    )
    val raceSnapshot: StateFlow<RaceSnapshot> = _raceSnapshot.asStateFlow()

    private val _rampTestState = MutableStateFlow(RampTestState())
    val rampTestState: StateFlow<RampTestState> = _rampTestState.asStateFlow()

    private val _trainingState = MutableStateFlow(TrainingSessionState())
    val trainingState: StateFlow<TrainingSessionState> = _trainingState.asStateFlow()

    private val _isGeneratingAiWorkout = MutableStateFlow(false)
    val isGeneratingAiWorkout: StateFlow<Boolean> = _isGeneratingAiWorkout.asStateFlow()

    private val _aiBuilderMessage = MutableStateFlow<String?>(null)
    val aiBuilderMessage: StateFlow<String?> = _aiBuilderMessage.asStateFlow()

    private val _pendingDraftWorkout = MutableStateFlow<StructuredWorkout?>(null)
    val pendingDraftWorkout: StateFlow<StructuredWorkout?> = _pendingDraftWorkout.asStateFlow()

    private var trainingLoopJob: Job? = null
    private var trainingStartEpochMs = 0L
    private val trainingTrackpoints = mutableListOf<WorkoutTrackpoint>()
    private var pendingTrainingStravaUploadAfterAuth = false
    private var pendingRunStravaUploadAfterAuth = false
    private var raceAnalyticsEndLogged = false
    private var rampAnalyticsEndLogged = false
    private var trainingAnalyticsEndLogged = false

    private val _manualInput = MutableStateFlow(ManualPedalInput())
    val manualInput: StateFlow<ManualPedalInput> = _manualInput.asStateFlow()

    private val _leaderboardExpanded = MutableStateFlow(false)
    val leaderboardExpanded: StateFlow<Boolean> = _leaderboardExpanded.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _cloudBusy = MutableStateFlow(false)
    val cloudBusy: StateFlow<Boolean> = _cloudBusy.asStateFlow()

    val riderUniqueIdNumber: Int = RiderProfile.uniqueIdNumberFor(currentUserId)
    val riderUniqueIdLabel: String = RiderProfile.formatRiderId(currentUserId)

    private val _needsNicknameSetup = MutableStateFlow(false)
    val needsNicknameSetup: StateFlow<Boolean> = _needsNicknameSetup.asStateFlow()

    private var raceLoopJob: Job? = null
    private var rampLoopJob: Job? = null
    private var roomWatcherJob: Job? = null
    private var wattsAccum = 0L
    private var cadenceAccum = 0L
    private var tickCount = 0L
    private var hrAccum = 0L
    private var hrTickCount = 0L
    private var recordSavedForCurrentRace = false
    private var lastCloudSyncElapsedMs = -2000L
    private var onlineRoomStartedKey: String? = null

    init {
        syncInitialProfileFromCloud()
        observeRoomStateTransitions()
        checkForGitHubAppUpdate()
        observeBleShifterEvents()
        autoFlushStravaQueueIfConnected()
    }

    private fun observeBleShifterEvents() {
        viewModelScope.launch {
            bleManager.shiftEvents.collect { delta ->
                if (_currentScreen.value == AppScreen.RACE) {
                    shiftVirtualGear(delta)
                } else if (_currentScreen.value == AppScreen.RUN_SESSION) {
                    runController.nudgeSpeed(delta * 0.1f)
                }
            }
        }
        viewModelScope.launch {
            bleManager.trainerResistanceEvents.collect { resLevel ->
                if (_currentScreen.value == AppScreen.RACE && !bleManager.uiState.value.isTreadmill) {
                    val idx = (resLevel - 1).coerceIn(0, VirtualDrivetrain.GEARS.lastIndex)
                    _raceSnapshot.update { it.copy(virtualGearIndex = idx) }
                }
            }
        }
        viewModelScope.launch {
            bleManager.absoluteGearEvents.collect { gearVal ->
                if (_currentScreen.value == AppScreen.RACE && !bleManager.uiState.value.isTreadmill) {
                    val displayGear = (gearVal + 15).coerceIn(0, 25)
                    val norm = displayGear / 25f
                    val idx = (norm * VirtualDrivetrain.GEARS.lastIndex).toInt()
                        .coerceIn(0, VirtualDrivetrain.GEARS.lastIndex)
                    _raceSnapshot.update { it.copy(virtualGearIndex = idx, trainerGearLabel = "$displayGear") }
                }
            }
        }
    }

    private fun autoFlushStravaQueueIfConnected() {
        viewModelScope.launch {
            stravaState.collect { st ->
                if (st.isConnected && stravaQueue.pendingUploads.value.isNotEmpty()) {
                    retryPendingStravaUploads()
                }
            }
        }
    }

    private fun checkForGitHubAppUpdate() {
        viewModelScope.launch {
            val update = AppUpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)
            if (update != null) {
                _availableUpdate.value = update
            }
        }
    }

    fun dismissUpdateBanner() {
        _availableUpdate.value = null
    }

    private fun syncInitialProfileFromCloud() {
        viewModelScope.launch {
            var syncedOnce = false
            cloudRepo.observeUserProfile(currentUserId)
                .catch { /* logged inside repository */ }
                .collect { cloudProfile ->
                    if (!syncedOnce) {
                        syncedOnce = true
                        if (cloudProfile != null && !RiderProfile.isDefaultPlaceholderNickname(cloudProfile.nickname)) {
                            profileStore.saveProfile(cloudProfile.toRiderProfile())
                            profileStore.markNicknameConfigured(currentUserId)
                            _needsNicknameSetup.value = false
                        } else {
                            // First login or still on placeholder nickname — require user to choose a nickname
                            if (cloudProfile != null) {
                                profileStore.saveProfile(cloudProfile.toRiderProfile())
                            }
                            _needsNicknameSetup.value = true
                        }
                    }
                }
        }
    }

    private fun observeRoomStateTransitions() {
        roomWatcherJob = viewModelScope.launch {
            activeRoomState.collect { state ->
                val room = (state as? CloudUiState.Success)?.data ?: return@collect
                if (room.status == "RACING") {
                    if (_currentScreen.value != AppScreen.RACE && onlineRoomStartedKey != room.roomCode) {
                        onlineRoomStartedKey = room.roomCode
                        launchOnlineRace(room)
                    } else if (_currentScreen.value == AppScreen.RACE && _raceSnapshot.value.isOnlineGroupRace) {
                        _raceSnapshot.update { snap ->
                            RaceEngine.mergeRemotePlayers(snap, room.players, currentUserId)
                        }
                    }
                }
            }
        }
    }

    fun selectTab(tab: PaddockTab) {
        if (_selectedTab.value != tab) {
            AnalyticsTracker.logTabViewed(tab.name)
        }
        _selectedTab.value = tab
    }

    private fun isBlePowerConnected(): Boolean {
        val ble = bleState.value
        return ble.connectionState == BleConnectionState.CONNECTED ||
            ble.auxConnectionState == BleConnectionState.CONNECTED
    }

    private fun raceAnalyticsMode(snapshot: RaceSnapshot): String = when {
        snapshot.isOnlineGroupRace -> "group_online"
        snapshot.raceMode.isFreeRide -> "free_ride"
        else -> "solo_race"
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun refreshBleStatus() {
        bleManager.refreshEnvironmentState()
    }

    fun startBleScan() {
        bleManager.startScan()
    }

    fun stopBleScan() {
        bleManager.stopScan()
    }

    fun connectTrainer(device: ScannedTrainerDevice) {
        bleManager.connect(device)
    }

    fun connectHrm(device: ScannedTrainerDevice) {
        bleManager.connectHrm(device)
    }

    fun connectAuxSensor(device: ScannedTrainerDevice) {
        bleManager.connectAuxSensor(device)
    }

    fun connectShifter(device: ScannedTrainerDevice) {
        bleManager.connectShifter(device)
    }

    fun connectSteering(device: ScannedTrainerDevice) {
        bleManager.connectSteering(device)
        _isSteeringEnabled.value = true
        _raceSnapshot.update { it.copy(isSteeringEnabled = true, playerSteerNormalized = 0f) }
    }

    fun disconnectTrainer() {
        bleManager.disconnectTrainerOnly()
    }

    fun disconnectHrm() {
        bleManager.disconnectHrm()
    }

    fun disconnectAuxSensor() {
        bleManager.disconnectAuxSensor()
    }

    fun disconnectShifter() {
        bleManager.disconnectShifter()
    }

    fun disconnectSteering() {
        bleManager.disconnectSteering()
    }

    fun shiftVirtualGear(delta: Int) {
        val current = _raceSnapshot.value
        val nextGear = VirtualDrivetrain.shift(current.virtualGearIndex, delta)
        if (nextGear == current.virtualGearIndex) return
        _raceSnapshot.update { it.copy(virtualGearIndex = nextGear, trainerGearLabel = null) }
        soundtrackEngine.triggerShiftClick()
        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            val gearOffset = VirtualDrivetrain.ftmsGradeOffsetPercent(nextGear)
            bleManager.updateSimulatedIncline(current.playerGradePercent + gearOffset, forceSend = true)
        }
    }

    fun cycleSoundtrackTheme() {
        val next = soundtrackEngine.cycleTheme()
        _statusMessage.value = "Music Theme: ${next.displayName}"
    }

    fun openMusicPlayer(context: Context) {
        soundtrackEngine.setAudioEnabled(false)
        val knownPackages = listOf(
            "com.spotify.music",
            "com.google.android.apps.youtube.music",
            "com.apple.android.music",
            "com.amazon.mp3"
        )
        for (pkg in knownPackages) {
            val launch = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching {
                    context.startActivity(launch)
                    _statusMessage.value = "In-app music muted • Opened music player"
                    return
                }
            }
        }
        val selectorIntent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallbackIntent = Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launched = runCatching { context.startActivity(selectorIntent) }.isSuccess ||
            runCatching { context.startActivity(fallbackIntent) }.isSuccess
        if (!launched) {
            openCyclingPlaylist(context, customPlaylistUrl.value)
        } else {
            _statusMessage.value = "In-app music muted • Opened music player"
        }
    }

    fun openCyclingPlaylist(context: Context, rawUrl: String) {
        soundtrackEngine.setAudioEnabled(false)
        val trimmed = rawUrl.trim()
        if (trimmed != customPlaylistUrl.value) {
            viewModelScope.launch {
                profileStore.savePlaylistUrl(trimmed)
            }
        }
        val resolvedUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("spotify:") -> trimmed
            trimmed.isNotBlank() -> "https://$trimmed"
            else -> "https://open.spotify.com/search/indoor%20cycling%20sprint%20workout"
        }
        try {
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(resolvedUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            _statusMessage.value = "In-app music muted • Opened cycling playlist"
        } catch (e: Exception) {
            _statusMessage.value = "Could not open playlist link: ${e.localizedMessage ?: "invalid URL"}"
        }
    }

    fun retryPendingStravaUploads() {
        val items = stravaQueue.pendingUploads.value
        if (items.isEmpty()) return
        if (!stravaState.value.isConnected) {
            _statusMessage.value = "Connect Strava first to sync ${items.size} queued workout(s)."
            return
        }
        viewModelScope.launch {
            var synced = 0
            for (item in items) {
                val tcx = stravaQueue.readTcxXml(item) ?: run {
                    stravaQueue.remove(item.id)
                    continue
                }
                val res = stravaManager.uploadTcxWorkout(tcx, item.title, item.description)
                if (res.isSuccess) {
                    stravaQueue.remove(item.id)
                    synced++
                }
            }
            if (synced > 0) {
                _statusMessage.value = "Synced $synced queued workout${if (synced > 1) "s" else ""} to Strava!"
            }
        }
    }

    fun selectLap(lap: StandardLap) {
        _selectedLap.value = lap
        if (!lap.isCustomSeed) {
            _trackSeed.value = lap.canonicalSeed
        }
        regeneratePreviewCircuit()
    }

    fun selectBiome(biome: CircuitBiome) {
        _selectedBiome.value = biome
        regeneratePreviewCircuit()
    }

    fun selectRaceMode(mode: RaceMode) {
        _selectedRaceMode.value = mode
        if (mode == RaceMode.KOM_CHALLENGE) {
            selectLap(StandardLap.COL_DU_WATT)
        }
    }

    fun toggleHandicap() {
        _isHandicapEnabled.update { !it }
    }

    fun setHandicapEnabled(enabled: Boolean) {
        _isHandicapEnabled.value = enabled
    }

    fun toggleCameraMode() {
        _isChaseCam.update { !it }
        _raceSnapshot.update { it.copy(isChaseCam = _isChaseCam.value) }
    }

    fun randomizeSeed() {
        _selectedLap.value = StandardLap.MYSTERY_CHAOS
        _trackSeed.value = Random.nextLong(1000L, 99999L)
        regeneratePreviewCircuit()
    }

    private fun regeneratePreviewCircuit() {
        _previewCircuit.value = CircuitGenerator.generate(
            seed = _trackSeed.value,
            biome = _selectedBiome.value,
            lap = _selectedLap.value
        )
    }

    fun saveRiderProfile(profile: RiderProfile) {
        viewModelScope.launch {
            profileStore.saveProfile(profile)
            if (!RiderProfile.isDefaultPlaceholderNickname(profile.nickname)) {
                profileStore.markNicknameConfigured(currentUserId)
                _needsNicknameSetup.value = false
            }
            val result = cloudRepo.saveUserProfile(currentUserId, profile)
            cloudRepo.syncNicknameToMyLeagues(profile)
            if (result.isFailure) {
                _statusMessage.value = "Saved locally; cloud profile sync failed."
            }
        }
    }

    fun completeNicknameOnboarding(rawNickname: String) {
        val clean = rawNickname.trim().take(20)
        if (clean.length < 2 || RiderProfile.isDefaultPlaceholderNickname(clean)) return
        viewModelScope.launch {
            val updated = riderProfile.value.copy(nickname = clean)
            profileStore.saveProfile(updated)
            profileStore.markNicknameConfigured(currentUserId)
            _needsNicknameSetup.value = false
            val result = cloudRepo.saveUserProfile(currentUserId, updated)
            cloudRepo.syncNicknameToMyLeagues(updated)
            _statusMessage.value = if (result.isSuccess) {
                "Welcome, ${updated.nickname}! Your Rider ID is $riderUniqueIdLabel"
            } else {
                "Welcome, ${updated.nickname} ($riderUniqueIdLabel)!"
            }
        }
    }

    fun setManualEffortWatts(watts: Int) {
        val clamped = watts.coerceIn(0, 650)
        val estimatedCadence = if (clamped < 20) 0 else (58 + clamped / 9).coerceIn(58, 118)
        _manualInput.update {
            it.copy(targetPowerWatts = clamped, cadenceRpm = estimatedCadence)
        }
    }

    fun triggerPedalSprintBurst() {
        val until = System.currentTimeMillis() + 1800L
        _manualInput.update {
            it.copy(boostActiveUntilMs = until)
        }
    }

    fun toggleLeaderboardExpanded() {
        _leaderboardExpanded.update { !it }
    }

    fun toggleVoiceMute() {
        voiceManager.toggleMute()
        _raceSnapshot.update { it.copy(isVoiceMuted = voiceManager.isMuted.value) }
    }

    fun toggleAudio() {
        soundtrackEngine.toggleAudio()
    }

    fun toggleSteering() {
        val next = !_isSteeringEnabled.value
        _isSteeringEnabled.value = next
        val bleSteeringConnected = bleState.value.steeringConnectionState == BleConnectionState.CONNECTED
        if (next && _currentScreen.value == AppScreen.RACE && !bleSteeringConnected) {
            steeringManager.start()
        } else if (!next) {
            steeringManager.stop()
        }
        _raceSnapshot.update { it.copy(isSteeringEnabled = next, playerSteerNormalized = 0f) }
    }

    fun recenterSteering() {
        steeringManager.recenter()
        bleManager.recenterBleSteering()
        _statusMessage.value = "Steering centered!"
    }

    fun takeRaceScreenshot(context: Context) {
        RacePosterSharer.captureAndSaveRaceScreenshot(context) { _, message ->
            _statusMessage.value = message
            _raceSnapshot.update { snap ->
                snap.copy(
                    activeBannerText = message,
                    bannerExpiresMs = snap.elapsedMs + 2800L
                )
            }
        }
    }

    fun connectStrava(context: Context) {
        if (!stravaManager.isConfigured) {
            _statusMessage.value = "Strava API credentials are not configured."
            return
        }
        try {
            context.startActivity(stravaManager.buildAuthorizeIntent())
        } catch (e: Exception) {
            _statusMessage.value = "Could not open Strava login: ${e.localizedMessage ?: "error"}"
        }
    }

    fun disconnectStrava() {
        viewModelScope.launch {
            stravaManager.disconnect()
            _statusMessage.value = "Disconnected from Strava."
        }
    }

    fun handleStravaOAuthCode(code: String) {
        viewModelScope.launch {
            _statusMessage.value = "Connecting to Strava..."
            val res = stravaManager.exchangeAuthorizationCode(code)
            res.onSuccess { athleteName ->
                _statusMessage.value = "Connected to Strava as $athleteName!"
                if (pendingStravaUploadAfterAuth && _raceSnapshot.value.isFinished) {
                    pendingStravaUploadAfterAuth = false
                    uploadCurrentRaceToStravaInternal()
                } else if (pendingTrainingStravaUploadAfterAuth && _trainingState.value.isFinished) {
                    pendingTrainingStravaUploadAfterAuth = false
                    uploadTrainingSessionToStravaInternal()
                } else if (pendingRunStravaUploadAfterAuth && runController.session.value.isFinished) {
                    pendingRunStravaUploadAfterAuth = false
                    uploadRunToStravaInternal()
                }
            }.onFailure { err ->
                pendingStravaUploadAfterAuth = false
                pendingTrainingStravaUploadAfterAuth = false
                pendingRunStravaUploadAfterAuth = false
                _statusMessage.value = err.message ?: "Strava authorization failed."
            }
        }
    }

    fun uploadCurrentRaceToStrava(context: Context) {
        if (_isStravaUploading.value || _stravaUploadedForRace.value) return
        if (!stravaState.value.isConnected) {
            pendingStravaUploadAfterAuth = true
            connectStrava(context)
            return
        }
        viewModelScope.launch {
            uploadCurrentRaceToStravaInternal()
        }
    }

    private suspend fun uploadCurrentRaceToStravaInternal() {
        val snap = _raceSnapshot.value
        _isStravaUploading.value = true
        _stravaUploadFeedback.value = null

        val durationMs = snap.player.finishTimeMs ?: snap.elapsedMs
        val startMs = if (raceStartEpochMs > 0L) raceStartEpochMs else (System.currentTimeMillis() - durationMs)
        val title = "WattLoop: ${snap.circuit.lap.displayName} (${snap.raceMode.shortLabel})"
        val comment = RaceCommentary.generate(snap, riderProfile.value.ftpWatts, snap.isOnlineGroupRace)
        val modeExtra = when {
            snap.raceMode.isKomChallenge -> " • ${snap.player.komPoints} KOM pts"
            snap.raceMode.isPointsRace -> " • ${snap.player.points} Sprint pts"
            else -> ""
        }
        val hrExtra = if (snap.avgPlayerHeartRateBpm > 0) " • ${snap.avgPlayerHeartRateBpm} bpm avg" else ""
        val desc = buildString {
            appendLine("🔥 WattLoop Roast — ${comment.headline}:")
            appendLine("\"${comment.quip}\"")
            appendLine()
            appendLine(
                "📊 P${snap.playerRank}/${snap.riders.size}$modeExtra • ${snap.avgPlayerWatts}W avg • " +
                    "${"%.1f".format(snap.avgPlayerSpeedKmh)} km/h avg • +${snap.playerElevationGainMeters.roundToInt()}m climbed • " +
                    "${snap.avgPlayerCadence} RPM • ${"%.1f".format(snap.maxPlayerSpeedKmh)} km/h max$hrExtra"
            )
            append("Recorded on WattLoop v2.1")
        }

        val tcxXml = TcxWorkoutBuilder.buildTcxXml(
            workoutName = title,
            startTimeMillis = startMs,
            durationMs = durationMs,
            totalDistanceMeters = snap.player.distanceMeters,
            avgWatts = snap.avgPlayerWatts,
            trackpoints = workoutTrackpoints.toList()
        )

        val result = stravaManager.uploadTcxWorkout(
            tcxXml = tcxXml,
            title = title,
            description = desc
        )
        _isStravaUploading.value = false
        result.onSuccess {
            _stravaUploadedForRace.value = true
            _stravaUploadFeedback.value = "Uploaded to Strava ✓"
            _statusMessage.value = "Workout uploaded to Strava!"
            AnalyticsTracker.logStravaUpload(mode = "race", success = true)
        }.onFailure { err ->
            stravaQueue.enqueue(title = title, description = desc, tcxXml = tcxXml)
            val msg = "Offline/Error — saved to Strava Queue (will auto-sync when online)."
            _stravaUploadFeedback.value = msg
            _statusMessage.value = msg
            AnalyticsTracker.logStravaUpload(mode = "race", success = false)
        }
    }

    fun updateFtpFromTimeTrial(newFtpWatts: Int) {
        val clamped = newFtpWatts.coerceIn(80, 550)
        viewModelScope.launch {
            val updated = riderProfile.value.copy(ftpWatts = clamped)
            profileStore.saveProfile(updated)
            cloudRepo.saveUserProfile(currentUserId, updated)
            _statusMessage.value = "FTP updated to ${clamped}W from your 20 km Time Trial!"
        }
    }

    fun startVoiceChat() {
        voiceManager.startVoiceChat()
    }

    fun stopVoiceChat() {
        voiceManager.stopVoiceChat()
    }

    fun startRace() {
        onlineRoomStartedKey = null
        if (voiceManager.hasRecordPermission() && !voiceManager.isVoiceActive.value) {
            voiceManager.startVoiceChat()
        }
        soundtrackEngine.start()
        if (_isSteeringEnabled.value && bleState.value.steeringConnectionState != BleConnectionState.CONNECTED) {
            steeringManager.start()
        }
        val circuit = _previewCircuit.value
        val mode = _selectedRaceMode.value
        val profile = riderProfile.value
        val pbRecord = if (!mode.isFreeRide) {
            topRecords.value
                .filter { it.raceMode == mode.name && it.biomeName.contains(circuit.lap.displayName, ignoreCase = true) }
                .minByOrNull { it.finishTimeMs }
        } else null
        val initial = RaceEngine.createInitialRace(
            circuit = circuit,
            raceMode = mode,
            playerProfile = profile,
            isHandicapEnabled = _isHandicapEnabled.value,
            isChaseCam = _isChaseCam.value,
            isSteeringEnabled = _isSteeringEnabled.value,
            personalBestTimeMs = pbRecord?.finishTimeMs,
            personalBestAvgWatts = pbRecord?.avgWatts
        ).copy(
            isRunning = true,
            isVoiceMuted = voiceManager.isMuted.value,
            isVoiceSpeaking = voiceManager.isSpeaking.value
        )

        launchSimulationLoop(initial, roomCode = null)
    }

    private fun launchOnlineRace(room: CloudRaceRoom) {
        if (voiceManager.hasRecordPermission() && !voiceManager.isVoiceActive.value) {
            voiceManager.startVoiceChat()
        }
        soundtrackEngine.start()
        if (_isSteeringEnabled.value && bleState.value.steeringConnectionState != BleConnectionState.CONNECTED) {
            steeringManager.start()
        }
        val lap = room.resolveLap()
        val biome = room.resolveBiome()
        val mode = room.resolveRaceMode()
        val circuit = CircuitGenerator.generate(
            seed = room.seed,
            biome = biome,
            lap = lap
        )
        val initial = RaceEngine.createOnlineRace(
            circuit = circuit,
            raceMode = mode,
            roomPlayers = room.players,
            localUid = currentUserId,
            playerProfile = riderProfile.value,
            isHandicapEnabled = _isHandicapEnabled.value,
            isChaseCam = _isChaseCam.value,
            isSteeringEnabled = _isSteeringEnabled.value
        ).copy(
            isRunning = true,
            isVoiceMuted = voiceManager.isMuted.value,
            isVoiceSpeaking = voiceManager.isSpeaking.value
        )

        launchSimulationLoop(initial, roomCode = room.roomCode)
    }

    private fun launchSimulationLoop(initialSnapshot: RaceSnapshot, roomCode: String?) {
        rampLoopJob?.cancel()
        raceLoopJob?.cancel()
        wattsAccum = 0L
        cadenceAccum = 0L
        tickCount = 0L
        hrAccum = 0L
        hrTickCount = 0L
        recordSavedForCurrentRace = false
        raceAnalyticsEndLogged = false
        lastCloudSyncElapsedMs = -2000L
        raceStartEpochMs = System.currentTimeMillis()
        workoutTrackpoints.clear()
        _stravaUploadedForRace.value = false
        _stravaUploadFeedback.value = null
        pendingStravaUploadAfterAuth = false

        _raceSnapshot.value = initialSnapshot
        _currentScreen.value = AppScreen.RACE

        AnalyticsTracker.logActivityStarted(
            mode = raceAnalyticsMode(initialSnapshot),
            subMode = initialSnapshot.raceMode.name,
            usedBleTrainer = isBlePowerConnected()
        )

        bleManager.updateSimulatedIncline(initialSnapshot.playerGradePercent, forceSend = true)

        raceLoopJob = viewModelScope.launch {
            var lastNanos = System.nanoTime()
            var lastTtRoastElapsedMs = -12_000L
            var ttRoastIndex = 0
            var lastTrackpointElapsedMs = -1000L
            while (isActive) {
                delay(33L)
                val nowNanos = System.nanoTime()
                val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.01f, 0.08f)
                lastNanos = nowNanos

                val snap = _raceSnapshot.value
                if (!snap.isRunning || snap.isPaused || snap.isFinished) continue

                val ble = bleState.value
                val isBleConnected = ble.connectionState == BleConnectionState.CONNECTED ||
                    ble.auxConnectionState == BleConnectionState.CONNECTED
                val nowMs = System.currentTimeMillis()
                val manual = _manualInput.value
                val sprintBonus = if (nowMs < manual.boostActiveUntilMs) 115 else 0

                val activeWatts: Int
                val activeCadence: Int
                val telemetrySpeed: Float?

                if (isBleConnected && nowMs - ble.telemetry.lastPacketMillis < 6_000L) {
                    activeWatts = ble.telemetry.powerWatts
                    activeCadence = ble.telemetry.cadenceRpm
                    telemetrySpeed = ble.telemetry.trainerSpeedKmh
                } else if (isBleConnected) {
                    activeWatts = ble.telemetry.powerWatts
                    activeCadence = ble.telemetry.cadenceRpm
                    telemetrySpeed = null
                } else {
                    activeWatts = (manual.targetPowerWatts + sprintBonus).coerceIn(0, 750)
                    activeCadence = if (sprintBonus > 0) (manual.cadenceRpm + 14).coerceAtMost(128) else manual.cadenceRpm
                    telemetrySpeed = null
                }

                val activeHrBpm = if (
                    (ble.hrmConnectionState == BleConnectionState.CONNECTED || isBleConnected) &&
                    nowMs - ble.telemetry.lastHrmPacketMillis < 6_000L
                ) {
                    ble.telemetry.heartRateBpm
                } else {
                    0
                }

                val steerInput = if (_isSteeringEnabled.value) {
                    if (ble.steeringConnectionState == BleConnectionState.CONNECTED) {
                        ble.telemetry.steeringNormalized
                    } else {
                        steeringManager.steeringNormalized.value
                    }
                } else 0f
                val nextSnap = RaceEngine.step(
                    snapshot = snap,
                    dtSeconds = dt,
                    playerPowerWatts = activeWatts,
                    playerCadenceRpm = activeCadence,
                    telemetrySpeedKmh = telemetrySpeed,
                    playerHeartRateBpm = activeHrBpm,
                    avgWattsAccumulator = wattsAccum,
                    avgCadenceAccumulator = cadenceAccum,
                    sampleTicks = tickCount,
                    avgHrAccumulator = hrAccum,
                    hrSampleTicks = hrTickCount,
                    playerSteerNormalized = steerInput
                )

                val pAfter = nextSnap.player
                wattsAccum += pAfter.powerWatts
                cadenceAccum += pAfter.cadenceRpm
                tickCount += 1
                if (activeHrBpm > 0) {
                    hrAccum += activeHrBpm
                    hrTickCount += 1
                }

                val speakingNow = voiceManager.isSpeaking.value
                val mutedNow = voiceManager.isMuted.value

                // Live sarcastic roasting commentary during 20 km Time Trial (every ~22 seconds)
                var bannerText = nextSnap.activeBannerText
                var bannerExp = nextSnap.bannerExpiresMs
                if (nextSnap.raceMode == RaceMode.TIME_TRIAL_20KM &&
                    !nextSnap.isFinished &&
                    bannerText == null &&
                    nextSnap.elapsedMs >= 8_000L &&
                    nextSnap.elapsedMs - lastTtRoastElapsedMs >= 22_000L
                ) {
                    lastTtRoastElapsedMs = nextSnap.elapsedMs
                    bannerText = RaceCommentary.generateTimeTrialLiveRoast(
                        snapshot = nextSnap,
                        playerFtpWatts = riderProfile.value.ftpWatts,
                        roastIndex = ttRoastIndex++
                    )
                    bannerExp = nextSnap.elapsedMs + 6_500L
                }

                val snapWithVoice = nextSnap.copy(
                    isVoiceMuted = mutedNow,
                    isVoiceSpeaking = speakingNow,
                    activeBannerText = bannerText,
                    bannerExpiresMs = bannerExp,
                    riders = nextSnap.riders.map { r ->
                        if (r.isPlayer) r.copy(isSpeaking = speakingNow) else r
                    }
                )

                _raceSnapshot.value = snapWithVoice

                // Record 1 Hz telemetry trackpoint for Strava .TCX upload
                if (snapWithVoice.isFinished || snapWithVoice.elapsedMs - lastTrackpointElapsedMs >= 1000L) {
                    lastTrackpointElapsedMs = snapWithVoice.elapsedMs
                    workoutTrackpoints.add(
                        WorkoutTrackpoint(
                            timestampMillis = raceStartEpochMs + snapWithVoice.elapsedMs,
                            distanceMeters = pAfter.distanceMeters,
                            altitudeMeters = snapWithVoice.playerElevationMeters,
                            speedMps = pAfter.speedMps,
                            watts = pAfter.powerWatts,
                            cadenceRpm = pAfter.cadenceRpm,
                            heartRateBpm = activeHrBpm
                        )
                    )
                }

                val lapDist = snapWithVoice.player.distanceMeters % snapWithVoice.circuit.totalLengthMeters
                val inPointsSprintZone = snapWithVoice.raceMode.isPointsRace &&
                    lapDist >= (snapWithVoice.circuit.totalLengthMeters - 1000f)
                val inFinalKick = !snapWithVoice.raceMode.isFreeRide &&
                    snapWithVoice.player.distanceMeters >= (snapWithVoice.targetDistanceMeters - 650f)
                val sprintWattsThreshold = (riderProfile.value.ftpWatts * 1.18f).toInt().coerceAtLeast(260)
                val isSprint = nowMs < manual.boostActiveUntilMs ||
                    snapWithVoice.playerBoostRemainingSec > 0f ||
                    inPointsSprintZone ||
                    inFinalKick ||
                    snapWithVoice.player.powerWatts >= sprintWattsThreshold
                soundtrackEngine.setSprintTempo(!snapWithVoice.isFinished && isSprint)

                val nearSummitOrPrime = snapWithVoice.activeBannerText != null
                val crowdIntensity = when {
                    nearSummitOrPrime -> 1.0f
                    isSprint -> 0.85f
                    snapWithVoice.player.speedKmh > 38f -> 0.65f
                    else -> 0.35f
                }
                soundtrackEngine.setCrowdIntensity(crowdIntensity)

                // Crowd Cheering or Jeering at Finish Line and Sprint/KOM Checkpoints
                val scoredPointsNow = snapWithVoice.player.points > snap.player.points ||
                    snapWithVoice.player.komPoints > snap.player.komPoints
                val checkpointPassedWithoutScore = !scoredPointsNow && (
                    snapWithVoice.lapSprintPlacements.size > snap.lapSprintPlacements.size ||
                        snapWithVoice.summitPlacements.size > snap.summitPlacements.size
                    )
                if (scoredPointsNow) {
                    soundtrackEngine.triggerCrowdCheer()
                } else if (checkpointPassedWithoutScore) {
                    soundtrackEngine.triggerCrowdJeer()
                } else if (snapWithVoice.isFinished && !snap.isFinished) {
                    if (snapWithVoice.playerRank <= 3) {
                        soundtrackEngine.triggerCrowdCheer()
                    } else {
                        soundtrackEngine.triggerCrowdJeer()
                    }
                }

                if (isBleConnected) {
                    val gearOffset = VirtualDrivetrain.ftmsGradeOffsetPercent(snapWithVoice.virtualGearIndex)
                    bleManager.updateSimulatedIncline(snapWithVoice.playerGradePercent + gearOffset)
                }

                if (roomCode != null && (snapWithVoice.isFinished || snapWithVoice.elapsedMs - lastCloudSyncElapsedMs >= 1000L)) {
                    lastCloudSyncElapsedMs = snapWithVoice.elapsedMs
                    val prof = riderProfile.value
                    val payload = RaceRoomPlayer(
                        nickname = prof.nickname,
                        shortTag = prof.shortTag,
                        jerseyColor = prof.jerseyColor.name,
                        ftpWatts = prof.ftpWatts,
                        distanceMeters = pAfter.distanceMeters.toDouble(),
                        speedMps = pAfter.speedMps.toDouble(),
                        powerWatts = pAfter.powerWatts,
                        cadenceRpm = pAfter.cadenceRpm,
                        finished = pAfter.finished,
                        finishTimeMs = pAfter.finishTimeMs ?: 0L,
                        ready = true,
                        isSpeaking = speakingNow,
                        voiceMuted = mutedNow
                    )
                    launch {
                        cloudRepo.updateRoomPlayerTelemetry(roomCode, payload)
                    }
                }

                if (snapWithVoice.isFinished && !recordSavedForCurrentRace) {
                    recordSavedForCurrentRace = true
                    saveRaceRecord(snapWithVoice, usedBle = isBleConnected)
                }
            }
        }
    }

    fun startRampTest() {
        raceLoopJob?.cancel()
        rampLoopJob?.cancel()

        val initial = RampTestEngine.createInitial()
        _rampTestState.value = initial
        _currentScreen.value = AppScreen.RAMP_TEST
        rampAnalyticsEndLogged = false
        AnalyticsTracker.logActivityStarted(
            mode = "ramp_test",
            subMode = "FTP_RAMP_TEST",
            usedBleTrainer = isBlePowerConnected()
        )

        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.setTargetPowerWatts(initial.targetWatts)
        }

        rampLoopJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val current = _rampTestState.value
                if (!current.isRunning || current.isPaused || current.isFinished) continue

                val ble = bleState.value
                val isBleConnected = ble.connectionState == BleConnectionState.CONNECTED ||
                    ble.auxConnectionState == BleConnectionState.CONNECTED
                val nowMs = System.currentTimeMillis()
                val manual = _manualInput.value

                val measuredWatts = if (isBleConnected && nowMs - ble.telemetry.lastPacketMillis < 6_000L) {
                    ble.telemetry.powerWatts
                } else if (isBleConnected) {
                    0
                } else {
                    manual.targetPowerWatts
                }

                val measuredCadence = if (isBleConnected && nowMs - ble.telemetry.lastPacketMillis < 6_000L) {
                    ble.telemetry.cadenceRpm
                } else if (isBleConnected) {
                    0
                } else {
                    manual.cadenceRpm
                }

                val measuredHr = if (
                    (ble.hrmConnectionState == BleConnectionState.CONNECTED || isBleConnected) &&
                    nowMs - ble.telemetry.lastHrmPacketMillis < 6_000L
                ) {
                    ble.telemetry.heartRateBpm
                } else {
                    0
                }

                val next = RampTestEngine.tickOneSecond(
                    state = current,
                    measuredWatts = measuredWatts,
                    measuredCadence = measuredCadence,
                    measuredHrBpm = measuredHr,
                    autoFailOnDrop = isBleConnected
                )
                _rampTestState.value = next

                if (isBleConnected && next.isRunning && next.targetWatts != current.targetWatts) {
                    bleManager.setTargetPowerWatts(next.targetWatts)
                }
                if (next.isFinished) {
                    if (!rampAnalyticsEndLogged) {
                        rampAnalyticsEndLogged = true
                        AnalyticsTracker.logActivityEnded(
                            mode = "ramp_test",
                            subMode = "FTP_RAMP_TEST",
                            durationSec = next.elapsedSeconds.toLong(),
                            completed = true,
                            usedBleTrainer = isBleConnected,
                            avgWatts = next.best1MinAvgWatts
                        )
                    }
                    if (isBleConnected) {
                        bleManager.updateSimulatedIncline(0f, forceSend = true)
                    }
                    break
                }
            }
        }
    }

    fun toggleRampTestPause() {
        val updated = RampTestEngine.togglePause(_rampTestState.value)
        _rampTestState.value = updated
        if (bleState.value.connectionState == BleConnectionState.CONNECTED && updated.isRunning && !updated.isFinished) {
            if (updated.isPaused) {
                bleManager.updateSimulatedIncline(0f, forceSend = true)
            } else {
                bleManager.setTargetPowerWatts(updated.targetWatts)
            }
        }
    }

    fun finishRampTestNow() {
        rampLoopJob?.cancel()
        val finished = RampTestEngine.finish(_rampTestState.value)
        _rampTestState.value = finished
        if (!rampAnalyticsEndLogged) {
            rampAnalyticsEndLogged = true
            AnalyticsTracker.logActivityEnded(
                mode = "ramp_test",
                subMode = "FTP_RAMP_TEST",
                durationSec = finished.elapsedSeconds.toLong(),
                completed = true,
                usedBleTrainer = isBlePowerConnected(),
                avgWatts = finished.best1MinAvgWatts
            )
        }
        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.updateSimulatedIncline(0f, forceSend = true)
        }
    }

    fun saveRampTestFtpAndExit(ftpWatts: Int) {
        rampLoopJob?.cancel()
        if (!rampAnalyticsEndLogged) {
            rampAnalyticsEndLogged = true
            val state = _rampTestState.value
            AnalyticsTracker.logActivityEnded(
                mode = "ramp_test",
                subMode = "FTP_RAMP_TEST",
                durationSec = state.elapsedSeconds.toLong(),
                completed = true,
                usedBleTrainer = isBlePowerConnected(),
                avgWatts = state.best1MinAvgWatts
            )
        }
        viewModelScope.launch {
            profileStore.updateFtp(ftpWatts)
            val updated = riderProfile.value.copy(ftpWatts = ftpWatts)
            cloudRepo.saveUserProfile(currentUserId, updated)
        }
        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.updateSimulatedIncline(0f, forceSend = true)
        }
        _currentScreen.value = AppScreen.PADDOCK
    }

    fun exitRampTest() {
        rampLoopJob?.cancel()
        if (!rampAnalyticsEndLogged && _currentScreen.value == AppScreen.RAMP_TEST) {
            rampAnalyticsEndLogged = true
            val state = _rampTestState.value
            AnalyticsTracker.logActivityEnded(
                mode = "ramp_test",
                subMode = "FTP_RAMP_TEST",
                durationSec = state.elapsedSeconds.toLong(),
                completed = state.isFinished,
                usedBleTrainer = isBlePowerConnected(),
                avgWatts = state.best1MinAvgWatts
            )
        }
        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.updateSimulatedIncline(0f, forceSend = true)
        }
        _currentScreen.value = AppScreen.PADDOCK
    }

    private fun saveRaceRecord(snapshot: RaceSnapshot, usedBle: Boolean) {
        val finishTimeMs = (snapshot.player.finishTimeMs ?: snapshot.elapsedMs).coerceAtLeast(1L)
        if (!raceAnalyticsEndLogged) {
            raceAnalyticsEndLogged = true
            AnalyticsTracker.logActivityEnded(
                mode = raceAnalyticsMode(snapshot),
                subMode = snapshot.raceMode.name,
                durationSec = finishTimeMs / 1000L,
                completed = true,
                usedBleTrainer = usedBle,
                avgWatts = snapshot.avgPlayerWatts
            )
        }
        val profile = riderProfile.value
        val comment = RaceCommentary.generate(
            snapshot = snapshot,
            playerFtpWatts = profile.ftpWatts,
            isOnlineGroupRace = snapshot.isOnlineGroupRace
        )
        val commentSummary = "${comment.headline} — ${comment.quip}".take(280)

        viewModelScope.launch {
            repository.saveRaceResult(
                RaceRecordEntity(
                    seed = snapshot.circuit.seed,
                    biomeName = "${snapshot.circuit.lap.displayName} • ${snapshot.circuit.biome.displayName}",
                    rank = snapshot.playerRank,
                    finishTimeMs = finishTimeMs,
                    avgWatts = snapshot.avgPlayerWatts,
                    avgCadenceRpm = snapshot.avgPlayerCadence,
                    maxSpeedKmh = (snapshot.maxPlayerSpeedKmh * 10f).roundToInt() / 10f,
                    usedBleTrainer = usedBle,
                    avgHeartRateBpm = snapshot.avgPlayerHeartRateBpm,
                    maxHeartRateBpm = snapshot.maxPlayerHeartRateBpm,
                    raceMode = snapshot.raceMode.name,
                    distanceKm = (snapshot.targetDistanceMeters / 1000f).roundToInt()
                )
            )

            cloudRepo.saveRaceRecord(
                userId = currentUserId,
                record = CloudRaceRecord(
                    userId = currentUserId,
                    lapId = snapshot.circuit.lap.name,
                    lapName = snapshot.circuit.lap.displayName,
                    biomeName = snapshot.circuit.biome.displayName,
                    raceMode = snapshot.raceMode.name,
                    distanceKm = (snapshot.targetDistanceMeters / 1000f).roundToInt().coerceAtLeast(1),
                    seed = snapshot.circuit.seed,
                    rank = snapshot.playerRank,
                    finishTimeMs = finishTimeMs,
                    avgWatts = snapshot.avgPlayerWatts,
                    avgCadenceRpm = snapshot.avgPlayerCadence,
                    maxSpeedKmh = ((snapshot.maxPlayerSpeedKmh * 10f).roundToInt() / 10.0),
                    avgHeartRateBpm = snapshot.avgPlayerHeartRateBpm,
                    maxHeartRateBpm = snapshot.maxPlayerHeartRateBpm,
                    sarcasticComment = commentSummary,
                    usedBleTrainer = usedBle
                )
            )

            cloudRepo.syncScoreToMyLeagues(
                profile = profile,
                raceMode = snapshot.raceMode,
                finishTimeMs = finishTimeMs,
                avgWatts = snapshot.avgPlayerWatts,
                lapName = snapshot.circuit.lap.displayName
            )
        }
    }

    // -------------------------------------------------------------------------
    // Leagues & CSV Export Actions
    // -------------------------------------------------------------------------

    fun createLeague(name: String) {
        viewModelScope.launch {
            _cloudBusy.value = true
            val res = cloudRepo.createLeague(name, riderProfile.value)
            _cloudBusy.value = false
            res.onSuccess { code ->
                AnalyticsTracker.logLeagueAction("create")
                _statusMessage.value = "Created league! Share join code: $code"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not create league."
            }
        }
    }

    fun joinLeague(code: String) {
        viewModelScope.launch {
            _cloudBusy.value = true
            val res = cloudRepo.joinLeague(code, riderProfile.value)
            _cloudBusy.value = false
            res.onSuccess { cleanCode ->
                AnalyticsTracker.logLeagueAction("join")
                _statusMessage.value = "Joined league $cleanCode!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not join league."
            }
        }
    }

    fun deleteLeague(league: CloudLeague) {
        viewModelScope.launch {
            _cloudBusy.value = true
            val res = cloudRepo.deleteLeague(league.joinCode)
            _cloudBusy.value = false
            res.onSuccess {
                _statusMessage.value = "Deleted league '${league.name}'."
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not delete league."
            }
        }
    }

    fun requestJoinAvailableLeague(joinCode: String, leagueName: String) {
        viewModelScope.launch {
            _cloudBusy.value = true
            val res = cloudRepo.joinOrCreateFeaturedLeague(joinCode, leagueName, riderProfile.value)
            _cloudBusy.value = false
            res.onSuccess { cleanCode ->
                AnalyticsTracker.logLeagueAction("join_featured")
                _statusMessage.value = "Request approved — joined $leagueName ($cleanCode)!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not join $leagueName."
            }
        }
    }

    fun exportLeagueCsv(context: Context, league: CloudLeague) {
        try {
            val csv = cloudRepo.buildLeagueCsv(league)
            RacePosterSharer.shareLeagueCsv(context, league.name, csv)
        } catch (e: Exception) {
            _statusMessage.value = "Export failed: ${e.localizedMessage ?: "unknown error"}"
        }
    }

    // -------------------------------------------------------------------------
    // Online Group Race Actions (Max 5 Players)
    // -------------------------------------------------------------------------

    fun createGroupRoom() {
        viewModelScope.launch {
            _cloudBusy.value = true
            val res = cloudRepo.createRaceRoom(
                profile = riderProfile.value,
                lap = _selectedLap.value,
                biome = _selectedBiome.value,
                raceMode = _selectedRaceMode.value,
                seed = _trackSeed.value
            )
            _cloudBusy.value = false
            res.onSuccess { code ->
                onlineRoomStartedKey = null
                _activeRoomCode.value = code
                AnalyticsTracker.logGroupRoomAction("create")
                _statusMessage.value = "Room $code ready (up to 5 riders)!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not create group room."
            }
        }
    }

    fun joinGroupRoom(code: String) {
        viewModelScope.launch {
            _cloudBusy.value = true
            val res = cloudRepo.joinRaceRoom(code, riderProfile.value)
            _cloudBusy.value = false
            res.onSuccess { cleanCode ->
                onlineRoomStartedKey = null
                _activeRoomCode.value = cleanCode
                AnalyticsTracker.logGroupRoomAction("join")
                _statusMessage.value = "Joined group race room $cleanCode!"
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not join room."
            }
        }
    }

    fun toggleGroupReady(room: CloudRaceRoom) {
        val current = room.players[currentUserId] ?: RaceRoomPlayer.fromProfile(riderProfile.value)
        viewModelScope.launch {
            val updated = current.copy(ready = !current.ready)
            val res = cloudRepo.updateRoomPlayerTelemetry(room.roomCode, updated)
            res.onFailure { err ->
                _statusMessage.value = err.message ?: "Could not update ready state."
            }
        }
    }

    fun startGroupRace(room: CloudRaceRoom) {
        if (room.hostId != currentUserId) return
        viewModelScope.launch {
            _cloudBusy.value = true
            val res = cloudRepo.startRaceRoom(room.roomCode)
            _cloudBusy.value = false
            res.onSuccess {
                AnalyticsTracker.logGroupRoomAction("start_race")
            }.onFailure { err ->
                _statusMessage.value = err.message ?: "Failed to start group race."
            }
        }
    }

    fun leaveGroupRoom() {
        val code = _activeRoomCode.value ?: return
        _activeRoomCode.value = null
        onlineRoomStartedKey = null
        viewModelScope.launch {
            cloudRepo.leaveRaceRoom(code)
        }
    }

    // -------------------------------------------------------------------------
    // Share Race Poster & Navigation
    // -------------------------------------------------------------------------

    fun shareRacePoster(context: Context) {
        val snap = _raceSnapshot.value
        val profile = riderProfile.value
        try {
            RacePosterSharer.shareRacePoster(
                context = context,
                snapshot = snap,
                playerNickname = profile.nickname,
                playerFtpWatts = profile.ftpWatts,
                isOnlineGroupRace = snap.isOnlineGroupRace
            )
        } catch (e: Exception) {
            _statusMessage.value = "Share failed: ${e.localizedMessage ?: "unknown error"}"
        }
    }

    fun togglePause() {
        _raceSnapshot.update { snap ->
            val nextPaused = !snap.isPaused
            if (nextPaused) soundtrackEngine.pause() else soundtrackEngine.resume()
            snap.copy(isPaused = nextPaused)
        }
    }

    fun finishFreeRide() {
        val snap = _raceSnapshot.value
        if (!snap.raceMode.isFreeRide || snap.isFinished) return
        raceLoopJob?.cancel()
        soundtrackEngine.stop()
        steeringManager.stop()
        bleManager.updateSimulatedIncline(0f, forceSend = true)
        val finished = RaceEngine.finishFreeRide(snap)
        _raceSnapshot.value = finished
        if (!recordSavedForCurrentRace) {
            recordSavedForCurrentRace = true
            val usedBle = bleState.value.connectionState == BleConnectionState.CONNECTED ||
                bleState.value.auxConnectionState == BleConnectionState.CONNECTED
            saveRaceRecord(finished, usedBle = usedBle)
        }
    }

    // -------------------------------------------------------------------------
    // Structured ERG Training & AI Workout Builder
    // -------------------------------------------------------------------------

    fun generateAiWorkout(prompt: String) {
        if (prompt.isBlank() || _isGeneratingAiWorkout.value) return
        viewModelScope.launch {
            _isGeneratingAiWorkout.value = true
            _aiBuilderMessage.value = null
            val res = AiWorkoutGenerator.generateFromPrompt(prompt, riderProfile.value.ftpWatts)
            _isGeneratingAiWorkout.value = false
            _aiBuilderMessage.value = res.note
            _pendingDraftWorkout.value = res.workout
            AnalyticsTracker.logAiWorkoutGenerated()
        }
    }

    fun consumeDraftWorkout() {
        _pendingDraftWorkout.value = null
    }

    fun saveCustomWorkout(workout: StructuredWorkout) {
        viewModelScope.launch {
            workoutStore.saveWorkout(workout)
            _statusMessage.value = "Saved \"${workout.title}\""
        }
    }

    fun deleteCustomWorkout(workoutId: String) {
        viewModelScope.launch {
            workoutStore.deleteWorkout(workoutId)
            _statusMessage.value = "Deleted custom workout."
        }
    }

    fun startStructuredWorkout(workout: StructuredWorkout) {
        raceLoopJob?.cancel()
        rampLoopJob?.cancel()
        trainingLoopJob?.cancel()
        soundtrackEngine.stop()
        steeringManager.stop()

        val initial = TrainingEngine.createSession(workout, riderProfile.value.ftpWatts)
        _trainingState.value = initial
        _currentScreen.value = AppScreen.TRAINING_SESSION
        trainingAnalyticsEndLogged = false
        trainingStartEpochMs = System.currentTimeMillis()
        trainingTrackpoints.clear()
        _stravaUploadedForRace.value = false
        _stravaUploadFeedback.value = null
        pendingTrainingStravaUploadAfterAuth = false

        AnalyticsTracker.logActivityStarted(
            mode = "training",
            subMode = workout.category.ifBlank { workout.title },
            usedBleTrainer = isBlePowerConnected()
        )

        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.setTargetPowerWatts(initial.targetWatts)
        }

        trainingLoopJob = viewModelScope.launch {
            var lastSentTargetW = initial.targetWatts
            var lastSentErg = initial.isErgEnabled
            while (isActive) {
                delay(1000L)
                val current = _trainingState.value
                if (!current.isRunning || current.isPaused || current.isFinished) continue

                val ble = bleState.value
                val isTrainerConnected = ble.connectionState == BleConnectionState.CONNECTED
                val isPowerConnected = isTrainerConnected || ble.auxConnectionState == BleConnectionState.CONNECTED
                val nowMs = System.currentTimeMillis()
                val manual = _manualInput.value

                val measuredWatts = if (isPowerConnected && nowMs - ble.telemetry.lastPacketMillis < 6_000L) {
                    ble.telemetry.powerWatts
                } else if (isPowerConnected) {
                    0
                } else {
                    manual.targetPowerWatts
                }

                val measuredCadence = if (isPowerConnected && nowMs - ble.telemetry.lastPacketMillis < 6_000L) {
                    ble.telemetry.cadenceRpm
                } else if (isPowerConnected) {
                    0
                } else {
                    manual.cadenceRpm
                }

                val measuredHr = if (
                    (ble.hrmConnectionState == BleConnectionState.CONNECTED || isTrainerConnected) &&
                    nowMs - ble.telemetry.lastHrmPacketMillis < 6_000L
                ) {
                    ble.telemetry.heartRateBpm
                } else {
                    0
                }

                val next = TrainingEngine.tickOneSecond(
                    state = current,
                    measuredWatts = measuredWatts,
                    measuredCadence = measuredCadence,
                    measuredHrBpm = measuredHr
                )
                _trainingState.value = next

                trainingTrackpoints.add(
                    WorkoutTrackpoint(
                        timestampMillis = nowMs,
                        distanceMeters = next.distanceMeters,
                        altitudeMeters = 0f,
                        speedMps = next.speedKmh / 3.6f,
                        watts = next.liveWatts,
                        cadenceRpm = next.liveCadenceRpm,
                        heartRateBpm = next.liveHrBpm
                    )
                )

                if (isTrainerConnected && next.isRunning) {
                    if (next.isErgEnabled) {
                        // Re-assert target power on every change AND every 4s so dropped packets self-heal
                        if (next.targetWatts != lastSentTargetW || !lastSentErg || next.elapsedSeconds % 4 == 0) {
                            bleManager.setTargetPowerWatts(next.targetWatts)
                            lastSentTargetW = next.targetWatts
                            lastSentErg = true
                        }
                    } else if (lastSentErg) {
                        bleManager.setTargetResistanceLevel(next.manualResistanceLevel)
                        lastSentErg = false
                    }
                }

                if (next.isFinished) {
                    if (!trainingAnalyticsEndLogged) {
                        trainingAnalyticsEndLogged = true
                        AnalyticsTracker.logActivityEnded(
                            mode = "training",
                            subMode = next.workout.category.ifBlank { next.workout.title },
                            durationSec = next.elapsedSeconds.toLong(),
                            completed = true,
                            usedBleTrainer = isPowerConnected,
                            avgWatts = next.avgWatts
                        )
                    }
                    if (isTrainerConnected) {
                        bleManager.updateSimulatedIncline(0f, forceSend = true)
                    }
                    break
                }
            }
        }
    }

    fun adjustTrainingBias(deltaPercent: Int) {
        val next = TrainingEngine.adjustBias(_trainingState.value, deltaPercent)
        _trainingState.value = next
        if (next.isErgEnabled && bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.setTargetPowerWatts(next.targetWatts)
        }
    }

    fun toggleTrainingErg() {
        val next = TrainingEngine.toggleErg(_trainingState.value)
        _trainingState.value = next
        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            if (next.isErgEnabled) {
                bleManager.setTargetPowerWatts(next.targetWatts)
            } else {
                bleManager.setTargetResistanceLevel(next.manualResistanceLevel)
            }
        }
    }

    fun adjustTrainingManualResistance(delta: Float) {
        val next = TrainingEngine.adjustManualResistance(_trainingState.value, delta)
        _trainingState.value = next
        if (!next.isErgEnabled && bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.setTargetResistanceLevel(next.manualResistanceLevel)
        }
    }

    fun skipTrainingBlock() {
        val next = TrainingEngine.skipBlock(_trainingState.value)
        _trainingState.value = next
        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            if (next.isFinished) {
                bleManager.updateSimulatedIncline(0f, forceSend = true)
            } else if (!next.isErgEnabled) {
                bleManager.setTargetResistanceLevel(next.manualResistanceLevel)
            } else {
                bleManager.setTargetPowerWatts(next.targetWatts)
            }
        }
    }

    fun toggleTrainingPause() {
        _trainingState.update { TrainingEngine.togglePause(it) }
    }

    fun finishTrainingEarly() {
        trainingLoopJob?.cancel()
        val finished = TrainingEngine.finish(_trainingState.value)
        _trainingState.value = finished
        if (!trainingAnalyticsEndLogged) {
            trainingAnalyticsEndLogged = true
            AnalyticsTracker.logActivityEnded(
                mode = "training",
                subMode = finished.workout.category.ifBlank { finished.workout.title },
                durationSec = finished.elapsedSeconds.toLong(),
                completed = false,
                usedBleTrainer = isBlePowerConnected(),
                avgWatts = finished.avgWatts
            )
        }
        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.updateSimulatedIncline(0f, forceSend = true)
        }
    }

    fun exitTrainingSession() {
        trainingLoopJob?.cancel()
        if (!trainingAnalyticsEndLogged && _currentScreen.value == AppScreen.TRAINING_SESSION) {
            trainingAnalyticsEndLogged = true
            val state = _trainingState.value
            AnalyticsTracker.logActivityEnded(
                mode = "training",
                subMode = state.workout.category.ifBlank { state.workout.title },
                durationSec = state.elapsedSeconds.toLong(),
                completed = state.isFinished,
                usedBleTrainer = isBlePowerConnected(),
                avgWatts = state.avgWatts
            )
        }
        if (bleState.value.connectionState == BleConnectionState.CONNECTED) {
            bleManager.updateSimulatedIncline(0f, forceSend = true)
        }
        _currentScreen.value = AppScreen.PADDOCK
    }

    fun uploadTrainingSessionToStrava(context: Context) {
        if (_isStravaUploading.value || _stravaUploadedForRace.value) return
        if (!stravaState.value.isConnected) {
            pendingTrainingStravaUploadAfterAuth = true
            connectStrava(context)
            return
        }
        viewModelScope.launch {
            uploadTrainingSessionToStravaInternal()
        }
    }

    private suspend fun uploadTrainingSessionToStravaInternal() {
        val session = _trainingState.value
        _isStravaUploading.value = true
        _stravaUploadFeedback.value = null

        val durationMs = (session.elapsedSeconds * 1000L).coerceAtLeast(1000L)
        val startMs = if (trainingStartEpochMs > 0L) trainingStartEpochMs else (System.currentTimeMillis() - durationMs)
        val title = "WattLoop ERG: ${session.workout.title}"
        val hrExtra = if (session.avgHrBpm > 0) " • ${session.avgHrBpm} bpm avg" else ""
        val desc = buildString {
            appendLine("⚡ Structured ERG Workout — ${session.workout.category}")
            if (session.workout.description.isNotBlank()) {
                appendLine(session.workout.description)
            }
            appendLine()
            appendLine("📊 ${session.avgWatts}W avg • ${"%.1f".format(session.avgSpeedKmh)} km/h avg • ${session.avgCadenceRpm} RPM • ${"%.2f".format(session.distanceMeters / 1000f)} km$hrExtra")
            append("Recorded on WattLoop v2.1")
        }

        val tcxXml = TcxWorkoutBuilder.buildTcxXml(
            workoutName = title,
            startTimeMillis = startMs,
            durationMs = durationMs,
            totalDistanceMeters = session.distanceMeters,
            avgWatts = session.avgWatts,
            trackpoints = trainingTrackpoints.toList()
        )

        val result = stravaManager.uploadTcxWorkout(
            tcxXml = tcxXml,
            title = title,
            description = desc
        )
        _isStravaUploading.value = false
        result.onSuccess { msg ->
            _stravaUploadedForRace.value = true
            _stravaUploadFeedback.value = msg
            _statusMessage.value = msg
            AnalyticsTracker.logStravaUpload(mode = "training", success = true)
        }.onFailure { err ->
            val msg = err.message ?: "Strava upload failed."
            _stravaUploadFeedback.value = msg
            _statusMessage.value = msg
            AnalyticsTracker.logStravaUpload(mode = "training", success = false)
        }
    }

    // ---------------------------------------------------------------------------------------
    // Treadmill Run mode
    // ---------------------------------------------------------------------------------------

    private fun prepareForRunSession() {
        raceLoopJob?.cancel()
        rampLoopJob?.cancel()
        trainingLoopJob?.cancel()
        soundtrackEngine.stop()
        steeringManager.stop()
        _stravaUploadedForRace.value = false
        _stravaUploadFeedback.value = null
        pendingRunStravaUploadAfterAuth = false
        _currentScreen.value = AppScreen.RUN_SESSION
        AnalyticsTracker.logActivityStarted(
            mode = "run",
            subMode = runController.session.value.kind.name,
            usedBleTrainer = runController.isTreadmillConnected()
        )
    }

    fun startRunWorkout(workout: RunWorkout) {
        runController.startWorkout(workout)
        prepareForRunSession()
    }

    fun startFreeRun() {
        runController.startFreeRun()
        prepareForRunSession()
    }

    fun startRunRampTest(baselineKmh: Float) {
        runController.startRampTest(baselineKmh)
        prepareForRunSession()
    }

    fun startRunThresholdTest(startKmh: Float) {
        runController.startThresholdTest(startKmh)
        prepareForRunSession()
    }

    fun exitRunSession() {
        val s = runController.session.value
        runController.exitSession()
        AnalyticsTracker.logActivityEnded(
            mode = "run",
            subMode = s.kind.name,
            durationSec = s.elapsedSec.toLong(),
            completed = s.isFinished,
            usedBleTrainer = runController.isTreadmillConnected(),
            avgWatts = 0
        )
        _selectedTab.value = PaddockTab.RUN
        _currentScreen.value = AppScreen.PADDOCK
    }

    fun uploadRunToStrava(context: Context) {
        if (_isStravaUploading.value || _stravaUploadedForRace.value) return
        if (!stravaState.value.isConnected) {
            pendingRunStravaUploadAfterAuth = true
            connectStrava(context)
            return
        }
        viewModelScope.launch { uploadRunToStravaInternal() }
    }

    private suspend fun uploadRunToStravaInternal() {
        _isStravaUploading.value = true
        _stravaUploadFeedback.value = null
        val payload = runController.buildStravaPayload()
        val result = stravaManager.uploadTcxWorkout(
            tcxXml = payload.tcxXml,
            title = payload.title,
            description = payload.description,
            sportType = "VirtualRun"
        )
        _isStravaUploading.value = false
        result.onSuccess { msg ->
            _stravaUploadedForRace.value = true
            _stravaUploadFeedback.value = msg
            _statusMessage.value = msg
            AnalyticsTracker.logStravaUpload(mode = "run", success = true)
        }.onFailure { err ->
            val msg = err.message ?: "Strava upload failed."
            _stravaUploadFeedback.value = msg
            _statusMessage.value = msg
            AnalyticsTracker.logStravaUpload(mode = "run", success = false)
        }
    }

    fun exitToPaddock() {
        raceLoopJob?.cancel()
        if (!raceAnalyticsEndLogged && _currentScreen.value == AppScreen.RACE) {
            raceAnalyticsEndLogged = true
            val snap = _raceSnapshot.value
            AnalyticsTracker.logActivityEnded(
                mode = raceAnalyticsMode(snap),
                subMode = snap.raceMode.name,
                durationSec = snap.elapsedMs / 1000L,
                completed = snap.isFinished,
                usedBleTrainer = isBlePowerConnected(),
                avgWatts = snap.avgPlayerWatts
            )
        }
        voiceManager.stopVoiceChat()
        soundtrackEngine.setSprintTempo(false)
        soundtrackEngine.stop()
        steeringManager.stop()
        bleManager.updateSimulatedIncline(0f, forceSend = true)
        _raceSnapshot.update { it.copy(isPaused = false, isRunning = false) }
        _currentScreen.value = AppScreen.PADDOCK
    }

    fun clearRecords() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun prepareForSignOut() {
        raceLoopJob?.cancel()
        rampLoopJob?.cancel()
        trainingLoopJob?.cancel()
        roomWatcherJob?.cancel()
        runController.exitSession()
        voiceManager.stopVoiceChat()
        soundtrackEngine.setSprintTempo(false)
        soundtrackEngine.stop()
        _activeRoomCode.value = null
        bleManager.disconnect()
    }

    override fun onCleared() {
        super.onCleared()
        raceLoopJob?.cancel()
        rampLoopJob?.cancel()
        trainingLoopJob?.cancel()
        roomWatcherJob?.cancel()
        runController.release()
        voiceManager.stopVoiceChat()
        soundtrackEngine.setSprintTempo(false)
        soundtrackEngine.stop()
        steeringManager.stop()
        bleManager.disconnect()
    }
}
