package com.petouha.xilek.bank

import com.petouha.xilek.bank.BankMessage.NotUnderstood
import com.petouha.xilek.bank.BankMessage.Payment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The sentence and its spaces are Revolut's own, read on a phone. The amounts and the names are made up. */
class RevolutNotificationTest {
    private fun read(text: String) = readNotification(REVOLUT, text)

    @Test fun `a payment gives its amount and its merchant`() {
        assertEquals(Payment(5_000, "Carrefour"), read("💳 Vous avez payé 50\u00A0€ à Carrefour"))
        assertEquals(Payment(1_250, "Le Petit Café"), read("💳 Vous avez payé 12,50\u00A0€ à Le Petit Café"))
    }

    @Test fun `thousands can be separated by any space`() {
        for (space in listOf(" ", "\u00A0", "\u202F", "")) {
            assertEquals(Payment(123_450, "Agence"), read("💳 Vous avez payé 1${space}234,50\u00A0€ à Agence"))
        }
    }

    @Test fun `the balance that follows is not an expense`() {
        assertEquals(Payment(5_000, "Carrefour"), read("💳 Vous avez payé 50\u00A0€ à Carrefour\n⚠️ Solde EUR\u00A0: 3,20\u00A0€"))
    }

    @Test fun `a merchant can have a digit or an à in its name`() {
        assertEquals(Payment(900, "Pizza à 2 pas"), read("💳 Vous avez payé 9\u00A0€ à Pizza à 2 pas"))
    }

    @Test fun `an unknown sentence with an amount is shown, not counted`() {
        for (text in listOf("Paiement refusé : 12\u00A0€ chez Carrefour", "Camille vous a envoyé 20\u00A0€", "Vous avez payé 30\u00A0$ à Diner", "Solde EUR\u00A0: 3,20\u00A0€")) {
            assertEquals(NotUnderstood(text), read(text))
        }
    }

    @Test fun `a message without an amount is ignored`() {
        assertNull(read("Si vous le pouvez, rechargez dès maintenant afin que votre prochaine transaction puisse être traitée."))
    }

    @Test fun `other apps are never read, even when they speak of money`() {
        assertNull(readNotification("com.whatsapp", "Vous avez payé 50\u00A0€ à Carrefour"))
        assertNull(readNotification("com.whatsapp", "Tu me dois 20\u00A0€"))
    }
}
