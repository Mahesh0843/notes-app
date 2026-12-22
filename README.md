# PadNotes

A handwriting notes app for the Xiaomi Pad 7 and Xiaomi Focus Pen.
Design and milestones: [docs/PLAN.md](docs/PLAN.md). Build prompts: [docs/PROMPT.md](docs/PROMPT.md).

**Status: milestone 3.** A library with notebooks, folders, favourites and a trash. Notebooks have any number
of pages on blank, ruled, grid or dotted paper. Pen, highlighter, eraser, undo and redo, palm rejection and
zoom work as before, and every stroke is saved when the pen lifts.

## Get the APK

- **From GitHub:** open the repository's *Actions* tab, choose the latest successful *Android* run, and
  download `padnotes-debug-apk`. It is a zip; unzip it to get `app-debug.apk`.
- **Build it yourself:** needs JDK 21 and the Android SDK (Android Studio installs both).

  ```bash
  ./gradlew assembleDebug
  ```

  The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Install on the tablet

Menu names can differ slightly between HyperOS versions.

**Without a computer:** download and unzip the APK on the tablet, tap it in the Files app, and allow that
app to install unknown apps when asked.

**With USB:**

1. *Settings > About tablet*: tap the *OS version* row seven times to enable developer options.
2. *Settings > Additional settings > Developer options*: turn on *USB debugging*. If installing is
   refused later, also turn on *Install via USB*, which may ask you to sign in to a Xiaomi account.
3. Connect the tablet, accept the prompt on its screen, then run:

   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

### Updating without losing notes

Android only updates an app when the new APK is signed with the same key. Otherwise you must uninstall
first, and **uninstalling erases your notes**. GitHub builds use a permanent key if the repository has an
Actions secret named `DEBUG_KEYSTORE_BASE64`. Without it, every build gets a new key and the run shows a
warning. The secret is an Android debug keystore, encoded as base64. Never commit it: this repository is
public, and anyone with the key could sign an app that replaces yours.

## Library checklist (milestone 3)

1. If you had version 0.3.0 with the same signing key, install over it. Your page must be in a notebook
   called *My notes*, with all its ink.
2. Create a notebook, write on it, add pages with **+**, and turn pages with the arrows. Try turning a page
   the moment you lift the pen: the last stroke must be there when you return.
3. Move a notebook to the trash, then restore it from **Trash**. Do the same with a single page.
4. Create many notebooks and scroll the library quickly. Watch for stutter.
5. Try each kind of paper (*⋮ > Paper*). Tell me if the lines are too faint, too strong or too close.

## Saving checklist (milestone 2)

1. Write a line and force-stop PadNotes straight after lifting the pen (*Settings > Apps > PadNotes >
   Force stop*, or swipe it away from recent apps). Reopen it: the line must be there.
2. Write a page, restart the tablet, and open the page again.
3. Choose the eraser and swipe across some words. Whole strokes disappear. If your pen has an eraser end,
   try that too.
4. Tap **Undo** and **Redo**, then try a two-finger tap (undo) and a three-finger tap (redo). Tell me if
   resting your hand ever triggers one.
5. Clear the page, then undo it.

## Writing checklist (milestone 1)

Open PadNotes and create a notebook.

1. Write half a page normally with your palm resting on the glass. Look for stray marks, gaps in lines,
   and the page shifting under your hand.
2. Watch the moment the pen lifts. The line should not flicker, jump or change thickness.
3. Write quickly, dot some i's and cross some t's. Every short stroke should appear.
4. Compare the lag behind the pen tip with Mi Canvas. Filming both at 240 fps gives the best answer.
5. Press lightly, then hard. See the note on pressure below.
6. Highlight over your writing, crossing your own highlight. It should not get darker where it crosses.
7. Pinch to zoom in, write small, zoom out. Ink should be sharp shortly after each pinch.
8. Move the page with one finger right after writing. Touches within 0.3 s of the pen are taken for a palm.
9. Zoom in and draw a line under the toolbar and off the edge of the paper. No ink should show there.
10. Rotate the tablet. The page and ink should stay.

The standard pen only gets wider in the top fifth of the pressure range. A pressure setting comes in
milestone 4; say if you want it sooner.

## Pen diagnostics checklist (milestone 0)

Connect the Focus Pen, open PadNotes, tap **Open pen diagnostics**, then **Clear**.

1. Write a few words normally in the white area.
2. Draw one line from the lightest to the hardest pressure you can.
3. Draw a line with the pen upright, then one with it tilted far over.
4. Hold the tip just above the glass for two seconds without touching, and move it around.
5. Press each of the three pen buttons once with the pen **away** from the screen.
6. Press each button once while **hovering** close to the glass.
7. Hold each button while **drawing** a line.
8. Double-press, then long-press, each button.
9. Rest your palm on the white area and write a sentence.
10. Draw fast circles for at least three seconds.
11. Tap **Copy report** and paste the text into the chat with Claude.

Also note anything the tablet did by itself, such as opening a menu, taking a screenshot or showing a
laser pointer. That means HyperOS used the button, and the app may never see it. If you use a keyboard while this
screen is open, the keys you press appear in the report, so do not type anything private.

## Development

```bash
./gradlew lintDebug testDebugUnitTest
```

These draw real ink strokes on your computer (Linux x86-64 only, where the ink library has a desktop build)
and save screenshots to `app/build/screenshots`.

```bash
./gradlew tabletDebugAndroidTest
```

This writes on an emulated tablet and needs hardware virtualisation. GitHub runs it on every push and
keeps the screenshots in the `pen-tests` artifact. All tests use synthetic pen events, so they check that
ink is drawn and kept, not how the real pen feels.
