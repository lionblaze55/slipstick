# Changing things

Steps for changing what's already there. For something new, see [adding things](Extending.md). When you're
done, always run `./gradlew :engine:test testDebugUnitTest lintDebug`.

## Fix a wrong answer

1. Write the keys as a test in `CalculatorTest.kt`, with the right answer. [Writing a
   test](Testing.md#write-a-test) says how.
2. Run it and see it fail.
3. Find out which part is wrong. Press S⇔D: if the decimal is right and the exact answer isn't, it's
   `Formatter.kt` or `Exact.kt`. If the decimal is wrong too, begin at the function's line in `function()` or
   `template()` in `Parser.kt` and follow it to what does the work.
4. Fix it and see the test pass.

## Change what a key types

`Typing` in `Key.kt` has a table each for a key by itself, after SHIFT and after ALPHA. Change the line of the key.
Keys that open boxes are in `TEMPLATES` and `SHIFTED_TEMPLATES`. The second part of those is what the key types in
line format.

## Change what a key does

`command()` in `Calculator.kt` has a line for each key that does something, such as =, MODE or CALC.

## Move a key or change its label

It's all in `ui/Keypad.kt`:

- `spots` has the positions. The numbers are the middle of a key, on a sheet 734 wide and 1112 high.
- `face()` is what's on the key.
- `marks()` is what's above it. For plain text use `shift("SOLVE")` or `alpha("X")`.
- `SPOKEN` is what a screen reader says.

## Change the colours

`Palette` in `ui/Palette.kt` has one block for each theme. The comment above it says what each colour is for. The
colour behind the app while it starts is separate, in `app/src/main/res/values/values.xml`.

The website has its own colours at the top of `site/assets/style.css`.

## Add a menu entry

The menus are in `Menus.kt`. An entry is `Option("Label") { what it does }`, and its number is its place in the
list. One that only types a symbol is shorter:

```kotlin
option(Token.DET)
```

A page can have nine entries. For more, add another list to the menu, which makes a second page.

## Change the order of operations

In `Parser.kt` there's one function for each level, listed at the top of the class. Move the operator's line to
the function of another level.

For example, newer Casio calculators do a × that's left out before ÷ and say that 6÷2(1+2) is 1. That's
`startsHiddenProduct()`, which `product()` uses. Change the test `hiddenMultiplication` first, so you notice what
else changes.

## Update the constants

`Tables.kt` has them. [NIST](https://physics.nist.gov/cuu/Constants/) publishes new values every four years.

1. Change the numbers in `Tables.kt`, and the year in its comment.
2. Change them in [constants and conversions](Constants-and-conversions.md) too. A test fails until both agree.
3. Change the year in [compared to the fx-115ES](Compared-to-the-fx-115ES.md).

Only add new constants at the end. The number people type is the place in the list, and saved lines use it.

## Change how many digits are shown

`maxDigits` in `Formatter.kt`. Inside, numbers have 15 digits (`MC15` in `Values.kt`), so more than about 12 would
show rounding errors.

## Change a text in the app

There's no separate list of texts. Search the code for the words. The app is only in English.

## Change the icon

`ic_foreground.xml` and `ic_monochrome.xml` in `app/src/main/res/drawable/`. The background colour is in
`values.xml`. The website has its own copy, `site/assets/icon.svg`.

## Change the wiki

These pages are Markdown files in `docs/`. A new page also needs a line in the `WIKI` list in `site/build.py`,
which puts it in the menu, and one in [the overview](Home.md). Run `python3 tools/check_docs.py` afterwards. The
website updates by itself after you push. To see it first, see [the website](Releasing.md#the-website).

## New screenshots for the website

Take them on a phone or emulator, scale them to 540 pixels wide and save them as WebP over the ones in
`site/assets/shots/`.
