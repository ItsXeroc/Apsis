<div align="center">

<img src="branding/icon-512.png" width="112" alt="Apsis">

# Apsis

Custom Android Telegram client forked from [exteraless](https://github.com/exteraless/exteraless) (Telegram 13.4.6), focused on the **Solar Yellow Eclipse** theme and clean defaults.

</div>

---

- **Package:** `com.apsis.app` (installs side-by-side with official Telegram and `exteraless`)
- **ABI:** `arm64-v8a` (default local build)
- **License:** GPL-3.0 (see [LICENSE](LICENSE) and [NOTICE](NOTICE))

## Key Changes from Upstream
- **Solar theme (default):** Obsidian dark base (`#0A0A0D` / `#121216`) with solar gold (`#F5B82E`) accents, gradient header title, complete chat text/bubble coverage, and readable dark-on-gold contrast tokens.
- **UI polish:** Centered iOS-style header title, curved iOS bubble tails and subtle bubble stroke (toggles in **Chats -> Messages**), 3 launcher icons (`Apsis`, `Nya`, `Go`), Ghost Mode shortcut in the top-right menu (off by default), and system music mute during voice/video recording.
- **Auth & branding:** Optional fallback API credentials for `auth.sendCode`, custom Firebase config (kept outside git), auto-updater disabled by default and pointed at `ItsXeroc/Apsis`, CI workflows removed for local builds.

## Local Build
1. Place `google-services.json` for `com.apsis.app` in `TMessagesProj/` (marked `--skip-worktree`) and configure `TELEGRAM_APP_ID` / `TELEGRAM_APP_HASH` (plus optional `*_FALLBACK` and keystore keys) in `local.properties`.
2. Fetch submodules and build:
   ```bash
   git submodule update --init --recursive --depth=1 --jobs=4
   JAVA_HOME=/usr/lib/jvm/java-21-openjdk NATIVE_TARGET=arm64-v8a ./gradlew :TMessagesProj:assembleDebug
   ```

## Credits
Built on [Telegram for Android](https://github.com/DrKLO/Telegram), [exteraless](https://github.com/exteraless/exteraless), and [NagramX](https://github.com/risin42/NagramX). Curved iOS bubble tails and bubble stroke follow the approach from [Cherrygram](https://github.com/arsLan4k1390/Cherrygram) as ported in [exinugram](https://github.com/SudoLunaChan/exinugram).
