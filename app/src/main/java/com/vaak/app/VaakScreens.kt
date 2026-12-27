package com.vaak.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

enum class SessionMode(val label: String, val subtitle: String) {
    LEARN("Learn", "Guided corrections, slower pacing, and phrasing tips"),
    PRACTICE("Practice", "Free-flowing conversation in your target language")
}

object VaakRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val LIVE = "live/{mode}"

    fun liveRoute(mode: SessionMode): String = "live/${mode.name}"
}

@Composable
fun VaakNavGraph(settingsStore: SettingsStore) {
    val navController = rememberNavController()
    var settings by remember { mutableStateOf(settingsStore.load()) }

    val startDestination = if (settings.geminiApiKey.isBlank()) {
        VaakRoutes.SETTINGS
    } else {
        VaakRoutes.HOME
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(VaakRoutes.HOME) {
            HomeScreen(
                settings = settings,
                onOpenSettings = { navController.navigate(VaakRoutes.SETTINGS) },
                onStartMode = { mode -> navController.navigate(VaakRoutes.liveRoute(mode)) }
            )
        }

        composable(VaakRoutes.SETTINGS) {
            SettingsScreen(
                initialSettings = settings,
                isFirstTime = settings.geminiApiKey.isBlank(),
                onSave = { updated ->
                    settingsStore.save(updated)
                    settings = settingsStore.load()
                    navController.navigate(VaakRoutes.HOME) {
                        popUpTo(VaakRoutes.SETTINGS) { inclusive = true }
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = VaakRoutes.LIVE,
            arguments = listOf(navArgument("mode") { type = NavType.StringType })
        ) { backStackEntry ->
            val modeName = backStackEntry.arguments?.getString("mode") ?: SessionMode.LEARN.name
            val mode = runCatching { SessionMode.valueOf(modeName) }.getOrDefault(SessionMode.LEARN)

            LiveCallScreen(
                settings = settings,
                mode = mode,
                onEndCall = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(VaakRoutes.SETTINGS) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(
    settings: VaakSettings,
    onOpenSettings: () -> Unit,
    onStartMode: (SessionMode) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Vaak") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val greeting = if (settings.userName.isBlank()) "Welcome!" else "Hi, ${settings.userName}"
            Text(greeting, style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Target language: ${settings.targetLanguage}",
                style = MaterialTheme.typography.bodyLarge
            )

            if (settings.geminiApiKey.isBlank()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("API key missing", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text("Add your Gemini API key in Settings before starting a live session.")
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onOpenSettings) {
                            Text("Open Settings")
                        }
                    }
                }
            }

            ModeCard(
                mode = SessionMode.LEARN,
                enabled = settings.geminiApiKey.isNotBlank(),
                onClick = { onStartMode(SessionMode.LEARN) }
            )
            ModeCard(
                mode = SessionMode.PRACTICE,
                enabled = settings.geminiApiKey.isNotBlank(),
                onClick = { onStartMode(SessionMode.PRACTICE) }
            )
        }
    }
}

@Composable
private fun ModeCard(
    mode: SessionMode,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.School, contentDescription = null)
                Text(mode.label, style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(6.dp))
            Text(mode.subtitle, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onClick, enabled = enabled) {
                Text("Start ${mode.label}")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    initialSettings: VaakSettings,
    isFirstTime: Boolean,
    onSave: (VaakSettings) -> Unit,
    onBack: () -> Unit
) {
    var name by remember { mutableStateOf(initialSettings.userName) }
    var language by remember { mutableStateOf(initialSettings.targetLanguage.ifBlank { "Spanish" }) }
    var apiKey by remember { mutableStateOf(initialSettings.geminiApiKey) }

    val languages = listOf("Spanish", "French", "German", "Japanese", "Hindi")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isFirstTime) "Setup Vaak" else "Settings") }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Your name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text("Target language", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                languages.take(3).forEach { lang ->
                    FilterChip(
                        selected = language == lang,
                        onClick = { language = lang },
                        label = { Text(lang) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                languages.drop(3).forEach { lang ->
                    FilterChip(
                        selected = language == lang,
                        onClick = { language = lang },
                        label = { Text(lang) }
                    )
                }
            }

            OutlinedTextField(
                value = language,
                onValueChange = { language = it },
                label = { Text("Or custom language") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("Gemini API key (stored locally)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(8.dp))

            Button(
                onClick = {
                    onSave(
                        VaakSettings(
                            userName = name,
                            targetLanguage = language,
                            geminiApiKey = apiKey
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save")
            }

            if (!isFirstTime) {
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LiveCallScreen(
    settings: VaakSettings,
    mode: SessionMode,
    onEndCall: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var isConnected by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Disconnected") }
    var errorText by remember { mutableStateOf<String?>(null) }

    var activeEngine by remember { mutableStateOf<AudioEngine?>(null) }
    var liveClient by remember { mutableStateOf<GeminiLiveClient?>(null) }

    fun stopSession() {
        liveClient?.disconnect()
        liveClient = null
        activeEngine?.release()
        activeEngine = null
        isConnected = false
        isMuted = false
        statusText = "Disconnected"
    }

    fun startSession() {
        errorText = null
        if (settings.geminiApiKey.isBlank()) {
            errorText = "Missing Gemini API key. Open Settings first."
            return
        }
        if (!hasMicPermission) {
            errorText = "Microphone permission is required."
            return
        }

        stopSession()

        var engineRef: AudioEngine? = null
        val client = GeminiLiveClient(
            apiKey = settings.geminiApiKey,
            onStatusChange = { status -> statusText = status },
            onAudioChunk = { pcm -> engineRef?.playPcmChunk(pcm) },
            onError = { msg -> errorText = msg }
        )

        val engine = AudioEngine(
            context = context,
            playbackSampleRate = 24000,
            onPcmFrameCaptured = { frame ->
                if (engineRef?.isMuted != true) {
                    client.sendPcmChunk(frame)
                }
            }
        )
        engineRef = engine

        val started = engine.start()
        if (started.isFailure) {
            engine.release()
            errorText = started.exceptionOrNull()?.message ?: "Unable to start audio"
            return
        }

        activeEngine = engine
        liveClient = client
        isConnected = true
        client.connect(
            mode = mode,
            targetLanguage = settings.targetLanguage,
            userName = settings.userName
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (!granted) {
            stopSession()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasMicPermission) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            stopSession()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("${mode.label} • ${settings.targetLanguage}") })
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = when {
                            !hasMicPermission -> "Microphone permission required"
                            isConnected && isMuted -> "$statusText (Muted)"
                            else -> statusText
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Mode: ${mode.label} • Input 16 kHz PCM → Output 24 kHz PCM",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    errorText?.let { err ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (!hasMicPermission) {
                Button(onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                    Text("Grant Microphone Permission")
                }
                OutlinedButton(onClick = onOpenSettings) {
                    Text("Check Settings")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            if (isConnected) stopSession() else startSession()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isConnected) Icons.Default.CallEnd else Icons.Default.Call,
                            contentDescription = null
                        )
                        Spacer(Modifier.padding(start = 6.dp))
                        Text(if (isConnected) "Disconnect" else "Connect")
                    }

                    OutlinedButton(
                        onClick = {
                            val nextMuted = !isMuted
                            isMuted = nextMuted
                            activeEngine?.isMuted = nextMuted
                        },
                        enabled = isConnected
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = null
                        )
                        Spacer(Modifier.padding(start = 6.dp))
                        Text(if (isMuted) "Unmute" else "Mute")
                    }
                }
            }

            Button(
                onClick = {
                    stopSession()
                    onEndCall()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("End Session")
            }
        }
    }
}