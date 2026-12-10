# PM

A dark, blue-accented desktop music player for Windows 10/11, with a modern streaming-app-inspired layout.

## Features
- Dark navy interface with blue, cyan and violet accents
- Sidebar navigation, featured hero area and collection cards
- Import local MP3, FLAC, WAV, OGG, M4A and AAC files
- Search, play/pause, previous/next, progress bar and favorites
- Explicit label support in the local library data

## Run from source
Requires Python 3.10+.

```bash
python -m pip install -r requirements.txt
python main.py
```

## Build on Windows
Run `build_windows.bat`. The app bundle is created under `dist/PM/`.

## Notes
PM is currently a local music player, not an online streaming catalogue. Codec support depends on Windows/Qt Multimedia codecs. Use audio files you own or are authorized to play.
