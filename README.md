# Kingside ♚

A compact, Material 3 chess app for Android — play Stockfish, play a friend, analyze, and pit engines against each other.

**Package:** `com.mesflit.kingside` · **License:** GPLv3 · **Min Android:** 8.0 (API 26)

## Features
- **Play vs Computer** – Stockfish 17.1 (skill 0–20 or Elo 1320–3190) plus 4 built-in Kotlin engines with personalities (Balanced, Attacker, Fortress, Trickster)
- **Pass & Play (1v1)** – auto-flip, face-to-face (tabletop) mode
- **Engine Arena (AI vs AI)** – N-game matches, colour-swapped opening pairs from a 20-opening book, live board, W/D/L, Elo difference ± 95 % error, export all games as PGN
- **Analysis board** – MultiPV (1–5 lines), best-move arrows, eval bar, move navigation and branching, PGN/FEN import, share/copy PGN & FEN
- **Clocks** – presets from bullet to classical + custom with increment, low-time warning, tenths, FIDE timeout-vs-insufficient-material rule
- **Full rules** – castling, en passant, promotion picker / auto-queen, check/mate/stalemate, threefold repetition, 50-move rule, insufficient material (perft-verified)
- Takebacks, hints, resign, draw offers, captured pieces & material balance
- **Customisation** – 7 board themes (incl. Material You), 3 piece styles, coordinates in/out/off, animation speed, tap/drag input, SAN or figurine notation, sound & haptics, dark/light/AMOLED, dynamic colour, keep-screen-on
- **Languages** – English, Türkçe, Español, Deutsch, Русский (per-app language on Android 13+)

## Adding more engines
1. **Bundled UCI engine:** put an Android build at `app/src/main/jniLibs/<abi>/libengine_<name>.so` – it shows up automatically.
2. **Network engine:** Engines → *Add network engine* → host/port of any UCI engine exposed over TCP.
Extra UCI options (e.g. `UCI_ShowWDL=true`) can be set per engine.

## Build
```bash
./gradlew :app:assembleRelease   # Stockfish binaries are downloaded automatically
```
Per-ABI APKs: `arm64-v8a`, `armeabi-v7a` (with Stockfish) and `x86_64` (built-in engines only).
Release signing via `KINGSIDE_KEYSTORE`, `KINGSIDE_KEYSTORE_PASSWORD`, `KINGSIDE_KEY_ALIAS`, `KINGSIDE_KEY_PASSWORD`.

## Credits
- [Stockfish](https://stockfishchess.org) — GPLv3 (see `COPYING`)
- Piece glyphs: Noto Sans Symbols 2 subset — SIL OFL 1.1 (see `FONT_LICENSE_OFL.txt`)
