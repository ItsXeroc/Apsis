<div align="center">

<img src="branding/banner.svg" width="100%" alt="Apsis - Solar Yellow Eclipse">

<br><br>

<img alt="Version" src="https://img.shields.io/badge/version-13.4.6-F5B82E?style=flat-square&labelColor=121216">
<img alt="Package" src="https://img.shields.io/badge/package-com.apsis.app-2E2E38?style=flat-square&labelColor=121216">
<img alt="Base" src="https://img.shields.io/badge/base-exteraless-2E2E38?style=flat-square&labelColor=121216">
<img alt="ABI" src="https://img.shields.io/badge/abi-arm64--v8a-2E2E38?style=flat-square&labelColor=121216">
<a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/license-GPL--3.0-2E2E38?style=flat-square&labelColor=121216"></a>

<br>

<sub>Installs side-by-side with official Telegram and <code>exteraless</code>.</sub>

</div>

<br>

## What Apsis Adds

| Area | Added in Apsis |
| --- | --- |
| **Solar theme** | Default obsidian dark base (`#0A0A0D` / `#121216`) with `#F5B82E` accents, dark-on-gold contrast tokens, gradient header title, and day/night theme fixes |
| **Glass UI** | Custom `GlassFabMenu` in the chat list and refined glass stroke rendering |
| **Chat polish** | Curved iOS bubble tails and subtle bubble stroke (**Chats -> Messages**), mic icon and counter badge contrast fixes, and RTL admin tag fix |
| **Header & icons** | Centered iOS-style header title and 3 launcher icons (`Apsis`, `Nya`, `Go`) |
| **Behavior** | Ghost Mode shortcut in the top-right menu (off by default) and system music mute during voice/video recording |
| **Auth & branding** | Optional `*_FALLBACK` API credentials for `auth.sendCode`, external Firebase config, auto-updater disabled by default (`ItsXeroc/Apsis`), and CI removed for local builds |

> [!NOTE]
> Builds are local-only. Place your own `google-services.json` for `com.apsis.app` in `TMessagesProj/` (tracked outside git via `--skip-worktree`).

<details>
<summary><strong>Local Build</strong></summary>

<br>

**Requirements:** JDK 21, Android SDK (`compileSdk 37`, `build-tools 36.0.0`), NDK `27.2.12479018`, CMake, Python 3.11 (Chaquopy), and `nasm` on Linux.

1. Create `local.properties` in the repo root (credentials from [my.telegram.org](https://my.telegram.org/auth)):

   ```properties
   TELEGRAM_APP_ID=<your_app_id>
   TELEGRAM_APP_HASH=<your_app_hash>
   # Optional:
   TELEGRAM_APP_ID_FALLBACK=<fallback_app_id>
   TELEGRAM_APP_HASH_FALLBACK=<fallback_app_hash>
   CHAQUOPY_BUILD_PYTHON=/usr/bin/python3.11
   KEYSTORE_PASS=<keystore_password>
   ALIAS_NAME=<key_alias>
   ALIAS_PASS=<key_password>
   ```

   Without `TMessagesProj/release.keystore`, Gradle falls back to the Android debug signing key.

2. Fetch submodules and build:

   ```bash
   git submodule update --init --recursive --depth=1 --jobs=4
   JAVA_HOME=/usr/lib/jvm/java-21-openjdk NATIVE_TARGET=arm64-v8a ./gradlew :TMessagesProj:assembleDebug
   ```

   Use `:TMessagesProj:assembleRelease` for a release build.

| `NATIVE_TARGET` | Output |
| --- | --- |
| `arm64-v8a` / `x86_64` | Single-ABI APK (faster build, smaller file) |
| `universal` or unset | Both `arm64-v8a` and `x86_64` |
| `SKIP` | Java/Kotlin and resources only (skips CMake) |

</details>

<details>
<summary><strong>Credits &amp; License</strong></summary>

<br>

Built on [Telegram for Android](https://github.com/DrKLO/Telegram), [exteraless](https://github.com/exteraless/exteraless), and [NagramX](https://github.com/risin42/NagramX). Curved iOS bubble tails and bubble stroke follow the approach from [Cherrygram](https://github.com/arsLan4k1390/Cherrygram) as ported in [exinugram](https://github.com/SudoLunaChan/exinugram).

Licensed under GPL-3.0 - see [LICENSE](LICENSE) and [NOTICE](NOTICE). Brand assets live in [branding/](branding/README.md).

</details>
