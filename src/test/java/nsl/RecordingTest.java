package nsl;

import nsl.Song.*;
import org.junit.jupiter.api.Test;

import javax.sound.midi.*;
import javax.swing.*;
import java.util.ArrayList;
import java.util.List;

import static javax.sound.midi.ShortMessage.*;
import static org.junit.jupiter.api.Assertions.*;

class RecordingTest {
    private static final Event SOURCE = new Event(100,Kind.NOTE,1,55,80,40);

    static class Keyboard implements MidiInput {
        Receiver receiver;
        public void open(Receiver receiver) throws MidiUnavailableException { this.receiver=receiver; }
        public boolean connected() { return receiver!=null; }
        public void close() { receiver=null; }
        void key(int velocity) {
            try {
                receiver.send(new ShortMessage(NOTE_ON,1,60,velocity),-1);
            } catch (InvalidMidiDataException e) { throw new AssertionError(e); }
        }
    }

    private static Studio studio(Keyboard keyboard) {
        var sink=new Receiver() {
            public void send(MidiMessage m,long t) {}
            public void close() {}
        };
        var s=new Studio(new Transport(sink));
        s.input=keyboard;
        s.setLane(Lane.blank().withEvents(List.of(SOURCE)));
        s.countBars=0;
        return s;
    }

    @Test void countInOffsetsBackingAndKeepsMetronomeOutOfSource() throws Exception {
        Song base=Song.blank("Pre-roll",192,4).withPattern(
                Pattern.blank().withTrack(0,Lane.blank().withEvents(List.of(SOURCE))));
        Sequence sequence=Transport.recording(base,-1,0,true,1,true);
        Track[] tracks=sequence.getTracks();
        assertEquals(3,tracks.length);
        assertEquals(868,tracks[1].get(0).getTick());
        List<Long> clicks=new ArrayList<>();
        for (int i=0;i<tracks[2].size();i++) {
            MidiEvent e=tracks[2].get(i);
            if (e.getTick()>=base.bar()) break;
            if (e.getMessage() instanceof ShortMessage message && message.getCommand()==NOTE_ON)
                clicks.add(e.getTick());
        }
        assertEquals(List.of(0L,192L,384L,576L),clicks);
        assertEquals(base.maxTick()+768L,sequence.getTickLength());
        assertEquals(1,Transport.recording(base,-1,0,false,0,false).getTracks().length);
        assertEquals(List.of(SOURCE),base.pattern(1).tracks().get(0).events());
    }

    @Test void replaceAndMergeAreSingleUndoableEdits() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var keyboard=new Keyboard();
            Studio s=studio(keyboard);
            try {
                Song initial=s.song;
                for (boolean merge : new boolean[]{false,true}) {
                    s.record(merge,false);
                    assertTrue(s.recording());
                    assertTrue(s.transport.running());
                    keyboard.key(100);
                    keyboard.key(0);
                    s.stop();
                    assertFalse(keyboard.connected());
                    assertFalse(s.recording());
                    assertEquals(merge ? 2 : 1,s.lane().events().size());
                    assertEquals(merge,s.lane().events().contains(SOURCE));
                    assertTrue(s.lane().events().stream().anyMatch(e -> e.channel()==2 && e.data1()==60));
                    assertEquals("**OK**",s.lane().name());
                    s.history(false);
                    assertEquals(initial,s.song);
                }
            } finally { s.close(); }
        });
    }

    @Test void dropKeepsRunningAndDoesNotRedirectToAnotherTrack() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var keyboard=new Keyboard();
            Studio s=studio(keyboard);
            try {
                s.start();
                s.seek(700);
                s.drop();
                assertTrue(s.recording());
                s.chooseTrack(1);
                keyboard.key(99);
                s.drop();
                assertFalse(s.recording());
                assertTrue(s.transport.running());
                assertTrue(s.tick()>=700);
                assertEquals(0,s.track);
                assertEquals(2,s.lane().events().size());
                assertTrue(s.current().tracks().get(1).events().isEmpty());
                s.stop();
                s.drop();
                assertTrue(s.recording());
                assertFalse(s.transport.running());
                s.pause();
                assertTrue(s.transport.running());
                s.pause();
                assertTrue(s.recording());
                assertFalse(s.transport.running());
                s.stop();
                assertFalse(s.recording());
            } finally { s.close(); }
        });
    }

    @Test void failedInputCannotEraseTheTrack() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var s=studio(new Keyboard() {
                @Override public void open(Receiver destination) throws MidiUnavailableException {
                    throw new MidiUnavailableException("Test disconnected input");
                }
            });
            try {
                Song before=s.song;
                s.countBars=1;
                assertThrows(MidiUnavailableException.class,() -> s.beginTake(false,false));
                assertEquals(before,s.song);
                assertFalse(s.recording());
                assertFalse(s.transport.running());
                assertEquals(0,s.tick());
            } finally { s.close(); }
        });
    }

    @Test void losingTheDeviceEndsHeldNotesAndPreservesAnUndoStep() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Keyboard keyboard=new Keyboard();
            Studio s=studio(keyboard);
            try {
                Song before=s.song;
                s.record(true,false);
                keyboard.key(92);
                keyboard.close();
                assertTrue(s.stopIfDisconnected());
                assertFalse(s.transport.running());
                assertFalse(s.recording());
                assertEquals(2,s.lane().events().size());
                assertTrue(s.lane().events().stream().anyMatch(e -> e.data1()==60 && e.length()>0));
                s.history(false);
                assertEquals(before,s.song);
            } finally { s.close(); }
        });
    }
}
