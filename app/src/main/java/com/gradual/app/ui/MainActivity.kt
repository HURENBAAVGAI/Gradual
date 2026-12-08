package com.gradual.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.icons.Icons
import androidx.compose.material3.icons.filled.ArrowForward
import androidx.compose.material3.icons.filled.CheckCircle
import androidx.compose.material3.icons.filled.Close
import androidx.compose.material3.icons.filled.Info
import androidx.compose.material3.icons.filled.Key
import androidx.compose.material3.icons.filled.Layers
import androidx.compose.material3.icons.filled.PlayArrow
import androidx.compose.material3.icons.filled.Refresh
import androidx.compose.material3.icons.filled.Settings
import androidx.compose.material3.icons.filled.VolumeUp
import androidx.compose.material3.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import java.util.Locale

class MainViewModel(private val wordRepository: com.gradual.app.data.WordRepository) : ViewModel() {

    private val dayProgressFlow = wordRepository.dayProgressFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.gradual.app.model.DayProgress())

    private val todaysWordsFlow = wordRepository.todaysWordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val activeWordsFlow = wordRepository.activeWordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val learnedWordsFlow = wordRepository.learnedWordsFlowPublic
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val uiState = combine(
        dayProgressFlow,
        todaysWordsFlow,
        activeWordsFlow,
        learnedWordsFlow
    ) { progress, today, active, learned ->
        UiState(progress, today, active, learned)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState())

    fun advanceDay() {
        viewModelScope.launch {
            wordRepository.advanceDay()
        }
    }

    fun resetProgress() {
        viewModelScope.launch {
            wordRepository.resetProgress()
        }
    }

    fun toggleDebugMode() {
        viewModelScope.launch {
            val current = wordRepository.isDebugModeEnabled()
            wordRepository.setDebugMode(!current)
        }
    }

    fun incrementTimesPronounced(wordId: Int) {
        viewModelScope.launch {
            wordRepository.incrementTimesPronounced(wordId)
        }
    }

    fun refreshOverlayService() {
        viewModelScope.launch {
            wordRepository.getActiveWords()
        }
    }
}

data class UiState(
    val progress: com.gradual.app.model.DayProgress = com.gradual.app.model.DayProgress(),
    val todaysWords: List<com.gradual.app.model.WordPair> = emptyList(),
    val activeWords: List<com.gradual.app.model.WordPair> = emptyList(),
    val learnedWords: List<com.gradual.app.model.LearnedWordEntry> = emptyList()
)

