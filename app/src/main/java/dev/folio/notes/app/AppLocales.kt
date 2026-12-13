package dev.folio.notes.app

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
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
        val tag = base.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return base
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration).apply { setLocales(LocaleList(locale)) }
        return base.createConfigurationContext(configuration)
    }

    /** Native name of a language, written in that language, for example "Deutsch". */
    fun nativeName(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    /** Maps platform tags such as zh-Hans-CN or pt-BR-u-... to a supported tag when one matches. */
    internal fun normalize(tag: String): String {
        if (tag in supported) return tag
        val locale = Locale.forLanguageTag(tag)
        val script = locale.script.ifEmpty {
            if (locale.language == "zh") if (locale.country in setOf("TW", "HK", "MO")) "Hant" else "Hans" else ""
        }
        val candidates = listOf(
            listOf(locale.language, script).filter { it.isNotEmpty() }.joinToString("-"),
            listOf(locale.language, locale.country).filter { it.isNotEmpty() }.joinToString("-"),
            locale.language,
        )
        return candidates.firstOrNull { it in supported } ?: tag
    }
}
