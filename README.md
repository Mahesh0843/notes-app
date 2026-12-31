# PadNotes

A handwriting notes app for the Xiaomi Pad 7 and Xiaomi Focus Pen.
Design and milestones: [docs/PLAN.md](docs/PLAN.md). Build prompts: [docs/PROMPT.md](docs/PROMPT.md).

**Status: milestone 6.** Handwriting and titles can be searched. PDFs can be imported, written on and exported, and notes can be shared as PDF or
picture. A library with notebooks, folders, favourites and a trash. Notebooks have any number
of pages on blank, ruled, grid or dotted paper. Pen, highlighter, eraser and lasso, undo and redo, palm
rejection and zoom. Settings for pen pressure, pen buttons and finger drawing. Every stroke is saved when the
pen lifts.
**Learn to draw** turns a photo into an outline to draw over, and teaches twenty-one drawings step by step, from an apple
to superheroes and anime portraits.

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

## Heroes and crazy pens checklist (0.10.0 and 0.11.0)

1. **Learn to draw** > *New drawing*: under *Heroes and anime* are thirteen lessons, such as *Gecko, the night climber*. New in
   0.11.0: *Jelly*, *Baron Cactus*, *Zip, the hummingbird*, *Owl ninja*, *Cloud dragon* and *Sky pilot*.
   Tap *Example* to see the finished picture in colour.
2. **Play** > *New painting*: twelve of the characters are also there to colour in. Choose the paint tool (🎨) and try *Action
   burst* behind a hero, and *Lava*, *Hologram* or *Galaxy* on a costume.
3. Draw something, then use *⋮ > Crazy outline*, or 🤯 in Play, before you fill the background. Tell me if it takes longer than about a second.
4. **Art studio** > *Brushes*: try the group *Comic and manga*, then *Fire*, *Galaxy*, *Candy cane*, *Rainbow snake 3D* and
   *3D glasses*. Press lightly and hard with *Comic ink*. Tell me if any of them lags behind the pen.
5. Open the colours and try the palettes, such as *Neon*, *Hero* and *Anime*.
6. In the studio, *⋮ > Effects* has *Pop art*, *Heat vision* and *Swirl*.

All characters were made for this app.

## Search checklist (milestone 6)

1. Tap the magnifier in the library, choose your language and tap **Turn on**. This downloads about 20 MB from
   Google, once. A new version of the app keeps it.
2. Wait until all pages have been read, then search for words you know are in your notes. Tap a page: the line is
   marked in yellow until the pen touches the paper.
3. Turn on airplane mode, write a new line, go back, and search for it after a few seconds.
4. Tell me which words are not found, and whether you print or join your letters.

Only handwriting and notebook titles are searched, not the printed text of a PDF. Your notes are read on the tablet.
Google states that its library sends technical statistics, such as the tablet model and the chosen language. As long as
the search for handwriting is turned off, the library is not started.

## PDF checklist (milestone 5)

1. Tap **Import PDF** in the library, or choose PadNotes when opening or sharing a PDF in another app. It
   becomes a notebook. Use a long one, of 100 pages or more, and leaf through it.
2. Zoom in on small print. It is soft for a moment and must then become sharp. Tell me if that takes too long.
3. Write in the margin, underline a word, highlight a line. Add an empty page between two pages with **+**.
4. Choose *⋮ > Share or save*, then *All pages as a PDF* and *Share* or *Save*. Open the result in another
   app or on a computer: the ink must be exactly where you wrote it, and the text can still be selected.
5. Do the same with *This page as a picture*.
6. Import a PDF with a password, such as a bank statement. PadNotes stores its copy without the password.

A PDF that was digitally signed loses the validity of its signature when it is exported with ink.

## Learn to draw checklist (0.9.0)

**Learn to draw** (button at the bottom left of the home screen)

1. *New drawing* > *Outline of a photo*. Choose a photo with one clear subject. Its outline appears in blue: draw
   over it. Try *Simple*, *Normal* and *Detailed*, and fade the outline with the *Lines* slider.
2. Do the same with a picture that is already a drawing. Each of its lines must become one line, not two.
3. Tap the eye to hide the outline, and *Example* to see the photo beside your drawing.
4. *New drawing* > *Cat*. Follow the steps with *Next*. The new lines are blue, earlier ones are grey, and dashed
   ones are only a help that is erased at the end.
5. Leave in the middle of a lesson and return: it must be at the same step.
6. *More* > *Save picture to Gallery*. Only your own drawing may be in it, not the lines to follow.

Photos are outlined on the tablet and never leave it.

## Painting checklist (0.6.0)

**Art studio** (button at the bottom left of the home screen)

1. Paint with the pen. Tap the brush button again to choose another of the 22 brushes. Fingers move and zoom.
2. Choose *Symmetry* > *Kaleidoscope* and paint anything with *Rainbow neon*.
3. Open *Layers*, add one, and try *Blend mode* and *Paint only over existing paint*.
4. Try *Smudge*, *Fill* with a pattern, *Shape* > *Ellipse*, and *Steady hand* at 100%.
5. *More*: add a photo, move it with the pen, turn and resize it with two fingers, then try *Effects*.
6. *More* > *Save time-lapse video*, then look in Gallery.

**Play** (for the child inside)

1. Start a mandala, or choose *A photo to colour in*.
2. Paint with several fingers at once and listen. The note button switches the sound off.
3. Try the dice, the thought bubble, the butterfly and *Ta-da!*.

The pen buttons work here as well. The button that holds the lasso in notebooks picks a colour here.
Paintings are stored on the tablet only. **Uninstalling the app erases them**, so save finished ones to Gallery.

## Lasso, pressure and buttons checklist (milestone 4)

1. Open a page written with an earlier version. It must look exactly as before.
2. Choose the lasso, draw a loop around a word, and drag the word. Drag a corner of the frame to resize it.
   A tap with the lasso selects a single stroke. Undo each step.
3. Change the colour of the selection. Copy it, turn to another page, and tap **Paste** in the toolbar.
4. Select half a page of writing and drag it. Tell me if it stutters.
5. In *Settings > Pen pressure*, try each level with light and hard strokes. Tell me which one feels right,
   and whether your normal writing comes out too thin or too thick.
6. In the editor, hold each pen button while writing. The first should erase and the second should lasso.
   If one does nothing, open *Settings > Find a pen button* and press it. If it is not found, please send a
   report from the pen diagnostics below.
7. Turn on *Settings > Draw with one finger* and write with a finger. Two fingers must still move the page.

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
5. Press lightly, then hard. The line should get wider.
6. Highlight over your writing, crossing your own highlight. It should not get darker where it crosses.
7. Pinch to zoom in, write small, zoom out. Ink should be sharp shortly after each pinch.
8. Move the page with one finger right after writing. Touches within 0.3 s of the pen are taken for a palm.
9. Zoom in and draw a line under the toolbar and off the edge of the paper. No ink should show there.
10. Rotate the tablet. The page and ink should stay.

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
