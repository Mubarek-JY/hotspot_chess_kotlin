# Passed Pawn

Offline chess for Android: play a friend over a local Wi-Fi network or phone hotspot, or play the bundled Stockfish engine. No account, no server, no Internet connection needed at play time.

The UI is built entirely with JetBrains Compose in Kotlin. It is deliberately monochrome — white, grey and near-black — with colour reserved for move-quality feedback in analysis. The interface uses bundled Inter fonts (SIL OFL) and works fully offline.

## What's in the app

Three tabs: **Play**, **History** and **Settings**. Games and analysis open full-screen.

- **Play a friend** — one phone hosts, the other joins. The host shows a QR code and its local IP address; the guest scans it or types the address. Pick a colour and a 1, 3, 5, 10, 15 or 30 minute clock. Moves travel directly between the phones over TCP port 8765.
- **Play Stockfish** — choose a difficulty (Easy, Medium, Hard, Full), your colour and a clock (or unlimited time). The engine binary is embedded in the APK, so it runs offline.
- **Game screen** — tap a piece then a destination, or drag it to a square. Legal-move dots, coordinates, move animation, premoves, takeback/undo (instant against Stockfish, by agreement with a friend), extra-time requests against a friend, both clocks, check/checkmate/draw detection, resign and draw offers, promotion picker, and an in-game move list are included.
- **History** — completed games are stored locally. Import a PGN, export a game, or delete entries.
- **Analysis** — replay any finished game, step through the engine's evaluation, and run a full-game review that grades each move (inaccuracy / mistake / blunder). Reviewed evaluations are saved with the game.
- **Settings** — system/light/dark theme, board coordinates, move animation, legal-move dots, default time control, and reset defaults.

## Build

Requirements: Android Studio Koala or newer, JDK 17, and Internet access for the first build (Gradle and the ARM Stockfish release are downloaded then).

1. Open the project folder in Android Studio and let it sync.
2. Build a release APK:

   ```sh
   ./gradlew :app:assembleRelease
   ```

   The build downloads the official Stockfish 19 Android release (ARM64 and ARMv7) and embeds it in the APK. The file is shared as `app/build/outputs/apk/release/app-release.apk`.

3. Debug builds work the same way and also embed the ARM engine:

   ```sh
   ./gradlew :app:assembleDebug
   ```

Release APKs are ARM-only in practice. The x86_64 split has no engine binary, because the emulator engine is produced separately (below).

### Running on an x86_64 emulator

The official ARM engine does not work reliably under the emulator's ARM translation layer, so debug builds can use a native x86_64 engine instead:

```sh
tools/build-stockfish-x86_64.sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-x86_64-debug.apk
```

The script is a host build (Linux x86_64) and needs `clang++`, `ld.lld`, `make`, `curl` and `tar`. It compiles Stockfish against musl libc and links it statically, then writes `app/src/debug/jniLibs/x86_64/libstockfish.so`. That directory is ignored by Git and only feeds debug APKs.

The musl route matters: the Android app sandbox rejects glibc's `clone3`/`rseq` startup path with an uncatchable `SIGSYS`. musl threads use the legacy `clone` syscall, which the sandbox allows. The build also enables a private `SF_STATIC_ANDROID` macro that turns off Stockfish's NUMA and shared-memory code, whose syscalls the sandbox blocks.

Useful environment variables for the script: `STOCKFISH_BUILD_DIR`, `STOCKFISH_TAG`, `CLANGXX`, `JOBS`.

## How to play with a friend

1. **Phone A** turns on Portable Hotspot (or both phones join the same Wi-Fi without Internet), opens **Play → Play a friend**, picks a colour and clock, and taps **Host game**. It shows a QR code and its local IP address.
2. **Phone B** joins the same network, opens **Play → Play a friend**, and scans the QR code or verifies the prefilled address and taps **Join game**.
3. Play starts immediately. If no IP address appears on the host, enable the hotspot first and tap **Refresh**.

Android may warn that the Wi-Fi network has no Internet. Keep the connection: the app binds its socket to Wi-Fi so traffic does not leak to mobile data.

## Project layout

```
app/src/main/java/com/example/hotspotchess/
  core/      Chess rules, positions, PGN, evaluation parsing
  net/       TCP transport, game protocol, QR helper, network discovery
  engine/    Stockfish UCI process wrapper and client
  game/      Game session and full-game analyser
  data/      Local game history and settings storage
  ui/        Compose theme, shared components, screens and view models
app/src/test/   Unit tests for rules, protocol, PGN and evaluation
tools/          Reproducible x86_64 emulator engine build
```

## Notes and limitations

- One TCP port is used: **8765**. Both phones must be on the same local network.
- Games are stored on the device; there is no cloud sync.
- Reconnecting after a dropped connection and sounds are not implemented.
- The board and interface follow the app theme. Move-quality colours (amber, orange, red) are the only intentional exceptions to the monochrome palette.

## Licensing

Stockfish 19 is licensed under **GPL-3.0-or-later**. Its pinned upstream source is [official-stockfish/Stockfish, tag `sf_19`](https://github.com/official-stockfish/Stockfish/tree/sf_19), and the Android binaries are the official release assets. The x86_64 emulator engine is built from the same tag by `tools/build-stockfish-x86_64.sh`.

Inter is licensed under the SIL Open Font License 1.1 and is bundled under `app/src/main/res/font/`.
