# PadNotes

A handwriting notes app for the Xiaomi Pad 7 and Xiaomi Focus Pen.
Design and milestones: [docs/PLAN.md](docs/PLAN.md). Build prompts: [docs/PROMPT.md](docs/PROMPT.md).

**Status: milestone 0.** The app has a pen diagnostics screen. It does not take notes yet.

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

Each GitHub build is signed with a new temporary key. If Android says the app conflicts with an existing
package, uninstall PadNotes first. Nothing is stored yet, so nothing is lost.

## Pen test checklist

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

UI tests save screenshots to `app/build/screenshots`. They use synthetic pen events, so they check that
readings are displayed correctly, not how the real pen behaves.
