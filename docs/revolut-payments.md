# Reading Revolut payments

An idea set aside for later. Paying with a Revolut card sends a notification: Xilek could read it and
note the expense by itself. Everything would stay on the phone, without going online.

## What exists on this branch

`bank/RevolutNotification.kt` turns the text of a notification into a payment, with its tests. **Nothing
calls it yet**: the app does not listen to notifications and does not ask for any permission.

## How it would work

1. The user turns it on in the settings. Android opens its own screen to allow access.
2. A payment arrives. Xilek reads the amount and the merchant, and puts it in a "To sort" list.
3. The user picks a category, and a line if they want to.
4. Xilek remembers the merchant. Next time, the expense is added by itself, and can be undone.

A sentence with an amount that Xilek does not know goes to a "Not understood" list. It is never counted.

## What Revolut writes

Seen on Android, in French, in December 2026. The app is `com.revolut.revolut`, the channel `Revolut`.

| Case | Text | Read as |
| --- | --- | --- |
| Card payment | `💳 Vous avez payé 12,50 € à Carrefour` | a payment |
| Low balance, on a second line | `⚠️ Solde EUR : 3,20 €` | nothing |
| Top-up advice | `Si vous le pouvez, rechargez dès maintenant…` | nothing |
| Refused payment, refund, money received or sent, other currency | **not seen yet** | not understood |

The space before `€` does not break (U+00A0). Android's history only keeps a day: read a new sentence
the day it arrives.

## What is left to do

- [ ] The `NotificationListenerService`, which drops everything that does not come from Revolut.
- [ ] The two lists, saved without breaking the existing data.
- [ ] The memory of merchants: "Carrefour" means Daily, Groceries.
- [ ] The setting, with a clear explanation of the access it asks for.
- [ ] The missing sentences, and those of Revolut in English.

## Traps

- Android gives access to the notifications of **every** app. The others must be dropped unread.
- The APK comes from GitHub: Android first wants "Allow restricted settings", in the app's info page.
- The same payment can come twice: typed by hand, or announced by Google Wallet too.
- Android can post the same notification again when it is updated.
- No notification, no expense. Importing the Revolut statement once a month could fill the gaps.

## To decide

- Does a payment lower what is left as soon as it arrives, or only once it is sorted?

## Others who do it

- [Waterfly III](https://github.com/dreautall/waterfly-iii) (MIT): finds the amount, then offers the
  expense. Keeps a list of what it missed, and why.
- [Cashew](https://github.com/jameskokoska/Cashew) (GPL-3.0): the user writes the text to look for. Its
  license does not allow copying its code here.

Revolut's own API is only open to regulated companies. [Enable Banking](https://docs.firefly-iii.org/tutorials/data-importer/eb/index.md)
lets people read their own accounts, but needs the internet and a secret key: too much for this app.
