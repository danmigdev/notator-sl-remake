package nsl;

import nsl.Song.*;

import javax.sound.midi.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static javax.sound.midi.ShortMessage.*;

/** Flattens playback parameters for Java Sound and imports SMF tracks into one pattern. */
public final class Midi {
    private Midi() {}

    private static final int NAME = 0x03, END = 0x2f, TEMPO = 0x51, METER = 0x58;
    private static final int MAX_MESSAGES = 500_000;

    /** The transport applies cycle locators. Export always contains a single linear pass. */
    public static Sequence render(Song song, int soloTrack) {
        if (soloTrack < -1 || soloTrack >= 16) throw new IllegalArgumentException("Invalid solo track");
        try {
            Sequence sequence = new Sequence(Sequence.PPQ, song.ppq());
            Track conductor = sequence.createTrack();
            meta(conductor, NAME, 0, song.title().getBytes(StandardCharsets.UTF_8));
            int micros = (60_000_000 + song.bpm() / 2) / song.bpm();
            meta(conductor, TEMPO, 0, (byte) (micros >> 16), (byte) (micros >> 8), (byte) micros);
            meta(conductor, METER, 0, (byte) song.beats(), (byte) 2, (byte) 24, (byte) 8);

            var renderer = new Renderer(song, soloTrack);
            int end;
            if (song.arrange()) {
                end = song.clips().stream().mapToInt(Clip::end).max().orElse(song.right());
                for (Clip clip : song.clips()) {
                    renderer.place(clip.pattern(), clip.chain(), clip.start(), clip.length());
                }
            } else {
                end = patternEnd(song);
                renderer.place(song.active(), 'a', 0, end);
            }
            meta(conductor, END, end);
            for (Part part : renderer.parts.values()) part.writeTo(sequence);
            return sequence;
        } catch (InvalidMidiDataException e) {
            throw new IllegalArgumentException("Cannot render MIDI data", e);
        }
    }

    private static int patternEnd(Song song) {
        int end = song.right();
        for (Lane lane : song.pattern(song.active()).tracks()) {
            if (lane.loop() != 0) continue;
            for (Event event : lane.events()) {
                int last = Math.max(event.tick(), onset(song, lane, event)) + Math.max(1, event.length());
                end = Math.max(end, last);
            }
        }
        return Math.min(song.maxTick(), end);
    }

    private static int onset(Song song, Lane lane, Event event) {
        int tick = event.kind() == Kind.NOTE ? lane.quantized(event.tick(), song.ppq()) : event.tick();
        return tick + lane.delay();
    }

    private static void meta(Track track, int type, int tick, byte... data) throws InvalidMidiDataException {
        track.add(new MidiEvent(new MetaMessage(type, data, data.length), tick));
    }

    // Collect by chain and lane, then sort once. Inserting a long second pass into a
    // Java Sound track one message at a time in the middle can take quadratic time.
    private record Part(String name, List<MidiEvent> messages) {
        void writeTo(Sequence sequence) throws InvalidMidiDataException {
            Track track = sequence.createTrack();
            if (!name.isBlank()) meta(track, NAME, 0, name.getBytes(StandardCharsets.UTF_8));
            messages.sort(Comparator.comparingLong(MidiEvent::getTick).thenComparingInt(e ->
                    switch (((ShortMessage) e.getMessage()).getCommand()) {
                        case NOTE_OFF -> 0;
                        case NOTE_ON -> 2;
                        default -> 1;
                    }));
            messages.forEach(track::add);
        }
    }

    private static final class Renderer {
        private final Song song;
        private final int solo;
        private final Map<Integer, Part> parts = new TreeMap<>();
        private int remaining = MAX_MESSAGES;
        private int visits;

        Renderer(Song song, int solo) {
            this.song = song;
            this.solo = solo;
        }

