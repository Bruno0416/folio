package dev.folio.notes.feature.settings.data

import dev.folio.notes.core.model.AppFont
import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.folio.notes.core.contracts.AppearanceStore
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ContentDensity
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.folioAppearanceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "folio_appearance_settings",
)

class DataStoreAppearanceStore(
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
) : AppearanceStore {

    constructor(
        context: Context,
        scope: CoroutineScope,
    ) : this(
        dataStore = context.applicationContext.folioAppearanceDataStore,
        scope = scope,
    )

    private val observeLock = Any()
    private var collectJob: Job? = null

    private val _settings = MutableStateFlow(AppearanceSettings())
    override val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()

    private val _isLoaded = MutableStateFlow(false)
    override val isLoaded: StateFlow<Boolean> = _isLoaded.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    override val loadError: StateFlow<String?> = _loadError.asStateFlow()

    init {
        startObserving(firstSignal = null)
    }

    override suspend fun retryLoad() {
        val firstSignal = CompletableDeferred<Unit>()
        startObserving(firstSignal = firstSignal)
        firstSignal.await()
    }

    override suspend fun setFont(font: AppFont) {
        updatePreferences { it[Keys.FONT] = font.name }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        updatePreferences { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    override suspend fun setAmoledEnabled(enabled: Boolean) {
        updatePreferences { it[Keys.AMOLED_ENABLED] = enabled }
    }

    override suspend fun setUseDynamicColor(enabled: Boolean) {
        updatePreferences { prefs ->
            prefs[Keys.USE_DYNAMIC_COLOR] = enabled
        }
    }

    override suspend fun setLayoutMode(mode: LibraryLayoutMode) {
        updatePreferences { prefs ->
            prefs[Keys.LAYOUT_MODE] = mode.name
        }
    }

    override suspend fun setDensity(density: ContentDensity) {
        updatePreferences { prefs ->
            prefs[Keys.DENSITY] = density.name
        }
    }

    override suspend fun setEditorTextSize(size: EditorTextSize) {
        updatePreferences { prefs ->
            prefs[Keys.EDITOR_TEXT_SIZE] = size.name
        }
    }

    override suspend fun setReduceMotion(enabled: Boolean) {
        updatePreferences { it[Keys.REDUCE_MOTION] = enabled }
    }

    override suspend fun setHapticsEnabled(enabled: Boolean) {
        updatePreferences { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    override suspend fun resetAppearance() {
        updatePreferences { prefs ->
            prefs.remove(Keys.FONT)
            prefs.remove(Keys.THEME_MODE)
            prefs.remove(Keys.USE_DYNAMIC_COLOR)
            prefs.remove(Keys.AMOLED_ENABLED)
            prefs.remove(Keys.LAYOUT_MODE)
            prefs.remove(Keys.DENSITY)
            prefs.remove(Keys.EDITOR_TEXT_SIZE)
        }
    }

    private fun startObserving(firstSignal: CompletableDeferred<Unit>?) {
        synchronized(observeLock) {
            collectJob?.cancel()
            _loadError.value = null
            collectJob = scope.launch {
                dataStore.data
                    .catch { cause ->
                        if (cause is IOException || cause is CorruptionException) {
                            _loadError.value = cause.message ?: DEFAULT_LOAD_ERROR_MESSAGE
                            _isLoaded.value = false
                            firstSignal?.complete(Unit)
                        } else {
                            firstSignal?.complete(Unit)
                            throw cause
                        }
                    }
                    .collect { prefs ->
                        _settings.value = prefs.toAppearanceSettings()
                        _loadError.value = null
                        _isLoaded.value = true
                        firstSignal?.complete(Unit)
                    }
            }
        }
    }

    private suspend fun updatePreferences(
        transform: (androidx.datastore.preferences.core.MutablePreferences) -> Unit,
    ) {
        try {
            val updated = dataStore.edit { prefs ->
                // Folio 0.4.0 replaced the manual palettes with one official theme. The stale
                // choice is ignored on read and dropped on the next write.
                prefs.remove(Keys.LEGACY_MANUAL_PALETTE)
                // Folio 0.4.0 also split AMOLED from the theme choice. A stored AMOLED theme becomes
                // Dark with the AMOLED switch on, unless the switch was already written.
                if (prefs[Keys.THEME_MODE] == LEGACY_AMOLED_THEME) {
                    prefs[Keys.THEME_MODE] = ThemeMode.DARK.name
                    if (prefs[Keys.AMOLED_ENABLED] == null) prefs[Keys.AMOLED_ENABLED] = true
                }
                transform(prefs)
            }
            _settings.value = updated.toAppearanceSettings()
            _loadError.value = null
            _isLoaded.value = true
        } catch (ce: CancellationException) {
            throw ce
        } catch (io: IOException) {
            _loadError.value = io.message ?: DEFAULT_LOAD_ERROR_MESSAGE
        } catch (ce: CorruptionException) {
            _loadError.value = ce.message ?: DEFAULT_LOAD_ERROR_MESSAGE
        }
    }

    private fun Preferences.toAppearanceSettings(): AppearanceSettings {
        val defaults = AppearanceSettings()
        val rawTheme = this[Keys.THEME_MODE]
        val legacyAmoled = rawTheme == LEGACY_AMOLED_THEME
        return AppearanceSettings(
            font = parseEnum(this[Keys.FONT], defaults.font),
            themeMode = if (legacyAmoled) ThemeMode.DARK else parseEnum(rawTheme, defaults.themeMode),
            amoledEnabled = this[Keys.AMOLED_ENABLED] ?: (legacyAmoled || defaults.amoledEnabled),
            useDynamicColor = this[Keys.USE_DYNAMIC_COLOR] ?: defaults.useDynamicColor,
            layoutMode = parseEnum(this[Keys.LAYOUT_MODE], defaults.layoutMode),
            density = parseEnum(this[Keys.DENSITY], defaults.density),
            editorTextSize = parseEnum(this[Keys.EDITOR_TEXT_SIZE], defaults.editorTextSize),
            reduceMotion = this[Keys.REDUCE_MOTION] ?: defaults.reduceMotion,
            hapticsEnabled = this[Keys.HAPTICS_ENABLED] ?: defaults.hapticsEnabled,
        )
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T =
        if (raw == null) fallback else enumValues<T>().firstOrNull { it.name == raw } ?: fallback

    private object Keys {
        val FONT = stringPreferencesKey("font")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val AMOLED_ENABLED = booleanPreferencesKey("amoled_enabled")

        /** Written by Folio 0.3.x and earlier; never read. */
        val LEGACY_MANUAL_PALETTE = stringPreferencesKey("manual_palette")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val DENSITY = stringPreferencesKey("density")
        val EDITOR_TEXT_SIZE = stringPreferencesKey("editor_text_size")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
    }

    companion object {
        /** theme_mode value written by Folio 0.3.x when AMOLED was a fourth theme. */
        private const val LEGACY_AMOLED_THEME = "AMOLED"
        private const val DEFAULT_LOAD_ERROR_MESSAGE = "No se pudo leer la configuración de apariencia."
    }
}
