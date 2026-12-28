# Recipes

Steps for common jobs. When you're done, always run `./gradlew :engine:test testDebugUnitTest lintDebug`.

## Fix a wrong answer

1. Write the keys as a test in `CalculatorTest.kt`, with the right answer. `Keys.kt` next to it has the
   short names for the keys.
2. See it fail.
3. If the calculation is wrong, look in `Parser.kt` for the order of operations and follow it to the
   function that does the work. If the number is right but looks wrong, it's `Formatter.kt`.
4. See the test pass.

## Move a key or change its label

It's all in `ui/Keypad.kt`. `spots` has the positions, `face()` is what's on the key and `marks()` is
what's above it. `SPOKEN` is what a screen reader says.

## Change what a key does

- **It types something:** `Typing` in `Key.kt` has a table for each of plain, SHIFT and ALPHA.
- **It does something:** `command()` in `Calculator.kt`.

## Add a function

1. `Expr.kt`: add it to `Tok` with the text to show. Use `Kind.FUNC` and end the text with `(` for
   something like `sin(`.
2. `Parser.kt`: say what it does in `function()`.
3. `Key.kt` for a key, or a menu in `Calculator.kt`, so people can type it.
4. Add a test.

## Add a menu entry

The menus are near the end of `Calculator.kt`. An entry is `Option("Label") { what it does }`, and its
number is its place in the list.

## Update the constants

`Tables.kt` has them. NIST publishes [new values](https://physics.nist.gov/cuu/Constants/) every four
years. Change the numbers, the year in the comment and the one in
[Compared to the fx-115ES](Compared-to-the-fx-115ES.md).

## Change the colours

`Palette` at the end of `ui/Keypad.kt` has one block for each theme.

## Make new check answers

`tools/golden.py` writes 420 key sequences with answers worked out by mpmath, a separate maths library.
Run it with `python3 tools/golden.py` after `pip install mpmath`.

## Update libraries

Dependabot opens a pull request each month. If the Build check passes, install the app once and try a
few calculations, then merge. The versions are in `gradle/libs.versions.toml`. Leave alone what you
don't need: the engine has no libraries at all, and the app only uses Android's own.

## New Android version

Raise `compileSdk`, `targetSdk` and `buildToolsVersion` in `app/build.gradle.kts` and run the app on it.

## New screenshots for the website

Take them on a phone or emulator, scale them to 540 pixels wide and save them as WebP over the ones in
`site/assets/shots/`.
