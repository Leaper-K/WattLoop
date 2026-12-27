package com.example

import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.firebase.AnalyticsTracker
import com.example.firebase.AuthManager
import com.example.firebase.WattLoopCloudRepository
import com.example.ui.AppScreen
import com.example.ui.PaddockTab
import com.example.ui.WattLoopViewModel
import com.example.ui.components.BleScannerSheet
import com.example.ui.components.NicknameOnboardingDialog
import com.example.ui.components.RiderProfileSheet
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.GroupRaceScreen
import com.example.ui.screens.LeaguesScreen
import com.example.ui.screens.PaddockScreen
import com.example.ui.screens.RaceScreen
import com.example.ui.screens.RampTestScreen
import com.example.ui.screens.RunHubScreen
import com.example.ui.screens.RunSessionScreen
import com.example.ui.screens.TrainingHubScreen
import com.example.ui.screens.TrainingSessionScreen
import com.example.ui.theme.WattLoopTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
    private val _stravaOAuthCode = MutableStateFlow<String?>(null)
    private val stravaOAuthCode: StateFlow<String?> = _stravaOAuthCode.asStateFlow()

    private val _hardwareShiftEvents = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    private val hardwareShiftEvents: SharedFlow<Int> = _hardwareShiftEvents.asSharedFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractStravaCodeFromIntent(intent)
        enableEdgeToEdge()
        setContent {
            WattLoopTheme {
                WattLoopRoot(
                    stravaOAuthCodeFlow = stravaOAuthCode,
                    hardwareShiftEvents = hardwareShiftEvents,
                    onConsumeStravaCode = { _stravaOAuthCode.value = null }
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val delta = when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_R2,
                KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_PLUS,
                KeyEvent.KEYCODE_EQUALS,
                KeyEvent.KEYCODE_NUMPAD_ADD,
                KeyEvent.KEYCODE_W,
                KeyEvent.KEYCODE_K -> +1

                KeyEvent.KEYCODE_BUTTON_L1,
                KeyEvent.KEYCODE_BUTTON_L2,
                KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT,
                KeyEvent.KEYCODE_MINUS,
                KeyEvent.KEYCODE_NUMPAD_SUBTRACT,
                KeyEvent.KEYCODE_S,
                KeyEvent.KEYCODE_I -> -1

                else -> 0
            }
            if (delta != 0) {
                _hardwareShiftEvents.tryEmit(delta)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractStravaCodeFromIntent(intent)
    }

    private fun extractStravaCodeFromIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "wattloop" && data.host == "localhost") {
            val code = data.getQueryParameter("code")
            if (!code.isNullOrBlank()) {
                _stravaOAuthCode.value = code
            }
        }
    }
}

@Composable
fun WattLoopRoot(
    stravaOAuthCodeFlow: StateFlow<String?>,
    hardwareShiftEvents: SharedFlow<Int>,
    onConsumeStravaCode: () -> Unit
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(currentUser?.uid) {
        AnalyticsTracker.setUserId(currentUser?.uid)
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val app = LocalContext.current.applicationContext as Application
            val viewModel: WattLoopViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val cloudRepo = WattLoopCloudRepository(app)
                        WattLoopViewModel(
                            application = app,
                            cloudRepo = cloudRepo,
                            currentUserId = uid
                        )
                    }
                }
            )
            WattLoopApp(
                viewModel = viewModel,
                userEmail = user.email,
                stravaOAuthCodeFlow = stravaOAuthCodeFlow,
                hardwareShiftEvents = hardwareShiftEvents,
                onConsumeStravaCode = onConsumeStravaCode,
                onSignedOut = { currentUser = Firebase.auth.currentUser }
            )
        }
    }
}

