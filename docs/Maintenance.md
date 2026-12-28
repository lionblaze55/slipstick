# Keeping it running

Slipstick doesn't need a server, and the engine has no libraries. If you do nothing, installed copies keep
working. This page is what's needed to keep it in good shape.

## What to do when

| When | What |
|---|---|
| Someone opens an issue | Repeat it in a [test](Testing.md#write-a-test), fix it, [release](Releasing.md) |
| Each month | Look at the pull requests from Dependabot, see below |
| Each autumn, after a new Android version | Try the app on it, then raise the versions, see [below](#new-android-versions) |
| Every four years, next in 2030 | [Update the constants](Recipes.md#update-the-constants) |
| Now and then | Check that you still have the [signing key and its password](Releasing.md#the-signing-key), in two places |

## Library updates

Dependabot opens a pull request when something Slipstick is built with has a new version. GitHub builds and
tests it.

- **Green:** get the branch, install the app, try a few calculations and both themes, then merge.
- **Red:** open the failed check and read the first lines after "What went wrong". Usually two things need each
  other. The table below says how.
- **Not worth it now:** close it. Nothing breaks if you skip some.

All versions are in `gradle/libs.versions.toml`, and Gradle's own is in
`gradle/wrapper/gradle-wrapper.properties`.

| Name | What it is | Goes together with |
|---|---|---|
| Gradle | Runs the build | `agp` needs a minimum version |
| `agp` | Android Gradle plugin, builds the app | Gradle, `compileSdk` and Android Studio |
| `kotlin` | The language, also makes Compose work | `agp` |
| `composeBom` | Compose, everything you see | `compileSdk` and `agp` need a minimum version |
| `activityCompose`, `lifecycle` | Connect Compose with Android | Like Compose |

Update in that order: Gradle, `agp` and `kotlin` first, then `compileSdk`, then the rest.

### The step to version 9 of the Android plugin

The project uses version 8.7.3 of the Android plugin with Kotlin 2.0.21. From version 9 the plugin has
Kotlin built in, and that needs a few changes by hand. Until then Dependabot's pull requests for it fail, and so do
the ones for Compose, which needs the new plugin. This is what worked, tried with Gradle 9.9.4, plugin 9.5.3 and
Kotlin 2.5.0:

1. In `gradle/wrapper/gradle-wrapper.properties`, change the version in `distributionUrl` to 9.9.4.
2. In `gradle/libs.versions.toml`, set `agp = "9.5.3"` and `kotlin = "2.5.0"`, and delete the line that
   begins with `kotlin-android`.
3. In `build.gradle.kts` and in `app/build.gradle.kts`, delete the line with `libs.plugins.kotlin.android`.
4. In `app/build.gradle.kts`, delete the line with `kotlinOptions` and set `buildToolsVersion` to `"37.0.0"`.
5. Run `./gradlew :engine:test testDebugUnitTest lintDebug assembleRelease`.

Commit that by itself. The new versions of Compose, `activityCompose` and `lifecycle` come after it. They ask
for `compileSdk = 37`, so do the [next section](#new-android-versions) at the same time. That second part hasn't
been tried yet.

Pages that help: [Android plugin versions](https://developer.android.com/build/releases/gradle-plugin) and
[Compose versions](https://developer.android.com/develop/ui/compose/bom/bom-mapping).

## New Android versions

There are three numbers in `app/build.gradle.kts`:

| Number | What it means | When to raise it |
|---|---|---|
| `compileSdk` | The Android version the code is built against | Any time. A library may ask for it |
| `targetSdk` | The version the app says it was made for. Android switches on new behaviour | After trying it on that version |
| `minSdk` | The oldest version it runs on | Only if a library needs it. People with older phones get no more updates |

1. In Android Studio, install the new version under Settings, Android SDK.
2. Raise `compileSdk`, and `buildToolsVersion` to one that's installed. Build and run the tests.
3. Read what [changes for apps](https://developer.android.com/about/versions) that target it.
4. Raise `targetSdk`, run the app on that version and check what it does at the edges of the screen, the update
   popup, copying and turning a tablet.

Newer phones refuse to install apps with a very old `targetSdk`, so do this every year or two.

## What it depends on

| Thing | What happens without it |
|---|---|
| The signing key | Nobody can update. There's no way to get it back |
| The GitHub repository at the same address | The update check finds nothing. The address is `REPO` in `AppUpdater.kt`. If you rename the repository, GitHub forwards the old one, as long as you don't use the name again |
| Releases named `v1.2.3` with one `.apk` | The update check doesn't see them |
| GitHub Actions | You have to make releases and the website by hand |
| GitHub Pages | The website and this wiki aren't online. They're still in the code |

GitHub sometimes retires old versions of the `uses:` lines in `.github/workflows/`. Dependabot updates those
too.

## Backups

- **The signing key and its password:** a password manager and one other place. Never in the code.
- **The code:** your computer has a full copy of the history, not only GitHub.

## If you stop

Say so at the top of `README.md` and archive the repository in its settings on GitHub. The app keeps working and
people can still download it. The licence, GPL-3.0, lets anyone carry on with a copy. They need their own signing
key and should use another `applicationId`, so that both can be installed.
