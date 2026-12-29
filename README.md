<p align="center"><img src="tools/brand/logo-mark.png" width="120" alt="Harness logo"></p>

# Harness

**Run Linux desktop apps and shells on Android. No root required.**

Harness puts a Debian 13 Linux environment inside an Android app, with a real terminal, coding-agent sessions, a file manager and Linux app support. Launch graphical apps, tile terminals and work with coding agents on your phone or tablet.

Harness is a rebranded fork of [TermFold](https://github.com/Bibarud/TermFold), licensed under Apache-2.0.

## Screenshots

<p align="center">
  <img src="docs/screenshots/phone.png" width="32%" alt="Harness tiled terminal on a phone">
  <img src="docs/screenshots/terminal.png" width="65%" alt="Harness terminal workspace on a tablet">
</p>
<p align="center">
  <img src="docs/screenshots/chat.png" width="85%" alt="Harness coding-agent chat with file preview">
</p>

## Features

- **Linux apps:** a bundled Debian 13 base with PRoot. Use the built-in package store, import `.deb` or AppImage files, or search Debian packages. Graphical apps run through X11, Openbox, fonts and Mesa.
- **Terminal workspaces:** real PTY shells powered by Termux's terminal emulator, tiled terminals, saved commands and projects stored in `~/projects`.
- **Coding agents:** ACP chat view, agent installers, sign-in sharing with shell sessions, and a built-in preview browser agents can drive.
- **Files and editor:** browse, edit and share project files from inside the app, with CodeMirror-based editing in the preview.
- **Tools:** git, Python, Node 22, apt, SSH and the usual Linux developer tooling work inside the environment after first-run setup.

## Install / build

```bash
python3 tools/fetch-shell-runtime.py    # PRoot and Debian images into jniLibs/ and assets/
python3 tools/fetch-ca-bundle.py        # CA bundle into assets/
./gradlew :app:assembleDebug
```

Release builds are unsigned unless you configure `HARNESS_KEYSTORE` and `HARNESS_STORE_PASSWORD` with alias `harness`, or edit `local.properties`. To publish your own builds:

1. Generate a fresh keystore with `tools/make-keystore.ps1` (Android updates require the same key forever, so back it up).
2. Set your GitHub owner/repo in `app/src/main/java/app/harness/com/update/UpdateManager.kt` (`REPO`) so in-app updates come from your releases.
3. Build and sign a release APK, then create a GitHub release with the APK asset.

Tests: `./gradlew :app:testDebugUnitTest`.

## Repository layout

- `app/` — Android app (Kotlin, Jetpack Compose)
- `app/src/main/assets/harness-*` — guest setup and helper scripts installed into the Linux environment
- `app/src/main/java/app/harness/com/` — app source
- `docs/` — Android compatibility and shell engineering notes
- `tools/` — runtime fetchers, icon generator, editor source, compatibility shim source and signing helpers
- `fastlane/` — store metadata

## Releases

Releases are built and published by GitHub Actions when a version tag is pushed:

```bash
git tag v1.0.0
git push origin v1.0.0
```

The workflow checks that the tag matches `versionName` in `app/build.gradle.kts`, builds the signed release APK, appends its `SHA-256` checksum to the release notes, and attaches `Harness-release.apk` to the GitHub Release. Required repository secrets:

- `KEYSTORE_BASE64` — base64 of `harness-release.jks` (PKCS12, alias `harness`)
- `KEYSTORE_PASSWORD` — keystore/key password
- `KEY_PASSWORD` — key password (falls back to `KEYSTORE_PASSWORD` if omitted)

## Package details

- App name: **Harness**
- Application ID / namespace: `app.harness.com`
- Minimum Android: 8.0 (API 26), compiled for API 36 with target SDK 28 (required to execute bundled binaries)

## Credits and license

Harness is licensed under the [Apache License 2.0](LICENSE).

This project is a modified fork of **TermFold** by Bibarud (<https://github.com/Bibarud/TermFold>), used under the Apache License 2.0. The original copyright and license notices are retained. See [NOTICE](NOTICE) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) for attribution and bundled third-party components (PRoot, talloc, Termux terminal libraries, Debian base image, fonts and icons).
