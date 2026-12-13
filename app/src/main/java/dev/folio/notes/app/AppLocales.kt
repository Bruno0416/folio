package dev.folio.notes.app

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.core.content.edit
import java.util.Locale

/**
 * Per-app language selection with one source of truth per platform level.
 *
 * Android 13 and later store the choice in the system's per-app locale service, which also exposes
 * it in system settings. Earlier versions keep the tag in a small synchronous preference that is
 * applied when the application and activity contexts are created. A `null` tag follows the system.
 */
object AppLocales {
    /** Language tags with complete Folio resources, in display order after "System". */
    val supported: List<String> = listOf(
        "en", "es", "pt-BR", "fr", "de", "it", "nl", "pl", "ru", "tr",
        "ar", "hi", "bn", "th", "vi", "id", "ja", "ko", "zh-Hans", "zh-Hant",
    )

    private const val PREFS = "folio_locale"
    private const val KEY = "language_tag"
    private val LEGACY_LANGUAGES = mapOf("in" to "id", "iw" to "he", "ji" to "yi")

    fun current(context: Context): String? =
        if (Build.VERSION.SDK_INT >= 33) {
            context.getSystemService(LocaleManager::class.java).applicationLocales
                .takeUnless { it.isEmpty }?.get(0)?.toLanguageTag()?.let(::normalize)
        } else {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        }

    /** Applies [tag]. The activity is recreated; Compose state, drafts and the vault lock survive. */
    fun apply(activity: Activity, tag: String?) {
        if (current(activity) == tag) return
        if (Build.VERSION.SDK_INT >= 33) {
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else {
            // Commit synchronously: recreate() reads the choice in attachBaseContext immediately.
            activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit(commit = true) {
                if (tag == null) remove(KEY) else putString(KEY, tag)
            }
            activity.recreate()
        }
    }

    /** Wraps a base context on Android 12 and earlier. Later versions are handled by the system. */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        if (tag == null) {
            // Returning to "System" must also restore formatting that reads the default locale.
            Locale.setDefault(Resources.getSystem().configuration.locales.get(0))
            return base
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration).apply { setLocales(LocaleList(locale)) }
        return base.createConfigurationContext(configuration)
    }

    /**
     * Moves a choice made on Android 12 or earlier into the system per-app locale service after an
     * upgrade to Android 13 or later, so the user's language survives the OS update.
     */
    fun migrateLegacyChoice(context: Context) {
        if (Build.VERSION.SDK_INT < 33) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tag = prefs.getString(KEY, null) ?: return
        val manager = context.getSystemService(LocaleManager::class.java)
        if (manager.applicationLocales.isEmpty) manager.applicationLocales = LocaleList.forLanguageTags(tag)
        prefs.edit { remove(KEY) }
    }

    /** Native name of a language, written in that language, for example "Deutsch". */
    fun nativeName(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    /** Maps platform tags such as zh-Hans-CN or pt-BR-u-... to a supported tag when one matches. */
    internal fun normalize(tag: String): String {
        if (tag in supported) return tag
        val parsed = Locale.forLanguageTag(tag)
        // Android reports Indonesian and Hebrew with their legacy ISO 639 codes.
        val language = LEGACY_LANGUAGES[parsed.language] ?: parsed.language
        val script = parsed.script.ifEmpty {
            if (language == "zh") if (parsed.country in setOf("TW", "HK", "MO")) "Hant" else "Hans" else ""
        }
        val candidates = listOf(
            listOf(language, script).filter { it.isNotEmpty() }.joinToString("-"),
            listOf(language, parsed.country).filter { it.isNotEmpty() }.joinToString("-"),
            language,
        )
        return candidates.firstOrNull { it in supported } ?: tag
    }
}
