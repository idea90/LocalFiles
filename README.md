<p align="center"><img src="docs/logo-banner.svg" alt="LocalFiles" width="560"></p>

# LocalFiles

A file manager for Android that also opens your pictures, text files, music and videos. Part of the Local family with [LocalScan](https://github.com/idea90/Localscan).

**It never goes online.** The app has no internet permission at all, and the build fails if a library ever adds one.

## What it does

- **Files:** browse internal storage and SD cards, search a folder and everything inside it, copy, move, rename, delete, share, new folder, new text file, show hidden files, sort by name, date, size or type.
- **Collections:** every image, video, song or document on the phone in one list, newest first.
- **Pictures:** swipe through a folder, pinch or double tap to zoom, animated GIFs play.
- **Text:** edit and save text and code files, undo and redo, find, line wrap, code font, text size.
- **Music:** plays a folder as a queue, keeps playing with the screen off, lock screen and notification controls, shuffle and repeat, album art.
- **Video:** plays a folder in order, full screen and landscape.
- Other apps can open pictures, videos, music and text in LocalFiles. Anything else opens with another app.

## Install

Each push to `main` builds the app on GitHub Actions and puts `LocalFiles.apk` on the [latest release](../../releases/tag/latest). Download it on the phone and open it.

Versions: raise `versionCode` and `versionName` in `app/build.gradle.kts`, add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`, then push a tag like `v1.0.0`. That build becomes its own release.

On first start, LocalFiles asks for **All files access**, which Android needs for any file manager.

## Build it yourself

```
./gradlew assembleRelease
```

Needs JDK 17 and the Android SDK (compile SDK 35). The signing key in `app/` is a test key, there only so each build installs over the last one. For a private key, set `LOCALFILES_KEYSTORE`, `LOCALFILES_STORE_PASSWORD`, `LOCALFILES_KEY_ALIAS` and `LOCALFILES_KEY_PASSWORD`; on GitHub Actions, set the secrets `LOCALFILES_KEYSTORE_BASE64` (the keystore file in base64) and the three passwords and alias with the same names.

Store text and the icon for F-Droid and Google Play are in `fastlane/metadata/android/`. The privacy policy is [docs/privacy.md](docs/privacy.md).

## License

GPL-3.0. See [LICENSE](LICENSE).

The logo comes from `docs/make_logo.py`.
