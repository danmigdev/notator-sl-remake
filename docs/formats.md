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

The manual mentions song resolution on PDF page 34, locator memory on page 38, reusable patterns on page 41 and startup settings on page 45. It supplies no binary layout for `.SON`, `.PAT` or startup projects. The program does not offer a native format reader or writer. Keep original files unchanged. Any future compatibility claim needs permitted evidence and an explicit verification case.
