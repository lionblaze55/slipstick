# How it works

## The two parts

```
 finger ─▶ KeypadView ─▶ CalculatorViewModel ─▶ Calculator.press(key)
                                                      │
 screen ◀─ ScreenView ◀──────────────────────── Calculator.display()

            app/ (Android)                       engine/ (plain Kotlin)
```

The engine is the whole calculator. It takes keys and gives back a description of the display. It doesn't
know that there's a phone, which is why the tests can press keys without one. The app draws and listens, and
does no maths.

Between them there's one small door: the public functions of `Calculator`.

## One calculation from start to end

What happens for 1 + 2 =:

1. A finger touches 1. `KeypadView` calls `press(Key.N1)` in `CalculatorViewModel`, which passes it to
   `Calculator.press()` on a background thread.
2. No menu is open and 1 isn't a key that does something, so `Typing.lookup()` in `Key.kt` is asked what it
   types. It says `Token.D1`, and the `Editor` puts that at the cursor.
3. The keys + and 2 go the same way. The line is now a `Row` with `D1`, `ADD` and `D2`.
4. = is a key that does something. `command()` calls `pressEquals()` in `Running.kt`.
5. `Parser` reads the row and makes a `Node`, something that can be calculated: a sum of 1 and 2.
6. The node runs with a `Context`, which has the memories and the angle unit. `Ops.add()` gives a `Num`
   with the value 3.
7. `finish()` keeps it as Ans, adds it to the history and shows it.
8. The view model calls `display()`. `DisplayBuilder.kt` makes a `Display`, and `Formatter` writes the 3.
9. `ScreenView` draws it, and a moment later the view model saves everything.

To watch this happen, put a breakpoint in `Calculator.press()` and debug a test. See
[testing and debugging](Testing.md#follow-one-key).

## Who gets a key

`dispatch()` in `Calculator.kt` offers a key to these, in this order. The first that wants it gets it.

1. SHIFT and ALPHA only switch themselves on or off.
2. An open menu, list or error.
3. STO or RCL that's waiting for a letter.
4. `command()`, for keys that do something: =, DEL, MODE, the direction pad and so on.
5. The keys that choose a number base, in BASE-N.
6. `Typing`, for keys that type something.

## Views and overlays

There's always one view, the main thing on the display:

| View | When |
|---|---|
| `CalcView` | The normal line, being typed or with its answer |
| `FunctionView` | Typing f(X) in TABLE |
| `AskView` | A question, such as A? |
| `GridView` | A grid of numbers: STAT, EQN, MATRIX, VECTOR, TABLE |
| `AnswerView` | Several answers, such as X₁ and X₂ |

An overlay can be on top of it: a menu, the constants, an error, a question before clearing. It gets the
keys first, and the view is still there when it closes. All of them are in `Views.kt`.

So to find out what a key does somewhere, look up the function for that key, and in it the line for that view.

## Expressions

An expression is a `Row` of items. An item is a `Symbol`, like 7 or sin(, or a `Template`, like a fraction. A
template has slots, and every slot is a `Row` again:

```
1 + 2/3      Row: 1, +, Template(FRAC)
                          slot 0: Row: 2
                          slot 1: Row: 3
```

The cursor is a row and a place in it, so moving through a fraction is just going from one row to another.

In line format (LineIO) there are no templates. The same keys type functions such as `√(` and `∫(` instead.

Answers are rows too. That's why the same code in `Typeset.kt` draws both.

## Reading an expression

`Parser` has one function for each level of the order of operations. Each reads what belongs to it and asks
the next level for the values in between. The comment at the top of the class has the list and an example.

A × that's left out has the same level as × and ÷. That's why 6÷2(1+2) is 9, as on the fx-115ES.

Mistakes in the line are found here and carry their place, so the cursor can go there.

## Numbers

A `Num` always has a `decimal` with 15 digits, and an `exact` form while there is one. The exact form is a sum
of fractions times square roots, times a power of π. `Ops` tries the exact forms first. If the result doesn't
fit that any more, as with sin(50), the exact form is dropped and the decimal carries on.

Integrals and SOLVE only use the decimals, because exact ones would be slow. Afterwards `Formatter.guess()`
looks whether the result is a tidy fraction, root or part of π, so an integral can still show 1/3.

`Outcome` is an answer together with how it's shown. S⇔D and ENG change that and never the number.

## Errors

Anything that can't be calculated throws a `CalcError`, from wherever it happens. `press()` catches it and
shows the message. `mathError()`, `syntaxError()` and `dimensionError()` throw the usual ones.

## Threads

Everything in `Calculator` runs on one background thread, one key after the other, so a slow integral
doesn't freeze the app and no key gets lost. There are two exceptions:

- `cancel()` can be called from anywhere. AC does that directly, because it can't wait for a calculation
  that's still running. Long calculations look at it in `Context.tick()`.
- A `Display` never changes after it's made, so the screen can read it at any time.

## Saving

`saveState()` in `Saving.kt` writes everything to a few short pieces of text, and `restoreState()` reads
them. The view model keeps them in the phone's storage. A part that can't be read is skipped, so a bad save
never stops the app from opening.

People update from every older version, so old saves have to stay readable. The rules for that are at the
top of `Saving.kt`.

## Drawing

`Typesetter` in `Typeset.kt` works with boxes. It makes a small one for a piece of text, puts two above each
other with a line between for a fraction, puts that next to another one, and so on until the whole line is one
box. A box knows its size and can draw itself.

The labels on the keys are made the same way. `Keypad.kt` has where they go, in units of its own: the keypad is
734 wide and 1112 high, whatever the phone. `KeypadView` turns that into pixels.

## The update check

`update/AppUpdater.kt` asks GitHub for the latest release. If it's newer, the popup in `ui/UpdateDialog.kt` shows
the changelog and can download and install it. It's the only thing that uses the internet.

## Words the code uses

| Word | Meaning |
|---|---|
| Token | One kind of symbol, such as `SIN` or `D7` |
| Symbol | A token in a line |
| Template | Something with boxes to fill in, such as a fraction |
| Shape | Which template it is |
| Slot | One of its boxes |
| Row | A line of symbols and templates. Every slot is one too |
| Node | An expression after reading, ready to be calculated |
| Statement | What's between two colons |
| Context | What a calculation can look up while it runs |
| Outcome | An answer and how it's shown |
| View, overlay | What's on the display, and what's on top of it |
| Layer | By itself, SHIFT or ALPHA |
| Textbook format, line format | MthIO and LineIO |
| Spot, face, mark | Where a key is, what's on it, and a label above it |
