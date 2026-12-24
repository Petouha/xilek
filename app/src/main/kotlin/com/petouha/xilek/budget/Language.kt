package com.petouha.xilek.budget

import java.util.Locale

/** The languages of the app. [label] is the name each one gives itself. */
enum class Language(val label: String, val locale: Locale) {
    English("English", Locale.ENGLISH),
    French("Français", Locale.FRENCH),
}

/** A name the app gives, in every language. */
internal class Word(private val english: String, private val french: String) {
    fun speak(language: Language) = when (language) {
        Language.English -> english
        Language.French -> french
    }

    fun means(name: String) = name == english || name == french
}
