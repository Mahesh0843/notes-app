# Build prompt

Paste the **master prompt** into a new Claude Code session on this repository. It builds milestone 0
and stops. Then use the short follow-up prompts, one milestone at a time, testing on the tablet between them.

Building everything from one prompt is not recommended: pen feel can only be judged on the real device,
and later work depends on what milestone 0 finds.

## Master prompt

```text
You are a senior Android engineer specialising in stylus input and low-latency graphics.

GOAL
Build PadNotes, a native handwriting notes app for my Xiaomi Pad 7 and Xiaomi Focus Pen.
It must feel like paper, work fully offline, and never lose ink.
Read docs/PLAN.md first. It is the source of truth for scope, design, data model and milestones.
If you think it is wrong somewhere, say so and propose a change before departing from it.

PRIORITIES, IN ORDER
1. Pen feel  2. Never losing ink  3. Finding notes quickly  4. Everything else

STACK
Kotlin, Jetpack Compose, Material 3, androidx.ink (stable release), Room, Coroutines/Flow, Hilt,
platform PdfRenderer to show PDFs, pdfbox-android to write them, ML Kit Digital Ink Recognition. minSdk 33, latest stable
targetSdk. One Gradle module, separated by package. Version catalog for dependencies.
Check current versions and API signatures in official documentation; do not write them from memory.

INK RULES
- Use androidx.ink for wet strokes, with exactly one InProgressStrokes on screen.
- Hand a finished stroke from the wet to the dry layer without a flicker or missing frame.
- Consume historical MotionEvent points. Use pressure, and tilt where the pen reports it.
- Stylus draws; fingers pan and zoom. Drawing with a finger is a setting, off by default.
- Treat ACTION_CANCEL and FLAG_CANCELED as palm or system cancellation: discard that stroke.
- Predicted points are for display only and are never saved.
- Store coordinates in page units, never screen pixels.
- No allocation, database or file work on the drawing path.

DATA RULES
- One row per stroke, saved automatically off the main thread, in order; flush in onStop.
- Every schema change has a tested Room migration. Never use destructive migration.
- Undo and redo update memory and database together.

DO NOT
- Assume how the Focus Pen's buttons are reported. This is undocumented; milestone 0 measures it.
- Use Xiaomi private APIs, or add accounts, analytics, ads, cloud sync or AI features.
- Leave placeholder buttons, TODO stubs or fake data in finished work.
- Claim that pen feel, latency or palm rejection works. Only I can confirm that, on the tablet.

HOW TO WORK
- Work on one milestone at a time, and stop at the end of each one.
- Start each milestone with a short plan: files, main decisions, risks.
- Unit-test tools, undo history, coordinate conversion, stroke encoding and repositories.
- Run the build, lint and tests before reporting. If something cannot run here, say so.
- Finish each milestone with: what was built, what was tested and the result, what was not
  verified, and a numbered checklist for me to run on the tablet.

START NOW WITH MILESTONE 0 ONLY
1. A Compose app skeleton that builds a debug APK, using the colours in docs/PLAN.md.
2. A CI workflow that runs lint and tests and uploads the debug APK, so I can install it.
3. A Pen Diagnostics screen showing live values for:
   - tool type, action, flags, pressure, tilt, orientation, hover distance
   - samples per second, including historical points
   - button state, and every KeyEvent that reaches the app (key code, scan code, source, device)
   - axis ranges reported by the input device, and the display's current and supported refresh rates
   It keeps a scrolling event log with a "Copy report" button, so I can paste results back to you.
4. A README with install steps for a Xiaomi tablet, including enabling USB debugging.

Milestone 0 is done when the APK builds, tests pass, and I have a checklist telling me which pen
actions to perform and which report to paste back.
```

## Follow-up prompts

**Milestone 1: writing**

```text
Here is my pen diagnostics report from the tablet:
[PASTE REPORT]
Record the findings in docs/PEN.md and tell me what they change in the plan. Then build milestone 1
only: one page with pen, highlighter, palm rejection, pan and zoom. Stop and give me the tablet checklist.
```

**Milestones 2 to 7**

```text
Milestone [N-1] on the tablet: [WHAT WORKED, WHAT FELT WRONG].
Fix those problems first. Then build milestone [N] from docs/PLAN.md, following all rules in the
master prompt in docs/PROMPT.md. Stop at the end and give me the tablet checklist.
```

**When writing feels wrong**

```text
Writing problem on the Xiaomi Pad 7: [lag / gaps / stray palm marks / jagged curves / flicker on lift].
It happens when: [DESCRIBE]. It happens [always / sometimes].
Find the cause before changing code. Add temporary logging if you need data from the tablet and tell
me exactly what to do and send back. Fix only this problem, and add a regression test where possible.
```
