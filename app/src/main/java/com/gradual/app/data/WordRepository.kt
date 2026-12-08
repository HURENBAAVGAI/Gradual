package com.gradual.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferencesKeys
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.rxjava3.RxPreferenceDataStoreBuilder
import androidx.datastore.preferences.rxjava3.createDataStore
import com.gradual.app.model.DayProgress
import com.gradual.app.model.LearnedWordEntry
import com.gradual.app.model.WordPair
import com.gradual.app.model.WordPair
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.rx3.asFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import io.reactivex.rxjava3.core.Completable
import io.reactivex.rxjava3.core.Single
import java.util.concurrent.ConcurrentHashMap

private const val CURRENT_DAY_KEY = "current_day"
private const val UNLOCKED_WORD_IDS_KEY = "unlocked_word_ids"
private const val LAST_UNLOCK_TIMESTAMP_KEY = "last_unlock_timestamp"
private const val DEBUG_MODE_KEY = "debug_mode_enabled"
private const val LEARNED_WORDS_KEY = "learned_words_json"
private const val WORDS_PER_DAY = 5
private const val TOTAL_DAYS = 6

object WordBank {
    val allWords: List<WordPair> = listOf(
        WordPair(1, "Settings", "Настройки", "Nastroyki", "settings", "system"),
        WordPair(2, "Battery", "Батарея", "Batareya", "settings", "system"),
        WordPair(3, "Display", "Экран", "Ekran", "settings", "system"),
        WordPair(4, "Sound", "Звук", "Zvuk", "settings", "system"),
        WordPair(5, "Wi-Fi", "Wi-Fi", "Vai-Fai", "settings", "network"),
        WordPair(6, "Bluetooth", "Блютуз", "Blyutuz", "settings", "network"),
        WordPair(7, "Storage", "Память", "Pamyat", "settings", "system"),
        WordPair(8, "Camera", "Камера", "Kamera", "general", "media"),
        WordPair(9, "Search", "Поиск", "Poisk", "general", "general"),
        WordPair(10, "Back", "Назад", "Nazad", "navigation", "system"),
        WordPair(11, "Home", "Домой", "Domoy", "navigation", "system"),
        WordPair(12, "Recent", "Недавние", "Nedavnie", "navigation", "system"),
        WordPair(13, "Notifications", "Уведомления", "Uvedomleniya", "notification", "system"),
        WordPair(14, "Apps", "Приложения", "Prilozheniya", "settings", "system"),
        WordPair(15, "Security", "Безопасность", "Bezopasnost", "settings", "system"),
        WordPair(16, "Privacy", "Конфиденциальность", "Konfidentsialnost", "settings", "system"),
        WordPair(17, "Location", "Местоположение", "Mestopolozhenie", "settings", "system"),
        WordPair(18, "Accounts", "Аккаунты", "Akkaunty", "settings", "system"),
        WordPair(19, "Language", "Язык", "Yazyk", "settings", "system"),
        WordPair(20, "Input", "Ввод", "Vvod", "settings", "system"),
        WordPair(21, "Gestures", "Жесты", "Zhesty", "settings", "system"),
        WordPair(22, "Accessibility", "Специальные возможности", "Spetsialnye vozmozhnosti", "settings", "system"),
        WordPair(23, "Digital Wellbeing", "Цифровое благополучие", "Tsifrovoe blagopoluchie", "settings", "system"),
        WordPair(24, "Google", "Google", "Gugl", "general", "general"),
        WordPair(25, "Play Store", "Play Store", "Plei Stor", "general", "general"),
        WordPair(26, "Download", "Загрузка", "Zagruzka", "general", "general"),
        WordPair(27, "Share", "Поделиться", "Podelit'sya", "general", "general"),
        WordPair(28, "Copy", "Копировать", "Kopirovat'", "general", "general"),
        WordPair(29, "Delete", "Удалить", "Udalit'", "general", "general"),
        WordPair(30, "Edit", "Редактировать", "Redaktirovat'", "general", "general")
    )

    fun getWordsForDay(day: Int): List<WordPair> {
        val startIndex = (day - 1) * WORDS_PER_DAY
        val endIndex = minOf(startIndex + WORDS_PER_DAY, allWords.size)
        return if (startIndex < allWords.size) allWords.subList(startIndex, endIndex) else emptyList()
    }

