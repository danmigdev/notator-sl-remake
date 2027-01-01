# notator-sl-remake

An independent desktop MIDI sequencer for Windows, macOS and Linux. The aim is to reproduce the **documented workflow of Notator SL 3.00**, one testable behavior at a time. This is an early development project.

## Evidence

Use only the supplied manual volumes and, where helpful, direct observations of the original application in an Atari ST emulator to establish original behavior. Cite one-based PDF pages or record the steps and observable result of an emulator session. Distinguish such evidence from modern design decisions. An entry in the contents alone cannot establish behavior.

Keep manuals, original binaries, emulator resources, and personal song files local. Use synthetic test events. Native Atari song compatibility is an open question.

## Plan

Follow the [milestones](https://github.com/danmigdev/notator-sl-remake/milestones), [issues](https://github.com/danmigdev/notator-sl-remake/issues), or the [structured backlog](docs/backlog.json). The [maintainer project](https://github.com/users/danmigdev/projects/4) requires access.

## Development

Use a JDK version 17 or newer. The Maven Wrapper downloads build dependencies on first use.

| Platform | Run tests |
| --- | --- |
| Windows PowerShell | `.\mvnw.cmd test` |
| macOS or Linux | `./mvnw test` |
