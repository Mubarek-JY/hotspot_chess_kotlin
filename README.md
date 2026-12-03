# Passed Pawn (Kotlin, Android)

Two-player chess over a local Wi-Fi or phone hotspot. No Internet needed.
No Compose, XML layouts, or image assets. ZXing is used for QR connection setup.

## Build

1. Open this folder in Android Studio (Koala or newer; JDK 17). Let it sync.
2. Build the APK with `./gradlew :app:assembleRelease`. The build downloads and embeds the official ARM64 Stockfish binary (about 80 MB).
3. Share `app/build/outputs/apk/release/app-release.apk`. Stockfish is included, so players install one APK and engine games work offline. Engine play requires Android 10 or newer on a 64-bit ARM phone.

## How to play

1. Phone A: turn on the hotspot (or use any Wi-Fi without Internet), open the app, tap **Host a game**. It shows a QR code and its IP address.
2. Phone B: join the same hotspot/Wi-Fi, open the app, tap **Scan host QR code**, and scan Phone A's code. You can still enter the host's IP manually with **Join game**.
3. Host chooses a 1, 3, 5, 10, or 15 minute clock and plays White. Tap a piece, then a dot. Use **Previous** and **Next** to replay positions on the board, and **Current position** to return to live play. A new move automatically returns the board to the current position. Out of turn, tap a piece and destination to queue a premove; it plays automatically if legal when your turn begins. Both clocks and the move list are shown during play. Resign, draw offers, promotion picker, check, checkmate, stalemate, repetition, 50-move and insufficient-material draws are handled.
4. To play Stockfish, tap **Play Stockfish**, then choose your color, strength, and clock. The engine is bundled in the app and runs offline.

## Files

- `Chess.kt`: rules engine (legal moves, castling, en passant, promotion, game result)
- `Net.kt`: TCP sockets, one text line per message (`START w|b`, `MOVE e2e4`, `RESIGN`, `DRAW`, `ACCEPT`)
- `StockfishClient.kt` and `StockfishEngine.kt`: local UCI connection to the bundled Stockfish binary.
- QR connection uses ZXing to display and scan the host address.
- `BoardView.kt`: board drawn with Canvas
- `MainActivity.kt`: menu, host/join, game screen and move list (UI built in code)

## Notes

- When Wi-Fi has no Internet, Android may send traffic over mobile data. The Join side binds the process to the Wi-Fi network to prevent that.
- Port 8765 is used. Both phones must be on the same network.
- Stockfish 19 is GPL-3.0 licensed. Its pinned upstream source is at [official-stockfish/Stockfish, tag sf_19](https://github.com/official-stockfish/Stockfish/tree/sf_19); the Android binary is downloaded from the official release when building the APK.
- Not yet done: reconnect after a dropped connection, undo, sounds.
