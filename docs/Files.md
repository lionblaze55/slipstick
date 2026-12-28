# Every file

## Where to look

| To change | Look in |
|---|---|
| A wrong answer | `Parser.kt` for the order of operations, then the function it calls |
| How an answer is written | `Formatter.kt` |
| What a key types | `Key.kt` |
| What a key does | `command()` in `Calculator.kt` |
| Where a key is or what's printed on it | `ui/Keypad.kt` |
| Colours | `ui/Palette.kt` |
| A menu | `Menus.kt` |
| How a fraction, root or integral is drawn | `ui/Typeset.kt` |
| What the display looks like | `ui/ScreenView.kt` |
| What's kept when the app closes | `Saving.kt` |
| The app's settings | `Settings.kt` and `ui/SettingsSheet.kt` |
| The website or this wiki | `site/` and `docs/` |

In Android Studio, press Shift twice and type a name to go straight to it.

## Engine

`engine/src/main/kotlin/io/github/lionblaze55/slipstick/engine/`. Plain Kotlin, no Android and no libraries.

**The calculator and its state**

| File | What's in it |
|---|---|
| `Calculator.kt` | All the state, what a key does, typing and moving the cursor. Begin here |
| `Views.kt` | The kinds of screens: a line, a grid, a question, a menu, an error |
| `Running.kt` | =, memory, CALC and SOLVE |
| `Answers.kt` | S⇔D, ENG and the other ways to show an answer |
| `Grids.kt` | STAT, EQN, MATRIX, VECTOR and TABLE |
| `Menus.kt` | Every menu, and the keys while one is open |
| `Setup.kt` | The modes and the settings in SETUP |
| `Saving.kt` | Turns everything into text and back |
| `DisplayBuilder.kt` | Makes the `Display` for the app from the state |
| `Display.kt` | What a `Display` contains |

**Expressions**

| File | What's in it |
|---|---|
| `Key.kt` | The keys, and what each one types |
| `Expr.kt` | The symbols and templates an expression is made of |
| `Editor.kt` | The line being typed and its cursor |
| `Parser.kt` | The order of operations, and what each function does |
| `Context.kt` | What a calculation can look up while it runs, such as memories and the angle unit |
| `Errors.kt` | The error messages |

**Numbers and maths**

| File | What's in it |
|---|---|
| `Values.kt` | Numbers, complex numbers, matrices and vectors |
| `Ops.kt` | Arithmetic on them |
| `Exact.kt` | Fractions, roots and π without rounding |
| `Trig.kt` | sin, cos and tan |
| `Numeric.kt` | Integrals, derivatives, sums and SOLVE |
| `Equations.kt` | The solvers of EQN mode |
| `Stats.kt` | The sums and curves of STAT mode |
| `Formatter.kt` | Writes numbers as digits, fractions, roots and so on |
| `Tables.kt` | The constants and conversions |

**Tests**, in `engine/src/test/`

| File | What's in it |
|---|---|
| `CalculatorTest.kt` | All tests, as keys and answers |
| `Bench.kt` | Presses the keys for the tests and reads the answer |
| `golden.tsv` | 420 answers worked out by another program |

## App

`app/src/main/kotlin/io/github/lionblaze55/slipstick/`. Everything you see and touch.

| File | What's in it |
|---|---|
| `MainActivity.kt` | Starts the app. Vibration, sound, clipboard, keyboard |
| `CalculatorViewModel.kt` | Runs the calculator in the background and saves it |
| `Settings.kt` | The app's own settings |
| `ui/CalculatorScreen.kt` | Where the display and the keypad go on the screen |
| `ui/ScreenView.kt` | Draws the display |
| `ui/Typeset.kt` | Draws maths: fractions, roots, integrals |
| `ui/Keypad.kt` | Where each key is and what's printed on it |
| `ui/KeypadView.kt` | Draws the keys and notices presses |
| `ui/Palette.kt` | The colours of both themes |
| `ui/SettingsSheet.kt` | The settings that slide up |
| `ui/UpdateDialog.kt` | The update popup |
| `update/AppUpdater.kt` | Asks GitHub for a new version, downloads and installs it |
| `update/UpdateSession.kt` | What the popup is doing right now |
| `AppUpdaterTest.kt` | Tests for the update check, in `app/src/test/` |

In `app/src/main/res/` are the icon, the typeface and the app's name. `AndroidManifest.xml` says what the app is
allowed to do.

## Everything else

| File | What it's for |
|---|---|
| `app/build.gradle.kts` | The app's version, the Android versions it supports, signing |
| `gradle/libs.versions.toml` | The versions of all libraries |
| `app/proguard-rules.pro` | What the release build has to leave alone when it removes unused code |
| `gradle.properties`, `settings.gradle.kts`, `gradlew` | Gradle, the build tool. Rarely need changing |
| `.github/workflows/build.yml` | Tests every push |
| `.github/workflows/release.yml` | Builds a release on GitHub, if the signing key is there |
| `.github/workflows/pages.yml` | Publishes the website |
| `.github/dependabot.yml` | Looks for library updates each month |
| `tools/drop-release.sh` | Builds a release on your computer and publishes it |
| `tools/publish-apk.yml` | The part of that which runs on GitHub |
| `tools/golden.py` | Makes the 420 answers for the tests |
| `tools/check_docs.py` | Checks links and file names in this wiki |
| `docs/` | This wiki |
| `site/` | The website: `build.py` makes it, `pages/` and `assets/` are what's on it |
| `CHANGELOG.md` | What changed in each version. The update popup shows it |
