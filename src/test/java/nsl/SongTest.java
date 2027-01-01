package nsl;

import nsl.Song.*;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SongTest {
    private final Song song = Song.blank("Timing", 192, 4);

    @Test void positionsAndLengthsHaveDistinctOrigins() {
        assertEquals("1 1 1 1", song.position(0));
        assertEquals("1 1 1 48", song.position(47));
        assertEquals("1 1 2 1", song.position(48));
        assertEquals("1 2 3 1", song.position(288));
        assertEquals("2 1 1 1", song.position(768));
        assertEquals("4 2 0 0", song.duration(3456));
        assertEquals("5 1 0 0", Song.blank("Triple", 192, 3).duration(3072));
        assertEquals(3072, song.parsePosition("5"));
        assertThrows(IllegalArgumentException.class, () -> song.parsePosition("1 5 1 1"));
        assertThrows(IllegalArgumentException.class, () -> song.parsePosition("2 1 3 49"));
        assertThrows(IllegalArgumentException.class, () -> song.parsePosition("2049 2"));
        assertEquals(0, song.left());
        assertEquals(3072, song.right());
    }

    @Test void roundTripAcrossClocks() {
        for (int ppq : new int[]{192,384}) {
            Song timing = Song.blank("Meter", ppq, 7);
            for (int tick = 0; tick <= timing.maxTick(); tick += 779)
                assertEquals(tick, timing.parsePosition(timing.position(tick)));
            assertEquals("1 1 2 1", timing.position(ppq / 4));
            assertEquals(timing.maxTick(), timing.parsePosition("2049"));
        }
    }

    @Test void lastPatternAndTrackAreIndependent() {
        var row = Lane.blank().edit(-1, note(0, 60, 47));
        Song next = song.settings(120, 0, 768, false, false, 99)
                .withPattern(Pattern.blank().withTrack(15, row));
        assertEquals(row, next.pattern(99).tracks().get(15));
        assertEquals(Lane.blank(), next.pattern(1).tracks().get(15));
        assertEquals(Pattern.blank(), song.pattern(99));
        assertThrows(IllegalArgumentException.class, () -> song.pattern(100));
        assertThrows(IllegalArgumentException.class, () -> song.withPattern(
                Pattern.blank().withTrack(0, row.edit(-1, note(song.maxTick(), 60, 10)))));
        assertThrows(UnsupportedOperationException.class, () -> row.events().clear());
    }

    private Event note(int tick, int pitch, int length) {
        return new Event(tick, Kind.NOTE, 1, pitch, 100, length);
    }

    @Test void editsSortNotesAndLimitOverlapsOnSamePitchAndChannel() {
        assertEquals("C3", Song.pitch(60));
        Lane lane = Lane.blank().edit(-1, note(0, 72, 96))
                .edit(-1, note(0, 60, 96)).edit(-1, note(48, 60, 47));
        assertEquals(List.of(note(0,60,48), note(0,72,96), note(48,60,47)), lane.events());
        assertEquals(lane, lane.edit(0, note(0,60,200)));
        assertThrows(IllegalArgumentException.class, () -> lane.edit(-1, note(48,60,11)));
        var otherChannel = new Event(0, Kind.NOTE, 2, 60, 127, 100);
        assertTrue(lane.edit(-1, otherChannel).events().contains(otherChannel));
    }

    @Test void allFourChainsReferToTheSameEditablePattern() {
        Song arranged = song.settings(120, 0, 768, false, true, 1).withClips(List.of(
                new Clip('d', 1, 150, 100), new Clip('a', 1, 0, 100),
                new Clip('b', 1, 50, 100), new Clip('c', 1, 100, 100), new Clip('a', 1, 100, 100)));
        assertEquals(1, Midi.render(arranged,-1).getTracks().length);
        Song changed = arranged.withPattern(Pattern.blank().withTrack(0, Lane.blank().edit(-1, note(0,60,192))));
        var tracks = Midi.render(changed,-1).getTracks();
        assertEquals(5, tracks.length);
        for (int i = 1; i <= 4; i++) {
            assertEquals(50L * (i-1), tracks[i].get(0).getTick());
            assertEquals(100L + 50L * (i-1), tracks[i].get(1).getTick());
        }
        assertEquals(100, tracks[1].get(2).getTick());
        assertEquals(200, tracks[1].get(3).getTick());
        Song single = changed.settings(120,0,768,false,false,1);
        assertEquals(2, Midi.render(single,-1).getTracks().length);
        assertThrows(IllegalArgumentException.class, () -> changed.withClips(List.of(
                new Clip('b', 1, 50, 100), new Clip('b', 2, 100, 100))));
    }
}
