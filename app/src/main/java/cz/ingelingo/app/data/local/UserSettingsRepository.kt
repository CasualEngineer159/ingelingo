package cz.ingelingo.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import cz.ingelingo.app.domain.ProgressionRules
import cz.ingelingo.app.domain.SkyTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userSettingsDataStore by preferencesDataStore(name = "user_settings")

enum class ThemeMode(val labelCs: String) {
    SYSTEM("Podle systému"),
    LIGHT("Světlý"),
    DARK("Tmavý")
}

enum class MountainNavigationMode(
    val labelCs: String,
    val descriptionCs: String
) {
    LESSON_BY_LESSON(
        labelCs = "Po lekcích (mezi stany)",
        descriptionCs = "Přiblížený pohled vždy ukáže celou cestu jedné lekce mezi dvěma stany, s šipkami vlevo/vpravo."
    ),
    FREE_TRAIL(
        labelCs = "Volný posuv po trase",
        descriptionCs = "Kamerou lze prstem plynule posouvat po celé trase výstupu na horu."
    )
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val dailyXpGoal: Int = 50,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val mountainNavigationMode: MountainNavigationMode = MountainNavigationMode.LESSON_BY_LESSON,
    val skyTheme: SkyTheme = SkyTheme.ALPINE_BLUE,
    val workerBaseUrl: String = "",
    val bivakTokens: Int = 1,
    val lastBivakAwardMilestone: Int = 0,
    val debugDayOffset: Int = 0
)

/** Stores user preferences, Bivak inventory, sky theme, and optional worker endpoint in DataStore. */
class UserSettingsRepository(private val context: Context) {

    val settings: Flow<UserSettings> = context.userSettingsDataStore.data.map { prefs ->
        val mode = prefs[KEY_THEME_MODE]?.let { raw ->
            ThemeMode.entries.firstOrNull { it.name == raw }
        } ?: ThemeMode.LIGHT
        val navMode = prefs[KEY_MOUNTAIN_NAV_MODE]?.let { raw ->
            MountainNavigationMode.entries.firstOrNull { it.name == raw }
        } ?: MountainNavigationMode.LESSON_BY_LESSON
        val sky = prefs[KEY_SKY_THEME]?.let { raw ->
            SkyTheme.entries.firstOrNull { it.name == raw }
        } ?: SkyTheme.ALPINE_BLUE
        UserSettings(
            themeMode = mode,
            dailyXpGoal = prefs[KEY_DAILY_XP_GOAL] ?: 50,
            soundEnabled = prefs[KEY_SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            mountainNavigationMode = navMode,
            skyTheme = sky,
            workerBaseUrl = prefs[KEY_WORKER_BASE_URL] ?: "",
            bivakTokens = (prefs[KEY_BIVAK_TOKENS] ?: 1).coerceIn(0, ProgressionRules.MAX_BIVAK_TOKENS),
            lastBivakAwardMilestone = prefs[KEY_LAST_BIVAK_MILESTONE] ?: 0,
            debugDayOffset = prefs[KEY_DEBUG_DAY_OFFSET] ?: 0
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.userSettingsDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDailyXpGoal(xpGoal: Int) {
        context.userSettingsDataStore.edit { it[KEY_DAILY_XP_GOAL] = xpGoal }
    }

    suspend fun setSoundEnabled(enabled: Boolean) {
        context.userSettingsDataStore.edit { it[KEY_SOUND_ENABLED] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.userSettingsDataStore.edit { it[KEY_HAPTICS_ENABLED] = enabled }
    }

    suspend fun setMountainNavigationMode(mode: MountainNavigationMode) {
        context.userSettingsDataStore.edit { it[KEY_MOUNTAIN_NAV_MODE] = mode.name }
    }

    suspend fun setSkyTheme(skyTheme: SkyTheme) {
        context.userSettingsDataStore.edit { it[KEY_SKY_THEME] = skyTheme.name }
    }

    suspend fun setWorkerBaseUrl(url: String) {
        context.userSettingsDataStore.edit { it[KEY_WORKER_BASE_URL] = url.trim().trimEnd('/') }
    }

    suspend fun adjustBivakTokens(delta: Int) {
        context.userSettingsDataStore.edit { prefs ->
            val current = prefs[KEY_BIVAK_TOKENS] ?: 1
            prefs[KEY_BIVAK_TOKENS] = (current + delta).coerceIn(0, ProgressionRules.MAX_BIVAK_TOKENS)
        }
    }

    suspend fun syncBivakStreakMilestone(currentStreak: Int) {
        val currentMilestone = (currentStreak / 7) * 7
        context.userSettingsDataStore.edit { prefs ->
            val prevMilestone = prefs[KEY_LAST_BIVAK_MILESTONE] ?: 0
            if (currentMilestone > prevMilestone && currentMilestone >= 7) {
                val earned = ((currentMilestone - prevMilestone) / 7).coerceAtLeast(1)
                val tokens = prefs[KEY_BIVAK_TOKENS] ?: 1
                prefs[KEY_BIVAK_TOKENS] = (tokens + earned).coerceIn(0, ProgressionRules.MAX_BIVAK_TOKENS)
                prefs[KEY_LAST_BIVAK_MILESTONE] = currentMilestone
            }
        }
    }

    suspend fun addDebugDayOffset(deltaDays: Int) {
        context.userSettingsDataStore.edit { prefs ->
            val current = prefs[KEY_DEBUG_DAY_OFFSET] ?: 0
            prefs[KEY_DEBUG_DAY_OFFSET] = (current + deltaDays).coerceIn(0, 365)
        }
    }

    suspend fun resetDebugSimulators() {
        context.userSettingsDataStore.edit { prefs ->
            prefs[KEY_DEBUG_DAY_OFFSET] = 0
            prefs[KEY_BIVAK_TOKENS] = 1
            prefs[KEY_LAST_BIVAK_MILESTONE] = 0
            prefs[KEY_SKY_THEME] = SkyTheme.ALPINE_BLUE.name
        }
    }

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DAILY_XP_GOAL = intPreferencesKey("daily_xp_goal")
        val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEY_MOUNTAIN_NAV_MODE = stringPreferencesKey("mountain_nav_mode")
        val KEY_SKY_THEME = stringPreferencesKey("sky_theme")
        val KEY_WORKER_BASE_URL = stringPreferencesKey("worker_base_url")
        val KEY_BIVAK_TOKENS = intPreferencesKey("bivak_tokens")
        val KEY_LAST_BIVAK_MILESTONE = intPreferencesKey("last_bivak_milestone")
        val KEY_DEBUG_DAY_OFFSET = intPreferencesKey("debug_day_offset")
    }
}
