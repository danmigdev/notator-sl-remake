# First Atari ST screen comparisons

On 2027-01-02 we reproduced five screens across four cold boots and compared three with the Java remake. **All three comparisons failed.** The sequence below provides a way to measure changes for [#43](https://github.com/danmigdev/notator-sl-remake/issues/43). Retail Notator SL 3.00 verification and [release sign-off](https://github.com/danmigdev/notator-sl-remake/issues/45) remain open.

## What ran

The title strip reads **NOTATOR 3.0**. [Atarimania’s catalogue entry](https://www.atarimania.com/games/atari-st-utilities-notator-43807) identifies the archived edition as modified and warns that its behavior can differ from retail. All observations below are provisional. The site was used for provenance only. We observed the visible application in Hatari, without inspecting its code, memory or song data.

We also tried the separate [Notator user group’s 3.21 update](https://notator.atari.org/html/software.html). Its program and supporting resources on a write-protected floppy reached the splash screen in Hatari 2.6.1 with 4 MiB RAM. The emulated CPU then halted. The archive documents a hardware key requirement and none was present. The cause of the halt is undetermined. This run contributed no comparison frames.

## Results at [b013630](https://github.com/danmigdev/notator-sl-remake/commit/b013630)

Each cell counts differing pixels out of 256,000. We compared the [three CI builds’ PNGs](https://github.com/danmigdev/notator-sl-remake/actions/runs/53236797493) locally. The separately rendered Windows JAR produced the same counts with `--compare`. An independent pixel check reproduced every difference map. Each Java self-comparison returned zero.

| Blank state | Windows | macOS Intel | Linux | Difference |
| --- | ---: | ---: | ---: | ---: |
| Main | 77,900 | 77,900 | 77,900 | 30.43% |
| Score | 48,345 | 48,345 | 48,345 | 18.88% |
| Matrix | 62,662 | 62,662 | 62,662 | 24.48% |

These are whole-screen diagnostics. The comparison includes the Atari pointer at the center, the memory counter, title, labels, selection, default arrangement entry and differences in track initialization. No pixels were cropped, realigned, masked or recolored. The Java captures show the nearest available blank views. They do not reproduce the entire input sequence.

## Main screen revision

The next local run used the same three reference frames and an independent count of every pixel in the generated difference maps.

| Blank state | First comparison | After alignment | Remaining difference |
| --- | ---: | ---: | ---: |
| Main | 77,900 | 573 | 0.22% |
| Score | 48,345 | 25,518 | 9.97% |
| Matrix | 62,662 | 39,961 | 15.61% |

On the main page, 483 changed pixels are in the hand-drawn wordmark, 54 are the pointer and 36 are in small labels. The entire blank parameter and transport panel matches at x = 425–620, y = 82–399. This check covers one stopped state. Other states still require comparison. The Java cursor is a host pointer, absent from the logical frame.

The title attributes the original application. The host window identifies the remake. The first arrangement row in a new song is a visual prompt. Playback still uses only entries the user has added. The empty-track question now appears on **E** or **EDIT**. Accepting creates an undoable track named `* New *`. The [Studio tests](../src/test/java/nsl/StudioTest.java) check this workflow, selection, time-counter boundaries, scaling, divider dragging and arrangement navigation.

The **FREE** estimate uses the observed 1 MiB starting value and the eight-slot change after entering the editor, plus the event costs described on PDF p. 23. This estimate does not cap project size or model the Atari input buffer. Empty tracks show the default insertion channel. A populated track without a channel override shows `orig`. The mute strip currently toggles Hide. Automated mutes are pending. The Desk presentation commands, Copy selected dialog, edge controls and editor toolbar are modern choices.

## Reproduce the session

The [Hatari](https://www.hatari-emu.org/download.html) Windows 2.6.1 build and Ubuntu 24.04 Hatari 2.4.1 under WSL used the same EmuTOS 1.4 ROM. Both gave the same main page. The keyboard sequence used the Ubuntu build and a local Unix control socket. Settings were Atari ST, 1 MiB RAM, monochrome, 640 × 400 at 1×, write-protected drive A, sound off and no MIDI devices. No borders, drive overlay, status bar or host window decorations were captured.

1. Boot the program disk and start `A:\NOTATOR.PRG`. Do not move the pointer. Frame 3,200 was still changing. At vertical blank 4,150 the settled main page matched across boots. Pattern 1 and track 1 were selected, transport stopped, tempo 120, meter 4/4, format 1/16, locators at bars 1 and 5, Arrange and Cycle off.
2. Press **E** on the empty track. A prompt asks whether to create a track. PDF p. 41 describes this prompt but names F. Pages 73–74 and 94 name E. In a separate fresh run, pressing F twice left the main page unchanged after each press. E then showed the prompt.
3. Press **Return** to accept. Wait for the redraw. A new track, an empty event list, a staff and the partbox appear. The divider sits at about y = 210. In a separate check, E returned to the main page and E reopened the initialized track without the prompt.
4. Press **N**. The staff disappears and the event list remains. The remake always selects Score with N. See PDF pp. 75 and 94.
5. Press **K**. The keyboard spans the bottom of the Matrix with pitch across the screen. The remake uses a horizontal time axis with pitches down the left. PDF p. 74 describes vertical beams. A separate K press closed the Matrix. J produced no visible change in the Matrix trial, so Hyper Edit remains unverified. Track editor changes in [#18](https://github.com/danmigdev/notator-sl-remake/issues/18).

Recheck the title strip, menu order, first arrangement row, channel labels and transport positions against an unmodified edition before treating the measurements as final. Test nonempty tracks, pointer movement, menus, dialogs, wide mode and zoom separately.

## Local repeat check

Use Python 3 on Linux or WSL with a Hatari build supporting `--control-socket`. Supply your own local paths. The optional [capture script](../tools/capture_hatari.py) starts two isolated sessions. It creates a new ignored folder in `references/` for each invocation. The script sends key events, saves the five frames and checks their dimensions and byte repeatability. A different Hatari build, loading speed or startup state can change the results. Inspect each image before treating it as the intended view.

```sh
python3 tools/capture_hatari.py --hatari hatari --tos "$ROM" --disk "$DISK"
```

Set `RUN` to the new output folder. After building the JAR, run each check separately. A difference returns a failing status and creates a map with differing pixels in white. Use fresh output names on a repeat run. [ScreenCheckTest](../src/test/java/nsl/ScreenCheckTest.java) covers the comparison rules.

```sh
java -Djava.awt.headless=true -jar target/notator-sl-remake.jar --compare main "$RUN/first/main.png" "$RUN/main-diff.png"
java -Djava.awt.headless=true -jar target/notator-sl-remake.jar --compare score "$RUN/first/score.png" "$RUN/score-diff.png"
java -Djava.awt.headless=true -jar target/notator-sl-remake.jar --compare matrix "$RUN/first/matrix.png" "$RUN/matrix-diff.png"
```

Keep application disks, ROMs, emulator files, captures and difference maps private. The automated desktop build compares only the remake across operating systems.
