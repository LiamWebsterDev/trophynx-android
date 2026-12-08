# TrophyNX Android

Achievements for [Peanuts Native](https://github.com/igawa6/peanuts-native) games, with a pop-up over the game when
you unlock one. An unofficial Android port of [TrophyNX](https://github.com/Imp3r1us/TrophyNX) by Imp3r1us: the same
rules engine and achievement lists, reading the saves Peanuts writes. Peanuts itself is not changed.

| Home | A game | Pop-ups |
|---|---|---|
| ![Home: points, completion ring, medals, latest unlocks, games](docs/screen-home.png) | ![A game: progress, medals by tier, filters, achievements](docs/screen-game.png) | ![The pop-up for each medal tier](docs/popups.png) |

*Screens from an Android 14 emulator.*

## How it works

```
Peanuts game ──writes──▶ /sdcard/PeanutsSaves/<TITLE ID>/…   (a save folder you pick in Peanuts)
                                   │  checked every 3 s (size + time of each file)
                                   ▼
                     WatcherService (foreground service)
                                   │  save unchanged for 1.5 s → read it
                                   ▼
             libtrophynx.so: TrophyNX rules engine (C++, unchanged)
                                   │  newly met achievements
                                   ▼
            Pop-up over the game (Display over other apps)
```

- **`external/TrophyNX`**: TrophyNX as a git submodule. Its engine (`rules.cpp`, `save_formats.cpp`, …) and its
  lists (`romfs/games/*.json`) are used as they are.
- **`engine/`**: the glue. A folder-based `SaveSource`, the unlock store (`unlocks.json`), the JNI bridge and
  `tnx_cli`, a desktop build of the same code for testing.
- **`app/`**: the Android app (Kotlin, no extra libraries): the watcher, the overlay, the home, game and settings
  screens, and the sounds.
- **`tools/make_sounds.py`**: synthesizes the sound effects (`app/src/main/res/raw/*.wav`) from sine partials, so the
  app ships no borrowed audio. Standard library only: `python3 tools/make_sounds.py`.

Peanuts writes each save through sibling folders (`<id>.work`, `.new`, `.old`, `_device`…). Only `<TITLE ID>` and
`<TITLE ID>_user_<uid>` folders count as saves (`engine/test/test_folder_names.cpp`).

## Setup on the device

1. Install the APK and open it. Allow **All files access**, **Display over other apps** and **Notifications**.
2. Tap **Create PeanutsSaves** (or pick or type any folder).
3. In Peanuts, for each game: game page › **Folders** › **Save folder** › **Pick…**. Make a folder named after the
   game's **title ID** inside `PeanutsSaves` (e.g. `PeanutsSaves/0100F2C0115B6000` for Tears of the Kingdom) and pick it.
   Peanuts asks before copying your current save there.
4. Tap **Start**. Saves already there are synced quietly (one notification). From then on, every new
   achievement pops up, with a chime for its medal tier, a moment after the game saves.
5. Optional: allow **Usage access** in Settings. The app then notices when a Peanuts game starts and re-reads the
   saves a few seconds in, so achievements you reset pop up over the game at launch.
6. Settings › **Try a pop-up** shows each medal tier with its sound.

### Starting over

A game's page has **Reset achievements…**, and Settings has **Reset all achievements…**. The unlocks are forgotten
(your save isn't touched). What the save has already earned unlocks again and pops up, either right away or the
next time the game starts (with usage access) or saves.

Encrypted saves (THEATRHYTHM and others) need their password file in `/sdcard/TrophyNX-Android/keys/`, as in
TrophyNX's `docs/encrypted-saves.md`. Your own lists go in `/sdcard/TrophyNX-Android/lists/` and override the built-in ones.

## What works and what doesn't

- ✅ Every **save-based** achievement in TrophyNX's lists (BOTW, TOTK, Mario Odyssey, Smash, MK8D, Hollow Knight,
  Hades, DELTARUNE, Kingdom Hearts… 78 lists).
- ❌ **Play-time / launch** achievements: they come from the Switch's own play log, which doesn't exist here.
- ❌ **Live memory** achievements: they read the running game's memory, which would mean changing Peanuts.
- ⏱ An achievement pops when the game **writes its save** (autosave, checkpoint, manual save), not the instant it is earned.

## Tested so far

On an Android 14 emulator (x86_64): the engine loads all 78 lists, finds the save folder, reads a BOTW save, and
when the save is replaced with a further one the watcher picks it up within seconds and shows the pop-ups
(3 → 11 of 33). A `<id>.work` sibling folder is ignored. Reset with "Pop up now" forgets the unlocks and re-unlocks
what the save holds, with pop-ups. Sounds and the launch re-check (usage access) are not yet tried on a device.

Debug builds take two test switches: `adb shell am start -n dev.tnxport.android/.MainActivity -e test_popup gold`
shows a pop-up, `--ez render_popup true` draws every tier's pop-up into the app's `files/popup_preview.png`. If a game doesn't unlock, `adb logcat -s tnx`
shows the engine's explanation (which files it looked for, each achievement's value).

## Building

```sh
git clone --recursive <this repo>        # or: git submodule update --init
./gradlew assembleDebug                  # needs the Android SDK, NDK 27.2.12479018 and CMake 3.22.1
```

Desktop test of the engine (no Android needed). It builds `tnx_cli`, makes TrophyNX's synthetic saves and checks
that they are read and that unlocks are kept:

```sh
engine/test/run_host_test.sh
```

`tnx_cli <lists dir> <data dir> <saves root>` scans a folder of `<TITLE ID>` save folders (add `-v` for the engine's
debug lines). Copy a real save off the phone and try it here first when a game doesn't unlock.

## License

GPL-2.0, as TrophyNX (whose code it includes). See `LICENSE`.