@Composable
fun WattLoopApp(
    viewModel: WattLoopViewModel,
    userEmail: String?,
    stravaOAuthCodeFlow: StateFlow<String?>,
    hardwareShiftEvents: SharedFlow<Int>,
    onConsumeStravaCode: () -> Unit,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val bleState by viewModel.bleState.collectAsStateWithLifecycle()
    val selectedLap by viewModel.selectedLap.collectAsStateWithLifecycle()
    val selectedBiome by viewModel.selectedBiome.collectAsStateWithLifecycle()
    val selectedRaceMode by viewModel.selectedRaceMode.collectAsStateWithLifecycle()
    val isHandicapEnabled by viewModel.isHandicapEnabled.collectAsStateWithLifecycle()
    val isSteeringEnabled by viewModel.isSteeringEnabled.collectAsStateWithLifecycle()
    val trackSeed by viewModel.trackSeed.collectAsStateWithLifecycle()
    val previewCircuit by viewModel.previewCircuit.collectAsStateWithLifecycle()
    val raceSnapshot by viewModel.raceSnapshot.collectAsStateWithLifecycle()
    val rampTestState by viewModel.rampTestState.collectAsStateWithLifecycle()
    val riderProfile by viewModel.riderProfile.collectAsStateWithLifecycle()
    val manualInput by viewModel.manualInput.collectAsStateWithLifecycle()
    val topRecords by viewModel.topRecords.collectAsStateWithLifecycle()
    val overallRecords by viewModel.overallFinishRecords.collectAsStateWithLifecycle()
    val leaderboardExpanded by viewModel.leaderboardExpanded.collectAsStateWithLifecycle()
    val leaguesState by viewModel.myLeaguesState.collectAsStateWithLifecycle()
    val cloudHistoryState by viewModel.cloudHistoryState.collectAsStateWithLifecycle()
    val activeRoomState by viewModel.activeRoomState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val cloudBusy by viewModel.cloudBusy.collectAsStateWithLifecycle()
    val isAudioEnabled by viewModel.isAudioEnabled.collectAsStateWithLifecycle()
    val soundtrackTheme by viewModel.soundtrackTheme.collectAsStateWithLifecycle()
    val customPlaylistUrl by viewModel.customPlaylistUrl.collectAsStateWithLifecycle()
    val needsNicknameSetup by viewModel.needsNicknameSetup.collectAsStateWithLifecycle()
    val stravaState by viewModel.stravaState.collectAsStateWithLifecycle()
    val pendingStravaCount by viewModel.pendingStravaCount.collectAsStateWithLifecycle()
    val isStravaUploading by viewModel.isStravaUploading.collectAsStateWithLifecycle()
    val stravaUploadedForRace by viewModel.stravaUploadedForRace.collectAsStateWithLifecycle()
    val stravaUploadFeedback by viewModel.stravaUploadFeedback.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val customWorkouts by viewModel.customWorkouts.collectAsStateWithLifecycle()
    val trainingState by viewModel.trainingState.collectAsStateWithLifecycle()
    val isGeneratingAiWorkout by viewModel.isGeneratingAiWorkout.collectAsStateWithLifecycle()
    val aiBuilderMessage by viewModel.aiBuilderMessage.collectAsStateWithLifecycle()
    val pendingDraftWorkout by viewModel.pendingDraftWorkout.collectAsStateWithLifecycle()
    val incomingStravaCode by stravaOAuthCodeFlow.collectAsStateWithLifecycle()
    val runnerProfile by viewModel.runController.profile.collectAsStateWithLifecycle()
    val customRunWorkouts by viewModel.runController.customWorkouts.collectAsStateWithLifecycle()
    val runHistory by viewModel.runController.history.collectAsStateWithLifecycle()
    val runSession by viewModel.runController.session.collectAsStateWithLifecycle()
    val runIsSimulating by viewModel.runController.isSimulating.collectAsStateWithLifecycle()
    val runTestResultSaved by viewModel.runController.testResultSaved.collectAsStateWithLifecycle()
    val isTreadmillConnected = bleState.connectionState == com.example.ble.BleConnectionState.CONNECTED && bleState.isTreadmill

    LaunchedEffect(incomingStravaCode) {
        val code = incomingStravaCode ?: return@LaunchedEffect
        onConsumeStravaCode()
        viewModel.handleStravaOAuthCode(code)
    }

    LaunchedEffect(hardwareShiftEvents) {
        hardwareShiftEvents.collect { delta ->
            if (viewModel.currentScreen.value == AppScreen.RACE) {
                viewModel.shiftVirtualGear(delta)
            } else if (viewModel.currentScreen.value == AppScreen.RUN_SESSION) {
                viewModel.runController.nudgeSpeed(delta * 0.1f)
            }
        }
    }

    var showBleSheet by remember { mutableStateOf(false) }
    var showProfileSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val enableBluetoothLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshBleStatus()
        if (viewModel.bleManager.hasBlePermissions() && viewModel.bleState.value.bluetoothEnabled) {
            viewModel.startBleScan()
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.startVoiceChat()
        }
    }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshBleStatus()
        if (results.values.all { it }) {
            if (viewModel.bleState.value.bluetoothEnabled) {
                viewModel.startBleScan()
            } else {
                enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
        }
    }

    val triggerBleScan: () -> Unit = {
        viewModel.refreshBleStatus()
        when {
            !viewModel.bleState.value.bluetoothAvailable -> Unit
            !viewModel.bleManager.hasBlePermissions() -> {
                blePermissionLauncher.launch(viewModel.bleManager.requiredPermissions())
            }
            !viewModel.bleState.value.bluetoothEnabled -> {
                enableBluetoothLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
            else -> viewModel.startBleScan()
        }
    }

    val handleSignOut: () -> Unit = {
        AuthManager.signOut(
            credentialManager = credentialManager,
            scope = scope,
            onBeforeSignOut = { viewModel.prepareForSignOut() },
            onSignOutComplete = onSignedOut
        )
    }

    Crossfade(targetState = currentScreen, label = "screen_crossfade") { screen ->
        when (screen) {
            AppScreen.PADDOCK -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        containerColor = MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            if (!useRail) {
                                NavigationBar {
                                    PaddockTab.entries.forEach { tab ->
                                        NavigationBarItem(
                                            selected = tab == selectedTab,
                                            onClick = { viewModel.selectTab(tab) },
                                            icon = { TabIcon(tab) },
                                            label = { Text(tab.label) },
                                            modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail) {
                                NavigationRail(modifier = Modifier.statusBarsPadding()) {
                                    PaddockTab.entries.forEach { tab ->
                                        NavigationRailItem(
                                            selected = tab == selectedTab,
                                            onClick = { viewModel.selectTab(tab) },
                                            icon = { TabIcon(tab) },
                                            label = { Text(tab.label) },
                                            modifier = Modifier.testTag("tab_${tab.name.lowercase()}")
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .statusBarsPadding()
                            ) {
                                when (selectedTab) {
                                    PaddockTab.RACE -> {
                                        PaddockScreen(
                                            bleState = bleState,
                                            riderProfile = riderProfile,
                                            riderUniqueIdLabel = viewModel.riderUniqueIdLabel,
                                            selectedLap = selectedLap,
                                            selectedBiome = selectedBiome,
                                            selectedRaceMode = selectedRaceMode,
                                            isHandicapEnabled = isHandicapEnabled,
                                            isSteeringEnabled = isSteeringEnabled,
                                            isSteeringSensorAvailable = viewModel.isSteeringSensorAvailable ||
                                                bleState.steeringConnectionState == com.example.ble.BleConnectionState.CONNECTED,
                                            stravaState = stravaState,
                                            pendingStravaCount = pendingStravaCount,
                                            availableUpdate = availableUpdate,
                                            trackSeed = trackSeed,
                                            previewCircuit = previewCircuit,
                                            topRecords = topRecords,
                                            overallRecords = overallRecords,
                                            userEmail = userEmail,
                                            onOpenBleSheet = {
                                                viewModel.refreshBleStatus()
                                                showBleSheet = true
                                            },
                                            onOpenProfileSheet = { showProfileSheet = true },
                                            onSelectLap = viewModel::selectLap,
                                            onSelectBiome = viewModel::selectBiome,
                                            onSelectRaceMode = viewModel::selectRaceMode,
                                            onToggleHandicap = viewModel::toggleHandicap,
                                            onToggleSteering = viewModel::toggleSteering,
                                            onConnectStrava = { viewModel.connectStrava(context) },
                                            onDisconnectStrava = viewModel::disconnectStrava,
                                            onRetryPendingStrava = viewModel::retryPendingStravaUploads,
                                            onDownloadUpdate = { url ->
                                                try {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                    )
                                                } catch (_: Exception) {
                                                }
                                            },
                                            onDismissUpdate = viewModel::dismissUpdateBanner,
                                            onRandomizeSeed = viewModel::randomizeSeed,
                                            onStartRace = viewModel::startRace,
                                            onStartRampTest = viewModel::startRampTest,
                                            onClearRecords = viewModel::clearRecords,
                                            onSignOut = handleSignOut
                                        )
                                    }

                                    PaddockTab.TRAIN -> {
                                        TrainingHubScreen(
                                            ftpWatts = riderProfile.ftpWatts,
                                            customWorkouts = customWorkouts,
                                            isGeneratingAiWorkout = isGeneratingAiWorkout,
                                            aiBuilderMessage = aiBuilderMessage,
                                            pendingDraftWorkout = pendingDraftWorkout,
                                            onGenerateAiWorkout = viewModel::generateAiWorkout,
                                            onConsumeDraftWorkout = viewModel::consumeDraftWorkout,
                                            onSaveCustomWorkout = viewModel::saveCustomWorkout,
                                            onDeleteCustomWorkout = viewModel::deleteCustomWorkout,
                                            onStartWorkout = viewModel::startStructuredWorkout,
                                            onStartRampTest = viewModel::startRampTest,
                                            onOpenMusicPlayer = { viewModel.openMusicPlayer(context) }
                                        )
                                    }

                                    PaddockTab.RUN -> {
                                        RunHubScreen(
                                            profile = runnerProfile,
                                            customWorkouts = customRunWorkouts,
                                            history = runHistory,
                                            bleState = bleState,
                                            isTreadmillConnected = isTreadmillConnected,
                                            onOpenBleSheet = {
                                                viewModel.refreshBleStatus()
                                                showBleSheet = true
                                            },
                                            onUpdateProfile = viewModel.runController::updateProfile,
                                            onSetFtPace = viewModel.runController::setFtPace,
                                            onStartFreeRun = viewModel::startFreeRun,
                                            onStartRampTest = viewModel::startRunRampTest,
                                            onStartThresholdTest = viewModel::startRunThresholdTest,
                                            onStartWorkout = viewModel::startRunWorkout,
                                            onSaveCustomWorkout = viewModel.runController::saveCustomWorkout,
                                            onDeleteCustomWorkout = viewModel.runController::deleteCustomWorkout,
                                            onClearHistory = viewModel.runController::clearHistory
                                        )
                                    }

                                    PaddockTab.LEAGUES -> {
                                        LeaguesScreen(
                                            leaguesState = leaguesState,
                                            currentUserId = viewModel.currentUserId,
                                            isBusy = cloudBusy,
                                            onCreateLeague = viewModel::createLeague,
                                            onJoinLeague = viewModel::joinLeague,
                                            onDeleteLeague = viewModel::deleteLeague,
                                            onRequestJoinAvailableLeague = viewModel::requestJoinAvailableLeague,
                                            onExportLeagueCsv = { league ->
                                                viewModel.exportLeagueCsv(context, league)
                                            }
                                        )
                                    }

                                    PaddockTab.GROUP -> {
                                        GroupRaceScreen(
                                            activeRoomState = activeRoomState,
                                            currentUserId = viewModel.currentUserId,
                                            selectedLap = selectedLap,
                                            selectedBiome = selectedBiome,
                                            selectedRaceMode = selectedRaceMode,
                                            isBusy = cloudBusy,
                                            onCreateRoom = viewModel::createGroupRoom,
                                            onJoinRoom = viewModel::joinGroupRoom,
                                            onToggleReady = viewModel::toggleGroupReady,
                                            onStartGroupRace = viewModel::startGroupRace,
                                            onLeaveRoom = viewModel::leaveGroupRoom
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AppScreen.RACE -> {
                RaceScreen(
                    snapshot = raceSnapshot,
                    bleState = bleState,
                    manualInput = manualInput,
                    playerFtpWatts = riderProfile.ftpWatts,
                    leaderboardExpanded = leaderboardExpanded,
                    isAudioEnabled = isAudioEnabled,
                    soundtrackThemeName = soundtrackTheme.displayName,
                    customPlaylistUrl = customPlaylistUrl,
                    isStravaConnected = stravaState.isConnected,
                    isStravaUploading = isStravaUploading,
                    isStravaUploaded = stravaUploadedForRace,
                    stravaUploadFeedback = stravaUploadFeedback,
                    onManualEffortChange = viewModel::setManualEffortWatts,
                    onSprintBurst = viewModel::triggerPedalSprintBurst,
                    onToggleLeaderboard = viewModel::toggleLeaderboardExpanded,
                    onTogglePause = viewModel::togglePause,
                    onTakeScreenshot = { viewModel.takeRaceScreenshot(context) },
                    onToggleVoiceMute = {
                        if (viewModel.voiceManager.hasRecordPermission()) {
                            if (!viewModel.voiceManager.isVoiceActive.value) {
                                viewModel.startVoiceChat()
                            } else {
                                viewModel.toggleVoiceMute()
                            }
                        } else {
                            audioPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onToggleAudio = viewModel::toggleAudio,
                    onCycleSoundtrackTheme = viewModel::cycleSoundtrackTheme,
                    onOpenMusicPlayer = { viewModel.openMusicPlayer(context) },
                    onOpenCyclingPlaylist = { url -> viewModel.openCyclingPlaylist(context, url) },
                    onShiftGearUp = { viewModel.shiftVirtualGear(+1) },
                    onShiftGearDown = { viewModel.shiftVirtualGear(-1) },
                    onToggleSteering = viewModel::toggleSteering,
                    onRecenterSteering = viewModel::recenterSteering,
                    onUpdateFtpFromTt = viewModel::updateFtpFromTimeTrial,
                    onOpenBleSheet = {
                        viewModel.refreshBleStatus()
                        showBleSheet = true
                    },
                    onSharePoster = { viewModel.shareRacePoster(context) },
                    onUploadToStrava = { viewModel.uploadCurrentRaceToStrava(context) },
                    onFinishFreeRide = viewModel::finishFreeRide,
                    onRestartRace = viewModel::startRace,
                    onExitToPaddock = viewModel::exitToPaddock
                )
            }

            AppScreen.RAMP_TEST -> {
                RampTestScreen(
                    state = rampTestState,
                    bleState = bleState,
                    manualInput = manualInput,
                    onManualEffortChange = viewModel::setManualEffortWatts,
                    onTogglePause = viewModel::toggleRampTestPause,
                    onFinishNow = viewModel::finishRampTestNow,
                    onSaveFtpAndExit = viewModel::saveRampTestFtpAndExit,
                    onDiscardAndExit = viewModel::exitRampTest
                )
            }

            AppScreen.TRAINING_SESSION -> {
                TrainingSessionScreen(
                    state = trainingState,
                    bleState = bleState,
                    manualInput = manualInput,
                    isStravaConnected = stravaState.isConnected,
                    isStravaUploading = isStravaUploading,
                    isStravaUploaded = stravaUploadedForRace,
                    stravaUploadFeedback = stravaUploadFeedback,
                    onManualEffortChange = viewModel::setManualEffortWatts,
                    onAdjustBias = viewModel::adjustTrainingBias,
                    onAdjustManualResistance = viewModel::adjustTrainingManualResistance,
                    onToggleErg = viewModel::toggleTrainingErg,
                    onSkipBlock = viewModel::skipTrainingBlock,
                    onTogglePause = viewModel::toggleTrainingPause,
                    onFinishEarly = viewModel::finishTrainingEarly,
                    onOpenBleSheet = {
                        viewModel.refreshBleStatus()
                        showBleSheet = true
                    },
                    onOpenMusicPlayer = { viewModel.openMusicPlayer(context) },
                    onUploadToStrava = { viewModel.uploadTrainingSessionToStrava(context) },
                    onExit = viewModel::exitTrainingSession
                )
            }

            AppScreen.RUN_SESSION -> {
                RunSessionScreen(
                    state = runSession,
                    bleState = bleState,
                    isSimulating = runIsSimulating,
                    isTreadmillConnected = isTreadmillConnected,
                    testResultSaved = runTestResultSaved,
                    isStravaConnected = stravaState.isConnected,
                    isStravaUploading = isStravaUploading,
                    isStravaUploaded = stravaUploadedForRace,
                    stravaUploadFeedback = stravaUploadFeedback,
                    onTogglePause = viewModel.runController::togglePause,
                    onResumeAutoControl = viewModel.runController::resumeAutoControl,
                    onNudgeSpeed = viewModel.runController::nudgeSpeed,
                    onAdjustBias = viewModel.runController::adjustBias,
                    onSetIncline = viewModel.runController::setIncline,
                    onNudgeIncline = viewModel.runController::nudgeIncline,
                    onToggleGapLock = viewModel.runController::toggleGapLock,
                    onToggleOutdoorBaseline = viewModel.runController::toggleOutdoorBaseline,
                    onSkipBlock = viewModel.runController::skipBlock,
                    onRestartBlock = viewModel.runController::restartBlock,
                    onEndTestEffort = viewModel.runController::endTestEffort,
                    onFinishNow = viewModel.runController::finishNow,
                    onSaveTestResult = viewModel.runController::saveTestResult,
                    onUploadToStrava = { viewModel.uploadRunToStrava(context) },
                    onOpenBleSheet = {
                        viewModel.refreshBleStatus()
                        showBleSheet = true
                    },
                    onOpenMusicPlayer = { viewModel.openMusicPlayer(context) },
                    onExit = viewModel::exitRunSession
                )
            }
        }
    }

    if (showBleSheet) {
        BleScannerSheet(
            bleState = bleState,
            onDismiss = {
                viewModel.stopBleScan()
                showBleSheet = false
            },
            onRequestScan = triggerBleScan,
            onStopScan = viewModel::stopBleScan,
            onSelectTrainer = { dev ->
                viewModel.connectTrainer(dev)
            },
            onSelectHrm = { dev ->
                viewModel.connectHrm(dev)
            },
            onSelectAuxSensor = { dev ->
                viewModel.connectAuxSensor(dev)
            },
            onSelectShifter = { dev ->
                viewModel.connectShifter(dev)
            },
            onSelectSteering = { dev ->
                viewModel.connectSteering(dev)
            },
            onDisconnectTrainer = viewModel::disconnectTrainer,
            onDisconnectHrm = viewModel::disconnectHrm,
            onDisconnectAuxSensor = viewModel::disconnectAuxSensor,
            onDisconnectShifter = viewModel::disconnectShifter,
            onDisconnectSteering = viewModel::disconnectSteering
        )
    }

    if (showProfileSheet) {
        RiderProfileSheet(
            initialProfile = riderProfile,
            riderUniqueIdLabel = viewModel.riderUniqueIdLabel,
            onSave = viewModel::saveRiderProfile,
            onDismiss = { showProfileSheet = false }
        )
    }

    if (needsNicknameSetup) {
        NicknameOnboardingDialog(
            initialProfile = riderProfile,
            riderUniqueIdLabel = viewModel.riderUniqueIdLabel,
            onConfirm = viewModel::completeNicknameOnboarding
        )
    }
}

@Composable
private fun TabIcon(tab: PaddockTab) {
    val icon = when (tab) {
        PaddockTab.RACE -> Icons.Rounded.DirectionsBike
        PaddockTab.TRAIN -> Icons.Rounded.FitnessCenter
        PaddockTab.RUN -> Icons.Rounded.DirectionsRun
        PaddockTab.LEAGUES -> Icons.Rounded.EmojiEvents
        PaddockTab.GROUP -> Icons.Rounded.Groups
    }
    Icon(imageVector = icon, contentDescription = tab.label)
}
