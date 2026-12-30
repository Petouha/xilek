package com.petouha.xilek.bank

import kotlin.math.abs

/** A notification already read. [key] is a digest: the key Android gives holds the whole sentence. */
data class Handled(val key: Int, val postedAt: Long)

// An app that updates its notification posts it again at once. Later, the same words are another payment:
// two coffees at the same price. Counted twice shows in the list; never counted would not show anywhere.
private const val SAME_PAYMENT_MILLIS = 10_000L

// Well above what a phone keeps on screen: one forgotten while still there would be read again.
private const val KEPT = 500

fun List<Handled>.holds(new: Handled): Boolean = any { it.key == new.key && abs(it.postedAt - new.postedAt) < SAME_PAYMENT_MILLIS }

fun List<Handled>.with(new: Handled): List<Handled> = (this + new).takeLast(KEPT)

fun List<Handled>.encoded(): String = joinToString(",") { "${it.key}:${it.postedAt}" }

fun decodeHandled(text: String): List<Handled> = text.split(',').mapNotNull { entry ->
    val (key, at) = entry.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
    Handled(key.toIntOrNull() ?: return@mapNotNull null, at.toLongOrNull() ?: return@mapNotNull null)
}
