# Start here

This page takes you from nothing to a change you can see. You need to know some Kotlin.

## Get it running

1. Install the newest [Android Studio](https://developer.android.com/studio).
2. Get the code: `git clone https://github.com/lionblaze55/slipstick.git`
3. Open the folder in Android Studio and wait for it to finish syncing.
4. Plug in a phone with USB debugging on, or start an emulator, and press Run.

If the released app is on that phone, uninstall it first. Your build is signed with another key.

You can also work without Android Studio. Install JDK 17 or newer and the Android SDK, then run
`./gradlew assembleDebug`. The app ends up in `app/build/outputs/apk/debug/`.

## Find your way around

There are two parts. `engine/` is the calculator and knows nothing about Android. `app/` draws it.

```
engine/src/main/kotlin/.../engine/
  Calculator.kt    takes key presses, holds all the state, runs the menus and modes
  Key.kt           the keys, and what each one types
  Editor.kt        the line being typed and its cursor
  Expr.kt          the symbols and templates an expression is made of
  Parser.kt        the order of operations
  Exact.kt         fractions, roots and pi kept exact
  Values.kt        numbers, complex numbers, matrices, vectors and their arithmetic
  Trig.kt          sin, cos and tan
  Numeric.kt       integrals, derivatives, sums and SOLVE
  Equations.kt     EQN mode
  Stats.kt         STAT mode
  Formatter.kt     how an answer is written
  Tables.kt        constants and conversions
app/src/main/kotlin/.../slipstick/
  ui/Keypad.kt     where each key is, what's printed on it, and the colours
  ui/KeypadView.kt draws the keys and notices presses
  ui/ScreenView.kt draws the display
  ui/Typeset.kt    draws fractions, roots and the rest
  update/          the update check
```

## Make a change

Try this one.

1. Open `ui/Keypad.kt` and find `Silver` near the bottom. Change `clear` to another colour.
2. Run the app. DEL and AC have your colour.
3. Undo it with `git checkout .`

For the engine you don't need a phone. Tests are key presses and the answer that should appear:

```
check("frac 2 down 3 =", "[2/3]")
```

They're in `engine/src/test/`. Run them with `./gradlew :engine:test`, which takes a few seconds.

## Send it in

1. Make a branch, commit, push it and open a pull request on GitHub.
2. GitHub runs the tests, lint and a release build. When they pass it can be merged.

## House rules

- Say what something is for in a comment above it. If it looks odd, say why.
- Every bug that gets fixed gets a test.
- No keys, passwords or signing files in the code.
- Don't rename the entries in `Tok`, `Shape`, `Mode` or the other lists of names. Phones store them, and
  a renamed one loses what people saved.

Next: [Recipes](Recipes.md) has steps for common jobs.
