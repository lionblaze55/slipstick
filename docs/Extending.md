# Adding things

Complete examples for the six things you're most likely to add. Each one was built and tested exactly as
it's written here, so you can follow one from start to finish to learn how it goes, then undo it with
`git checkout .` and make your own.

For small changes to what's already there, see [changing things](Recipes.md).

A lot of the time the compiler tells you what's left to do. The code uses `when` on lists like `Shape` without
an `else`, so if you add an entry, every place that has to know about it becomes an error until you've filled
it in. Where that doesn't happen, the steps below say so.

## A function on a key

This adds GCD, the greatest common divisor, on SHIFT 6, which is free on this calculator.

**1. The symbol.** In `Expr.kt`, add it to `Token` next to the other functions. The text ends with the bracket.

```kotlin
    GCD("GCD(", Kind.FUNC),
```

**2. What it does.** In `Parser.kt`, add a line to `function()`. `arguments(2)` reads two values with a comma
between them.

```kotlin
            Token.GCD -> arguments(2).let { a -> Node { c -> gcd(a[0].num(c), a[1].num(c)) } }
```

And the calculation, at the end of the same file next to `ln` and `log10`. `toLongStrict()` gives a Math ERROR
for anything that isn't a whole number.

```kotlin
        private fun gcd(a: Num, b: Num) = Num.of(Exact.gcd(a.toLongStrict(), b.toLongStrict()))
```

**3. The key.** In `Key.kt`, add it to `SHIFTED`.

```kotlin
        Key.N6 to Token.GCD,
```

**4. The label.** In the app's `ui/Keypad.kt`, add a line to `marks()`.

```kotlin
        Key.N6 -> listOf(shift("GCD"))
```

**5. A test.** In `CalculatorTest.kt`. `S` is SHIFT, and `S )` types the comma.

```kotlin
    @Test fun greatestCommonDivisor() {
        check("S 6 12 S ) 18 ) =", "6")
        check("S 6 1 . 5 S ) 3 ) =", "Math ERROR")
    }
```

