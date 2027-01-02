# Atari ST emulator verification

Use the supplied manual and direct observations of Notator SL only. Keep the emulator, reference software, disk images, captures and difference images local under the ignored references directory. Leave the open remake session and any unsaved song intact.

- [x] Check local availability and search online at the user's request. No local reference was available. The Notator user group has the 3.21 update. Atarimania lists a modified 3.0 disk. Keep both separate from retail 3.00 evidence.
- [x] Boot Hatari 2.6.1 and EmuTOS 1.4 in monochrome with write protection and MIDI and sound disabled. Observe the EmuTOS desktop, the 3.21 splash followed by a CPU halt and a 3.0 sequencer page.
- [x] Check the native frame dimensions and repeatability. A frame taken during redraw varied. The settled frame at vertical blank 4,150 matched across two Windows cold boots and Linux. A second isolated Hatari build under WSL supplied keyboard input without moving the host pointer.
- [x] Use separate Java processes to render the three views and compare each against its own control. Independently recount all mismatches and verify the three full-frame difference images. At b013630 the main, score and Matrix pages differ at 77,900, 48,345 and 62,662 pixels respectively.
- [x] Run the opt-in keyboard capture tool twice. Each of five screens matched across four cold starts. Verify 11 embedded images and all four section links in the private side-by-side report.
- [x] Record provisional differences and state mismatches in the [emulator report](../emulator.md). The nine desktop CI frames reproduced the three difference maps. All 51 Java tests passed locally. Only the script and written observations belong in Git.

## Restart note

Continue [#43](https://github.com/danmigdev/notator-sl-remake/issues/43) with the title strip, information bar and arrangement panel. Coordinate [#18](https://github.com/danmigdev/notator-sl-remake/issues/18) with the Matrix orientation and editor toggles. Keep [#45](https://github.com/danmigdev/notator-sl-remake/issues/45) open pending unmodified retail captures and exact comparisons. The archived edition cannot establish retail parity.