        void place(int pattern, char chain, int start, int length) throws InvalidMidiDataException {
            if (solo >= 0 && pattern != song.active()) return;
            var tracks = song.pattern(pattern).tracks();
            for (int i = 0; i < tracks.size(); i++) {
                Lane lane = tracks.get(i);
                if (lane.hidden() || (solo >= 0 && i != solo)) continue;
                int key = (chain - 'a') * 16 + i;
                visits += lane.events().size();
                if (visits > 4 * MAX_MESSAGES) {
                    throw new IllegalArgumentException("Too many source events across arrangement entries");
                }
                for (Event event : lane.events()) {
                    emit(key, lane, event, start, length);
                }
            }
        }

        private void emit(int key, Lane lane, Event event, int start, int length) throws InvalidMidiDataException {
            int period = lane.loop() * song.ppq();
            if (period > 0 && event.tick() >= period) return;
            int at = onset(song, lane, event);
            if (at < 0 && period > 0) at = Math.floorMod(at, period);
            if (at < 0 || at >= length) return;
            boolean note = event.kind() == Kind.NOTE;
            int data1 = event.data1() + (note ? lane.transpose() : 0);
            if (data1 < 0 || data1 > 127) return;
            int data2 = note ? Math.max(1, Math.min(127, event.data2() + lane.velocity())) : event.data2();
            int channel = (lane.channel() == 0 ? event.channel() : lane.channel()) - 1;
            int command = switch (event.kind()) {
                case NOTE -> NOTE_ON;
                case PROGRAM -> PROGRAM_CHANGE;
                case CONTROL -> CONTROL_CHANGE;
            };
            int step = period > 0 ? period : length;
            int repeats = 1 + (length - 1 - at) / step;
            remaining -= repeats * (note ? 2 : 1);
            if (remaining < 0) {
                throw new IllegalArgumentException("Playback exceeds " + MAX_MESSAGES + " MIDI messages");
            }
            Part part = parts.computeIfAbsent(key, k -> new Part(lane.name(), new ArrayList<>()));
            for (; at < length; at += step) {
                part.messages().add(new MidiEvent(new ShortMessage(command, channel, data1, data2), start + at));
                if (note) {
                    int off = start + Math.min(length, at + event.length());
                    part.messages().add(new MidiEvent(new ShortMessage(NOTE_OFF, channel, data1, 0), off));
                }
            }
        }
    }

    public static Song read(Path file) throws IOException {
        if (Files.size(file) > 8 * 1024 * 1024) throw new IOException("MIDI import limit is 8 MiB");
        try {
            Sequence sequence = MidiSystem.getSequence(file.toFile());
            if (sequence.getDivisionType() != Sequence.PPQ || sequence.getResolution() <= 0) {
                throw new IOException("Only positive PPQ timebases are supported");
            }
            long messages = 0;
            for (Track track : sequence.getTracks()) messages += track.size();
            if (messages > MAX_MESSAGES + 256) throw new IOException("Too many MIDI messages to import");

            int bpm = readTempo(firstMeta(sequence, TEMPO));
            int beats = readBeats(firstMeta(sequence, METER));
            int ppq = sequence.getResolution() <= 192 ? 192 : 384;
            int bar = beats * ppq;
            var clock = new Clock(sequence.getResolution(), ppq, Song.MAX_BARS * bar);
            int end = clock.tick(sequence.getTickLength());
            String title = name(firstMeta(sequence, NAME), file.getFileName().toString());
            Pattern pattern = Pattern.blank();
            int count = 0;
            for (Track track : sequence.getTracks()) {
                Lane lane = readLane(track, clock);
                if (lane.events().isEmpty()) continue;
                if (count >= 16) throw new IOException("More than 16 musical MIDI tracks");
                pattern = pattern.withTrack(count++, lane);
            }
            int right = Math.max(bar, end);
            return new Song(title, ppq, beats, bpm, 0, right, false, false, 1, Map.of(1, pattern), List.of());
        } catch (InvalidMidiDataException | IllegalArgumentException e) {
            throw new IOException("Cannot import MIDI file: " + e.getMessage(), e);
        }
    }

