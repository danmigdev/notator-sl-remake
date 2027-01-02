package nsl;

import nsl.Song.Event;
import nsl.Song.Lane;
import org.junit.jupiter.api.Test;

import javax.sound.midi.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static javax.sound.midi.ShortMessage.*;
import static nsl.Song.Kind.*;
import static org.junit.jupiter.api.Assertions.*;

class MidiTakeTest {
    private record Output(int command, int channel, int a, int b) {}

    private static final class Monitor implements Receiver {
        final List<Output> messages = new ArrayList<>();
        boolean closed;

        @Override public void send(MidiMessage message, long timestamp) {
            assertEquals(-1, timestamp);
            var m = (ShortMessage) message;
            messages.add(new Output(m.getCommand(), m.getChannel(), m.getData1(), m.getData2()));
        }

        @Override public void close() { closed = true; }
    }

    private final AtomicInteger clock = new AtomicInteger();
    private final Monitor monitor = new Monitor();

    private void send(MidiTake take, int at, int command, int channel, int a, int b)
            throws InvalidMidiDataException {
        clock.set(at);
        take.send(new ShortMessage(command, channel, a, b), 999_999);
    }

    @Test void capturesOriginalValuesAndAppliesOnlyLiveTransformsToOutput() throws Exception {
        var target = new Lane("Input", 7, 16, 12, 45, 99, 0, false, List.of());
        var take = new MidiTake(target, clock::get, 960, monitor);
        send(take, 31, NOTE_ON, 2, 60, 100);
        assertEquals(0, take.count());
        send(take, 32, PROGRAM_CHANGE, 0, 20, 0);
        send(take, 33, CONTROL_CHANGE, 4, 7, 84);
        assertEquals(2, take.count());
        send(take, 77, NOTE_OFF, 2, 60, 25);
        assertEquals(3, take.count());
        assertEquals(List.of(
                new Event(31, NOTE, 3, 60, 100, 46),
                new Event(32, PROGRAM, 1, 20, 0, 0),
                new Event(33, CONTROL, 5, 7, 84, 0)), take.finish());
        assertEquals(List.of(
                new Output(NOTE_ON, 6, 72, 127),
                new Output(PROGRAM_CHANGE, 6, 20, 0),
                new Output(CONTROL_CHANGE, 6, 7, 84),
                new Output(NOTE_OFF, 6, 72, 25)), monitor.messages);
        assertTrue(target.events().isEmpty());
    }

    @Test void overlappingAttacksPairFifoBySourceChannelAndPitch() throws Exception {
        var take = new MidiTake(Lane.blank(), clock::get, 100, null);
        send(take, 1, NOTE_OFF, 7, 60, 0);
        send(take, 2, NOTE_ON, 7, 60, 30);
        send(take, 3, NOTE_ON, 7, 60, 55);
        send(take, 4, NOTE_ON, 15, 60, 20);
        send(take, 5, NOTE_ON, 7, 61, 90);
        send(take, 6, NOTE_ON, 15, 60, 0);
        send(take, 8, NOTE_OFF, 7, 61, 0);
        send(take, 9, NOTE_ON, 7, 60, 0);
        send(take, 21, NOTE_OFF, 7, 60, 0);
        assertEquals(List.of(
                new Event(2, NOTE, 8, 60, 30, 7), new Event(3, NOTE, 8, 60, 55, 18),
                new Event(4, NOTE, 16, 60, 20, 2), new Event(5, NOTE, 8, 61, 90, 3)), take.finish());
    }

    @Test void countInIsAudibleAndHeldNotesAreClippedAtZero() throws Exception {
        var take = new MidiTake(Lane.blank(), clock::get, 100, monitor);
        send(take, -24, CONTROL_CHANGE, 0, 1, 70);
        send(take, -20, PROGRAM_CHANGE, 1, 40, 0);
        send(take, -7, NOTE_ON, 1, 60, 64);
        send(take, -6, NOTE_ON, 1, 60, 0);
        send(take, -4, NOTE_ON, 1, 60, 80);
        assertEquals(0, take.count());
        assertEquals(5, monitor.messages.size());
        send(take, 9, NOTE_OFF, 1, 60, 0);
        assertEquals(List.of(new Event(0, NOTE, 2, 60, 80, 9)), take.finish());
    }

    @Test void closeDuringCountInReleasesSoundWithoutCreatingEvents() throws Exception {
        var take = new MidiTake(Lane.blank(), clock::get, 100, monitor);
        send(take, -24, NOTE_ON, 4, 61, 75);
        take.close();
        assertTrue(take.finish().isEmpty());
        assertEquals(new Output(NOTE_OFF, 4, 61, 0), monitor.messages.get(1));
    }