Without a free key, put it in a menu instead of steps 3 and 4: see
[add a menu entry](Recipes.md#add-a-menu-entry).

## A setting in SETUP

This adds a setting that writes 1234567 as 1 234 567. It's for settings that change how the calculator works.
For the app around it, like vibration, see the [next example](#a-setting-in-the-app).

**1. The setting.** In `Setup.kt`, at the end of `Setup`. The default has to be how it was before.

```kotlin
    /** Write 1 234 567 instead of 1234567. */
    val groups: Boolean = false,
```

**2. The menu.** In `Menus.kt`, at the end of the second page in `setupMenu()`.

```kotlin
            Option("Group") {
                overlay = menu("Group?", listOf(set("ON") { it.copy(groups = true) }, set("OFF") { it.copy(groups = false) }))
            },
```

**3. Saving.** In `Saving.kt`, add `groups` at the **end** of the list in `saveState()`:

```kotlin
        listOf(textbook, angle, style, digits, mixedFractions, polar, frequency, decimalComma, contrast, groups).joinToString(",")
```

and read it in `restoreState()`. Saves from older versions don't have it, so use `getOrNull`, which gives
false for them.

```kotlin
            groups = p.getOrNull(9).toBoolean(),
```

**4. Using it.** In `Formatter.kt`, add the function that does it

```kotlin
    /** 1234567 becomes 1 234 567. Only the part before the point. */
    private fun grouped(s: String): String {
        if (!setup.groups) return s
        val whole = s.takeWhile { it != '.' && it != ',' }
        return whole.replace(Regex("(?<=\\d)(?=(\\d{3})+$)"), " ") + s.drop(whole.length)
    }
```

and call it in the two places that write out ordinary numbers. Decimals are in `plain()`:

```kotlin
    private fun plain(b: BigDecimal) = Row().text(grouped(sign(b.toPlainString())))
```

Exact whole numbers are in the first line of `fraction()`:

```kotlin
        if (q.isInt) return if (digits(q.numerator) <= maxDigits) Row().text(grouped(sign(q.numerator.toString()))) else null
```

**5. A test.**

```kotlin
    @Test fun digitGroups() {
        check("S mode down 7 1 1234567 =", "1 234 567")
        check("S mode down 7 1 12345 . 5 = sd", "12 345.5")
        check("1234567 =", "1234567")
    }
```

## A setting in the app

This adds a switch that hides the name above the display. The engine isn't involved.

**1. The setting.** In `Settings.kt`, with the others. The name in quotes is what it's stored under.

```kotlin
    var showName by mutableStateOf(prefs.getBoolean("name", true)); private set
```

```kotlin
    fun useShowName(on: Boolean) { showName = on; prefs.edit().putBoolean("name", on).apply() }
```

**2. The switch.** In `ui/SettingsSheet.kt`, in `SettingsContent()`.

```kotlin
        Toggle("Show the name", settings.showName, settings::useShowName)
```

**3. Using it.** In `ui/CalculatorScreen.kt`, `Header()` draws the name. Give it the setting where it's called:

```kotlin
                        Header(palette, settings.showName) { showSettings = true }
```

```kotlin
private fun Header(palette: Palette, showName: Boolean, onSettings: () -> Unit) {
```

and use it for the text:

```kotlin
            if (showName) "Slipstick" else "", Modifier.weight(1f).padding(start = 4.dp), palette.plain.copy(alpha = 0.75f), 14.sp,
```

The screen updates by itself when the switch changes, because `showName` is a `mutableStateOf`.

## A theme

**1. The colours.** In `ui/Palette.kt`, next to `Silver` and `Dark`. Copy one of them and change it. The
comment above `Palette` says what each colour is for.

```kotlin
        /** Dark blue with pale keys. */
        val Blue = Palette(
            body = Color(0xFF1B2A41), bodyEdge = Color(0xFF111C2D), function = Color(0xFF3A5070), number = Color(0xFF2A3C58),
            clear = Color(0xFFB4483A), round = Color(0xFF2F4362),
            onFunction = Color(0xFFF2F5FA), onNumber = Color(0xFFFFFFFF), onClear = Color(0xFFFFFFFF),
            shift = Color(0xFFE5B567), alpha = Color(0xFFF28B82), base = Color(0xFF7BD0B5), complex = Color(0xFFBBA7F0),
            plain = Color(0xFFC6D0E0),
            screen = Color(0xFFC3CFB4), ink = Color(0xFF14180F), dark = true,
        )
```

**2. The name.** In `Settings.kt`, at the **end** of `Theme`, because phones store its position.

```kotlin
enum class Theme(val label: String) { SILVER("Silver"), DARK("Dark"), AUTO("Match phone"), BLUE("Blue") }
```

**3. Choosing it.** In `MainActivity.kt`, where the compiler now complains.

```kotlin
                Theme.BLUE -> Palette.Blue
```

It shows up in the settings by itself. Check the labels above the keys: brown and red have to be readable on
the new body.

## A template with boxes

This adds the textbook form of nCr, one number above the other in brackets, on SHIFT =.

**1. The shape.** In `Expr.kt`, add it to `Shape`. The number is how many boxes it has.

```kotlin
    /** Slots: top, bottom. */
    BINOM(2),
```

The compiler now finds three places that need to know about it.

**2. As text.** In `Expr.kt`, in `plain()`. This is what gets copied to other apps.

```kotlin
                    Shape.BINOM -> "nCr(${s[0]},${s[1]})"
```

**3. What it does.** In `Parser.kt`, in `template()`. `s` has what's in the boxes.

```kotlin
            Shape.BINOM -> Node { c -> Ops.combinations(s[0].num(c), s[1].num(c)) }
```

**4. How it looks.** In the app's `ui/Typeset.kt`, in the function `template()`:

```kotlin
            Shape.BINOM -> brackets(stack(slot(0, fr), slot(1, fr), size), size)
```

and next to `fraction()`, a way to put one box above another. `up` and `down` are measured from the
baseline, the line that text stands on.

```kotlin
    /** One box over another, like a fraction without its line. */
    fun stack(top: MathBox, bottom: MathBox, size: Float): MathBox {
        val w = maxOf(top.w, bottom.w)
        val axis = size * 0.32f
        return MathBox(
            w, up = axis + top.h, down = bottom.h - axis,
            kids = listOf(
                MathBox.Placed(top, (w - top.w) / 2, -axis - top.down),
                MathBox.Placed(bottom, (w - bottom.w) / 2, -axis + bottom.up),
            ),
        )
    }
```

**5. Up and down.** The compiler doesn't notice this one. In `Editor.kt`, `neighbour()` says which box is above
or below another. This works like a fraction, so add it to that line:

```kotlin
            Shape.FRAC, Shape.BINOM -> if (up && slot == 1) 0 else if (!up && slot == 0) 1 else null
```

**6. The key.** In `Key.kt`, add it to `SHIFTED_TEMPLATES`. The second part is what the key types in line format,
where there are no boxes.

```kotlin
        Key.EQUALS to (Shape.BINOM to Token.NCR),
```

And its label, in `ui/Keypad.kt`:

```kotlin
        Key.EQUALS -> listOf(shift("nCk"))
```

**7. A test.**

```kotlin
    @Test fun stackedCombinations() {
        check("S = 5 down 2 =", "10")
        check("S mode 2 5 S = 2 =", "10")
    }
```

Run the app too, and look at it inside a fraction and with a long number in one box.

## A mode

This adds mode 9, RATIO, which finds X in a : b = X : d. It uses a grid, like EQN. A mode without a grid needs
even less.

**1. The mode.** In `Setup.kt`, at the end of `Mode`. The MODE menu makes its entries from this list.

```kotlin
    RATIO("RATIO"),
```

**2. The kind of grid.** In `Views.kt`, add it to `GridKind`.

```kotlin
internal enum class GridKind { STAT, EQUATION, MATRIX, VECTOR, TABLE, RESULT, RATIO }
```

**3. The grid and the calculation.** In `Grids.kt`:

```kotlin
// ---- RATIO ----

/** The grid for a : b = X : d. */
internal fun ratioGrid() = GridView(
    GridKind.RATIO, "", listOf("a", "b", "d"), { "" }, mutableListOf(mutableListOf(Num.ONE, Num.ONE, Num.ONE)),
)

/** a/b is the same as X/d, so X is a·d/b. AC goes back to the grid. */
private fun Calculator.solveRatio(g: GridView) {
    val (a, b, d) = g.cells[0]
    view = AnswerView(listOf("X=" to outcome(Ops.div(Ops.mul(a, d), b), Row())), back = g)
}
```

**4. The = key.** `enterCell()` in the same file already puts typed numbers in the grid. Say what = does when
nothing is typed:

```kotlin
            GridKind.RATIO -> solveRatio(g)
```

**5. What the mode opens with.** In `Menus.kt`, in `openingView()`.

```kotlin
    Mode.RATIO -> ratioGrid()
```

**6. The AC key.** In `Calculator.kt`, in `allClear()`. Without this AC would leave the grid and lose the numbers.

```kotlin
            v is GridView && (v.kind == GridKind.EQUATION || v.kind == GridKind.RATIO) -> v
```

**7. A test.**

```kotlin
    @Test fun ratio() {
        check("mode 9 1 = 2 = 10 = =", "X=5")
        check("mode 9 1 = 0 = 10 = =", "Math ERROR")
        check("mode 9 3 = AC", "3 1 1")
    }
```

There's nothing to do in the app: it draws any grid and any menu. If a mode needs a screen of its own kind, add
a class to `View` in `Views.kt` and one to `Content` in `Display.kt`. The compiler then shows you the places that
have to handle it, and `ui/ScreenView.kt` is where you draw it.

## Afterwards

1. Run `./gradlew :engine:test testDebugUnitTest lintDebug`.
2. Try it on a phone, in both themes.
3. Add it to the user guide: [every key](Keys.md), [modes](Modes.md) or [using Slipstick](Using-Slipstick.md). If the
   real calculator doesn't have it, also to [compared to the fx-115ES](Compared-to-the-fx-115ES.md).
4. Add a line to `CHANGELOG.md`.
