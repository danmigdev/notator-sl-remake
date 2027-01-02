package nsl;

import javax.sound.midi.InvalidMidiDataException;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import java.util.*;
import java.util.function.IntSupplier;

import static javax.sound.midi.ShortMessage.*;

/** One take. Java Sound delivers input on a device thread while the UI reads or finishes it. */
public final class MidiTake implements Receiver {
    // Reserve room for every accepted attack's release, even at the capture limit.
    static final int MAX_EVENTS = 250_000;
    static final int MAX_HELD = 16 * 128;
    private record Attack(int tick, int velocity) {}

    private final Song.Lane target;
    private final IntSupplier tick;
    private final int maxTick;
    private final Receiver monitor;
    private final Map<Integer, Deque<Attack>> held = new LinkedHashMap<>();
    private final boolean[] sustain = new boolean[16];
    private List<Song.Event> events = new ArrayList<>();
    private int heldCount;
    private boolean finished;
    private boolean forwarding;

    public MidiTake(Song.Lane target, IntSupplier tick, int maxTick, Receiver monitor) {
        this.target = Objects.requireNonNull(target);
        this.tick = Objects.requireNonNull(tick);
        if (maxTick < 1) throw new IllegalArgumentException("Recording requires a positive end tick");
        this.maxTick = maxTick;
        this.monitor = monitor;
    }

    @Override public synchronized void send(MidiMessage message, long timeStamp) {
        if (finished || forwarding || !(message instanceof ShortMessage input)) return;
        int command = input.getCommand();
        if (command != NOTE_ON && command != NOTE_OFF && command != CONTROL_CHANGE && command != PROGRAM_CHANGE)
            return;

        int at = Math.min(maxTick, tick.getAsInt());
        int channel = input.getChannel();
        int a = input.getData1();
        int b = input.getData2();
        int key = channel * 128 + a;
        // PDF p. 65. Both release encodings close the oldest matching raw attack.
        if (command == NOTE_OFF || (command == NOTE_ON && b == 0)) {
            var queue = held.get(key);
            if (queue == null) return;
            recordNote(queue.removeFirst(), channel, a, at);
            heldCount--;
            if (queue.isEmpty()) held.remove(key);
            forward(NOTE_OFF, channel, a, b);
            return;
        }

        if (at >= maxTick || events.size() + heldCount >= MAX_EVENTS) return;
        if (command == NOTE_ON) {
            if (heldCount >= MAX_HELD) return;
            held.computeIfAbsent(key, k -> new ArrayDeque<>()).addLast(new Attack(at, b));
            heldCount++;
        } else if (at >= 0) {
            var kind = command == CONTROL_CHANGE ? Song.Kind.CONTROL : Song.Kind.PROGRAM;
            events.add(new Song.Event(at, kind, channel + 1, a, b, 0));
        }
        forward(command, channel, a, b);
    }

    private void recordNote(Attack attack, int channel, int pitch, int end) {
        // The current model has no negative positions. Keep the audible part of
        // a note held through the count-in and omit notes wholly before zero.
        if (attack.tick() < 0 && end <= 0) return;
        int start = Math.max(0, attack.tick());
        int length = Math.max(1, end - start);
        events.add(new Song.Event(start, Song.Kind.NOTE, channel + 1, pitch, attack.velocity(), length));
    }

    private void forward(int command, int channel, int a, int b) {
        if (monitor == null) return;
        if (target.channel() != 0) channel = target.channel() - 1;
        if (command == NOTE_ON || command == NOTE_OFF) {
            a += target.transpose();
            if (a < 0 || a > 127) return;
            if (command == NOTE_ON) b = Math.max(1, Math.min(127, b + target.velocity()));
        }
        if (command == CONTROL_CHANGE && a == 64) sustain[channel] = b != 0;
        try {
            forwarding = true;
            monitor.send(new ShortMessage(command, channel, a, b), -1);
        } catch (IllegalStateException disconnected) {
            // A closed monitoring port must not discard the input take.
        } catch (InvalidMidiDataException impossible) {
            throw new AssertionError(impossible);
        } finally {
            forwarding = false;
        }
    }

    /** Completed events only. Outstanding attacks are included once released or stopped. */
    public synchronized int count() { return events.size(); }

    public synchronized List<Song.Event> finish() {
        if (finished) return events;
        int end = Math.min(maxTick, tick.getAsInt());
        held.forEach((key, queue) -> {
            for (Attack attack : queue) recordNote(attack, key / 128, key % 128, end);
        });
        events = target.withEvents(events).events();
        finished = true;
        // The receiver is shared with playback. Release only this take's notes and pedals.
        held.forEach((key, queue) -> {
            for (Attack ignored : queue) forward(NOTE_OFF, key / 128, key % 128, 0);
        });
        held.clear();
        heldCount = 0;
        for (int channel = 0; channel < sustain.length; channel++) {
            if (sustain[channel]) forward(CONTROL_CHANGE, channel, 64, 0);
        }
        return events;
    }

    @Override public void close() { finish(); }
}
