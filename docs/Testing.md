# Testing and debugging

## Run the tests

```
./gradlew :engine:test
```

This tests the calculator and takes seconds. If something fails, the end of the output has a link to a page
with the details. In Android Studio, press the green arrow next to a test to run only that one.

Before you push, run everything GitHub will run:

```
./gradlew :engine:test testDebugUnitTest lintDebug assembleRelease
```

Lint is Android's own checker. Its warnings about newer versions of libraries are fine. Errors aren't.

## Write a test

Tests are in `CalculatorTest.kt`. A test is the keys to press and the answer that should appear:

```kotlin
check("frac 1 down 2 right + 3 =", "[7/2]")
```

**Keys** have spaces between them. A key is its name in `Key.kt`, in any case, and these have a short name:

| Write | Key |
|---|---|
| `123` | 1, 2 and 3 |
| `+ - * / = . ( )` | the same |
| `S`, `A` | SHIFT, ALPHA |
| `frac` | fraction |
| `sqrt` | √ |
| `x2`, `x^`, `x-1` | x², x▫, x⁻¹ |
| `logb`, `int` | log▫▫, ∫ |
| `neg`, `dms` | (−), ° ′ ″ |
| `sd`, `m+` | S⇔D, M+ |
| `up down left right` | the direction pad |

So X is `A )`, SOLVE is `S CALC` and π is `S exp`.

**Answers** are written like this:

| Answer | Written |
|---|---|
| 1/2 | `[1/2]` |
| 1 1/2 | `1[1/2]` |
| √2 | `√(2)` |
| 5×10⁻³ | `5×10−3` |
| Two lines, as for SOLVE | <code>X=2 &#124; L−R=0</code> |
| A grid | `1 2 ; 3 4` |
| A minus sign | `−`, not `-` |
| An error | `Math ERROR` |

The easiest way to get the right characters is to write anything, run the test and copy the real answer from
the message, once you're sure that it's right.

To look at more than the answer, use `Bench` yourself. `input` is the line being typed, and `screen` is
everything on the display:

```kotlin
val b = Bench().keys("frac 1 down 2 right + 3")
assertEquals("[1/2]+3", b.input)
assertEquals("[7/2]", b.keys("=").answer)
```

## What the tests cover

- **Most of `CalculatorTest`:** a few cases for each function, mode and menu.
- **`matchesIndependentAnswers`:** 420 answers in `golden.tsv`, worked out with another maths library.
- **`randomKeys`:** presses 36,000 random keys. Nothing may crash.
- **`opensWhatAnOlderVersionSaved`:** a save from version 1.0.0 still opens.
- **`wikiListsTheSameTables`:** the constants and conversions in this wiki are the ones in the code.
- **`AppUpdaterTest`:** comparing versions and tidying up release notes.

There are no automatic tests for how the app looks. Check that yourself after changing something in `ui/`.

## Make more check answers

`tools/golden.py` writes `golden.tsv`. Add a line to `FUNCTIONS` in it for a new function, then run:

```
pip install mpmath
python3 tools/golden.py
```

## Check how it looks

After a change in `ui/`, look at these:

- Both themes
- A small phone and a tablet, or an emulator of each
- A long line, and a fraction in a root in a fraction
- A table, a menu with two pages, and the list of constants
- An error, and SOLVE
- SHIFT and ALPHA, when some labels go dim

## Follow one key

1. Open `Calculator.kt` and click next to the first line of `press()` to set a breakpoint.
2. In `CalculatorTest.kt`, click the green arrow next to a test and choose Debug.
3. It stops at the first key. Step Into (F7) goes into a function, Step Over (F8) to the next line.
4. In the panel below you see `view`, `overlay`, `vars` and everything else the calculator holds.

It works the same with the app on a phone. Choose Debug instead of Run.

## Find a crash

With the phone connected, open Logcat in Android Studio and type `package:mine level:error`. Or in a terminal:

```
adb logcat -b crash
```

The lines beginning with `at io.github.lionblaze55.slipstick` say where it happened, the innermost first. The
names in release builds are the real ones, so a report from someone else reads the same.

A crash in the calculator can nearly always be repeated in a test. Ask which keys were pressed.

## The app is slow or a key hangs

- **In a calculation:** `Context.tick()` counts how often a function was tried and stops at three million. A
  loop that doesn't call it can't be stopped with AC.
- **While drawing:** `MathBox`es should be made inside `remember` or when something changes, not each time the
  screen is drawn.

## Problems with the build

| Problem | What to do |
|---|---|
| "SDK location not found" | Open the project in Android Studio once, or make a file `local.properties` with `sdk.dir=/path/to/Android/Sdk` |
| "Failed to install the following Android SDK packages" | Android Studio, Settings, Android SDK: install the version it names |
| "Unsupported class file major version" | Your JDK is newer than this Gradle knows. In Android Studio, set the Gradle JDK to 17 or 21 |
| "Requires Android Gradle plugin 9.x" or "compile against version N" | A library is too new for the build tools. See [library updates](Maintenance.md#library-updates) |
| "Received status code 429" | The download server is busy. Wait a minute and try again |
| "App not installed" or "signatures do not match" | Uninstall the app on the phone first |
| Out of memory | Raise `-Xmx3g` in `gradle.properties` |
| Errors that make no sense, or after moving the folder | `./gradlew clean`, then build again |
