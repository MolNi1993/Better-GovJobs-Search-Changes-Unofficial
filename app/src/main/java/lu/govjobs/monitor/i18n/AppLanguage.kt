package lu.govjobs.monitor.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import lu.govjobs.monitor.BuildConfig
import java.util.Locale

/** The eleven interface languages, in the order they are offered. Names are shown in their own script. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    DE("de", "Deutsch"),
    EN("en", "English"),
    ZH("zh", "中文（普通话）"),
    HI("hi", "हिन्दी"),
    ES("es", "Español"),
    FR("fr", "Français"),
    AR("ar", "العربية"),
    BN("bn", "বাংলা"),
    PT("pt", "Português"),
    RU("ru", "Русский"),
    UR("ur", "اردو");

    val locale: Locale
        get() = if (this == ZH) Locale.SIMPLIFIED_CHINESE else Locale.forLanguageTag(tag)

    companion object {
        fun fromTag(tag: String?): AppLanguage? = entries.firstOrNull { it.tag == tag }
    }
}

/**
 * Stores the chosen interface language and applies it to a [Context].
 *
 * The private edition starts in German, the GitHub edition in English and shows a language picker on
 * its first start ([BuildConfig.SHOW_LANGUAGE_PICKER]).
 */
object LanguageStore {

    private const val PREFS = "govjobs_settings"
    private const val KEY_LANGUAGE = "ui_language"
    private const val KEY_CHOSEN = "ui_language_chosen"

    val defaultLanguage: AppLanguage
        get() = AppLanguage.fromTag(BuildConfig.DEFAULT_LANGUAGE) ?: AppLanguage.DE

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun current(context: Context): AppLanguage =
        AppLanguage.fromTag(prefs(context).getString(KEY_LANGUAGE, null)) ?: defaultLanguage

    /** Written synchronously, because the activity is recreated right afterwards. */
    fun set(context: Context, language: AppLanguage) {
        prefs(context).edit().putString(KEY_LANGUAGE, language.tag).commit()
    }

    /** False only in the GitHub edition until the first-start picker was confirmed. */
    fun isChosen(context: Context): Boolean =
        !BuildConfig.SHOW_LANGUAGE_PICKER || prefs(context).getBoolean(KEY_CHOSEN, false)

    fun markChosen(context: Context) {
        prefs(context).edit().putBoolean(KEY_CHOSEN, true).commit()
    }

    /** Returns a context whose resources use the chosen language (and its text direction). */
    fun wrap(base: Context): Context {
        val locale = current(base).locale
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}

/** Localised strings outside of Compose (scan engine, notifications, exports). */
fun interface TextSource {
    fun get(@StringRes id: Int, vararg args: Any): String
}

/** [TextSource] that follows the stored language; the localised context is cached per language. */
class Localizer(private val appContext: Context) : TextSource {

    @Volatile
    private var cached: Pair<AppLanguage, Context>? = null

    fun context(): Context {
        val language = LanguageStore.current(appContext)
        cached?.let { if (it.first == language) return it.second }
        val wrapped = LanguageStore.wrap(appContext)
        cached = language to wrapped
        return wrapped
    }

    override fun get(@StringRes id: Int, vararg args: Any): String =
        if (args.isEmpty()) context().getString(id) else context().getString(id, *args)

    fun language(): AppLanguage = LanguageStore.current(appContext)
}
