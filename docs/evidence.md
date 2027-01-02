# Behavioral verification

Original behavior has two permitted sources in this project. The first is a supplied Notator SL manual. The second is direct observation through the user interface of the original application running in an Atari ST emulator. Cite the source when interpreting a feature. Modern implementation choices may be tested in their own right. They cannot establish original behavior.

## Reference coverage

The reference is the supplied 149-page PDF of the version 3 manual. Page numbers below are one-based PDF indices. Pages 1–15 are the table of contents. Pages 16–145 cover chapters 1–12, with omissions. PDF page 38 reports missing printed pages 63–64. Pages 146–149 contain shortcut charts. Detailed text for chapters 13–29 and the appendix is unavailable here. A heading or cross-reference identifies a topic for investigation.

The [first emulator session](emulator.md) records the main page, track creation, score, event list and Matrix from a modified Notator 3.0 edition. These observations remain provisional. There has been no examination of executable internals or native file layouts. No original application, manual, or user song is distributed here.

## Documented behavior and tests

| PDF pages | Observable rule | Automated checks |
| --- | --- | --- |
| 28–29 | Choose any of 99 patterns with 16 tracks. Four independent arrange chains can reference the same pattern. | SongTest and MidiTest |
| 29–34 | At 192 PPQ, tick 288 shows `1 2 3 1` while a length of 3456 shows `4 2 0 0`. The higher resolution doubles the ticks. | SongTest |
| 36–39 | Start uses the left cycle locator, otherwise the selected arrangement entry rounded down to a bar or the first bar. A second Stop rewinds. The right locator is excluded. | TransportTest with a virtual receiver |
| 40–49 | Channel override, transpose, velocity offset, hide, solo, delay and track loops leave source data intact. Quantized positions are visible. | MidiTest |
| 65–67, 78–83 | Keep note durations with note onsets, show pitch 60 as C3, order chords lowest first and constrain edited lengths before a repeat. | SongTest and MidiTest |
| 73–74, 87–88, 93–101 | Shared data for list and graphic editors. A sixteenth is 48 ticks at 192 PPQ with a default gate of 47. Drag to move and Shift-drag to copy. | NoteCanvasTest and SongTest |
| 34, 38, 41, 45 | Projects remember resolution and locator information. The manual mentions .SON, .PAT and AUTOLOAD.SON. | Native layouts are unknown. ProjectFilesTest covers only the modern .nsl format. |

## Modern choices and remaining questions

- Use Java Sound, Swing and a desktop file chooser. Use an independent JSON project format. Use Standard MIDI Files as a lossy interchange option. These choices do not establish original file compatibility.
- One constant tempo and a meter with quarter-note beats apply to the song. The first version uses up to 2,048 bars. Negative positions and pre-roll still require implementation.
- Snap note starts to the nearest grid point, breaking ties toward the later point. Apply delay afterward. Drop pitches outside MIDI range. A track loop repeats within the rendered interval. An arrangement entry cuts any remaining notes at its end. These exact boundary rules require further evidence.
- The horizontal piano roll, simplified treble staff, click-to-add and right-click deletion are desktop interaction choices. Full engraving and the original Matrix, Hyper Edit and printing workflows remain open.
- Additional MIDI types, extended arrange commands, meter maps, quantize algorithms, sync, peripherals and native file operations are tracked in the [milestones](https://github.com/danmigdev/notator-sl-remake/milestones). Defer behavior when evidence is insufficient.

## Recording

PDF pp. 22, 36–38, 57–59 and 65 describe one bar of count-in, monitoring, recording into one track, replacing or merging its contents, Drop without a transport restart and two MIDI release encodings. RecordingTest and MidiTakeTest exercise these with simulated input and a Java Sound clock. The current build limits recording to one pattern with Arrange and Cycle off. M3.3 and M5.2 track additional modes.

The Java implementation samples the sequencer tick on input. It applies channel, transposition and velocity parameters to monitored output, preserving incoming values for editing. A dedicated playback track sends metronome clicks using percussion channel 10, key 37. The click track is never added to the saved song. The count-in can be set to zero through four bars. Events wholly before tick zero are omitted. Notes spanning that boundary start at zero. This differs from the original support for stored upbeats.

The current take holds up to 250,000 events and 2,048 pending notes. Stop or a reported port disconnect releases those notes and the monitored sustain pedal. Driver behavior on physical unplug is unverified. A take is one undoable change. Pending input is committed when a file command ends recording. On Drop-out, the backing sequence continues unchanged until the next playback.

## Emulator observation protocol

For each open question, record the application version, emulator and settings, initial visible state, exact input steps, observable output, and repeat count. Use short synthetic events. Keep apparatus files local. Link the observation to a GitHub issue and a regression test. If behavior differs from the manual, retain both records and identify what could account for the difference before changing the implementation.

| Question | Steps to reproduce | Record |
| --- | --- | --- |
| Quantize ties | Choose 192 PPQ, enter a note at pulse offset 24 and apply 1/16 quantize. Disable it again. | Displayed onset in both states |
| Release at wrap | Hold a note across the right locator, then repeat with a note beginning exactly at the right locator. | Sound and visible cursor movement across two wraps |
| Parallel chains | Reference pattern 1 twice on chain a and once on b. Edit one source event. | Which occurrences reflect the change and how longer notes end |
| Project settings | Save a test project through the original UI after changing resolution and locators, then reload it. | Restored values visible in the UI only |
