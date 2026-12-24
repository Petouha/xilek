package com.petouha.xilek.ui

import android.app.DatePickerDialog
import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayAndMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH)

private val fullDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)

fun LocalDate.spoken(): String = format(dayAndMonth)

/** "Janvier" is a title; in the middle of a French sentence, a month takes no capital. */
fun String.inSentence(): String = lowercase(Locale.FRENCH)

fun LocalDate.spokenWithWeekday(): String = format(fullDay).replaceFirstChar { it.titlecase(Locale.FRENCH) }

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