    private static MetaMessage firstMeta(Sequence sequence, int type) {
        long first = Long.MAX_VALUE;
        MetaMessage result = null;
        for (Track track : sequence.getTracks()) {
            for (int i = 0; i < track.size() && track.get(i).getTick() < first; i++) {
                MidiEvent event = track.get(i);
                if (event.getMessage() instanceof MetaMessage meta && meta.getType() == type) {
                    first = event.getTick();
                    result = meta;
                    break;
                }
            }
        }
        return result;
    }

    private static String name(MetaMessage message, String fallback) {
        String text = message == null ? "" : new String(message.getData(), StandardCharsets.UTF_8)
                .replaceAll("\\p{Cc}", " ").strip();
        if (text.isEmpty()) text = fallback;
        if (text.length() <= 80) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(79)) ? 79 : 80);
    }

    private static int readTempo(MetaMessage message) throws IOException {
        if (message == null) return 120;
        byte[] data = message.getData();
        if (data.length != 3) throw new IOException("Malformed MIDI tempo");
        int micros = (data[0] & 255) << 16 | (data[1] & 255) << 8 | (data[2] & 255);
        if (micros < 200_000 || micros > 3_000_000) throw new IOException("Tempo must be 20–300 BPM");
        return (60_000_000 + micros / 2) / micros;
    }

    private static int readBeats(MetaMessage message) throws IOException {
        if (message == null) return 4;
        byte[] data = message.getData();
        if (data.length != 4 || data[0] < 1 || data[0] > 16 || data[1] != 2) {
            throw new IOException("Supported MIDI meters are 1/4 through 16/4");
        }
        return data[0];
    }

    private record Clock(int source, int ppq, int maxTick) {
        int tick(long original) throws IOException {
            if (original < 0 || original > (long) maxTick * source / ppq) {
                throw new IOException("MIDI file exceeds " + Song.MAX_BARS + " bars");
            }
            return (int) ((original * ppq + source / 2) / source);
        }
    }

    // Match overlapping notes FIFO within each channel and pitch. Use the same
    // rounded absolute clock for both endpoints to avoid accumulated timing error.
    private static Lane readLane(Track track, Clock clock) throws IOException {
        var pending = new HashMap<Integer, Deque<MidiEvent>>();
        var events = new ArrayList<Event>();
        String name = "";
        for (int i = 0; i < track.size(); i++) {
            MidiEvent event = track.get(i);
            if (event.getMessage() instanceof MetaMessage meta && meta.getType() == NAME && name.isEmpty()) {
                name = name(meta, "");
            }
            if (!(event.getMessage() instanceof ShortMessage message)) continue;
            int tick = clock.tick(event.getTick());
            int channel = message.getChannel() + 1;
            int a = message.getData1(), b = message.getData2();
            switch (message.getCommand()) {
                case NOTE_ON, NOTE_OFF -> {
                    var queue = pending.computeIfAbsent(channel * 128 + a, k -> new ArrayDeque<>());
                    if (message.getCommand() == NOTE_ON && b > 0) queue.addLast(event);
                    else if (!queue.isEmpty()) events.add(note(queue.removeFirst(), tick, clock));
                }
                case CONTROL_CHANGE -> events.add(new Event(tick, Kind.CONTROL, channel, a, b, 0));
                case PROGRAM_CHANGE -> events.add(new Event(tick, Kind.PROGRAM, channel, a, 0, 0));
            }
        }
        int end = clock.tick(track.ticks());
        for (var queue : pending.values()) {
            for (MidiEvent start : queue) events.add(note(start, end, clock));
        }
        return new Lane(name, 0, 0, 0, 0, 0, 0, false, events);
    }

    private static Event note(MidiEvent start, int end, Clock clock) throws IOException {
        var message = (ShortMessage) start.getMessage();
        int tick = clock.tick(start.getTick());
        if (tick >= clock.maxTick()) throw new IOException("MIDI note starts beyond the last bar");
        return new Event(tick, Kind.NOTE, message.getChannel() + 1, message.getData1(), message.getData2(),
                Math.max(1, end - tick));
    }
}
