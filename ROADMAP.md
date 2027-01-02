# Notator SL Remake roadmap

The 45 issues are grouped by theme. Milestone and task IDs stay fixed across themes. Use the [five-hour plan](#five-hour-work-plan) for a suggested sequence or the **Depends on** column to find the next available task.

**Release requires an exact visual match.** M10 runs alongside the other milestones. Its full-screen comparison must pass before M9 can close.

[Milestones](https://github.com/danmigdev/notator-sl-remake/milestones) · [Issue status](https://github.com/danmigdev/notator-sl-remake/issues) · [Acceptance criteria](docs/backlog.json)

[Foundations](#foundations) · [Interface and notation](#interface-and-notation) · [MIDI and synchronization](#midi-and-synchronization) · [Editing and arrangement](#editing-and-arrangement) · [Files and distribution](#files-and-distribution)

## Five-hour work plan

**Checkpoint on 2027-01-02.** The first two milestones are complete. Seventeen issues have closed, including #1–13, #34–35, #38 and #42. The file compatibility decision defers native Atari import and export because the supplied manual has no layouts. The [live tracker](https://github.com/danmigdev/notator-sl-remake/issues) holds the latest status.

The original budgets for the 28 open issues total **120–263 five-hour windows** (600–1,315 active hours) for one contributor. These are broad allocations, with the entire original budget for each in-progress issue still included. Actual turnaround for the first implementation was much faster than the initial allocations. Re-estimate at each checkpoint using observed progress, especially before scheduling the larger notation and display tasks.

Each window budgets **4 h 15 min** for research, implementation and iteration, then **45 min** for validation, a push and a restart note. Record the last tested commit, checks run, unresolved questions and first action for the next window. Split longer issues at a reproducible test case.

The ranges include MIDI playback and recording tests, notation revisions and visual comparisons. They exclude account lockouts and waiting for emulator access or captures. Reset times are unknown, so these are effort estimates without calendar dates. Revisit #35 if a supplied manual establishes a native file layout. The current estimate covers the compatibility decision.

### Effort by milestone

The task tables below show original windows. Each estimate in [the backlog](docs/backlog.json) stores the lower and upper bounds in `windows`. To refresh the remaining estimate, total both bounds across open issues and multiply each by five for active hours.

| Milestone | All windows | Active hours | Remaining windows | Remaining hours |
| --- | ---: | ---: | ---: | ---: |
| M1 | 3–5 | 15–25 | 0 | 0 |
| M2 | 13–29 | 65–145 | 0 | 0 |
| M10 | 27–64 | 135–320 | 25–60 | 125–300 |
| M6 | 26–56 | 130–280 | 26–56 | 130–280 |
| M3 | 11–22 | 55–110 | 6–12 | 30–60 |
| M7 | 16–34 | 80–170 | 16–34 | 80–170 |
| M4 | 16–34 | 80–170 | 16–34 | 80–170 |
| M5 | 15–32 | 75–160 | 15–32 | 75–160 |
| M8 | 8–20 | 40–100 | 6–14 | 30–70 |
| M9 | 11–24 | 55–120 | 10–21 | 50–105 |
| **Total** | 146–320 | 730–1,600 | 120–263 | 600–1,315 |

### Suggested order

Follow this order for a single contributor, skipping closed work. Start the interface alongside the editors after #9, then finish #43–44 once all screens exist. If captures are unavailable, continue independent work and keep #45 and #41 pending.

| Work | Issue order | Remaining windows |
| --- | --- | ---: |
| Build and identify evidence gaps | #1–3, #42, #34 | 0 |
| Play, edit and save a pattern, then automate builds | #4–11, #38, #35 | 0 |
| Record and recover takes | #12–15 | 6–12 |
| Edit events and arrange songs | #16–24 | 31–66 |
| Lay out and print scores | #25–29 | 26–56 |
| Route MIDI and test synchronization | #30–33 | 16–34 |
| Verify project recovery and finish display options | #36–37, #43–44 | 23–54 |
| Test all platforms, compare captures and release | #39–40, #45, #41 | 18–41 |

## Foundations

Start with a reproducible build and define what counts as evidence. Then follow one pattern from note entry to playback and MIDI export.

### [M1 · Project and evidence](https://github.com/danmigdev/notator-sl-remake/milestone/1)

**Exit criteria** — A clean checkout builds and runs tests with the Maven Wrapper. Each behavior has a manual citation, an Atari ST emulator observation or an explicit uncertainty.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M1.1 | [#1 Set up the public repository and delivery plan](https://github.com/danmigdev/notator-sl-remake/issues/1) | None | 1 |
| M1.2 | [#2 Build and test the desktop app with the Maven Wrapper](https://github.com/danmigdev/notator-sl-remake/issues/2) | M1.1 | 1–2 |
| M1.3 | [#3 Define the behavioral evidence policy and verification matrix](https://github.com/danmigdev/notator-sl-remake/issues/3) | M1.1 | 1–2 |

### [M2 · Playable sequencer](https://github.com/danmigdev/notator-sl-remake/milestone/2)

**Exit criteria** — Timing and rendering tests pass at 192 and 384 PPQ. A user can edit, play, save, reopen and exchange a project via MIDI.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M2.1 | [#4 Model patterns, tracks and musical time](https://github.com/danmigdev/notator-sl-remake/issues/4) | M1.2, M1.3 | 1–2 |
| M2.2 | [#5 Render reversible track parameters and track loops](https://github.com/danmigdev/notator-sl-remake/issues/5) | M2.1 | 1–3 |
| M2.3 | [#6 Play patterns with Java Sound and cycle locators](https://github.com/danmigdev/notator-sl-remake/issues/6) | M2.2 | 2–4 |
| M2.4 | [#7 Arrange patterns on four simultaneous chains](https://github.com/danmigdev/notator-sl-remake/issues/7) | M2.2 | 2–4 |
| M2.5 | [#8 Edit notes, controllers and program changes in the event list](https://github.com/danmigdev/notator-sl-remake/issues/8) | M2.1 | 2–4 |
| M2.6 | [#9 Share notes between the Matrix and a treble staff](https://github.com/danmigdev/notator-sl-remake/issues/9) | M2.5 | 2–5 |
| M2.7 | [#10 Save and reopen versioned .nsl projects](https://github.com/danmigdev/notator-sl-remake/issues/10) | M2.4, M2.5 | 1–3 |
| M2.8 | [#11 Exchange Standard MIDI Files and document conversion limits](https://github.com/danmigdev/notator-sl-remake/issues/11) | M2.2, M2.4, M2.5 | 2–4 |

## Interface and notation

Reproduce the original monochrome interface and keep notation tied to the same events as the sequencer. Wide mode and zoom are independent, opt-in extensions.

### [M10 · Monochrome display fidelity](https://github.com/danmigdev/notator-sl-remake/milestone/10)

The [first emulator check](docs/emulator.md) covers three full-screen comparisons and two additional editor states from a modified 3.0 disk. The three builds agree on the differences. Retail verification remains open.

**Exit criteria** — Every default screen and state matches a supplied emulator capture with zero differing pixels on all three platforms. Missing captures block sign-off. Every control passes wide-mode and zoom tests.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M10.1 | [#42 Inventory monochrome screens, controls and missing references](https://github.com/danmigdev/notator-sl-remake/issues/42) | M1.3 | 2–4 |
| M10.2 | [#43 Reproduce the original monochrome screens and interaction geometry](https://github.com/danmigdev/notator-sl-remake/issues/43) | M10.1, M2.6 | 12–30 |
| M10.3 | [#44 Apply opt-in wide mode and zoom to every interface element](https://github.com/danmigdev/notator-sl-remake/issues/44) | M10.2 | 5–10 |
| M10.4 | [#45 Require exact full-screen emulator comparisons before release](https://github.com/danmigdev/notator-sl-remake/issues/45) | M10.3, M9.1 | 8–20 |

### [M6 · Notation and printing](https://github.com/danmigdev/notator-sl-remake/milestone/6)

**Exit criteria** — Rhythm, polyphony and symbol tests pass. Preview and print agree on page breaks. Display corrections preserve MIDI timing.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M6.1 | [#25 Build the score partbox and rhythmic layout engine](https://github.com/danmigdev/notator-sl-remake/issues/25) | M2.6, M5.1 | 7–14 |
| M6.2 | [#26 Lay out clefs, keys, voices and multi-staff systems](https://github.com/danmigdev/notator-sl-remake/issues/26) | M6.1 | 6–12 |
| M6.3 | [#27 Add percussion maps, symbols and note attributes](https://github.com/danmigdev/notator-sl-remake/issues/27) | M6.2 | 6–14 |
| M6.4 | [#28 Attach lyrics, text and modern font styles to the score](https://github.com/danmigdev/notator-sl-remake/issues/28) | M6.2 | 3–7 |
| M6.5 | [#29 Preview and print parts and full scores](https://github.com/danmigdev/notator-sl-remake/issues/29) | M6.3, M6.4 | 4–9 |

## MIDI and synchronization

Record a performance, recover a take and keep devices in sync as the transport changes.

### [M3 · MIDI capture and transport](https://github.com/danmigdev/notator-sl-remake/milestone/3)

**Exit criteria** — Simulated input passes count-in, cycle boundary, undo, disconnect and restart tests without stuck notes.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M3.1 | [#12 Capture MIDI input with monitoring and a count-in](https://github.com/danmigdev/notator-sl-remake/issues/12) | M2.3, M2.5 | 3–6 |
| M3.2 | [#13 Implement replace, merge and drop recording](https://github.com/danmigdev/notator-sl-remake/issues/13) | M3.1, M2.7 | 2–4 |
| M3.3 | [#14 Support cycle overdub, punch and automatic drop](https://github.com/danmigdev/notator-sl-remake/issues/14) | M3.2 | 4–8 |
| M3.4 | [#15 Restore transport shortcuts and locator memories](https://github.com/danmigdev/notator-sl-remake/issues/15) | M2.3, M2.4, M2.7 | 2–4 |

### [M7 · Routing, automation and synchronization](https://github.com/danmigdev/notator-sl-remake/milestone/7)

**Exit criteria** — Virtual devices verify all 96 port and channel pairs, automation playback and recovery after clock loss. The report identifies unverified hardware functions.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M7.1 | [#30 Route logical MIDI ports and manage studio settings](https://github.com/danmigdev/notator-sl-remake/issues/30) | M3.3, M4.4 | 4–8 |
| M7.2 | [#31 Record fader automation and apply Transform rules](https://github.com/danmigdev/notator-sl-remake/issues/31) | M4.1, M7.1 | 5–10 |
| M7.3 | [#32 Synchronize internal and MIDI clock transport](https://github.com/danmigdev/notator-sl-remake/issues/32) | M5.1, M7.1 | 5–11 |
| M7.4 | [#33 Map legacy peripherals and synchronization workflows](https://github.com/danmigdev/notator-sl-remake/issues/33) | M7.3 | 2–5 |

## Editing and arrangement

Edit individual events and reuse patterns across a song. Keep playback adjustments reversible until the user explicitly applies them.

### [M4 · Event editing and processing](https://github.com/danmigdev/notator-sl-remake/milestone/4)

**Exit criteria** — Tests verify note pairing, step entry, filtered edits and restoration of the original events after undo.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M4.1 | [#16 Preserve extended event types across editing and playback](https://github.com/danmigdev/notator-sl-remake/issues/16) | M2.5, M2.7 | 3–6 |
| M4.2 | [#17 Complete event navigation, step entry and editing shortcuts](https://github.com/danmigdev/notator-sl-remake/issues/17) | M3.1, M3.4, M4.1 | 3–6 |
| M4.3 | [#18 Extend Matrix editing and introduce Hyper Edit](https://github.com/danmigdev/notator-sl-remake/issues/18) | M2.6, M4.2 | 4–9 |
| M4.4 | [#19 Implement ghost tracks, pitch filters and velocity compression](https://github.com/danmigdev/notator-sl-remake/issues/19) | M2.2, M2.7 | 2–5 |
| M4.5 | [#20 Add track, segment and pattern operations with undo](https://github.com/danmigdev/notator-sl-remake/issues/20) | M4.2, M4.4 | 4–8 |

### [M5 · Arrangement and musical timing](https://github.com/danmigdev/notator-sl-remake/milestone/5)

**Exit criteria** — List and graphical edits agree. Tests cover seeking, meter and tempo changes, and recovery of the original timing after quantization.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M5.1 | [#21 Implement meter maps, tempo events and state restoration](https://github.com/danmigdev/notator-sl-remake/issues/21) | M2.3, M4.1 | 4–7 |
| M5.2 | [#22 Extend arrange entries and record into the selected pattern](https://github.com/danmigdev/notator-sl-remake/issues/22) | M2.4, M3.2, M5.1 | 3–7 |
| M5.3 | [#23 Synchronize list and graphical arrangement editing](https://github.com/danmigdev/notator-sl-remake/issues/23) | M4.5, M5.2 | 4–8 |
| M5.4 | [#24 Support reversible quantize modes and groove templates](https://github.com/danmigdev/notator-sl-remake/issues/24) | M4.4, M5.1 | 4–10 |

## Files and distribution

Protect editable projects, explain conversion losses and verify the desktop packages on Windows, macOS and Linux.

### [M8 · Project data and interoperability](https://github.com/danmigdev/notator-sl-remake/milestone/8)

**Exit criteria** — Projects survive migration and interrupted saves. Each native Atari file operation has documented support criteria or an explicit deferral.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M8.1 | [#34 Catalogue documented file operations and emulator scenarios](https://github.com/danmigdev/notator-sl-remake/issues/34) | M1.3 | 1–3 |
| M8.2 | [#35 Decide native format support from supplied documentation](https://github.com/danmigdev/notator-sl-remake/issues/35) | M8.1, M2.7 | 1–3 |
| M8.3 | [#36 Migrate projects and recover interrupted saves](https://github.com/danmigdev/notator-sl-remake/issues/36) | M2.7, M5.4, M6.5, M7.2 | 3–7 |
| M8.4 | [#37 Expand MIDI exchange and report conversion losses](https://github.com/danmigdev/notator-sl-remake/issues/37) | M2.8, M4.1, M5.1, M7.1 | 3–7 |

### [M9 · Cross-platform release](https://github.com/danmigdev/notator-sl-remake/milestone/9)

**Exit criteria** — All three packages pass installation, workflow and accessibility checks. Release also requires M10.4 to pass on every platform.

| ID | Issue | Depends on | Windows |
| --- | --- | --- | ---: |
| M9.1 | [#38 Run automated builds and tests on all target platforms](https://github.com/danmigdev/notator-sl-remake/issues/38) | M1.2, M2.8 | 1–3 |
| M9.2 | [#39 Verify complete workflows, timing and accessibility](https://github.com/danmigdev/notator-sl-remake/issues/39) | M3.4, M5.3, M6.5, M7.3, M8.3, M8.4, M9.1 | 6–12 |
| M9.3 | [#40 Package self-contained desktop distributions](https://github.com/danmigdev/notator-sl-remake/issues/40) | M9.1, M8.3 | 3–6 |
| M9.4 | [#41 Publish release evidence and the remaining compatibility gaps](https://github.com/danmigdev/notator-sl-remake/issues/41) | M7.4, M8.2, M9.2, M9.3 | 1–3 |
