package com.petouha.xilek.ui

import android.app.DatePickerDialog
import android.content.Context
import com.petouha.xilek.budget.Language
import com.petouha.xilek.budget.isMonthOfTheYear
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private fun formats(english: String, french: String) = mapOf(
    Language.English to DateTimeFormatter.ofPattern(english, Language.English.locale),
    Language.French to DateTimeFormatter.ofPattern(french, Language.French.locale),
)

private val dayAndMonth = formats("MMMM d", "d MMMM")

private val withYear = formats("MMMM d, yyyy", "d MMMM yyyy")

private val fullDay = formats("EEEE, MMMM d", "EEEE d MMMM")

fun LocalDate.spoken(): String = format(dayAndMonth.getValue(AppLanguage.current))

private val shortDay = formats("MMM d", "d MMM")

/** For a small line under a movement. "today" and "yesterday" are said by the screen. */
fun LocalDate.brief(): String = format(shortDay.getValue(AppLanguage.current))

private val hourAndMinute = DateTimeFormatter.ofPattern("HH:mm")

fun LocalTime.spoken(): String = format(hourAndMinute)

/** The year is only worth saying when it is not this one: [unless]. */
fun LocalDate.spokenWithYear(unless: Int): String = if (year == unless) spoken() else format(withYear.getValue(AppLanguage.current))

/**
 * "Janvier" is a title; in the middle of a French sentence, a month takes no capital. In English, it does.
 * A name the user wrote keeps its own: "Vacances en Bretagne".
 */
fun String.inSentence(): String = if (AppLanguage.current == Language.French && isMonthOfTheYear(this)) lowercase(Language.French.locale) else this

fun LocalDate.spokenWithWeekday(): String =
    format(fullDay.getValue(AppLanguage.current)).replaceFirstChar { it.titlecase(AppLanguage.current.locale) }

private fun LocalDate.millis() = atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** The phone's own calendar, which the user already knows. */
fun pickDate(context: Context, current: LocalDate, from: LocalDate? = null, to: LocalDate? = null, onPick: (LocalDate) -> Unit) {
    // Android's calendar counts months from zero.
    val dialog = DatePickerDialog(
        context,
        { _, year, month, day -> onPick(LocalDate.of(year, month + 1, day)) },
        current.year, current.monthValue - 1, current.dayOfMonth,
    )
    from?.let { dialog.datePicker.minDate = it.millis() }
    to?.let { dialog.datePicker.maxDate = it.millis() }
    dialog.show()
}