    @Test void stopClosesHeldNotesResetsOnlyActivePedalsAndIgnoresLateInput() throws Exception {
        var target = new Lane("", 0, 0, -12, -90, 0, 0, false, List.of());
        var take = new MidiTake(target, clock::get, 100, monitor);
        send(take, 0, CONTROL_CHANGE, 5, 64, 127);
        send(take, 1, CONTROL_CHANGE, 4, 64, 127);
        send(take, 2, CONTROL_CHANGE, 4, 64, 0);
        send(take, 10, NOTE_ON, 5, 60, 55);
        clock.set(51);
        var result = take.finish();
        assertEquals(4, take.count());
        assertEquals(new Event(10, NOTE, 6, 60, 55, 41), result.get(3));
        assertThrows(UnsupportedOperationException.class, result::clear);
        take.close();
        send(take, 54, NOTE_ON, 5, 61, 44);
        assertSame(result, take.finish());
        assertFalse(monitor.closed);
        assertEquals(List.of(new Output(NOTE_ON, 5, 48, 1), new Output(NOTE_OFF, 5, 48, 0),
                new Output(CONTROL_CHANGE, 5, 64, 0)), monitor.messages.subList(3, monitor.messages.size()));
    }

    @Test void outOfRangeTransposeSuppressesOnlyMonitoringAndReleaseRespectsEnd() throws Exception {
        var target = new Lane("", 2, 0, 50, 0, 0, 0, false, List.of());
        var take = new MidiTake(target, clock::get, 100, monitor);
        send(take, 90, NOTE_ON, 5, 101, 80);
        send(take, 97, NOTE_ON, 5, 60, 80);
        send(take, 97, NOTE_OFF, 5, 60, 0);
        send(take, 99, NOTE_ON, 7, 62, 33);
        send(take, 100, PROGRAM_CHANGE, 7, 3, 0);
        send(take, 110, NOTE_OFF, 5, 101, 0);
        send(take, 112, NOTE_ON, 5, 68, 80);
        assertEquals(List.of(new Event(90, NOTE, 6, 101, 80, 10),
                new Event(97, NOTE, 6, 60, 80, 1), new Event(99, NOTE, 8, 62, 33, 1)), take.finish());
        assertEquals(4, monitor.messages.size());
        assertEquals(new Output(NOTE_OFF, 1, 112, 0), monitor.messages.get(3));
    }

    @Test void unsupportedAndLateMessagesDoNotReadClockAndDeviceCanReuseInput() throws Exception {
        var take = new MidiTake(Lane.blank(), clock::getAndIncrement, 100, null);
        take.send(new MetaMessage(), -1);
        take.send(new ShortMessage(PITCH_BEND, 2, 0, 64), -1);
        var input = new ShortMessage(NOTE_ON, 0, 62, 95);
        take.send(input, -1);
        input.setMessage(NOTE_ON, 0, 64, 85);
        take.send(input, -1);
        assertEquals(List.of(new Event(0, NOTE, 1, 62, 95, 2), new Event(1, NOTE, 1, 64, 85, 1)),
                take.finish());
        take.send(input, -1);
        take.close();
        assertEquals(3, clock.get());
    }

    @Test void monitorDisconnectionDoesNotLoseInput() throws Exception {
        var unavailable = new Receiver() {
            @Override public void send(MidiMessage msg, long timestamp) { throw new IllegalStateException(); }
            @Override public void close() { fail("Shared output was closed"); }
        };
        var take = new MidiTake(Lane.blank(), clock::get, 100, unavailable);
        send(take, 1, NOTE_ON, 0, 60, 90);
        clock.set(20);
        assertEquals(List.of(new Event(1, NOTE, 1, 60, 90, 19)), take.finish());
    }

    @Test void boundedTakeReservesSpaceForOutstandingNotes() throws Exception {
        var take = new MidiTake(Lane.blank(), clock::get, 100, null);
        var attack = new ShortMessage(NOTE_ON, 0, 60, 100);
        var control = new ShortMessage(CONTROL_CHANGE, 0, 1, 80);
        for (int i = 0; i <= MidiTake.MAX_HELD; i++) take.send(attack, -1);
        for (int i = 0; i <= MidiTake.MAX_EVENTS; i++) take.send(control, -1);
        assertEquals(MidiTake.MAX_EVENTS - MidiTake.MAX_HELD, take.count());
        send(take, 10, NOTE_OFF, 0, 60, 0);
        assertEquals(MidiTake.MAX_EVENTS - MidiTake.MAX_HELD + 1, take.count());
        assertEquals(MidiTake.MAX_EVENTS, take.finish().size());
    }

    @Test void concurrentInputsAndFinishShareOneImmutableResult() throws Exception {
        var take = new MidiTake(Lane.blank(), () -> 1, 100, null);
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> recordInput(take, 4));
            var second = pool.submit(() -> recordInput(take, 5));
            first.get(5, TimeUnit.SECONDS);
            second.get(5, TimeUnit.SECONDS);
            var a = pool.submit(take::finish);
            var b = pool.submit(take::finish);
            assertSame(a.get(5, TimeUnit.SECONDS), b.get(5, TimeUnit.SECONDS));
            assertEquals(500, take.count());
        } finally {
            pool.shutdownNow();
        }
    }

    private static int recordInput(MidiTake take, int channel) throws InvalidMidiDataException {
        for (int i = 0; i < 250; i++) {
            take.send(new ShortMessage(NOTE_ON, channel, 60, 95), -1);
            take.send(new ShortMessage(NOTE_OFF, channel, 60, 0), -1);
        }
        return take.count();
    }
}
