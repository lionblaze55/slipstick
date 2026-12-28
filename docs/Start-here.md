# Start here

This page takes you from nothing to a change you can see. After that, [every file](Files.md) shows you
around, [how it works](Architecture.md) explains the whole thing, and [changing things](Recipes.md) and
[adding things](Extending.md) have steps for most jobs.

## What you need to know

- **Kotlin**, the language everything is written in. If you know another language, the
  [Kotlin tour](https://kotlinlang.org/docs/kotlin-tour-welcome.html) is enough to start.
- **Jetpack Compose**, only if you want to change how the app looks. The
  [Compose tutorial](https://developer.android.com/develop/ui/compose/tutorial) covers what's used here.
- A little **Git**: clone, commit, push.

You don't need any of the maths to change keys, colours or menus.

## Get it running

1. Install the newest [Android Studio](https://developer.android.com/studio).
2. Get the code: `git clone https://github.com/lionblaze55/slipstick.git`
3. Open the folder in Android Studio and wait for it to finish syncing. The first time takes a while,
   because it downloads the build tools.
4. Plug in a phone with
   [USB debugging](https://developer.android.com/studio/debug/dev-options) on, or start an emulator, and
   press Run.

If the released app is on that phone, uninstall it first. Your build is signed with another key and
Android won't put one over the other.

You can also work without Android Studio. Install JDK 17 or newer and the
[Android command line tools](https://developer.android.com/studio#command-line-tools-only), then run
`./gradlew assembleDebug`. The app ends up in `app/build/outputs/apk/debug/`.

## Make a change

There are two parts. `engine/` is the calculator and knows nothing about Android. `app/` draws it.

**In the app:**

1. Open `ui/Palette.kt` and find `Silver`. Change `clear` to another colour.
2. Run the app. DEL and AC have your colour.

**In the engine**, where you don't need a phone:

1. Open `CalculatorTest.kt` in `engine/src/test/`. A test is the keys to press and the answer that should
   appear. Add this to one of them:

        check("frac 2 down 4 =", "[1/2]")

2. Run `./gradlew :engine:test`, or press the green arrow next to the test. It passes.
3. Change the answer to `[1/3]` and run it again, to see what a failing test looks like.

Undo both with `git checkout .`

## Commands

| Command | What it does |
|---|---|
| `./gradlew :engine:test` | Tests the calculator. Takes seconds |
| `./gradlew assembleDebug` | Builds the app |
| `./gradlew installDebug` | Builds it and puts it on the connected phone |
| `./gradlew :engine:test testDebugUnitTest lintDebug` | Everything to run before you push |
| `./gradlew assembleRelease` | The release build, see [releasing](Releasing.md) |
| `./gradlew clean` | Throws away everything that was built. Try it when the build acts strange |
| `python3 tools/check_docs.py` | Checks the links and file names in these pages |

On Windows it's `gradlew` without the `./`.

## Send it in

On your own copy you can commit to `main` and push. For someone else's, make a branch, push it and open a pull
request on GitHub. Either way GitHub runs the tests, lint and a release build, and shows a red cross if
something fails.

## House rules

- Say what something is for in a comment above it. If it looks odd, say why.
- Every bug that gets fixed gets a test.
- When you change how something works, change its page here too.
- No keys, passwords or signing files in the code.
- Don't rename the entries in `Token`, `Shape`, `Mode` or the other lists of names. Phones store them, and a
  renamed one loses what people saved.
