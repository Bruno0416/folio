package dev.folio.notes.data

import dev.folio.notes.feature.settings.data.DataStoreAppearanceStore
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.folio.notes.core.model.AppFont
import dev.folio.notes.core.model.AppearanceSettings
import dev.folio.notes.core.model.ContentDensity
import dev.folio.notes.core.model.EditorTextSize
import dev.folio.notes.core.model.LibraryLayoutMode
import dev.folio.notes.core.model.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreAppearanceStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun defaultsMatchAppearanceSettings() = runTest(UnconfinedTestDispatcher()) {
        val file = File(tempFolder.newFolder(), "appearance_defaults.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val store = DataStoreAppearanceStore(dataStore = dataStore, scope = backgroundScope)
        withTimeout(5_000L) { store.isLoaded.first { it } }

        assertTrue(store.isLoaded.value)
        assertNull(store.loadError.value)
        assertEquals(AppearanceSettings(), store.settings.value)
    }

    @Test
    fun newInstallUsesSystemBrightnessAndTheOfficialTheme() {
        val defaults = AppearanceSettings()
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
        assertFalse(defaults.useDynamicColor)
    }

    @Test
    fun legacyManualPaletteMigratesToTheOfficialThemeAndKeepsOtherPreferences() = runTest(UnconfinedTestDispatcher()) {
        val file = File(tempFolder.newFolder(), "appearance_legacy_palette.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        // Folio 0.3.3 preferences: Material You turned off explicitly, Rose palette, AMOLED.
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("theme_mode")] = ThemeMode.AMOLED.name
            prefs[booleanPreferencesKey("use_dynamic_color")] = false
            prefs[stringPreferencesKey("manual_palette")] = "ROSE"
            prefs[stringPreferencesKey("font")] = AppFont.SYSTEM.name
            prefs[stringPreferencesKey("density")] = ContentDensity.COMPACT.name
            prefs[booleanPreferencesKey("reduce_motion")] = true
        }
        val store = DataStoreAppearanceStore(dataStore = dataStore, scope = backgroundScope)
        withTimeout(5_000L) { store.isLoaded.first { it } }

        val migrated = store.settings.value
        assertEquals(ThemeMode.AMOLED, migrated.themeMode)
        assertFalse(migrated.useDynamicColor)
        assertEquals(AppFont.SYSTEM, migrated.font)
        assertEquals(ContentDensity.COMPACT, migrated.density)
        assertTrue(migrated.reduceMotion)

        // The stale palette key is dropped on the next write; nothing else changes.
        store.setLayoutMode(LibraryLayoutMode.LIST)
        val stored = dataStore.data.first()
        assertNull(stored[stringPreferencesKey("manual_palette")])
        assertEquals(ThemeMode.AMOLED.name, stored[stringPreferencesKey("theme_mode")])
        assertEquals(false, stored[booleanPreferencesKey("use_dynamic_color")])
    }

    @Test
    fun explicitMaterialYouChoiceSurvivesTheUpgrade() = runTest(UnconfinedTestDispatcher()) {
        val file = File(tempFolder.newFolder(), "appearance_legacy_dynamic.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("theme_mode")] = ThemeMode.DARK.name
            prefs[booleanPreferencesKey("use_dynamic_color")] = true
            prefs[stringPreferencesKey("manual_palette")] = "INDIGO"
        }
        val store = DataStoreAppearanceStore(dataStore = dataStore, scope = backgroundScope)
        withTimeout(5_000L) { store.isLoaded.first { it } }

        assertEquals(ThemeMode.DARK, store.settings.value.themeMode)
        assertTrue(store.settings.value.useDynamicColor)
    }

    @Test
    fun unknownLegacyPaletteValueDoesNotBreakLoading() = runTest(UnconfinedTestDispatcher()) {
        val file = File(tempFolder.newFolder(), "appearance_unknown_palette.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        dataStore.edit { prefs -> prefs[stringPreferencesKey("manual_palette")] = "TEAL_FROM_THE_FUTURE" }
        val store = DataStoreAppearanceStore(dataStore = dataStore, scope = backgroundScope)
        withTimeout(5_000L) { store.isLoaded.first { it } }

        assertNull(store.loadError.value)
        assertEquals(AppearanceSettings(), store.settings.value)
    }

    @Test
    fun accessibilityPreferencesPersistAndSurviveAppearanceReset() = runTest(UnconfinedTestDispatcher()) {
        val file = File(tempFolder.newFolder(), "appearance_access.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        val store = DataStoreAppearanceStore(dataStore = dataStore, scope = backgroundScope)
        withTimeout(5_000L) { store.isLoaded.first { it } }
        assertFalse(store.settings.value.reduceMotion)
        assertTrue(store.settings.value.hapticsEnabled)

        store.setThemeMode(ThemeMode.AMOLED)
        store.setReduceMotion(true)
        store.setHapticsEnabled(false)
        val restarted = DataStoreAppearanceStore(dataStore = dataStore, scope = backgroundScope)
        withTimeout(5_000L) { restarted.isLoaded.first { it } }
        assertEquals(ThemeMode.AMOLED, restarted.settings.value.themeMode)
        assertTrue(restarted.settings.value.reduceMotion)
        assertFalse(restarted.settings.value.hapticsEnabled)

        store.resetAppearance()
        assertEquals(ThemeMode.SYSTEM, store.settings.value.themeMode)
        assertTrue(store.settings.value.reduceMotion)
        assertFalse(store.settings.value.hapticsEnabled)
    }

    @Test
    fun updatesPersistAndResetRestoresDefaults() = runTest(UnconfinedTestDispatcher()) {
        val file = File(tempFolder.newFolder(), "appearance_updates.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { file },
        )
        val store = DataStoreAppearanceStore(
            dataStore = dataStore,
            scope = backgroundScope,
        )
        withTimeout(5_000L) { store.isLoaded.first { it } }

        store.setFont(AppFont.SYSTEM)
        store.setThemeMode(ThemeMode.DARK)
        store.setUseDynamicColor(true)
        store.setLayoutMode(LibraryLayoutMode.LIST)
        store.setDensity(ContentDensity.COMPACT)
        store.setEditorTextSize(EditorTextSize.LARGE)

        val expected = AppearanceSettings(
            font = AppFont.SYSTEM,
            themeMode = ThemeMode.DARK,
            useDynamicColor = true,
            layoutMode = LibraryLayoutMode.LIST,
            density = ContentDensity.COMPACT,
            editorTextSize = EditorTextSize.LARGE,
        )
        assertEquals(expected, store.settings.value)
        assertNull(store.loadError.value)
        assertTrue(store.isLoaded.value)

        // Verify a second observer over the same DataStore reads the persisted values.
        val secondStore = DataStoreAppearanceStore(
            dataStore = dataStore,
            scope = backgroundScope,
        )
        withTimeout(5_000L) { secondStore.isLoaded.first { it } }
        assertEquals(expected, secondStore.settings.value)

        // Reset restores defaults without error.
        store.resetAppearance()
        withTimeout(5_000L) { secondStore.settings.first { it == AppearanceSettings() } }
        assertEquals(AppearanceSettings(), store.settings.value)
        assertEquals(AppearanceSettings(), secondStore.settings.value)
    }

    @Test
    fun ioExceptionEmitsRecoverableLoadErrorWithoutWipingDataAndAllowsRetry() = runTest(UnconfinedTestDispatcher()) {
        val flakyDataStore = FlakyPreferencesDataStore(shouldFailReads = true)
        val store = DataStoreAppearanceStore(
            dataStore = flakyDataStore,
            scope = backgroundScope,
        )
        withTimeout(5_000L) { store.loadError.first { it != null } }

        assertFalse(store.isLoaded.value)
        assertNotNull(store.loadError.value)
        assertEquals(AppearanceSettings(), store.settings.value)

        // Persist a real setting directly into backing store (simulating intact disk data).
        flakyDataStore.seed(ThemeMode.LIGHT, legacyPalette = "AMBER")
        flakyDataStore.shouldFailReads = false

        store.retryLoad()
        withTimeout(5_000L) { store.isLoaded.first { it } }

        assertTrue(store.isLoaded.value)
        assertNull(store.loadError.value)
        assertEquals(ThemeMode.LIGHT, store.settings.value.themeMode)
        assertFalse(store.settings.value.useDynamicColor)
    }

    private class FlakyPreferencesDataStore(
        @Volatile var shouldFailReads: Boolean,
    ) : DataStore<Preferences> {
        private val backing = MutableStateFlow<Preferences>(emptyPreferences())

        override val data: Flow<Preferences> = flow {
            if (shouldFailReads) {
                throw IOException("Simulated disk read failure")
            }
            backing.collect { emit(it) }
        }

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val updated = transform(backing.value)
            backing.value = updated
            return updated
        }

        suspend fun seed(themeMode: ThemeMode, legacyPalette: String) {
            updateData { prefs ->
                prefs.toMutablePreferences().apply {
                    this[androidx.datastore.preferences.core.stringPreferencesKey("theme_mode")] =
                        themeMode.name
                    this[androidx.datastore.preferences.core.stringPreferencesKey("manual_palette")] =
                        legacyPalette
                }
            }
        }
    }
}
