package com.petouha.xilek.ui

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.Composable
import com.petouha.diode.SegmentedControl
import com.petouha.diode.money.Money
import com.petouha.diode.money.MoneyStyle
import com.petouha.xilek.budget.Language
import java.util.Locale

/** The language the user picked. Android 12 has no such setting for a single app, so we keep it ourselves. */
object AppLanguage {
    private const val KEY = "language"

    var current = Language.English
        private set

    /**
     * To call before anything is shown. Without a choice yet, the app speaks like the phone, unless
     * it is [alreadyUsed]: it only spoke French back then, and must not change on its own.
     */
    fun start(context: Context, alreadyUsed: Boolean) {
        val chosen = Language.entries.find { it.name == preferences(context).getString(KEY, null) }
        val phone = context.resources.configuration.locales[0].language
        choose(context, chosen ?: if (alreadyUsed || phone == Language.French.locale.language) Language.French else Language.English)
    }

    fun choose(context: Context, language: Language) {
        current = language
        preferences(context).edit().putString(KEY, language.name).apply()
        Money.style = when (language) {
            Language.English -> MoneyStyle(prefix = "€")
            Language.French -> MoneyStyle(prefix = "", suffix = "\u00A0€", group = "\u00A0", decimal = ',')
        }
    }

    /** What to change in a context for its texts to be in the app's language. */
    fun configuration(): Configuration {
        // The phone's region stays: it decides which day a week starts on.
        val locale = Locale.Builder().setLanguage(current.locale.language).setRegion(Locale.getDefault().country).build()
        // Android's calendar reads the default language, not that of its screen.
        Locale.setDefault(locale)
        return Configuration().apply { setLocale(locale) }
    }
}

@Composable
fun LanguageControl(onPick: (Language) -> Unit) =
    SegmentedControl(Language.entries.map { it.label }, AppLanguage.current.ordinal, { onPick(Language.entries[it]) })
