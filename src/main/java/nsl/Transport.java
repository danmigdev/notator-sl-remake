package nsl;

import javax.sound.midi.*;
import java.util.Objects;

/** Java Sound transport. All commands are issued from the Swing event thread. */
final class Transport implements AutoCloseable {
    private volatile Sequencer player;
    private Synthesizer synth;
    private Receiver receiver;
    private final Receiver testOutput;
    private int stoppedAt, clickTrack = -1;
    private volatile int leadIn;

    Transport() { testOutput = null; }
    Transport(Receiver output) { testOutput = Objects.requireNonNull(output); }

    private void connect() throws MidiUnavailableException {
        if (player != null) return;
        try {
            player = MidiSystem.getSequencer(false);
            if (player == null) throw new MidiUnavailableException("No sequencer");
            player.open();
            Receiver output = testOutput;
            if (output == null) {
                synth = MidiSystem.getSynthesizer();
                synth.open();
                output = synth.getReceiver();
            }
            receiver = output;
            player.getTransmitter().setReceiver(output);
        } catch (MidiUnavailableException | RuntimeException e) {
            close();
            throw new MidiUnavailableException("Cannot open Java Sound. Check the audio output and try Start again. "
                    + e.getMessage());
        }
    }

    boolean running() { return player != null && player.isRunning(); }

    int tick() {
        Sequencer clock = player;
        if (clock != null && clock.getSequence() != null) return (int) clock.getTickPosition() - leadIn;
        return stoppedAt;
    }

    Receiver output() throws MidiUnavailableException {
        connect();
        return receiver;
    }

    static int startAt(Song song, int entry) {
        if (song.cycle()) return song.left();
        if (song.arrange() && entry >= 0 && entry < song.clips().size())
            return song.clips().get(entry).start() / song.bar() * song.bar();
        return 0;
    }

    void start(Song song, int solo, int entry) throws MidiUnavailableException, InvalidMidiDataException {
        play(song, solo, startAt(song, entry));
    }

    void play(Song song, int solo, int position) throws MidiUnavailableException, InvalidMidiDataException {
        Sequence sequence = playback(song, solo);
        connect();
        player.stop();
        endClick();
        leadIn = 0;
        player.setSequence(sequence);
        for (int i=0;i<sequence.getTracks().length;i++) player.setTrackMute(i,false);
        player.setLoopStartPoint(song.cycle() ? song.left() : 0);
        player.setLoopEndPoint(-1);
        player.setLoopCount(song.cycle() ? Sequencer.LOOP_CONTINUOUSLY : 0);
        if (position >= sequence.getTickLength() || song.cycle() && position < song.left())
            position = song.cycle() ? song.left() : 0;
        player.setTickPosition(position);
        player.setTempoInBPM(song.bpm());
        player.start();
    }

    // The metronome is part of the recording sequence, so UI repaint timing
    // cannot move the clicks or create drift relative to the MIDI input clock.
    static Sequence recording(Song song, int solo, int track, boolean merge, int countBars, boolean click)
            throws InvalidMidiDataException {
        Song.Pattern pattern = song.pattern(song.active());
        if (!merge) {
            pattern = pattern.withTrack(track, Song.Lane.blank());
            song = song.withPattern(pattern);
        }
        Song backing = song.settings(song.bpm(),0,song.maxTick(),false,false,song.active());
        Sequence source = Midi.render(backing,solo);
        int offset = countBars*song.bar();
        var result = new Sequence(Sequence.PPQ,song.ppq());
        for (Track from : source.getTracks()) {
            Track target = result.createTrack();
            for (int i=0;i<from.size();i++) {
                MidiEvent event = from.get(i);
                boolean header = event.getMessage() instanceof MetaMessage m && m.getType()!=0x2f;
                target.add(new MidiEvent(event.getMessage(),header ? 0 : event.getTick()+offset));
            }
        }
        if (click) {
            Track metronome = result.createTrack();
            for (int tick=0;tick<offset+song.maxTick();tick+=song.ppq()) {
                int volume = tick % song.bar()==0 ? 98 : 70;
                metronome.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_ON,9,37,volume),tick));
                metronome.add(new MidiEvent(new ShortMessage(ShortMessage.NOTE_OFF,9,37,0),tick+song.ppq()/8));
            }
        }
        return result;
    }

    void prepareRecord(Song song,int solo,int track,boolean merge,int countBars,boolean click)
            throws MidiUnavailableException,InvalidMidiDataException {
        Sequence sequence = recording(song,solo,track,merge,countBars,click);
        connect();
        player.stop();
        endClick();
        leadIn = countBars*song.bar();
        player.setSequence(sequence);
        for (int i=0;i<sequence.getTracks().length;i++) player.setTrackMute(i,false);
        player.setLoopStartPoint(0);
        player.setLoopEndPoint(-1);
        player.setLoopCount(0);
        player.setTickPosition(0);
        player.setTempoInBPM(song.bpm());
        if (click) clickTrack = sequence.getTracks().length-1;
    }

    void resume() { player.start(); }

    void endClick() {
        if (clickTrack >= 0 && player != null) {
            player.setTrackMute(clickTrack,true);
            clickTrack = -1;
        }
    }

    // PDF p. 39. Trim at the exclusive locator before looping. Java Sound's loop
    // endpoints alone can let the first event of the next bar escape.
    static Sequence playback(Song song, int solo) throws InvalidMidiDataException {
        Sequence source = Midi.render(song, solo);
        if (!song.cycle()) return source;
        var result = new Sequence(Sequence.PPQ, song.ppq());
        for (Track from : source.getTracks()) {
            Track track = result.createTrack();
            for (int i = 0; i < from.size(); i++) {
                MidiEvent event = from.get(i);
                if (event.getMessage() instanceof MetaMessage m && m.getType() == 0x2f) continue;
                if (event.getTick() < song.right()) track.add(event);
            }
            track.add(new MidiEvent(new MetaMessage(0x2f, new byte[0], 0), song.right()));
        }
        return result;
    }

    void pause() {
        if (player != null) player.stop();
    }

    void stop() {
        if (running()) pause();
        else {
            seek(0);
            if (synth != null) {
                for (MidiChannel channel : synth.getChannels()) {
                    if (channel == null) continue;
                    channel.allNotesOff();
                    channel.resetAllControllers();
                }
            }
        }
    }

    void seek(int position) {
        stoppedAt = position;
        if (player != null && player.getSequence() != null) {
            if (position + leadIn > player.getTickLength()) {
                // A stopped cursor may be beyond the last rendered sequence.
                close();
            } else player.setTickPosition(position + leadIn);
        }
    }

    @Override public void close() {
        if (player != null) player.close();
        if (synth != null) synth.close();
        player = null;
        synth = null;
        receiver = null;
        clickTrack = -1;
        leadIn = 0;
    }
}
