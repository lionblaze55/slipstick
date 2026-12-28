# How it works

## From a key to an answer

1. `KeypadView` notices the finger and calls `CalculatorViewModel.press()`.
2. The view model passes the key to `Calculator.press()` on a background thread, one at a time and in
   order. AC also calls `cancel()` directly, so it can stop a calculation that's still running.
3. `Calculator` decides what the key means right now. That depends on SHIFT and ALPHA, the mode and
   what's on the display. Usually it types something into the `Editor`.
4. On =, `Parser` turns the expression into `Node`s and runs them with a `Context`, which has the
   memories, angle unit and so on.
5. `Calculator.display()` returns a `Display`, a picture of what to show. It never changes after it's
   made, so the UI can read it from its own thread.
6. `ScreenView` draws it.

## Expressions

An expression is a `Row` of items. An item is a symbol, like 7 or sin(, or a template, like a fraction. A
template has slots and every slot is a `Row` again. The cursor is a row and a place in it, so moving
through a fraction is just going from one row to another.

Answers are rows too. That's why the same code in `Typeset.kt` draws both.

## Numbers

A `Num` has a decimal with 15 digits, and an exact form while there is one. The exact form is a sum of
fractions times square roots, times a power of π. If a calculation doesn't fit that any more, as with
sin(50), the exact form is dropped and the decimal carries on.

Integrals and SOLVE only use the decimals, because exact ones would be slow. Afterwards
`Formatter.guess()` looks whether the result is a tidy fraction, root or part of π.

## Views and overlays

`Calculator` always has one view: the normal line, a grid, a question and so on. A menu, list or error
is an overlay on top, and gets the keys first. Everything that's shown is one of these, so for "what
happens when I press this here" you look up the view in `Calculator.kt`.

## Saving

`Calculator.save()` writes everything to a few short strings, and `restore()` reads them. A part that
can't be read is skipped, so a bad save never stops the app from opening.

## The update check

`update/AppUpdater.kt` asks GitHub for the latest release. If it's newer, the popup in
`ui/UpdateDialog.kt` shows the changelog and can download and install it. It's the only thing that uses
the internet.