    fun getWordsUpToDay(day: Int): List<WordPair> {
        val endIndex = minOf(day * WORDS_PER_DAY, allWords.size)
        return if (endIndex > 0) allWords.subList(0, endIndex) else emptyList()
    }

    fun findByEnglishText(text: String): WordPair? = allWords.find { it.english.equals(text, ignoreCase = true) }
    fun findById(id: Int): WordPair? = allWords.find { it.id == id }
}

class WordRepository private constructor(
    private val context: Context
) {
    private val dataStore = createDataStore()

    private val currentDayFlow: Flow<Int> = dataStore.data
        .asFlow()
        .map { prefs -> prefs[CURRENT_DAY_KEY] ?: 1 }
        .distinctUntilChanged()
        .shareIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO), kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(), 1)

    private val unlockedWordIdsFlow: Flow<Set<Int>> = dataStore.data
        .asFlow()
        .map { prefs -> (prefs[UNLOCKED_WORD_IDS_KEY] ?: "").split(",").filter { it.isNotBlank() }.map { it.toInt() }.toSet() }
        .distinctUntilChanged()
        .shareIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO), kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(), 1)

    private val debugModeFlow: Flow<Boolean> = dataStore.data
        .asFlow()
        .map { prefs -> prefs[DEBUG_MODE_KEY] ?: false }
        .distinctUntilChanged()

    private val learnedWordsFlow: Flow<List<LearnedWordEntry>> = dataStore.data
        .asFlow()
        .map { prefs ->
            val json = prefs[LEARNED_WORDS_KEY] ?: "[]"
            Json.decodeFromString<List<LearnedWordEntry>>(json)
        }
        .distinctUntilChanged()
        .shareIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO), kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(), 1)

    suspend fun getCurrentDay(): Int = dataStore.data.first()[CURRENT_DAY_KEY] ?: 1

    suspend fun getUnlockedWordIds(): Set<Int> {
        val prefs = dataStore.data.first()
        val idsString = prefs[UNLOCKED_WORD_IDS_KEY] ?: ""
        return idsString.split(",").filter { it.isNotBlank() }.map { it.toInt() }.toSet()
    }

    suspend fun getDayProgress(): DayProgress {
        val day = await getCurrentDay()
        val unlockedIds = await getUnlockedWordIds()
        val debug = dataStore.data.first()[DEBUG_MODE_KEY] ?: false
        val lastUnlock = dataStore.data.first()[LAST_UNLOCK_TIMESTAMP_KEY] ?: System.currentTimeMillis()
        return DayProgress(day, unlockedIds.toList(), lastUnlock, debug)
    }

    suspend fun getActiveWords(): List<WordPair> {
        val unlockedIds = await getUnlockedWordIds()
        return WordBank.allWords.filter { it.id in unlockedIds }
    }

    suspend fun getTodaysWords(): List<WordPair> {
        val day = await getCurrentDay()
        return WordBank.getWordsForDay(day)
    }

    suspend fun getAllLearnedWords(): List<LearnedWordEntry> = dataStore.data.first().let { prefs ->
        val json = prefs[LEARNED_WORDS_KEY] ?: "[]"
        Json.decodeFromString<List<LearnedWordEntry>>(json)
    }

    suspend fun advanceDay(): DayProgress {
        val currentDay = await getCurrentDay()
        if (currentDay >= TOTAL_DAYS) {
            return await getDayProgress()
        }
        val newDay = currentDay + 1
        val newWords = WordBank.getWordsForDay(newDay).map { it.id }
        val currentUnlocked = await getUnlockedWordIds()
        val allUnlocked = (currentUnlocked + newWords).toList()

        dataStore.edit { prefs ->
            prefs[CURRENT_DAY_KEY] = newDay
            prefs[UNLOCKED_WORD_IDS_KEY] = allUnlocked.joinToString(",")
            prefs[LAST_UNLOCK_TIMESTAMP_KEY] = System.currentTimeMillis()
        }.await()

        val newEntries = newWords.mapNotNull { id ->
            WordBank.findById(id)?.let { LearnedWordEntry(it, newDay) }
        }
        if (newEntries.isNotEmpty()) {
            await addLearnedWords(newEntries)
        }

        return await getDayProgress()
    }

    suspend fun resetProgress() {
        dataStore.edit { prefs ->
            prefs[CURRENT_DAY_KEY] = 1
            prefs[UNLOCKED_WORD_IDS_KEY] = WordBank.getWordsForDay(1).map { it.id }.joinToString(",")
            prefs[LAST_UNLOCK_TIMESTAMP_KEY] = System.currentTimeMillis()
            prefs[DEBUG_MODE_KEY] = false
            prefs[LEARNED_WORDS_KEY] = "[]"
        }.await()
    }

    suspend fun setDebugMode(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[DEBUG_MODE_KEY] = enabled
        }.await()
    }

    suspend fun isDebugModeEnabled(): Boolean = dataStore.data.first()[DEBUG_MODE_KEY] ?: false

    private suspend fun addLearnedWords(entries: List<LearnedWordEntry>) {
        val current = await getAllLearnedWords()
        val merged = (current + entries).distinctBy { it.wordPair.id }
        dataStore.edit { prefs ->
            prefs[LEARNED_WORDS_KEY] = Json.encodeToString(merged)
        }.await()
    }

    suspend fun incrementTimesSeen(wordId: Int) {
        val current = await getAllLearnedWords()
        val updated = current.map { entry ->
            if (entry.wordPair.id == wordId) {
                entry.copy(timesSeen = entry.timesSeen + 1)
            } else entry
        }
        dataStore.edit { prefs ->
            prefs[LEARNED_WORDS_KEY] = Json.encodeToString(updated)
        }.await()
    }

    suspend fun incrementTimesPronounced(wordId: Int) {
        val current = await getAllLearnedWords()
        val updated = current.map { entry ->
            if (entry.wordPair.id == wordId) {
                entry.copy(timesPronounced = entry.timesPronounced + 1)
            } else entry
        }
        dataStore.edit { prefs ->
            prefs[LEARNED_WORDS_KEY] = Json.encodeToString(updated)
        }.await()
    }

    val dayProgressFlow: Flow<DayProgress> = kotlinx.coroutines.flow.combine(
        currentDayFlow,
        unlockedWordIdsFlow,
        debugModeFlow
    ) { day, ids, debug ->
        val prefs = dataStore.data.first()
        DayProgress(day, ids.toList(), prefs[LAST_UNLOCK_TIMESTAMP_KEY] ?: System.currentTimeMillis(), debug)
    }.shareIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO), kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(), 1)

    val activeWordsFlow: Flow<List<WordPair>> = unlockedWordIdsFlow
        .map { ids -> WordBank.allWords.filter { it.id in ids } }
        .distinctUntilChanged()
        .shareIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO), kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(), 1)

    val todaysWordsFlow: Flow<List<WordPair>> = currentDayFlow
        .map { day -> WordBank.getWordsForDay(day) }
        .distinctUntilChanged()
        .shareIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO), kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(), 1)

    val learnedWordsFlowPublic: Flow<List<LearnedWordEntry>> = learnedWordsFlow

    companion object {
        @Volatile private var INSTANCE: WordRepository? = null

        fun getInstance(context: Context): WordRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: WordRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    private fun createDataStore() = RxPreferenceDataStoreBuilder(context, "gradual_prefs").build()
}

private val Preferences.CURRENT_DAY_KEY: Preferences.Key<Int> = intPreferencesKey(CURRENT_DAY_KEY)
private val Preferences.UNLOCKED_WORD_IDS_KEY: Preferences.Key<String> = stringPreferencesKey(UNLOCKED_WORD_IDS_KEY)
private val Preferences.LAST_UNLOCK_TIMESTAMP_KEY: Preferences.Key<Long> = longPreferencesKey(LAST_UNLOCK_TIMESTAMP_KEY)
private val Preferences.DEBUG_MODE_KEY: Preferences.Key<Boolean> = PreferencesKeys.boolPreferencesKey(DEBUG_MODE_KEY)
private val Preferences.LEARNED_WORDS_KEY: Preferences.Key<String> = stringPreferencesKey(LEARNED_WORDS_KEY)

private suspend fun <T> Single<T>.await(): T = kotlinx.coroutines.rx3.await(this)
private suspend fun Completable.await() = kotlinx.coroutines.rx3.await(this)