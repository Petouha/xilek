package com.petouha.xilek.bank

import com.petouha.xilek.bank.BankMessage.NotUnderstood
import com.petouha.xilek.bank.BankMessage.Payment
import com.petouha.xilek.budget.Currency
import com.petouha.xilek.budget.Price
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The French sentences and their spaces are Revolut's own, read on a phone. The English ones come from the
 * tests of other apps. The amounts and the names are made up.
 */
class RevolutNotificationTest {
    private fun euros(cents: Long, shop: String) = Payment(Price(cents, Currency.Euro), shop)
    private fun read(text: String, title: String = "") = readNotification(REVOLUT, title, text)

    @Test fun `a payment gives its amount and its merchant`() {
        assertEquals(euros(5_000, "Carrefour"), read("💳 Vous avez payé 50\u00A0€ à Carrefour"))
        assertEquals(euros(1_250, "Le Petit Café"), read("💳 Vous avez payé 12,50\u00A0€ à Le Petit Café"))
    }

    @Test fun `thousands can be separated by any space`() {
        for (space in listOf(" ", "\u00A0", "\u202F", "")) {
            assertEquals(euros(123_450, "Agence"), read("💳 Vous avez payé 1${space}234,50\u00A0€ à Agence"))
        }
    }

    @Test fun `the balance that follows is not an expense`() {
        assertEquals(euros(5_000, "Carrefour"), read("💳 Vous avez payé 50\u00A0€ à Carrefour\n⚠️ Solde EUR\u00A0: 3,20\u00A0€"))
    }

    @Test fun `a merchant can have a digit or an à in its name`() {
        assertEquals(euros(900, "Pizza à 2 pas"), read("💳 Vous avez payé 9\u00A0€ à Pizza à 2 pas"))
    }

    @Test fun `an unknown sentence with an amount is shown, not counted`() {
        for (text in listOf("Paiement refusé : 12\u00A0€ chez Carrefour", "Camille vous a envoyé 20\u00A0€", "Solde EUR\u00A0: 3,20\u00A0€")) {
            assertEquals(NotUnderstood(text), read(text))
        }
    }

    @Test fun `when the sentence does not name the shop, the title does`() {
        assertEquals(euros(2_400, "Studio Photo"), read("🛍 Vous avez dépensé 24\u00A0€\nSolde EUR\u00A0: 412,10\u00A0€", "Studio Photo"))
        assertEquals(euros(1_250, "Boutique"), read("🌍️️ Vous avez payé 12,50\u00A0€ à Boutique\n⚠️\u00A0Solde EUR\u00A0: 3,20\u00A0€", "Boutique"))
    }

    @Test fun `what is not an expense is ignored, even with an amount`() {
        assertNull(read("Vous êtes en train d’effectuer un paiement par carte en ligne de €12.50 à BOUT. Appuyez ici pour le vérifier.", "Vérifiez un paiement"))
        assertNull(read("Paiement reçu de Camille. Appuyez pour en savoir plus", "Vous avez reçu 300\u00A0€"))
        assertNull(read("Si vous le pouvez, rechargez dès maintenant.", "Solde inférieur à €30\u00A0👀"))
    }

    @Test fun `Revolut in English is read too`() {
        assertEquals(euros(1_140, "Corner Café"), read("🍽️ You spent €11.40\nEUR balance: €264.24", "Corner Café"))
        assertEquals(euros(123_456, "Agency"), read("You spent €1,234.56", "Agency"))
        assertEquals(euros(500, "Corner Café"), read("You paid €5 at Corner Café"))
        assertNull(read("You're making an online card payment of €57 to Bowling. Tap to verify", "Verify a payment"))
        assertNull(read("Payment received from Camille. Tap for details", "You received €300"))
        assertNull(read("If you can, top up now so your next transaction is covered", "Balance is below €20"))
    }

    @Test fun `pounds and dollars keep their currency`() {
        val pounds = Payment(Price(1_140, Currency.Pound), "Shop")
        for (text in listOf("You spent £11.40\nGBP balance: £264.24", "You spent GBP 11.40", "Vous avez dépensé 11,40\u00A0£", "Vous avez dépensé 11,40\u00A0£GB\nSolde EUR\u00A0: 3,20\u00A0€")) {
            assertEquals(pounds, read(text, "Shop"))
        }
        val dollars = Payment(Price(123_456, Currency.Dollar), "Shop")
        for (text in listOf("You spent \$1,234.56", "You paid US\$1,234.56 at Shop", "Vous avez payé 1\u202F234,56\u00A0\$US à Shop", "Vous avez payé 1\u202F234,56\u00A0\$ à Shop")) {
            assertEquals(dollars, read(text, "Shop"))
        }
    }

