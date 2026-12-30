package com.petouha.xilek.bank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandledTest {
    private val coffee = Handled("coffee".hashCode(), 1_000_000)
    private val handled = emptyList<Handled>().with(coffee)

    @Test fun `the same notification is only read once`() {
        assertTrue(handled.holds(coffee))
        assertTrue(handled.holds(coffee.copy(postedAt = coffee.postedAt + 2_000)))
    }

    @Test fun `the same coffee again, a little later, is another payment`() {
        assertFalse(handled.holds(coffee.copy(postedAt = coffee.postedAt + 60_000)))
        assertFalse(handled.holds(coffee.copy(key = 3)))
    }

    @Test fun `what is saved is read back, and only the latest are kept`() {
        val many = (1..600).fold(emptyList<Handled>()) { list, i -> list.with(Handled(-i, i * 1_000L)) }
        assertEquals(500, many.size)
        assertEquals(many, decodeHandled(many.encoded()))
        assertEquals(emptyList<Handled>(), decodeHandled(""))
        assertEquals(emptyList<Handled>(), decodeHandled("broken,1:x"))
    }
}
