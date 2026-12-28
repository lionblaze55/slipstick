# Releasing

## The signing key

Android only installs an update if it's signed with the same key as the app that's already there. So
every release has to be signed with Slipstick's key. If the key is lost, nobody can update and everyone
has to uninstall first. Keep a backup in a safe place and never put it in the code.

To sign with it, set these before you build:

| Variable | What it is |
|---|---|
| `SLIPSTICK_KEYSTORE` | where the key file is |
| `SLIPSTICK_KEYSTORE_PASSWORD` | the password of the file |
| `SLIPSTICK_KEY_ALIAS` | the name of the key in the file |
| `SLIPSTICK_KEY_PASSWORD` | the password of the key |

Without them the build uses the debug key of your computer. That's fine for trying things out but not
for a release. This shows which key an app was signed with
(`apksigner` is in the `build-tools` folder of the Android SDK):

```
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

The SHA-256 digest has to be
`e99dbb5dbec97b5a5366ca8595ddff19317a6209e6a9f64881d2631edae71cd9`.

## Making a release

1. Check that the [Build](https://github.com/lionblaze55/slipstick/actions/workflows/build.yml) on
   `main` is green.
2. Build it with `./gradlew assembleRelease`. Check the key as above and try it on a phone.
3. In `app/build.gradle.kts` add 1 to `versionCode` and raise `versionName`.
4. Add a section for the version at the top of `CHANGELOG.md`. People see it in the update popup, so
   write it for them.
5. Commit and push to `main`.
6. Run `tools/drop-release.sh`. It builds and signs the app and pushes it to the `apk-drop` branch.
   GitHub then makes the release and updates the website.
7. Open the [latest release](https://github.com/lionblaze55/slipstick/releases/latest) and check that the
   app is attached.

A version that already has a release is skipped, so running it twice does no harm.

## If a release is broken

You can't take back an update that people have installed. Undo the change with `git revert`, raise the
version again and release that. The app offers it to everyone at the next check.

## Releasing without your own computer

GitHub can build and sign releases by itself whenever `versionName` changes. For that it needs the key
in the repository's secrets: `SLIPSTICK_KEYSTORE_BASE64` (the key file as base64 text),
`SLIPSTICK_KEYSTORE_PASSWORD`, `SLIPSTICK_KEY_ALIAS` and `SLIPSTICK_KEY_PASSWORD`. Until those are there,
`.github/workflows/release.yml` does nothing and you need the script above.

## The update popup

The app looks for the latest release on GitHub (`update/AppUpdater.kt`). For that to keep working a
release needs a tag like `v1.0.0` and one `.apk` file. The script does both.

## The website

It's made from `site/` and `docs/` by `site/build.py`. GitHub publishes it by itself when one of them
changes on `main`. To see it on your computer first:

```
pip install markdown
python site/build.py
python -m http.server -d _site
```

A new page in `docs/` also needs a line in the `WIKI` list in `site/build.py`.
