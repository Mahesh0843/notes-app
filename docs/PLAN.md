# Notes app for Xiaomi Pad 7 + Focus Pen: design, architecture and plan

Working name: **PadNotes**. The build prompt that implements this plan is in [PROMPT.md](PROMPT.md).

## 1. Goal

A native Android handwriting app that feels like paper: open it, touch the pen to the glass, write.
Everything is stored on the tablet and works offline, with no account. Only the language file for the handwriting search is downloaded.

**Priorities, in order:** (1) pen feel, (2) never lose ink, (3) speed of finding notes, (4) everything else.

### In version 1

- Notebooks, pages, paper templates (blank, ruled, grid, dotted)
- Pen, highlighter, eraser, lasso (move, resize, recolour, copy, delete), undo/redo
- Palm rejection, two-finger pan and zoom
- PDF import and annotation; PDF and PNG export
- Search over titles and handwriting
- Backup to, and restore from, a single file

### Left out of version 1

Cloud sync, collaboration, audio recording, AI features, phone layout, iOS.
The data model leaves room for sync, but none of it should be built yet.

## 2. The hardware, and what it means for the app

| Fact | Consequence |
|---|---|
| 11.2" class, 3200 × 2136, 3:2, ~345 ppi [1] | Design landscape first, support portrait. A full-screen bitmap is ~27 MB, so limit the number cached. |
| Up to 144 Hz adaptive display [1] | 6.9 ms per frame at 144 Hz. HyperOS decides which apps get 144 Hz, so measure it. |
| Touch sampled at 240 Hz with the Focus Pen [1] | Several pen samples arrive per frame. Read *historical* points or curves turn into polygons. |
| Snapdragon 7+ Gen 3 [1] | Enough for GPU ink and on-device handwriting recognition. |
| 8192 pressure levels [2] | Android reports pressure as a float, normally 0–1. Apply a user-adjustable curve. |
| Focus Pen has 3 buttons: Focus, Primary, Secondary [3] | See the risk below. |
| Xiaomi's 3 ms latency applies to its own apps; third-party support "may vary" [4] | Do not promise 3 ms. Use front-buffered ink plus prediction, then measure. |

**Largest unknown: the pen buttons.** I found no Xiaomi documentation of what third-party apps receive
when a button is pressed. It could be a stylus button state, a key event, or nothing. Milestone 0
therefore builds a diagnostics screen and records real values from your pen before any button feature
is designed. No core action may depend on a button. The Focus Pen Pro has no buttons at all and uses
gestures instead [5], so the toolbar must always be sufficient.

## 3. Experience design

### Principles

1. **Ink first.** The editor is mostly page. Controls float and fade while the pen is down.
2. **Pen writes, fingers navigate.** No mode switch. Finger drawing is an opt-in setting.
3. **No save button.** Each finished stroke is saved automatically.
4. **Two taps maximum** to any tool, colour or width.

### Screens

**Library**

```
┌────────────┬──────────────────────────────────────────────┐
│ PadNotes   │  All notes               [Search]   [+ New]  │
│            │                                              │
│ All notes  │  ┌──────┐  ┌──────┐  ┌──────┐  ┌──────┐      │
│ Favourites │  │ page │  │ page │  │ page │  │ page │      │
│ Trash      │  │ thumb│  │ thumb│  │ thumb│  │ thumb│      │
│            │  └──────┘  └──────┘  └──────┘  └──────┘      │
│ FOLDERS    │  Physics   Meeting   Sketches  Tax PDF       │
│  College   │  Today     Yesterday 12 Dec    3 Dec         │
│  Work      │                                              │
└────────────┴──────────────────────────────────────────────┘
```

**Editor**

```
┌───────────────────────────────────────────────────────────┐
│ ‹  Physics                       ↶ ↷   Pages  Export  ⋮   │
│ ┌──┐                                                      │
│ │✒ │                                                      │
│ │🖍│                                                      │
│ │⌫ │                    page                              │
│ │⬚ │                                                      │
│ ├──┤                                                      │
│ │● │                                                      │
│ │● │                                                      │
│ │━ │                                              3 / 12  │
│ └──┘                                                      │
└───────────────────────────────────────────────────────────┘
```

The toolbar docks left or right, so it never sits under the writing hand. Tapping the selected tool
again opens its colour and width options. Other screens: page overview grid, search, settings, and
pen diagnostics.

### Input map

| Input | Action |
|---|---|
| Pen tip | Current tool |
| Pen hover, if reported | Small nib preview |
| Pen buttons | First: erase while held. Second: lasso while held. Any button can be changed in the settings |
| Pen on selected ink | Move it; on a corner of the frame, resize it |
| One finger | Pan, or draw if turned on in the settings |
| Two fingers | Pan and zoom |
| Two-finger tap / three-finger tap | Undo / redo |
| Palm while the pen is active | Ignored |