@kotlinx.coroutines.android.AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels(
        factoryProducer = {
            ViewModelProvider.Factory { modelClass ->
                MainViewModel(com.gradual.app.data.WordRepository.getInstance(this@MainActivity))
            }
        }
    )

    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initTts()
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    GradualScreen(viewModel, onSpeak = { word ->
                        speakWord(word)
                    })
                }
            }
        }
    }

    private fun initTts() {
        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale("ru", "RU"))
                ttsReady = result == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                    result == TextToSpeech.LANG_AVAILABLE
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {}
            override fun onError(utteranceId: String?) {}
        })
    }

    private fun speakWord(word: com.gradual.app.model.WordPair) {
        if (ttsReady && tts != null) {
            val params = android.os.Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "word_${word.id}")
            }
            tts?.speak(word.russian, TextToSpeech.QUEUE_FLUSH, params, "word_${word.id}")
            viewModel.incrementTimesPronounced(word.id)
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun GradualScreen(
    viewModel: MainViewModel,
    onSpeak: (com.gradual.app.model.WordPair) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentTab by remember { mutableStateOf(Tab.DASHBOARD) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Top
    ) {
        TopAppBar(
            title = { Text("Gradual") },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            ),
            actions = {
                IconButton(onClick = { viewModel.toggleDebugMode() }) {
                    Icon(
                        imageVector = if (uiState.progress.debugModeEnabled) Icons.Filled.Settings else Icons.Filled.Layers,
                        contentDescription = stringResource(id = com.gradual.app.R.string.debug_mode)
                    )
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Tab.values().forEach { tab ->
                TabButton(
                    tab = tab,
                    isSelected = currentTab == tab,
                    onClick = { currentTab = tab }
                )
            }
        }

        Divider()

        when (currentTab) {
            Tab.DASHBOARD -> DashboardScreen(
                progress = uiState.progress,
                todaysWords = uiState.todaysWords,
                onAdvanceDay = { viewModel.advanceDay() },
                onResetProgress = { viewModel.resetProgress() },
                onSpeak = onSpeak
            )
            Tab.LEARNED -> LearnedWordsScreen(
                learnedWords = uiState.learnedWords,
                onSpeak = onSpeak
            )
            Tab.PERMISSIONS -> PermissionsScreen()
            Tab.DEBUG -> DebugScreen(
                progress = uiState.progress,
                activeWords = uiState.activeWords,
                onAdvanceDay = { viewModel.advanceDay() },
                onResetProgress = { viewModel.resetProgress() },
                onToggleDebug = { viewModel.toggleDebugMode() }
            )
        }
    }
}

enum class Tab { DASHBOARD, LEARNED, PERMISSIONS, DEBUG }

@Composable
fun TabButton(
    tab: Tab,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val label = when (tab) {
        Tab.DASHBOARD -> "Today"
        Tab.LEARNED -> "Learned"
        Tab.PERMISSIONS -> "Permissions"
        Tab.DEBUG -> "Debug"
    }
    val icon = when (tab) {
        Tab.DASHBOARD -> Icons.Filled.Layers
        Tab.LEARNED -> Icons.Filled.CheckCircle
        Tab.PERMISSIONS -> Icons.Filled.Key
        Tab.DEBUG -> Icons.Filled.Settings
    }

    Button(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp, 8.dp),
        colors = if (isSelected) {
            androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        } else {
            androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
            androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
            Text(text = label, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun DashboardScreen(
    progress: com.gradual.app.model.DayProgress,
    todaysWords: List<com.gradual.app.model.WordPair>,
    onAdvanceDay: () -> Unit,
    onResetProgress: () -> Unit,
    onSpeak: (com.gradual.app.model.WordPair) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Day ${progress.currentDay}",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${progress.totalWordsUnlocked}/30 words",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (todaysWords.isNotEmpty()) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(id = com.gradual.app.R.string.todays_words),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))

                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(todaysWords) { word ->
                            WordCard(word = word, onSpeak = onSpeak, showDayBadge = false)
                        }
                    }
                } else {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(id = com.gradual.app.R.string.no_words_yet),
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAdvanceDay,
                modifier = Modifier.weight(1f, fill = true),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text(stringResource(id = com.gradual.app.R.string.debug_advance_day), fontWeight = FontWeight.Medium)
            }
            Button(
                onClick = onResetProgress,
                modifier = Modifier.weight(1f, fill = true),
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                )
            ) {
                Text(stringResource(id = com.gradual.app.R.string.debug_reset_progress), fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun LearnedWordsScreen(
    learnedWords: List<com.gradual.app.model.LearnedWordEntry>,
    onSpeak: (com.gradual.app.model.WordPair) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (learnedWords.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                    Text(
                        text = "No words learned yet",
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Start using the app to unlock words",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(learnedWords.sortedByDescending { it.dayUnlocked }) { entry ->
                    WordCard(
                        word = entry.wordPair,
                        onSpeak = onSpeak,
                        showDayBadge = true,
                        dayUnlocked = entry.dayUnlocked,
                        timesSeen = entry.timesSeen,
                        timesPronounced = entry.timesPronounced
                    )
                }
            }
        }
    }
}

