<p align="center"><img src="docs/logo.svg" width="112" alt="Xilek logo: a wallet drawn in dots"></p>

# Xilek

A monthly budget app for Android. It answers one question: **how much can I still spend until the
next payday?**

**[Download the latest APK](https://github.com/Petouha/xilek/releases/latest)** (Android 12 or later).
The app speaks English and French: you
choose on the first screen, and can change it in the settings.

<p align="center"><img src="docs/images/screens.png" alt="Four screens of Xilek: the month, adding an expense, a category with its envelopes, and savings"></p>

- **The month** starts when you say you got paid, not on a fixed date. A hundred dots show what is left.
- **Adding an expense** takes a few seconds: an amount, a category, done.
- **Envelopes** reserve money for a category or for a single line, such as restaurants.
- **On payday**, your habits come back and everything left goes to savings.
- **Past months** stay side by side, to compare each one with your usual spending.
- **Search** finds a movement in any month.
- **An evening reminder**, off until you turn it on, comes when nothing was noted that day.
- **A widget** shows what is left on the home screen, with a button to add an expense.
- **Your data stays on your phone**: no account, no analytics. You can export it to a file and load it
  back.
- **Updates** install from the settings. Xilek only goes online when you look for one: it asks GitHub for
  the latest version, and sends nothing about you or your budget.

## What is in here

| Folder      | What it holds                                                                    |
| ----------- | -------------------------------------------------------------------------------- |
| `app/`      | The app, in Kotlin and Compose. The budget rules are plain Kotlin, and tested.    |
| `mockup/`   | A clickable web version of the flow, used to settle the design before coding it. |
| `scripts/`  | The flows GitHub Actions plays in an emulator, with screenshots.                 |
| `drawings/` | The logo, one letter per dot.                                                    |

The interface comes from [Diode](https://github.com/Petouha/diode), a dot-matrix design system for
Android and the web.

## Building

Clone [Diode](https://github.com/Petouha/diode) next to this repository, as `diode`: the app uses its
modules and its library versions. Then, with the Android SDK installed:

```bash
git -C ../diode checkout 5935510 # the version this app is built with
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

Without the project's signing key, the APK gets your debug key. It installs fine, but not over a
release from this page.

On each push, GitHub Actions runs the tests, builds the APK, then plays five flows in emulators. The
APK and the screenshots are in the artifacts of the build.

To open the mockup:

```bash
cp -r ../diode/web/lib mockup/lib && python3 -m http.server -d mockup
```

To see the logo large, small and in one color:

```bash
node ../diode/scripts/draw.mjs view drawings/xilek.txt
```

## License

Xilek is free for any noncommercial use, under the
[PolyForm Noncommercial License 1.0.0](LICENSE.md): you can use it, change it and share it, as long as
the license and its notice come along.

**Any commercial use needs a paid license**, including selling the app or republishing it with ads. To
ask for one, [open an issue](https://github.com/Petouha/xilek/issues/new).

It builds on work that keeps its own license:

| Source | What comes from it | License |
| ------ | ------------------ | ------- |
| [Diode](https://github.com/Petouha/diode) | the components, the dots and the keypad | [MIT](https://github.com/Petouha/diode/blob/main/LICENSE) |
| [nothing-os5-concepts](https://github.com/newpink-cell/nothing-os5-concepts), Yehia Seyam | through Diode: the dot characters, some icons, the keypad | [MIT](https://github.com/Petouha/diode/blob/main/docs/licenses/nothing-os5-concepts-MIT.txt) |
| [Geist](https://github.com/vercel/geist-font), Vercel | the typeface | [OFL 1.1](https://github.com/Petouha/diode/blob/main/docs/licenses/Geist-OFL.txt) |
| [Haze](https://github.com/chrisbanes/haze), Chris Banes | the blur | Apache 2.0 |

Xilek is an independent project. It is not made, endorsed or approved by Nothing Technology.

Built with the help of Claude, Anthropic's AI assistant.