HyperOS has its own three-finger gestures (screenshot, for example), so redo also has a button and
the gesture can be turned off.

### Visual style

- Quiet neutral interface; the user's ink is the most saturated thing on screen.
- Light: background `#F4F3F0`, paper `#FFFFFF`, text `#1C1B1A`, accent `#2F5DA8`.
- Dark: background `#161616`, surface `#222120`, text `#ECEAE6`, accent `#9DBCF0`.
  Paper stays light by default, with dark paper as a per-notebook choice. Stored ink colours never change.
- Default inks: black `#1C1B1A`, blue `#1F4FA3`, red `#B3261E`, green `#2E6B3A`. Highlighters: yellow, green, pink.
- System font, 8 dp grid, touch targets at least 48 dp, content descriptions on every control.

## 4. Technology

| Area | Choice | Why |
|---|---|---|
| Platform | Native Kotlin | Web and cross-platform layers add latency and hide pen data |
| UI | Jetpack Compose, Material 3 | Current standard; handles resizable windows |
| Ink | `androidx.ink` 1.1.0-alpha14; move to 1.1.0 when stable | Google's library: low-latency wet ink, brushes, geometry, serialisation |
| Storage | Room (SQLite) | Transactions protect ink |
| Async / DI | Coroutines and Flow / Hilt | Conventional, testable |
| PDF | Platform `PdfRenderer` to show, `pdfbox-android` to write | The platform can only write new PDFs, where imported pages would become pictures |
| Handwriting to text | ML Kit Digital Ink Recognition | On-device; ~20 MB model per language, downloaded once [6] |
| SDK | `minSdk 33` | Android 13+ flags cancelled (palm) touches with `FLAG_CANCELED` [7] |

Stable versions on Google's Maven repository, checked 22 December 2026: `input-motionprediction` 1.0.1, Room 2.8.5, Compose BOM 2026.12.00,
`digital-ink-recognition` 19.0.0, Android Gradle Plugin 9.5.3. Two exceptions:

- **Ink is an alpha.** Stable 1.0.0 crashed in five of five emulator runs. When the page closes just after
  writing, it destroys its renderer while its own thread is still drawing. The 1.1.0 alphas wait for that.
- **Kotlin stays at 2.4.21** until Hilt can read code compiled by Kotlin 2.5.

Google's ink library is preferred over a hand-written OpenGL renderer because it already solves the
hardest part of this project. It also avoids Xiaomi-only APIs, so the app will run on other tablets.

## 5. Architecture

One Gradle module at first, split into packages. Split into modules only when build times demand it.

```
 ui/library   ui/editor   ui/search   ui/settings   ui/diagnostics
      │            │           │
      └────── ViewModels (StateFlow in, events out) ──────┐
                   │                                      │
              editor/  tools, undo history, selection     │
                   │                                      │
   ink/  wet layer, dry renderer, input routing           │
                   │                                      │
      data/  repositories ── Room ── file store ◄─────────┘
                   │
      pdf/   recognition/   backup/     (background work)
```

Rules: `ui` never touches Room; `data` never imports Compose; `editor` logic is plain Kotlin and unit-testable.

### Ink pipeline

```
Focus Pen → MotionEvent (with historical points)
   → InputRouter: stylus → tool | finger → pan/zoom | palm → ignored
   → WET LAYER   InProgressStrokes; low latency; drawn on top
   → pen up: stroke finished
        ├─► added to page state and DRY LAYER in the same frame (no flicker)
        ├─► pushed to undo history
        └─► queued to Room on a background thread
```

- **Wet layer:** only the stroke being drawn. Exactly one on screen.
- **Dry layer:** finished strokes, cached in a GPU image a quarter larger than the view on each side.
  During a pinch the image is scaled, then re-rendered sharply when the pinch ends. It is also redrawn when
  a move leaves its area. New strokes are drawn on top and folded in when the pen rests for a second.
- **Mask:** the wet layer is above everything, so it is masked at the toolbar and outside the paper.
- **Palm rule:** a finger that lands while the pen is down, or within 300 ms of it touching or hovering,
  is ignored until lifted. If a palm moved the page just before the pen landed, that move is undone.
- **Culling:** skip strokes whose bounds are outside the viewport.
- **Coordinates:** stored in page units, never screen pixels, so zoom and rotation lose nothing.
- **Cancelled strokes:** `ACTION_CANCEL` or `FLAG_CANCELED` removes the wet stroke and saves nothing.

### Painting

