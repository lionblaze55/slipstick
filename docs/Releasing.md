# Releasing

## In short

Once it's [set up](#set-it-up-once):

1. Raise the version in `app/build.gradle.kts`.
2. Write what's new in `CHANGELOG.md`.
3. Push to `main`.
4. If you sign on your own computer, run `tools/drop-release.sh`.

Everyone who has the app gets a popup with the changelog the next time it checks.

## Making a release

1. Check that the [build](https://github.com/lionblaze55/slipstick/actions/workflows/build.yml) on `main`
   is green.
2. Build the release version with `./gradlew assembleRelease` and try it on a phone. It leaves out unused code,
   so in rare cases it breaks when the normal build doesn't. It's in `app/build/outputs/apk/release/`.
3. In `app/build.gradle.kts` add 1 to `versionCode`, and raise `versionName`:

    | Change | For example |
    |---|---|
    | Only fixes | 1.0.0 to 1.0.1 |
    | Something new | 1.0.1 to 1.1.0 |
    | Very different | 1.1.0 to 2.0.0 |

4. Add a section at the top of `CHANGELOG.md`, with the same version. People see it in the update popup, so
   write it for them:

        ## 1.0.1
        - Fixed: 5 nPr 0 gave an error instead of 1.

5. Commit and push to `main`.
6. If GitHub has the key, it does the rest. If you sign on your computer, run `tools/drop-release.sh`.
7. After a few minutes, open the [latest release](https://github.com/lionblaze55/slipstick/releases/latest) and
   check that the app is attached. Then open the app on your phone and let it update itself.

A version that already has a release is skipped, so doing it twice does no harm.

## The signing key

Android only installs an update if it's signed with the same key as the app that's already there. So
every release has to be signed with Slipstick's key. If the key is lost, nobody can update and everyone
has to uninstall first. Keep a backup in a safe place and never put it in the code.

This shows which key an app was signed with (`apksigner` is in the `build-tools` folder of the Android SDK):

```
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

The SHA-256 digest has to be
`e99dbb5dbec97b5a5366ca8595ddff19317a6209e6a9f64881d2631edae71cd9`.

## Set it up once

Choose one of these. GitHub is less work, your own computer keeps the key to yourself.

### GitHub signs

1. Turn the key file into text. On Linux `base64 -w0 slipstick-release.keystore`, on a Mac
   `base64 -i slipstick-release.keystore`.
2. On GitHub, open the repository's Settings, then Secrets and variables, then Actions. Add these four:

    | Secret | What it is |
    |---|---|
    | `SLIPSTICK_KEYSTORE_BASE64` | the text from step 1 |
    | `SLIPSTICK_KEYSTORE_PASSWORD` | the password of the key file |
    | `SLIPSTICK_KEY_ALIAS` | the name of the key in the file |
    | `SLIPSTICK_KEY_PASSWORD` | the password of the key |

From then on `.github/workflows/release.yml` makes a release whenever the version changes on `main`.

### Your computer signs

Set these before you build. The easiest way is a file outside the project that you load with
`source slipstick-signing.env`:

```
export SLIPSTICK_KEYSTORE=/path/to/slipstick-release.keystore
export SLIPSTICK_KEYSTORE_PASSWORD=...
export SLIPSTICK_KEY_ALIAS=...
export SLIPSTICK_KEY_PASSWORD=...
```

Without them the build uses the debug key of your computer. That's fine for trying things out but not
for a release.

`tools/drop-release.sh` then builds and signs the app and pushes it to a branch called `apk-drop`. GitHub makes the
release from that. On Windows, run it in Git Bash.

## By hand

If none of this works, a release is only a page on GitHub with a file:

1. Build the signed app as above and name it `Slipstick-1.0.1.apk`.
2. On GitHub, open Releases, then Draft a new release. Make a tag `v1.0.1`, with the v.
3. Paste the changelog section, attach the file and publish.

The update check only needs the tag and one `.apk`.

## If a release is broken

You can't take back an update that people have installed. Undo the change with `git revert`, raise the
version again and release that. The app offers it to everyone at the next check. To stop more people from
getting the broken one meanwhile, delete it on GitHub.

## The website

It's made from `site/` and `docs/` by `site/build.py`. GitHub publishes it by itself when one of them
changes on `main`, and after each release. To see it on your computer first:

```
pip install markdown
python3 site/build.py
python3 -m http.server -d _site
```

Then open `http://localhost:8000`.
