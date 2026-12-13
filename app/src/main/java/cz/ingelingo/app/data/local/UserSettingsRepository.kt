package cz.ingelingo.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dailyXpGoal: Int = 50,
    val soundEnabled: Boolean = true,
    val hapticsEnabled: Boolean = true,
    val mountainNavigationMode: MountainNavigationMode = MountainNavigationMode.LESSON_BY_LESSON
)

/** Stores user preferences in Jetpack DataStore. */
class UserSettingsRepository(private val context: Context) {

    val settings: Flow<UserSettings> = context.userSettingsDataStore.data.map { prefs ->
        val mode = prefs[KEY_THEME_MODE]?.let { raw ->
            ThemeMode.entries.firstOrNull { it.name == raw }
        } ?: ThemeMode.SYSTEM
        val navMode = prefs[KEY_MOUNTAIN_NAV_MODE]?.let { raw ->
            MountainNavigationMode.entries.firstOrNull { it.name == raw }
        } ?: MountainNavigationMode.LESSON_BY_LESSON
        UserSettings(
            themeMode = mode,
            dailyXpGoal = prefs[KEY_DAILY_XP_GOAL] ?: 50,
            soundEnabled = prefs[KEY_SOUND_ENABLED] ?: true,
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            mountainNavigationMode = navMode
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

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_DAILY_XP_GOAL = intPreferencesKey("daily_xp_goal")
        val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEY_MOUNTAIN_NAV_MODE = stringPreferencesKey("mountain_nav_mode")
    }
}
