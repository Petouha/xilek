# Reading Revolut payments

Paying with a Revolut card sends a notification: Xilek reads it and notes the expense. Everything stays
on the phone, without going online.

## What exists on this branch

- `bank/RevolutNotification.kt` turns the title and the text of a notification into a payment.
- `bank/RevolutListener.kt` receives the notifications, once the user turns it on in the settings and Android
  allows it. It drops those of other apps unread, and those from before it was turned on.
- `bank/Handled.kt` keeps the same notification from counting twice.
- `budget/ToSort.kt` notes the payment, which has no category yet, and sorts it later.
- The month shows "5 to sort", which opens the list. A payment opens a sheet: category, then line.

To try the screens with made-up payments: `scripts/preview.sh payments`. The simulated phone receives no
notification: **listening is not tried on a real phone yet**.

## The rules

- Only payments are read. Money received is left out.
- The user sorts everything by hand: a shop does not say what was bought there.
- A payment lowers what is left as soon as it arrives. Sorting it, or not, does not change that.
- "Do not count" is for what is already noted, such as a subscription counted on payday.
- The shop goes in the note. The date and the time stay with the expense.
- An expense noted by hand gets the time too, if it is dated today.

## What Revolut writes

Seen on Android, in French, in December 2026. The app is `com.revolut.revolut`, the channel `Revolut`.
Shops and amounts are made up.

| Case | Title | Text | Read as |
| --- | --- | --- | --- |
| Card payment | `Boutique` | `💳 Vous avez payé 12,50 € à Boutique`, or with `🌍️️` | a payment |
| Card payment, other words | `Boutique` | `🛍 Vous avez dépensé 24 €` | a payment, the shop is the title |
| Balance, on a second line | | `Solde EUR : 3,20 €` | nothing |
| Online payment to confirm | `Vérifiez un paiement` | `… paiement par carte en ligne de €12.50 à BOUT. …` | nothing: the payment has its own |
| Money received | `Vous avez reçu 300 €` | `Paiement reçu de Camille. …` | nothing |
| Low balance | `Solde inférieur à €30 👀` | `Si vous le pouvez, rechargez…` | nothing |
| Refused payment, refund, money sent | | **not seen yet** | not understood |

In English, not seen on our phones, but in the tests of other apps ([1], [2], [3]), which agree with each other and with
the French ones: `You spent €11.40` then `EUR balance: €264.24`, with the shop as the title. `🚌 Paid €4.55 at …` comes from [a fourth][4], and `Paid $5 (RON22) at …`
from [a fifth][5]: when one of the two amounts is in euros, that one counts. `You paid €5 at …` is a guess. Ignored:
`Verify a payment`, `You received €300`, `Balance is below €20`. The language is that of Revolut, not that of Xilek.

[1]: https://github.com/Khalifa996/Kitty
[2]: https://github.com/fanis/expense-notification
[3]: https://github.com/teppe21/Finances_Android
[4]: https://github.com/Synthetize/cashflow-android
[5]: https://github.com/mirceanton/firefly-flutter

Euros, dollars and pounds are read. Other currencies, and other dollars such as `CA$`, are not understood. **No payment in another
currency has been seen in French**: `11,40 £GB` and `11,40 $US` are how French usually writes them.

The space before `€` does not break (U+00A0). Android's history only keeps a day: read a new sentence
the day it arrives.

## What is left to do

- [ ] A trial on a real phone: the access, a real payment, a payment after a restart.
- [ ] Cash withdrawals (`You withdrew €100`), money sent, and payments taken back (`Card payment reverted`): to decide.
- [ ] A sentence that is not understood is dropped without a word: say so somewhere?
- [ ] The missing sentences, and those of Revolut in English on a real phone.
- [ ] On payday, offer to sort what is left before the month closes, to be decided.

## Traps

- Android gives access to the notifications of **every** app. The others must be dropped unread.
- The APK comes from GitHub: Android first wants "Allow restricted settings", in the app's info page.
- The same payment can come twice: typed by hand, or announced by Google Wallet too.
- Android can post the same notification again when it is updated.
- No notification, no expense. Importing the Revolut statement once a month could fill the gaps.

## Others who do it

- [Waterfly III](https://github.com/dreautall/waterfly-iii) (MIT): finds the amount, then offers the
  expense. Keeps a list of what it missed, and why.
- [Cashew](https://github.com/jameskokoska/Cashew) (GPL-3.0): the user writes the text to look for. Its
  license does not allow copying its code here.

Revolut's own API is only open to regulated companies. [Enable Banking](https://docs.firefly-iii.org/tutorials/data-importer/eb/index.md)
lets people read their own accounts, but needs the internet and a secret key: too much for this app.