@Composable
fun WordCard(
    word: com.gradual.app.model.WordPair,
    onSpeak: (com.gradual.app.model.WordPair) -> Unit,
    showDayBadge: Boolean = false,
    dayUnlocked: Int = 0,
    timesSeen: Int = 0,
    timesPronounced: Int = 0
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = word.english,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (showDayBadge) {
                        androidx.compose.material3.Text(
                            text = "Day $dayUnlocked",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                                .background(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(12.dp)
                                )
                        )
                    }
                }
                Text(
                    text = "${word.russian} (${word.phonetic})",
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (timesSeen > 0 || timesPronounced > 0) {
                    Text(
                        text = "Seen: $timesSeen • Pronounced: $timesPronounced",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    )
                }
            }
            IconButton(onClick = { onSpeak(word) }) {
                Icon(
                    imageVector = Icons.Filled.VolumeUp,
                    contentDescription = stringResource(id = com.gradual.app.R.string.speak_word),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun PermissionsScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(id = com.gradual.app.R.string.accessibility_permission_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(id = com.gradual.app.R.string.accessibility_permission_summary),
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))

                PermissionRow(
                    title = "Accessibility Service",
                    description = "Allows Gradual to read screen text and overlay translations",
                    isGranted = checkAccessibilityPermission(),
                    onClick = { openAccessibilitySettings() }
                )

                androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))

                PermissionRow(
                    title = "Display Over Apps",
                    description = "Allows translation labels to appear over other apps",
                    isGranted = checkOverlayPermission(),
                    onClick = { openOverlaySettings() }
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "How it works",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepRow(1, "Enable Accessibility Service in Settings")
                    StepRow(2, "Enable 'Display over other apps' permission")
                    StepRow(3, "Open any app - translations appear automatically")
                    StepRow(4, "Tap speaker icon to hear pronunciation")
                }
            }
        }
    }
}

@Composable
fun StepRow(number: Int, text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.material3.Text(
            text = "$number",
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .size(24.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                .wrapContentSize(Alignment.Center)
        )
        Text(text = text, fontSize = 14.sp)
    }
}

@Composable
fun PermissionRow(
    title: String,
    description: String,
    isGranted: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isGranted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(text = title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(text = description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                imageVector = if (isGranted) Icons.Filled.CheckCircle else Icons.Filled.ArrowForward,
                contentDescription = if (isGranted) "Granted" else "Tap to enable",
                tint = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun DebugScreen(
    progress: com.gradual.app.model.DayProgress,
    activeWords: List<com.gradual.app.model.WordPair>,
    onAdvanceDay: () -> Unit,
    onResetProgress: () -> Unit,
    onToggleDebug: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Debug Controls", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))

                DebugRow(
                    label = "Current Day",
                    value = progress.currentDay.toString()
                )
                DebugRow(
                    label = "Words Unlocked",
                    value = "${progress.totalWordsUnlocked}/30"
                )
                DebugRow(
                    label = "Debug Mode",
                    value = if (progress.debugModeEnabled) "ON" else "OFF",
                    valueColor = if (progress.debugModeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                DebugRow(
                    label = "Active Words Count",
                    value = activeWords.size.toString()
                )

                androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
                Divider()
                androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))

                Button(
                    onClick = onAdvanceDay,
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text(stringResource(id = com.gradual.app.R.string.debug_advance_day), fontWeight = FontWeight.Medium)
                }

                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))

                Button(
                    onClick = onResetProgress,
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Text(stringResource(id = com.gradual.app.R.string.debug_reset_progress), fontWeight = FontWeight.Medium)
                }

                androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))

                Button(
                    onClick = onToggleDebug,
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = if (progress.debugModeEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(if (progress.debugModeEnabled) "Disable Debug Mode" else "Enable Debug Mode", fontWeight = FontWeight.Medium)
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Active Words", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(activeWords) { word ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${word.english} → ${word.russian} (${word.phonetic})", fontSize = 14.sp)
                            Text("Day ${((word.id - 1) / 5) + 1}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DebugRow(label: String, value: String, valueColor: androidx.compose.ui.graphics.Color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = valueColor)
    }
}

private fun checkAccessibilityPermission(): Boolean {
    try {
        val context = androidx.compose.ui.platform.LocalContext.current
        val accessibilityManager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as android.view.accessibility.AccessibilityManager
        val services = accessibilityManager.getEnabledAccessibilityServiceList(android.view.accessibility.AccessibilityServiceInfo.FEEDBACK_GENERIC)
        return services.any { it.id.contains("com.gradual.app") }
    } catch (e: Exception) {
        return false
    }
}

private fun checkOverlayPermission(): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        return Settings.canDrawOverlays(androidx.compose.ui.platform.LocalContext.current)
    }
    return true
}

private fun openAccessibilitySettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
    context.startActivity(intent)
}

private fun openOverlaySettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        context.startActivity(intent)
    }
}