The art studio and Play share one engine in `paint/`. It is separate from note ink: notes are strokes that can be
selected and recoloured, paintings are pixels on layers.

- **Layers** are 2304 × 1536 pixels in tiles of 256. A tile never changes once it is part of a picture. So undo is a
  list of earlier pictures that costs only the tiles that were painted, and saving can run in the background.
- **Brushes** are data (`PaintBrush`): a tip, spacing, scatter, grain and where the colour comes from. `Painter` puts
  marks into a buffer, which is mixed into the layer when the pen lifts. The preview uses the same steps.
- **Characters** (`Figure`, `Characters`) are shapes from back to front, each with a colour and the step in which it is
  drawn. The same shapes give the lesson, the page to colour in and the example. They are original: this repository is
  public, so it holds no characters that belong to somebody else.
- **Outlines** around a drawing (`CrazyOutline`) are computed from how far each pixel is from the paint. An area that is
  closed off by lines, such as a face, counts as painted.
- **Files**: a folder for each painting with one PNG for every layer, a description, a preview and time-lapse frames.
  Changed layers get new files and the description is replaced last, so a crash never leaves a mixture.
- **Time-lapse**: a small picture after each step, at most 400. When there are more, every second one is dropped.
- Paint is drawn by a normal view, not by the low-latency layer that notes use, as that one cannot draw these brushes.

### Data model

```
Folder    id, name, createdAt, updatedAt
Notebook  id, folderId?, title, favorite, lastPageId?, createdAt, updatedAt, deletedAt?
Page      id, notebookId, position, width, height, template, createdAt, updatedAt, deletedAt?
          pdfAssetId?, pdfPageIndex?
Stroke    id, pageId, zOrder, brushFamily, colorArgb, size, epsilon,
          points BLOB, minX, minY, maxX, maxY, formatVersion, createdAt
Asset     id, sha256, mimeType, fileName, byteSize, createdAt
PageText  pageId, reader, sourceUpdatedAt
TextLine  id, pageId, inkKey, text, searchable, left, top, right, bottom
```

- IDs are UUIDs. Deleted notebooks and pages go to the trash and stay there until you erase them. Deleting a
  folder keeps its notebooks.
- One row per stroke: saving is a small insert, not a rewrite of the page.
- `formatVersion` allows the ink encoding to change without breaking old notes.
- Room migrations are always written and tested. Destructive migration is forbidden.

### Never losing ink

- Each finished stroke is written promptly; pending writes are flushed in `onStop`.
- SQLite write-ahead logging is on. A crash can lose at most the stroke being drawn and any write still queued.
- Undo history is a list of commands (add, remove, transform, restyle) applied to both memory and database.
- Backup is one `.padnotes` zip: a consistent database snapshot, assets, and a manifest with checksums.
  Restore validates everything before replacing any data.

## 6. Milestones

Each one ends with something you can install and try. Do not start one until the previous passes on the tablet.

| # | Deliverable | Done when |
|---|---|---|
| **0** | App skeleton, CI build, **pen diagnostics screen** | On your tablet, you have recorded pressure, tilt, hover, buttons, eraser and refresh rate |
| **1** | One page: pen, highlighter, palm rejection, zoom | You write half a page with your palm resting and get no stray marks, gaps or flicker |
| **2** | Saving, stroke eraser, undo/redo | Force-stopping the app right after writing keeps the finished strokes |
| **3** | Library, notebooks, pages, templates, trash | 50 notebooks scroll smoothly; a deleted notebook can be restored |
| **4** | Lasso, pen button mapping, pressure setting, optional finger drawing | Selections move and undo correctly; buttons do what milestone 0 showed is possible |
| **5** | PDF import, annotation and export | A 100-page PDF opens without running out of memory; exported ink lines up in another reader |
| **6** | Handwriting search | Works in airplane mode after the model download |
| **7** | Backup, restore, accessibility, polish | A backup restored on a clean install matches the original |

Milestones 0–2 decide whether the app is worth using. Milestones 0–3 are already a usable notebook.

**Open from milestone 0:** no pen report from the real tablet has been recorded yet. Milestone 4 was therefore
built without assuming how the Focus Pen reports its buttons, and its pressure levels are not tuned to the
real pen. Both must be checked on the tablet.

**Found in milestone 1:** the ink library's standard pen (1.0.0) widens only above 80% pressure. A pen that
follows the whole range needs a custom brush. Milestone 4 adds these.

**Found in milestone 2:**

- The ink library stores positions rounded to 1/8192 of the stroke's size: at most 0.1 page units on a line
  across the whole page, far less in handwriting.
- Its rotated-rectangle hit test misses strokes when the rectangle points exactly down, so the eraser uses
  triangles instead.

