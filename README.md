# notator-sl-remake

An independent desktop MIDI sequencer for Windows, macOS and Linux. The aim is to reproduce the **documented workflow of Notator SL 3.00**, one testable behavior at a time. This is an early development project.

![Current remake main page at 2× logical resolution](docs/images/main.png)

The main page now differs from the [provisional Atari frame](docs/emulator.md) at 573 of 256,000 pixels. The archived 3.0 edition is modified. Verification against retail 3.00 remains open. See the [display inventory and comparison tool](docs/display.md).

## Run

Use Java 17 or newer. A local build needs a JDK. The [desktop workflow](https://github.com/danmigdev/notator-sl-remake/actions/workflows/desktop.yml) also produces a JAR and test reports for each platform.

| Platform | Build and test | Launch after building |
| --- | --- | --- |
| Windows PowerShell | `.\mvnw.cmd verify` | `java -jar target/notator-sl-remake.jar` |
| macOS or Linux | `./mvnw verify` | `java -jar target/notator-sl-remake.jar` |

The Maven Wrapper downloads build dependencies on first use. Run `java -jar target/notator-sl-remake.jar --check` for an off-screen startup test. The main window uses Java Sound's built-in synthesizer when you press Start.

## First session

1. Select a track and press **E**. On an empty track, press **Return** to create it or **Esc** to cancel. Pick a duration in the left partbox, then click the staff to place a note. **K** opens Matrix and **N** returns to the staff.
2. Drag a note to move it. Shift-drag copies it. Right-click a note to delete it. Double-click an event row to edit its source data. **Insert** adds a note, controller or program change in the editor.
3. Use **0** for Start, the decimal key for Pause or Continue and keypad Enter for Stop. A second Stop rewinds. **E** returns to the main page.
4. Click the upper or lower locator numbers to set a loop. Enter a bar number or all four position fields. **C** toggles Cycle. The right locator is excluded.
5. On the main page double-click a track to set playback parameters. Left and right clicks on supported numeric fields raise and lower their values. **H** hides the track and **O** solos it.
6. On the main page use **Insert** to add a timed pattern reference to chain a, b, c or d. The first row in an empty arrangement is a placeholder. **F1** and **F2** select the previous and next entry. **A** switches between the selected pattern and the arrangement. Use **File → Save project** to keep all editable data.

**Desk** offers fit, five zoom levels and a wide layout. Ctrl with plus, minus or zero zooms in, out or fits. Shift with the mouse wheel scrolls the editor horizontally. Use the same shortcuts with Command on macOS. System dialogs and the pointer still require visual work.

## Record a pattern

1. Connect a MIDI keyboard. Open **MIDI → Recording input** and select the input, monitoring, metronome and count-in. The default count-in is one bar.
2. Leave Arrange and Cycle off and select the destination track. **Right-click Record** or press **R** to merge. **Left-click Record** or press keypad **\*** to replace the entire track, including when you record silence.
3. Use **Stop** to finish or **Start** to finish and listen immediately. **Undo** restores the previous track. **Space** drops in and out during playback without restarting the backing sequence.

Only notes, controller data and program changes are captured. Input is monitored during the count-in. Notes held across the first downbeat are clipped to that downbeat. Earlier events are omitted. Use a separate track when you need to keep an existing take. See the [recording verification notes](docs/evidence.md#recording).

## Scope

| Area | Available | Open work |
| --- | --- | --- |
| Sequencer | 99 patterns of 16 tracks, 192/384 PPQ, four chains, one MIDI output | Full arrangement workflow, meter maps, sync and multiport routing |
| Recording | Pattern replace, merge, Drop, metronome, count-in and live monitoring | Recording in Cycle and Arrange, punch, layer undo, negative positions and full MIDI Thru |
| Editing | Linked event list, horizontal Matrix and basic treble staff, undo and redo | Hyper Edit, full engraving, printing and complete shortcuts |
| Files | Versioned JSON projects and Standard MIDI File import/export | Original Atari formats, project migrations and full MIDI event coverage |

Use `.nsl` to preserve the song. MIDI export flattens the arrangement and track parameters. MIDI import accepts up to 16 populated tracks, the first tempo and meter, notes, controls and programs. Read the [format limits](docs/formats.md) before exchanging songs. Buttons for pending functions display a notice.

The [automated build](https://github.com/danmigdev/notator-sl-remake/actions/workflows/desktop.yml) targets Windows, Intel macOS and Linux on JDK 17. Tests use off-screen graphics and virtual MIDI devices. A Windows 11 check also opened the Java Sound synthesizer with a silent sequence. Interactive macOS and Linux sessions and physical MIDI devices are still pending.

## Evidence

Use only the supplied manual volumes and, where helpful, direct observations of the original application in an Atari ST emulator to establish original behavior. Cite one-based PDF pages or record the steps and observable result of an emulator session. Distinguish such evidence from modern design decisions. An entry in the contents alone cannot establish behavior.

Keep manuals, original binaries, emulator resources, and personal song files local. Use synthetic test events. The [verification matrix](docs/evidence.md) lists references and the questions that remain open.

## Plan

The [thematic roadmap](ROADMAP.md) groups 45 issues into 10 milestones and five themes. Work is estimated in five-hour Codex windows. See the [milestones](https://github.com/danmigdev/notator-sl-remake/milestones), [issues](https://github.com/danmigdev/notator-sl-remake/issues), or [structured backlog](docs/backlog.json). The [maintainer project](https://github.com/users/danmigdev/projects/4) requires access.
