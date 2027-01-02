"""Rehearse the blank-track UI on a local Atari disk. See docs/emulator.md."""

import argparse
import os
from pathlib import Path
import shutil
import socket
import struct
import subprocess
import tempfile
import time


ROOT = Path(__file__).resolve().parents[1]
PAGES = ("main", "prompt", "score", "list", "matrix")


def frame(directory, name):
    """Wait for a complete native PNG. Never scale or strip the cursor."""
    path = directory / (name + ".png")
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        if path.is_file():
            data = path.read_bytes()
            if data.endswith(b"IEND\xaeB\x60\x82"):
                if (len(data) < 33 or data[:8] != b"\x89PNG\r\n\x1a\n"
                        or struct.unpack(">II", data[16:24]) != (640, 400)):
                    raise ValueError(f"Expected a native 640 x 400 PNG at {path}")
                return data
        time.sleep(0.05)
    raise TimeoutError(f"Missing or incomplete capture at {path}")


def observe(connection, directory):
    def send(command):
        connection.sendall((command + "\n").encode("ascii"))

    def key(scancode, delay):
        send(f"hatari-event keydown {scancode}")
        time.sleep(0.08)
        send(f"hatari-event keyup {scancode}")
        time.sleep(delay)

    def capture(name):
        send(f"hatari-debug screenshot {name}.png")
        frame(directory, name)

    frame(directory, "main")
    send("hatari-option --fast-forward off")
    time.sleep(0.3)
    key(18, 0.6)  # E on uninitialized track 1
    capture("prompt")
    key(28, 3.6)  # Return accepts the default
    capture("score")
    key(49, 3.2)  # N hides the staff
    capture("list")
    key(37, 2.8)  # K opens Matrix
    capture("matrix")
    send("hatari-shortcut quit")


def boot(args, directory):
    directory.mkdir()
    # Time the initial frame by vertical blanks alone.
    (directory / "start.ini").write_text("b VBL = 4150 :trace :once :file main.ini\n")
    (directory / "main.ini").write_text("screenshot main.png\n")
    env = dict(os.environ, HOME=str(directory), HATARI_HOME=str(directory),
               XDG_CONFIG_HOME=str(directory), XDG_DATA_HOME=str(directory),
               SDL_VIDEODRIVER="dummy", SDL_AUDIODRIVER="dummy", SDL_RENDER_DRIVER="software")
    with tempfile.TemporaryDirectory() as tmp, socket.socket(socket.AF_UNIX) as server:
        endpoint = str(Path(tmp) / "control")
        server.bind(endpoint)
        server.listen(1)
        server.settimeout(8)
        command = [
            args.hatari, "--tos", args.tos, "--machine", "st", "--memsize", "1",
            "--monitor", "mono", "--statusbar", "off", "--drive-led", "off",
            "--borders", "off", "--max-width", "640", "--max-height", "400", "--zoom", "1",
            "--sound", "off", "--log-level", "error", "--confirm-quit", "off", "--fast-forward", "on",
            "--frameskips", "0", "--protect-floppy", "on", "--protect-hd", "on",
            "--parse", "start.ini", "--control-socket", endpoint,
            "--disk-a", args.disk, "--auto", r"A:\NOTATOR.PRG",
        ]
        with subprocess.Popen(command, cwd=directory, env=env, stdin=subprocess.DEVNULL) as proc:
            try:
                with server.accept()[0] as connection:
                    observe(connection, directory)
                if proc.wait(timeout=5) != 0:
                    raise RuntimeError(f"Hatari exited with code {proc.returncode}")
            finally:
                if proc.poll() is None:
                    proc.kill()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--hatari", default="hatari", help="Hatari with Unix control sockets")
    parser.add_argument("--tos", required=True, type=Path)
    parser.add_argument("--disk", required=True, type=Path)
    args = parser.parse_args()
    executable = shutil.which(args.hatari)
    if os.name != "posix" or not executable:
        parser.error("Use a POSIX Hatari installation, for example under Linux or WSL")
    args.hatari = Path(executable).resolve()
    args.tos, args.disk = args.tos.resolve(), args.disk.resolve()
    if not args.tos.is_file() or not args.disk.is_file():
        parser.error("Supply existing ROM and floppy image files")

    private = ROOT / "references"
    private.mkdir(exist_ok=True)
    output = Path(tempfile.mkdtemp(prefix="hatari-check-", dir=private))
    print(f"Private output in {output}", flush=True)
    first, second = output / "first", output / "second"
    boot(args, first)
    boot(args, second)
    captures = {name: frame(first, name) for name in PAGES}
    changed = [name for name, data in captures.items() if data != frame(second, name)]
    if changed:
        raise SystemExit(f"PNG files vary between boots for {', '.join(changed)}. Inspect both runs.")
    if len(set(captures.values())) != len(PAGES):
        raise SystemExit("Some stages have identical PNGs. Check startup and keyboard input.")
    print("Both boots produced the same five PNGs. Inspect the visible states before comparing.")


if __name__ == "__main__":
    main()
