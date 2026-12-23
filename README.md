# ChordCraft

An offline-first Android app for extracting guitar chords from audio files and public recordings, synced in real time with playback and interactive fretboard diagrams.

Built with Kotlin, Jetpack Compose, Media3 ExoPlayer, Room, and an on-device DSP chord recognition pipeline.

---

## Features

- **Local Audio Import**: Pick MP3, WAV, M4A, AAC, FLAC, or OGG files via Android's Storage Access Framework (`MediaExtractor` + `MediaCodec` decoding, plus a fast-path WAV parser).
- **Public Online Audio**: Search Creative Commons and public-domain recordings via the Internet Archive API, or validate and analyze direct public audio URLs. Restricted streaming platforms are detected and blocked cleanly instead of scraping.
- **On-Device Chord Detection**:
  - 4096-point Hann-windowed STFT (`FftProcessor`) with automatic tuning-offset estimation
  - 12-tone harmonic chromagram + low-frequency bass chromagram (`ChromagramExtractor`)
  - Autocorrelation BPM & beat-grid tracking + Krumhansl-Schmuckler key estimation (`TempoAndKeyTracker`)
  - Template matching across 10 chord qualities (`maj`, `m`, `7`, `maj7`, `m7`, `sus2`, `sus4`, `dim`, `aug`, `5`) with Viterbi HMM smoothing (`ChordRecognizer`)
- **Playable Guitar Voicing Engine**:
  - Curated open/barre shapes plus a constraint-based MIDI fretboard solver (`GuitarVoicingEngine`)
  - Supports **Standard, Drop D, Eb Standard, Open G, and DADGAD** tunings
  - **Capo (0–12)** and **semitone transposition (-11 to +11)** with separate concert chord and physical finger-shape labels
  - Left-handed diagram mirroring and sharp/flat notation toggle
- **Synced Practice Player**:
  - Live current/next chord cards, interactive waveform scrubber, and auto-scrolling chord timeline
  - Tap any chord diagram to hear a plucked Karplus-Strong acoustic guitar preview (`GuitarSynthesizer`)
  - Variable speed (`0.5x`–`1.25x`), A–B section looping, manual chord editing (persisted in Room), and plain-text chord sheet export
- **Built-in Demo Mode**: One-tap synthesized `G - D - Em - C` acoustic progression for testing without importing a file.
- **Interactive Guitar Guide (`Basics` & `Advanced`)**: Step-by-step intro covering open strings (tap-to-hear), posture, fretting, reading chord diagrams, beginner strumming patterns, plus an Advanced track for CAGED barre chords, capo theory, alternate tunings, and fingerstyle dynamics.

---

## Project Structure

```text
app/src/main/java/com/chordcraft/app/
├── core/
│   ├── audio/        # MediaCodec + WAV decoder, Karplus-Strong guitar synth
│   ├── database/     # Room database, DAO, entity JSON mappers
│   ├── datastore/    # User preferences (tuning, capo, notation, speed)
│   ├── design/       # Dark studio Material 3 theme
│   ├── dsp/          # FFT, chromagram, tempo/key tracker, Viterbi chord recognizer
│   ├── guitar/       # Voicing solver, capo/transpose math, Canvas fretboard diagram
│   ├── network/      # Internet Archive Retrofit API & URL validator
│   └── player/       # Media3 ExoPlayer wrapper with A-B loop & 35ms sync polling
├── data/repository/  # SongRepository coordinating analysis, caching & corrections
├── di/               # Hilt dependency injection module
└── feature/          # Home, Online Songs, Synced Player, Chord Library, Settings
```

---

## Building & Testing

Requires JDK 17+ and Android SDK (API 35).

```bash
# Run JVM unit tests (DSP chord detection, WAV round-trip, guitar voicing & capo math)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

The compiled APK is output to `app/build/outputs/apk/debug/app-debug.apk`.

---

## Notes & Limitations

- Chord recognition runs on mixed audio and is probabilistic; low-confidence segments expose top-3 alternative candidates and can be manually corrected inline.
- Audio decoding for compressed formats (`MP3`, `M4A`, `FLAC`) relies on Android `MediaExtractor`/`MediaCodec`, so unit tests validate the DSP pipeline using WAV/PCM inputs.
