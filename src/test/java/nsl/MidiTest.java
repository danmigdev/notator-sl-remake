package nsl;

import nsl.Song.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sound.midi.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static javax.sound.midi.ShortMessage.*;
import static org.junit.jupiter.api.Assertions.*;

class MidiTest {
    @TempDir Path temp;

    private static Song pattern(Lane lane) {
        return new Song("Test", 192, 4, 120, 0, 768, false, false, 1,
                Map.of(1, Pattern.blank().withTrack(0, lane)), List.of());
    }

    private static Event note(int tick, int length) {
        return new Event(tick, Kind.NOTE, 4, 60, 100, length);
    }

    private record Message(long tick, int command, int channel, int a, int b) {}

    private static List<Message> messages(Track track) {
        var result = new ArrayList<Message>();
        for (int i = 0; i < track.size(); i++) {
            MidiEvent e = track.get(i);
            if (e.getMessage() instanceof ShortMessage m) {
                result.add(new Message(e.getTick(), m.getCommand(), m.getChannel() + 1, m.getData1(), m.getData2()));
            }
        }
        return result;
    }

    private Song readBack(Sequence sequence, int fileType) throws IOException {
        Path path = temp.resolve("test.mid");
        assertTrue(MidiSystem.write(sequence, fileType, path.toFile()) > 0);
        return Midi.read(path);
    }

    @Test void transformsOnlyOutputAndQuantizesOnlyNotes() {
        var lane = new Lane("A", 16, 16, 12, 35, 3, 0, false, List.of(
                new Event(12, Kind.PROGRAM, 2, 8, 0, 0),
                new Event(25, Kind.CONTROL, 4, 7, 85, 0),
                note(45, 70)));
        Sequence sequence = Midi.render(pattern(lane), -1);
        assertEquals(768, sequence.getTickLength());
        assertEquals(2_000_000, sequence.getMicrosecondLength());
        assertEquals(List.of(
                new Message(15, PROGRAM_CHANGE, 16, 8, 0),
                new Message(28, CONTROL_CHANGE, 16, 7, 85),
                new Message(51, NOTE_ON, 16, 72, 127),
                new Message(121, NOTE_OFF, 16, 72, 0)), messages(sequence.getTracks()[1]));
        assertEquals(note(45, 70), lane.events().get(2));
        var restored = new Lane("A", 0, 0, 0, 0, 0, 0, false, lane.events());
        assertEquals(List.of(
                new Message(12, PROGRAM_CHANGE, 2, 8, 0),
                new Message(25, CONTROL_CHANGE, 4, 7, 85),
                new Message(45, NOTE_ON, 4, 60, 100),
                new Message(115, NOTE_OFF, 4, 60, 0)),
                messages(Midi.render(pattern(restored), -1).getTracks()[1]));
    }

    @Test void negativeAdvanceCanSuppressDownbeatAndLaterNotesExtendPastLocator() {
        var lane = new Lane("", 0, 0, 0, -126, -3, 0, false, List.of(note(0, 12), note(790, 12)));
        Sequence sequence = Midi.render(pattern(lane), -1);
        assertTrue(sequence.getTickLength() >= 799);
        assertEquals(List.of(new Message(787, NOTE_ON, 4, 60, 1),
                new Message(799, NOTE_OFF, 4, 60, 0)), messages(sequence.getTracks()[1]));
    }

    @Test void loopUsesFirstFourBeatsOnlyAndReleasesBeforeRetrigger() {
        var lane = new Lane("", 0, 0, 0, 0, 0, 4, false, List.of(note(0, 768), note(768, 20)));
        var song = new Song("Loop", 192, 4, 120, 0, 3072, false, false, 1,
                Map.of(1, Pattern.blank().withTrack(0, lane)), List.of());
        var result = messages(Midi.render(song, -1).getTracks()[1]);
        assertEquals(8, result.size());
        for (int i = 0; i < 4; i++) {
            assertEquals(new Message(i * 768, NOTE_ON, 4, 60, 100), result.get(i * 2));
            assertEquals(new Message((i + 1) * 768, NOTE_OFF, 4, 60, 0), result.get(i * 2 + 1));
        }
    }

    @Test void arrangementUsesIndependentChainsAndTrimsNotesAtEachEntryEnd() {
        var lane = new Lane("", 0, 0, 0, 0, 0, 0, false, List.of(note(0, 1500)));
        var hidden = new Lane("", 2, 0, 0, 0, 0, 0, true, List.of(note(0, 10)));
        var first = Pattern.blank().withTrack(0, lane).withTrack(2, hidden);
        var second = Pattern.blank().withTrack(0, lane);
        Song song = new Song("Clips", 192, 4, 120, 0, 768, true, true, 1,
                Map.of(1, first, 2, second), List.of(
                        new Clip('a', 1, 0, 768), new Clip('b', 2, 0, 1536), new Clip('a', 1, 768, 768)));
        Sequence sequence = Midi.render(song, -1);
        assertEquals(1536, sequence.getTickLength());
        assertEquals(3, sequence.getTracks().length);
        List<Message> a = messages(sequence.getTracks()[1]);
        assertEquals(4, a.size());
        assertEquals(new Message(768, NOTE_OFF, 4, 60, 0), a.get(1));
        assertEquals(new Message(768, NOTE_ON, 4, 60, 100), a.get(2));
        assertEquals(1536, a.get(3).tick());
        assertEquals(1500, messages(sequence.getTracks()[2]).get(1).tick());
        assertEquals(2, Midi.render(song, 0).getTracks().length);
        assertEquals(1, Midi.render(song, 2).getTracks().length);
    }

