package nsl;

import javax.sound.midi.*;
import java.util.Objects;

/** Java Sound transport. All commands are issued from the Swing event thread. */
final class Transport implements AutoCloseable {
    private Sequencer player;
    private Synthesizer synth;
    private final Receiver testOutput;
    private int stoppedAt;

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
            player.getTransmitter().setReceiver(output);
        } catch (MidiUnavailableException | RuntimeException e) {
            close();
            throw new MidiUnavailableException("Cannot open Java Sound. Check the audio output and try Start again. "
                    + e.getMessage());
        }
    }

    boolean running() { return player != null && player.isRunning(); }

    int tick() {
        if (player != null && player.getSequence() != null) return (int) player.getTickPosition();
        return stoppedAt;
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
        player.setSequence(sequence);
        player.setLoopStartPoint(song.cycle() ? song.left() : 0);
        player.setLoopEndPoint(-1);
        player.setLoopCount(song.cycle() ? Sequencer.LOOP_CONTINUOUSLY : 0);
        if (position >= sequence.getTickLength() || song.cycle() && position < song.left())
            position = song.cycle() ? song.left() : 0;
        player.setTickPosition(position);
        player.setTempoInBPM(song.bpm());
        player.start();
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
            if (position > player.getTickLength()) {
                // A stopped cursor may be beyond the last rendered sequence.
                close();
            } else player.setTickPosition(position);
        }
    }

    @Override public void close() {
        if (player != null) player.close();
        if (synth != null) synth.close();
        player = null;
        synth = null;
    }
}
