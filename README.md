# Slipstick

Slipstick is a free and open-source scientific calculator for Android with the key layout of the
Casio fx-115ES (the original one, not the Plus). If your fingers know that calculator, they know
this one.

No ads, no account, no trackers.

**[Website](https://lionblaze55.github.io/slipstick/)** ·
**[Download the latest APK](https://github.com/lionblaze55/slipstick/releases/latest)** ·
**[Wiki](https://lionblaze55.github.io/slipstick/wiki/)** ·
[Changelog](CHANGELOG.md)

<p>
  <img src="site/assets/shots/integral.webp" width="220" alt="An integral with an exact answer">
  <img src="site/assets/shots/table.webp" width="220" alt="Table mode">
  <img src="site/assets/shots/dark.webp" width="220" alt="Dark theme">
</p>

Needs Android 8.0 or newer.

## Features

- **The same keys:** every key, SHIFT function and ALPHA letter where it is on the fx-115ES.
- **Textbook input:** fractions, roots, powers, logs, integrals and sums look the way you'd write them.
- **Exact answers:** 7/6, 2√3 or 1/4 π when there is one. S⇔D switches to decimal.
- **All eight modes:** COMP, CMPLX, STAT, BASE-N, EQN, MATRIX, TABLE and VECTOR.
- **CALC and SOLVE**, 40 constants, 40 unit conversions and seven memories plus Ans.
- **Touch extras:** tap the expression to move the cursor, hold the display to copy or paste.
- **Silver and dark themes.**
- **Updates:** checks GitHub for new versions. That's all it uses the internet for, and you can turn
  it off.

## Install

Download the APK from [releases](https://github.com/lionblaze55/slipstick/releases/latest) on your
phone and open it.

## Documentation

The [wiki](https://lionblaze55.github.io/slipstick/wiki/) (the files in [docs/](docs/)) has two parts:

- **User guide:** [using Slipstick](docs/Using-Slipstick.md), [every key](docs/Keys.md),
  [CALC, SOLVE and integrals](docs/CALC-and-SOLVE.md), [modes](docs/Modes.md),
  [errors and problems](docs/Errors.md)
- **Developer guide:** [start here](docs/Start-here.md), [every file](docs/Files.md),
  [how it works](docs/Architecture.md), [changing things](docs/Recipes.md),
  [adding things](docs/Extending.md), [keeping it running](docs/Maintenance.md)

## Building

You need JDK 17 or newer and the Android SDK.

```
./gradlew assembleDebug
./gradlew :engine:test
```

The calculator itself is in `engine/`, plain Kotlin that knows nothing about Android. `app/` draws it.
To change something, begin with [Start here](docs/Start-here.md).

## Support

Slipstick is free. If it's useful to you, you can support it on
[Ko-fi](https://ko-fi.com/lionblaze55). Bugs, wrong answers and ideas go in
[issues](https://github.com/lionblaze55/slipstick/issues).

## License

Slipstick is [GPL-3.0](LICENSE). The typeface is IBM Plex, under the
[SIL Open Font License](FONT-LICENSE.txt).

Slipstick isn't made by or connected with Casio. The name is only used to say which calculator the
key layout follows.
