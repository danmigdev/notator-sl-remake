# Project storage and MIDI exchange

## Editable projects

Use **Save project** for editing. A version 1 `.nsl` file is a UTF-8 JSON object containing `version` and `song`. It stores tempo and resolution, meter, active pattern, both locators, cycle and arrange modes, sparse patterns with 16 tracks each, original events, track playback settings and timed arrangement entries. Absent patterns open as blank. Solo, selection, the undo stack and window preferences are transient.

The reader checks the version, field names, types and bounds before the current song is replaced. Projects are limited to 64 MiB. Writing uses a temporary file in the same directory followed by an atomic move if supported. The fallback replacement on other filesystems provides less protection against interruption.

## Standard MIDI Files

This is a modern interchange mapping. The supplied manual lists the data management chapter on PDF page 15. Its detailed text is unavailable.

| Operation | Behavior |
| --- | --- |
| Import | Read PPQ-based files into one pattern. Each populated file track becomes a multi-channel track, up to 16. A single-track file stays on one track. |
| Timing | Convert resolutions up to 192 to 192 PPQ, higher values to 384 PPQ. Round absolute start and end times independently. Notes last at least one tick. |
| Tempo and meter | Take the earliest tempo and meter. Defaults are 120 BPM and 4/4. Use integer 20–300 BPM and 1–16 quarter-note beats per bar. |
| Supported events | Note on/off, controller and program changes. Pair repeated notes in arrival order by channel and pitch. End unpaired notes at the track end. |
| Export | Write a type 1 MIDI file. Export either the active pattern or all arranged entries according to Arrange. Use a conductor track and up to 64 populated chain and track combinations. |
| Playback choices | Render hidden tracks as silent and apply track parameters. Ignore temporary solo for export. Render one linear pass without cycling. In pattern mode the right locator sets the minimum extent. Non-looped events can extend it. |
| Resource limits | Up to 8 MiB per MIDI import, 2,048 bars per project, 500,000 rendered messages and 2,000,000 visits to source events per render. |

MIDI exchange loses reusable pattern references, editable parameters, locators, note release velocities, later tempo and meter changes, and unsupported event types such as SysEx and pitch bend. An export containing more than 16 populated tracks cannot be reimported into one pattern. Keep the editable project alongside any exported MIDI file.

## Original Atari files

The supplied manual identifies visible operations. PDF page 15 lists chapter 28, whose detailed text is missing. No supplied section specifies a binary layout. The application rejects unsupported inputs before opening a document. StudioTest uses a renamed modern project to check that the extension guard preserves the current document, selection and undo history.

| Original operation | Evidence and state | Read decision | Write decision |
| --- | --- | --- | --- |
| Song | PDF pp. 23, 27, 34, 38, 104 and 132 describe a global save with macros, resolution, locator memories, display defaults and drum maps. | Defer `.SON` until the layout, versions and state types are documented. | Defer until encoding and emulator reload are verified. |
| Pattern | Page 41 describes reusing initialized tracks and settings through `.PAT`. | Defer until the pattern layout and destination behavior are known. | Defer until the layout is documented and empty-track settings can be round-tripped. |
| Sequence | Page 69 describes saving and loading a named track, including a SysEx workflow. | Defer until the extension, layout, event types and timing conversion are documented. | Defer until the encoding is known. Current projects cannot preserve SysEx. |
| Load System | Page 45 allows channel names to be loaded from a song independently. | Defer until the full set of system fields and selection rules are known. | No independent system writer is established. Defer. |
| Startup project | Pages 45, 90, 104 and 132 describe `AUTOLOAD.SON` for names and defaults. | Defer automatic loading. The startup path, failure behavior and native encoding remain unknown. | Defer writing any automatic startup project. |
| Preload and exchange | Page 72 describes P_USER 20 loading into memory and later switching songs. | Defer until selection, path and transport semantics are known. No automatic file operations are triggered by MIDI input. | Defer the event encoding in legacy projects. |
| Standard MIDI | Pages 15 and 53 identify exchange and normalization. | Supported through the modern mapping above. Original mapping unknown. | Supported through the modern mapping above. Original mapping unknown. |
| Disk operations | Pages 15 and 23 mention the selector, backups, deletion and formatting. | Use the desktop selector for supported formats. Backup recovery is open. | Only explicit project save and MIDI export are offered. Disk formatting and deletion are outside the desktop implementation. |

### Emulator scenarios

These are proposed observations. None has been run. Use a fresh emulator session with a disposable writable disk, no external hardware and synthetic events. Keep originals unchanged. For each experiment, record the application version, initial state, commands, visible prompts, outcome and remaining questions. Never inspect file bytes or program internals.

1. **Song.** Start at 192 PPQ. Name one track, add a controller event and store a locator pair. Save under a fresh name, start a blank song and reload. Record the title, resolution, locator recall and event data shown by the UI.
2. **Pattern.** Initialize two empty tracks with different channels. Save a pattern. Select another pattern and load into it. Record the destination, names, status markers, channels and any prompt about overwriting.
3. **Sequence.** Give one track a controller at bar 2. Save Sequence, select an empty track and Load Sequence. Observe the selector suffix, timing and channel. Repeat at the other resolution and record prompts.
4. **System.** Save a song with a channel name. Add an unrelated note to a new song. Use Load System and check which names or parameters change and whether the note survives.
5. **Startup.** On a separate blank disk, save a named channel and a changed drum map as a startup project. Restart from that disk, then without it. Record restored defaults and any warnings.
6. **Exchange.** Make two temporary songs with different track names. Use only visible original controls to exercise preload and exchange. Record when the visible title changes and whether playback continues. Stop if file selection is ambiguous.
7. **MIDI.** Export one short note and one controller from two synthetic tracks. Reimport using the original UI and compare visible tracks, resolution, timing and playback parameters. Repeat with a transposed track before and after normalization.

UI observations establish workflow only. A future native reader or writer needs a layout explicitly documented in a supplied manual. Validate a new writer on a separate output file by reopening through the original application before claiming compatibility.
