package nsl;

import nsl.Song.*;
import org.junit.jupiter.api.Test;
import javax.sound.midi.*;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class TransportTest {
    @Test void startPriorityAndExcludedRightBoundary() throws Exception {
        Song base = Song.blank("Boundary",192,4).withClips(List.of(new Clip('b', 1, 770, 5000)));
        assertEquals(0, Transport.startAt(base,0));
        assertEquals(768, Transport.startAt(base.settings(120,0,3072,false,true,1),0));
        assertEquals(50, Transport.startAt(base.settings(120,50,3072,true,true,1),0));
        var lane = Lane.blank().withEvents(List.of(
                new Event(3071,Kind.CONTROL,1,7,90,0), new Event(3072,Kind.NOTE,1,60,90,96)));
        var cycle = base.settings(120,0,3072,true,false,1).withPattern(Pattern.blank().withTrack(0,lane));
        Sequence result = Transport.playback(cycle,-1);
        assertEquals(3072,result.getTickLength());
        assertEquals(2,result.getTracks()[1].size());
        assertEquals(3071,result.getTracks()[1].get(0).getTick());
        assertInstanceOf(MetaMessage.class,result.getTracks()[1].get(1).getMessage());
    }

    @Test void realSequencerLoopsToLeftPausesAndRewindsWithoutAudioDevice() throws Exception {
        var repeated = new CountDownLatch(2);
        var outside = new AtomicBoolean();
        Receiver sink = new Receiver() {
            public void close() {}
            public void send(MidiMessage msg, long time) {
                if (msg instanceof ShortMessage m && m.getCommand() == ShortMessage.NOTE_ON && m.getData2() > 0) {
                    if (m.getData1() == 60) repeated.countDown();
                    else outside.set(true);
                }
            }
        };
        var lane = Lane.blank().withEvents(List.of(new Event(0,Kind.NOTE,1,48,90,12),
                new Event(192,Kind.NOTE,1,60,90,48), new Event(384,Kind.NOTE,1,72,90,12)));
        Song song = Song.blank("Cycle",192,4).settings(240,192,384,true,false,1)
                .withPattern(Pattern.blank().withTrack(0,lane));
        try (var transport = new Transport(sink)) {
            transport.start(song,-1,-1);
            assertTrue(repeated.await(5,TimeUnit.SECONDS));
            transport.pause();
            assertFalse(transport.running());
            int at = transport.tick();
            assertTrue(at >= 192 && at <= 384);
            assertFalse(outside.get());
            transport.play(song,-1,at);
            assertTrue(transport.running());
            transport.stop();
            assertFalse(transport.running());
            assertTrue(transport.tick() >= 192);
            transport.stop();
            assertEquals(0,transport.tick());
        }
    }
}