    @Test void smfRoundTripRetainsTitleMeterTempoAndMixedChannels() throws IOException {
        var lane = new Lane("Piano", 0, 0, 0, 0, 0, 0, false, List.of(
                new Event(0, Kind.PROGRAM, 1, 9, 0, 0), new Event(3, Kind.CONTROL, 2, 7, 45, 0), note(12, 81)));
        var song = new Song("Test à", 384, 3, 113, 0, 2304, false, false, 1,
                Map.of(1, Pattern.blank().withTrack(0, lane)), List.of());
        Song imported = readBack(Midi.render(song, -1), 1);
        assertEquals(song.title(), imported.title());
        assertEquals(113, imported.bpm());
        assertEquals(384, imported.ppq());
        assertEquals(3, imported.beats());
        assertEquals(2304, imported.right());
        assertEquals(lane, imported.pattern(1).tracks().get(0));
    }

    @Test void typeZeroRescalesAbsoluteTicksAndRecognizesZeroVelocityRelease() throws Exception {
        Sequence sequence = new Sequence(Sequence.PPQ, 480);
        Track track = sequence.createTrack();
        track.add(new MidiEvent(new ShortMessage(NOTE_ON, 3, 60, 100), 60));
        track.add(new MidiEvent(new ShortMessage(NOTE_ON, 3, 60, 0), 240));
        track.add(new MidiEvent(new ShortMessage(NOTE_ON, 15, 60, 80), 480));
        track.add(new MidiEvent(new ShortMessage(NOTE_OFF, 15, 60, 33), 481));
        Song song = readBack(sequence, 0);
        assertEquals(384, song.ppq());
        assertEquals(List.of(note(48, 144), new Event(384, Kind.NOTE, 16, 60, 80, 1)),
                song.pattern(1).tracks().get(0).events());
    }

    @Test void readsFirstTempoByTimeAcrossTracksAndClosesUnpairedNotes() throws Exception {
        Sequence sequence = new Sequence(Sequence.PPQ, 96);
        Track first = sequence.createTrack();
        first.add(new MidiEvent(new MetaMessage(0x51, new byte[]{7, (byte) 0xa1, 0x20}, 3), 96));
        Track music = sequence.createTrack();
        music.add(new MidiEvent(new MetaMessage(0x51, new byte[]{9, 0x27, (byte) 0xc0}, 3), 0));
        music.add(new MidiEvent(new ShortMessage(NOTE_ON, 3, 60, 100), 0));
        music.add(new MidiEvent(new ShortMessage(NOTE_ON, 3, 60, 100), 8));
        music.add(new MidiEvent(new ShortMessage(NOTE_OFF, 3, 60, 0), 16));
        music.add(new MidiEvent(new MetaMessage(0x2f, new byte[0], 0), 24));
        Song song = readBack(sequence, 1);
        assertEquals(100, song.bpm());
        assertEquals(192, song.ppq());
        assertEquals(List.of(note(0, 32), note(16, 32)), song.pattern(1).tracks().get(0).events());
    }

    @Test void rejectsUnsupportedTimebaseTempoMeterAndLength() throws Exception {
        Sequence frames = new Sequence(Sequence.SMPTE_25, 40, 1);
        assertThrows(IOException.class, () -> readBack(frames, 0));
        for (int micros : new int[]{0, 199_999, 3_000_001}) {
            Sequence tempo = new Sequence(Sequence.PPQ, 192);
            byte[] data = {(byte) (micros >> 16), (byte) (micros >> 8), (byte) micros};
            tempo.createTrack().add(new MidiEvent(new MetaMessage(0x51, data, 3), 0));
            assertThrows(IOException.class, () -> readBack(tempo, 0));
        }
        Sequence meter = new Sequence(Sequence.PPQ, 192);
        meter.createTrack().add(new MidiEvent(new MetaMessage(0x58, new byte[]{6, 3, 24, 8}, 4), 0));
        assertThrows(IOException.class, () -> readBack(meter, 0));
        Sequence longSong = new Sequence(Sequence.PPQ, 96);
        longSong.createTrack().add(new MidiEvent(new ShortMessage(CONTROL_CHANGE, 0, 1, 2),
                384L * Song.MAX_BARS + 1));
        assertThrows(IOException.class, () -> readBack(longSong, 0));
    }

    @Test void refusesTooManyMusicalTracks() throws Exception {
        Sequence crowded = new Sequence(Sequence.PPQ, 192);
        for (int i = 0; i < 17; i++) {
            crowded.createTrack().add(new MidiEvent(new ShortMessage(CONTROL_CHANGE, 0, 1, 2), 0));
        }
        assertThrows(IOException.class, () -> readBack(crowded, 1));
    }

    @Test void cleansPaddedTrackNamesAndIgnoresUnsupportedMessages() throws Exception {
        Sequence sequence = new Sequence(Sequence.PPQ, 192);
        Track track = sequence.createTrack();
        track.add(new MidiEvent(new MetaMessage(3, new byte[]{'A', 0, 'B', 0}, 4), 0));
        track.add(new MidiEvent(new ShortMessage(PITCH_BEND, 2, 0, 64), 5));
        track.add(new MidiEvent(new ShortMessage(CONTROL_CHANGE, 2, 1, 2), 10));
        Song song = readBack(sequence, 0);
        assertEquals("A B", song.title());
        var lane = song.pattern(1).tracks().get(0);
        assertEquals("A B", lane.name());
        assertEquals(List.of(new Event(10, Kind.CONTROL, 3, 1, 2, 0)), lane.events());
    }
}
