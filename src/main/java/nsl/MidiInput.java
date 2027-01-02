package nsl;

import javax.sound.midi.*;
import java.util.ArrayList;
import java.util.List;

/** Only an explicitly selected input is opened. Its transmitter lives for one take. */
interface MidiInput extends AutoCloseable {
    void open(Receiver destination) throws MidiUnavailableException;
    boolean connected();
    @Override void close();

    static List<MidiInput> available() {
        var result = new ArrayList<MidiInput>();
        for (MidiDevice.Info info : MidiSystem.getMidiDeviceInfo()) {
            try {
                MidiDevice device = MidiSystem.getMidiDevice(info);
                if (device.getMaxTransmitters() != 0 && !(device instanceof Sequencer)
                        && !(device instanceof Synthesizer)) result.add(new Port(device));
            } catch (MidiUnavailableException ignored) {
                // Device disappeared during enumeration.
            }
        }
        return result;
    }

    final class Port implements MidiInput {
        private final MidiDevice device;
        private Transmitter source;
        private boolean owned;

        Port(MidiDevice device) { this.device = device; }

        @Override public String toString() { return device.getDeviceInfo().getName(); }
        @Override public boolean connected() { return source != null && device.isOpen(); }

        @Override public void open(Receiver destination) throws MidiUnavailableException {
            close();
            boolean alreadyOpen = device.isOpen();
            try {
                if (!alreadyOpen) {
                    device.open();
                    owned = true;
                }
                source = device.getTransmitter();
                source.setReceiver(destination);
            } catch (MidiUnavailableException | RuntimeException e) {
                close();
                throw e;
            }
        }

        @Override public void close() {
            if (source != null) source.close();
            source = null;
            if (owned) device.close();
            owned = false;
        }
    }
}
