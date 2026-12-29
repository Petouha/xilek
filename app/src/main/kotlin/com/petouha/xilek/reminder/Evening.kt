package com.petouha.xilek.reminder

import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.needsAmount
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// When to remind, and whether to. Without Android.

/** The next time the clock shows [at]: tomorrow if it already did today. */
fun nextEvening(now: LocalDateTime, at: LocalTime): LocalDateTime =
    now.toLocalDate().atTime(at).let { if (it > now) it else it.plusDays(1) }

/** Nothing to ask before the first month, nor on a day that already has a movement. */
fun Budget.nothingNotedOn(day: LocalDate): Boolean = month?.movements?.none { it.date == day && !it.needsAmount } ?: false