**Decided in milestone 3:**

- A damaged database file is moved aside and reported, never deleted (Android's default is to delete it).
- Covers are pictures of the first page, so there is no cover colour. Folders are not nested.
- Dark paper is left for later, as it needs an answer for black ink. Search comes with milestone 6.

**Decided in milestone 4:**

- Each pressure level is a brush of its own, stored by name with every stroke. The levels must never be
  retuned, as that would change old notes; a new level gets a new name.
- Buttons are read both as button states and as keys. The standard stylus buttons work at once. Any other
  is learned by pressing it once in the settings, as it could also be a key on a keyboard.
- Moving or resizing calculates strokes anew from the pen input instead of storing a transformation, so
  eraser, lasso, saving and export need no special handling. Only uniform resizing is possible.
- A selection stays until the pen touches elsewhere, whatever the tool, so that a held lasso button can be
  released before dragging.
- The gesture for undo and redo can be turned off, as planned.

**Decided in milestone 5:**

- A PDF becomes a notebook of its own. The file is copied into the app once, named after its checksum, and
  deleted when its last page is erased. Its pages can be reordered, trashed, and mixed with empty ones.
- Every imported page gets the area of an A4 page in page units, so pens are equally thick on all of them.
- On screen a page is one picture of moderate size, plus the visible part in full sharpness once the page
  rests. Memory therefore depends neither on the zoom nor on the number of pages.
- Exported ink is the stroke outline as a filled path. Android draws ink with meshes, which a PDF cannot
  hold; these are the outlines the ink library itself uses where meshes are missing.
- Pages that were left out are emptied in the exported file, together with bookmarks, forms and the
  structure tree, as these could still carry their content.
- A password is asked for once. The stored copy has none, but keeps the author's other restrictions.

**Decided in milestone 6:**

- The recognition reads one line at a time, so the app finds the lines itself (`InkLines.kt`). Frames, underlines,
  drawings and the highlighter are left out.
- Up to five readings of each line are stored and searched, as the right word is often the second guess. They are
  compared as parts of words, not with a full-text index, which only finds whole words or their beginnings.
- A page is read three seconds after the last change, in a thread that gives way to everything else. Lines whose
  strokes did not change are not read again. All of it can be made anew, so it is never shown as if it were the note.
- It is off until the user turns it on, because it downloads from Google and Google's library sends statistics. Until
  then the library is not even started.
- One language at a time. Languages written from the right are not offered, as words are put in order from the left.
- The printed text of PDFs is not searched yet.

## 7. Performance targets

These are goals to measure on the tablet, not measured results.

| Measure | Target |
|---|---|
| Pen-to-ink latency | No visible gap at normal writing speed; film at 240 fps to compare with Mi Canvas |
| Frames while writing | 95% within the display's current frame time |
| Open a 2,000-stroke page | Under 300 ms |
| Cold start to library | Under 1 s |
| Memory with a 100-page PDF | Under 400 MB |

## 8. Risks

| Risk | Response |
|---|---|
| Pen buttons not visible to third-party apps | Checked with *Find a pen button* in the settings; the toolbar covers everything |
| Latency worse than Xiaomi's own apps | Test in milestone 1, before building features; try motion prediction and refresh-rate requests |
| Ink may not draw correctly to a PDF canvas, since its renderer can use GPU meshes | Test early in milestone 5; fall back to stroke outlines as paths, then to a 300 dpi image |
| HyperOS stops background work | Save in the foreground; treat recognition as resumable |
| Recognition is poor for some handwriting | Search titles too; never replace ink with recognised text |
| Emulator hides pen problems | An emulator cannot validate pen feel. Every milestone needs a check on the real tablet |

## Sources

1. [Xiaomi Pad 7 specs](https://www.mi.com/in/product/xiaomi-pad-7/specs/)
2. [Xiaomi Pad 7 product page](https://www.mi.com/om/product/xiaomi-pad-7/) lists 8192 levels in its accessories section; I read that as the pen's figure
3. [Focus Pen FAQ](https://www.mi.com/global/support/faq/details/KA-630877/)
4. [Focus Pen product page](https://www.mi.com/global/product/xiaomi-focus-pen/)
5. [Focus Pen Pro product page](https://www.mi.com/global/product/xiaomi-focus-pen-pro/)
6. [ML Kit Digital Ink Recognition](https://developers.google.com/ml-kit/vision/digital-ink-recognition/android)
7. [Android: advanced stylus features](https://developer.android.com/develop/ui/compose/touch-input/stylus-input/advanced-stylus-features)

These were read through search results rather than page by page. Items 1–5 are Xiaomi's own claims.