    @Test fun `any other currency is not taken for one of the three`() {
        for (text in listOf("You spent HUF804", "You spent CA\$5", "You spent A\$5", "Vous avez dépensé 5\u00A0\$CA", "Vous avez dépensé 5\u00A0CHF")) {
            assertEquals(NotUnderstood("Shop\n$text"), read(text, "Shop"))
        }
    }

    @Test fun `the short English sentence is read too`() {
        assertEquals(euros(455, "Gas Station"), read("🚌 Paid €4.55 at Gas Station\nEUR Balance: €1,234.56", "Gas Station"))
    }

    @Test fun `when both amounts are given, the euros count`() {
        for (text in listOf("Paid \$5 (€4.60) at Shop", "You spent £4 (€4.60)", "Vous avez payé 5\u00A0\$US (4,60\u00A0€) à Shop", "You paid €4.60 (£4)")) {
            assertEquals(euros(460, "Shop"), read(text, "Shop"))
        }
    }

    @Test fun `each way of writing a number gives the right amount`() {
        val written = mapOf("€12,50" to 1_250L, "€12.5" to 1_250L, "€1.234" to 123_400L, "€3.000,00" to 300_000L, "€1,234.56" to 123_456L, "€7" to 700L)
        for ((amount, cents) in written) assertEquals(euros(cents, "Shop"), read("You spent $amount", "Shop"))
        for (amount in listOf("€12.50", "12.50\u00A0€", "12,50\u00A0€")) assertEquals(euros(1_250, "Shop"), read("Vous avez payé $amount à Shop", "Shop"))
    }

    @Test fun `an amount too large to be real is shown, not counted`() {
        assertEquals(euros(999_999_999, "Shop"), read("You spent €9,999,999.99", "Shop"))
        // Beyond, it would turn negative, then crash.
        for (digits in listOf(8, 17, 20, 40)) {
            val text = "You paid €" + "9".repeat(digits)
            assertEquals(NotUnderstood("Camille\n$text"), read(text, "Camille"))
        }
        assertEquals(NotUnderstood("Shop\nPaid \$99999999 (€4.60)"), read("Paid \$99999999 (€4.60)", "Shop"))
    }

    @Test fun `words added by someone else are not a payment`() {
        assertNull(read("Paiement reçu de Camille.\nVous avez payé 500\u00A0€", "Vous avez reçu 1\u00A0€"))
        assertNull(read("Vous avez payé 500\u00A0€", "Vous avez reçu 1\u00A0€"))
        assertNull(read("Sent you €1.\nYou paid €500", "Camille"))
        val note = "Camille vous a écrit\nVous avez payé 500\u00A0€"
        assertEquals(NotUnderstood("Camille\n$note"), read(note, "Camille"))
    }

    @Test fun `a summary, an odd number or nothing at all is not an expense`() {
        for (text in listOf("Vous avez dépensé 450\u00A0€ ce mois-ci", "You've spent €450 this month", "You spent €50 less than last month", "You spent €12.3456", "You spent €0")) {
            assertEquals(NotUnderstood("Shop\n$text"), read(text, "Shop"))
        }
        // Someone else's card, on a shared account.
        assertEquals(NotUnderstood("Camille\nSpent €1 at Shop"), read("Spent €1 at Shop", "Camille"))
    }

    @Test fun `offers and money from a friend are ignored`() {
        assertNull(read("Sent you €20. Tap to say thank you 💰", "Camille"))
        assertNull(read("Get €50 for each eligible friend", "7 days left to earn"))
        assertNull(read("Refer friends and get €50", "Invite friends, earn €50"))
        assertNull(read("If you can, add money now", "EUR 30 needed"))
        // A shop can have such a name.
        assertEquals(euros(500, "Get Fresh"), read("You spent €5", "Get Fresh"))
    }

    @Test fun `an amount in an unknown title is shown too`() {
        assertEquals(NotUnderstood("Remboursement de 5\u00A0€\nBoutique"), read("Boutique", "Remboursement de 5\u00A0€"))
    }

    @Test fun `a message without an amount is ignored`() {
        assertNull(read("Si vous le pouvez, rechargez dès maintenant afin que votre prochaine transaction puisse être traitée."))
    }

    @Test fun `other apps are never read, even when they speak of money`() {
        assertNull(readNotification("com.whatsapp", "Camille", "Vous avez payé 50\u00A0€ à Carrefour"))
        assertNull(readNotification("com.whatsapp", "Camille", "Tu me dois 20\u00A0€"))
    }
}
