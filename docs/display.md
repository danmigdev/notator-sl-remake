# Monochrome display verification

The target for the default display is an exact match to the original. **No complete screen has passed yet.** The [first emulator check](emulator.md) compares three full frames from a modified 3.0 archive. All manual references are one-based PDF pages.

The development canvas uses 640 × 400 logical pixels. The three archived views share these dimensions. Retail geometry still needs confirmation. A page scan includes resampling and print artifacts. Its pixels cannot serve as a full-screen reference.

## Inventory and capture checklist

Use an unmodified starting configuration and a blank project. Record the application version, emulator version and display configuration. Save the original lossless framebuffer without window decorations, interpolation, aspect correction, filters, or cropping. Record the cursor position and capture instant separately. Repeat each case after a fresh start.

| Screen or state | Manual evidence | Emulator actions to record | Unverified details |
| --- | --- | --- | --- |
| Main page | 19, 22–23, 30, 40–43, 108 | Start with pattern 1, track 1 and transport stopped. Capture the untouched page. | Full geometry, menu headings, dither, font metrics, FREE value, unused space |
| Information bar | 22, 29–33, 108 | Change tempo, display format, signature and each counter column individually. | Digit widths, resolution labels, precision, reset hit regions |
| Track and status | 40–54 | Initialize a track, select a second track, then return, hide and solo. Change channel, velocity and loop one at a time. | Meter and filter indicators, inversion, inactive fields, right-edge parameter positioning |
| Arrange list | 28–29, 32, 36–39 | Add adjacent and concurrent entries, select the second and enable arrange. | Column and chain geometry, names, selection and footer. Chapter 20 is missing. |
| Locators and transport | 24–25, 35–39, 57 | Set the right locator at bar 5, enable cycle, start, pause and stop twice. Capture the same counter values. | Selected controls, numeric hotspots, recording inversion and clock precision |
| Event list | 73–90, 94, 98 | Enter an initialized track with E, insert one note and one controller, change selection and drag the divider. | Original event filters, velocity bars, row height, scroll and selection behavior |
| Score and partbox | 93–108, 113–118, 130 | Enable score display. Capture blank staff, open partbox, place middle C and select the note. | Symbol outlines, partbox order, beaming, spacing, cursor shapes and default voices |
| Matrix and Hyper Edit | 73–75, 147 | Record K and J separately on a track with one synthetic event. | Full Matrix and Hyper Edit chapters are missing. The horizontal roll is provisional. Hyper Edit is pending. |
| Menus and pointers | 24–27, 99, 146–148 | Hover over each original menu, then move to each item. Capture arrow, cross and drag hand at documented positions. | Menu spacing, item order, disabled marks, pointer glyphs and shortcuts |
| Dialogs | 24, 33, 41–45, 54, 104–105, 114, 139 | Capture track naming, resolution confirmation, parameter and attributes dialogs with active and inactive fields. | Window borders, default actions, typography, focus, selection and pointer positions |
| File selector and errors | 23, 34, 41, 45 | Open the file selector, cancel, then record a recoverable error with synthetic input. | Original selector and warning layouts. Desktop file operations use Swing. |

Repeat with a stable mouse position in a blank region, and separately with the pointer over an active control. Distinguish application-drawn cursors from emulator overlays. Record uncertainties instead of discarding pixels. Use the supplied manual and direct Atari ST emulator observations for original behavior. Label modified editions separately.

## Check a frame locally

Keep private captures in the ignored `references/` folder. Build the JAR first. The initial checker handles blank `main`, `score` and `matrix` views. Select an equivalent state in the original before comparing. Run from the repository root with fresh output filenames.

```sh
java -jar target/notator-sl-remake.jar --capture main target/remake-main.png
java -jar target/notator-sl-remake.jar --compare main references/main.png target/main-diff.png
```

The comparison checks all logical pixels, rejects different dimensions and returns a failing exit status for a mismatch. The difference image shows mismatched pixels in white. Existing output files are never replaced. A successful self-comparison verifies only the checker. A capture showing a pointer or a different default state can still fail. The checker has no masks, color tolerances or automatic alignment.

## Wide mode and zoom

The default width stays fixed. **Desk → Wide layout** expands the arrangement, track names and horizontal editing space while preserving the original logical height and control sizes. **Fit window** keeps the original aspect ratio. Fixed presentation sizes of 100%, 150%, 200%, 300% and 400% use nearest-neighbor sampling. Prefer integer sizes for regular pixel widths. Scroll bars appear when the canvas exceeds the window.

The application uses a one-bit surface for the main and edit pages, menus, counters and controls. The same transform maps pointer input back to logical pixels. Startup forms, file selectors and notices currently use Swing with scaled typography constrained by desktop space. Their borders, icons, native pointer and OS scrollbars are provisional. Full zoom coverage of desktop chrome is tracked under [#44](https://github.com/danmigdev/notator-sl-remake/issues/44).

Keep baseline comparison, wide-mode usability and scaling checks separate. For each tested OS, record the JDK, screen scale, application zoom, viewport dimensions, reference name, differences and any unverified states. The release comparison in [#45](https://github.com/danmigdev/notator-sl-remake/issues/45) requires zero differing pixels for all baseline states.
