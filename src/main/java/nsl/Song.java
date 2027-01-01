package nsl;

import java.util.*;

/** Immutable source data. Times are ticks, public pattern numbers and MIDI channels are one-based. */
public record Song(String title, int ppq, int beats, int bpm, int left, int right,
                   boolean cycle, boolean arrange, int active,
                   Map<Integer, Pattern> patterns, List<Clip> clips) {
    public static final int MAX_BARS = 2048;
    private static final String[] PITCHES = {"C","C#","D","D#","E","F","F#","G","G#","A","A#","B"};

    public Song {
        checkName(title);
        if (title.isBlank()) throw new IllegalArgumentException("Song title is required");
        if (ppq != 192 && ppq != 384) throw new IllegalArgumentException("Choose 192 or 384 PPQ");
        range("Beats", beats, 1, 16);
        range("Tempo", bpm, 20, 300);
        range("Pattern", active, 1, 99);
        int limit = MAX_BARS * beats * ppq;
        range("Left locator", left, 0, limit - 1);
        range("Right locator", right, left + 1, limit);
        patterns = Map.copyOf(patterns);
        patterns.forEach((number, pattern) -> {
            range("Pattern", number, 1, 99);
            for (Lane lane : pattern.tracks()) {
                for (Event event : lane.events()) {
                    if (event.tick() >= limit || (long) event.tick() + event.length() > limit)
                        throw new IllegalArgumentException("Event exceeds " + MAX_BARS + " bars");
                }
            }
        });
        var sorted = new ArrayList<>(clips);
        sorted.sort(Comparator.comparingInt(Clip::start).thenComparingInt(Clip::chain));
        int[] ends = new int[4];
        for (Clip clip : sorted) {
            int chain = clip.chain() - 'a';
            if (clip.start() < ends[chain])
                throw new IllegalArgumentException("Entries overlap in chain " + clip.chain());
            if (clip.end() > limit) throw new IllegalArgumentException("Arrangement exceeds " + MAX_BARS + " bars");
            ends[chain] = clip.end();
        }
        clips = List.copyOf(sorted);
    }

    public static Song blank(String title, int ppq, int beats) {
        return new Song(title, ppq, beats, 120, 0, beats * ppq * 4, false, false, 1, Map.of(), List.of());
    }

    private static void range(String field, int n, int min, int max) {
        if (n < min || n > max) throw new IllegalArgumentException(field + " must be " + min + " to " + max);
    }

    private static void checkName(String s) {
        if (s.length() > 80 || s.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Names allow up to 80 printable characters");
    }

    public int bar() { return ppq * beats; }
    public int maxTick() { return bar() * MAX_BARS; }
    public Pattern pattern(int number) {
        range("Pattern", number, 1, 99);
        return patterns.getOrDefault(number, Pattern.blank());
    }

    public Song settings(int tempo, int from, int to, boolean repeat, boolean arranged, int number) {
        return new Song(title, ppq, beats, tempo, from, to, repeat, arranged, number, patterns, clips);
    }

    public Song withPattern(Pattern value) {
        var next = new HashMap<>(patterns);
        next.put(active, value);
        return new Song(title, ppq, beats, bpm, left, right, cycle, arrange, active, next, clips);
    }

    public Song withClips(List<Clip> entries) {
        return new Song(title, ppq, beats, bpm, left, right, cycle, arrange, active, patterns, entries);
    }

    public static String pitch(int note) {
        range("Pitch", note, 0, 127);
        return PITCHES[note % 12] + (note / 12 - 2);
    }

    // PDF pp. 29–30. Positions start at one in each column. Lengths start at zero.
    public String position(int tick) { return format(tick, 1); }
    public String duration(int length) { return format(length, 0); }

    private String format(int tick, int offset) {
        int sub = ppq / 4;
        return (tick / bar() + offset) + " " + (tick / ppq % beats + offset) + " "
                + (tick / sub % 4 + offset) + " " + (tick % sub + offset);
    }

    public int parsePosition(String text) {
        String[] parts = text.strip().split("[ .|:]+");
        if (parts.length < 1 || parts.length > 4)
            throw new IllegalArgumentException("Use bar beat sixteenth pulse");
        int[] units = {bar(), ppq, ppq / 4, 1};
        int[] maxima = {MAX_BARS + 1, beats, 4, ppq / 4};
        int tick = 0;
        for (int i = 0; i < parts.length; i++) {
            int n = Integer.parseInt(parts[i]);
            range(new String[]{"Bar","Beat","Sixteenth","Pulse"}[i], n, 1, maxima[i]);
            tick += (n - 1) * units[i];
        }
        range("Position", tick, 0, maxTick());
        return tick;
    }

    public record Clip(char chain, int pattern, int start, int length) {
        public Clip {
            if (chain < 'a' || chain > 'd') throw new IllegalArgumentException("Choose chain a to d");
            range("Pattern", pattern, 1, 99);
            range("Start", start, 0, Integer.MAX_VALUE - 1);
            range("Length", length, 1, Integer.MAX_VALUE - start);
        }
        public int end() { return start + length; }
    }

    public record Pattern(String name, List<Lane> tracks) {
        private static final Pattern EMPTY = new Pattern("", Collections.nCopies(16, Lane.blank()));

        public Pattern {
            checkName(name);
            tracks = List.copyOf(tracks);
            if (tracks.size() != 16) throw new IllegalArgumentException("A pattern requires 16 tracks");
        }

        public static Pattern blank() { return EMPTY; }
        public Pattern withTrack(int index, Lane value) {
            var next = new ArrayList<>(tracks);
            next.set(index, value);
            return new Pattern(name, next);
        }
    }

    public enum Kind { NOTE, CONTROL, PROGRAM }

    public record Event(int tick, Kind kind, int channel, int data1, int data2, int length) {
        public Event {
            Objects.requireNonNull(kind);
            range("Time", tick, 0, Integer.MAX_VALUE - 1);
            range("Channel", channel, 1, 16);
            range("Data 1", data1, 0, 127);
            range("Data 2", data2, kind == Kind.NOTE ? 1 : 0, kind == Kind.PROGRAM ? 0 : 127);
            if (kind == Kind.NOTE) range("Note length", length, 1, Integer.MAX_VALUE - tick);
            else range("Non-note length", length, 0, 0);
        }

        public Event moved(int time, int pitch) {
            return new Event(time, kind, channel, pitch, data2, length);
        }
    }

    public record Lane(String name, int channel, int quantize, int transpose, int velocity,
                       int delay, int loop, boolean hidden, List<Event> events) {
        public Lane {
            checkName(name);
            range("Channel", channel, 0, 16);
            if (!Set.of(0, 4, 8, 16, 32, 64).contains(quantize))
                throw new IllegalArgumentException("Invalid quantize grid");
            range("Transpose", transpose, -96, 96);
            range("Velocity offset", velocity, -126, 126);
            range("Delay", delay, -1536, 1536);
            range("Loop beats", loop, 0, 256);
            var ordered = new ArrayList<>(events);
            // Preserve the order of simultaneous controller messages.
            ordered.sort(Comparator.comparingInt(Event::tick)
                    .thenComparingInt(e -> e.kind() == Kind.NOTE ? e.data1() : -1));
            events = List.copyOf(ordered);
        }

        public static Lane blank() { return new Lane("", 0, 0, 0, 0, 0, 0, false, List.of()); }

        public Lane withEvents(List<Event> values) {
            return new Lane(name, channel, quantize, transpose, velocity, delay, loop, hidden, values);
        }

        public Lane toggleHide() {
            return new Lane(name, channel, quantize, transpose, velocity, delay, loop, !hidden, events);
        }

        public int quantized(int tick, int ppq) {
            if (quantize == 0) return tick;
            int grid = 4 * ppq / quantize;
            return ((tick + grid / 2) / grid) * grid;
        }

        /** PDF p. 83. Constrain edited lengths without rewriting imported performances. */
        public Lane edit(int index, Event value) {
            var next = new ArrayList<>(events);
            if (index >= 0) next.remove(index);
            if (value.kind() == Kind.NOTE) {
                for (int i = 0; i < next.size(); i++) {
                    Event other = next.get(i);
                    if (other.kind() != Kind.NOTE || other.channel() != value.channel()
                            || other.data1() != value.data1()) continue;
                    if (other.tick() == value.tick())
                        throw new IllegalArgumentException("This pitch and channel already start here");
                    if (other.tick() < value.tick()) {
                        if (other.tick() + other.length() > value.tick())
                            next.set(i, until(other, value.tick()));
                    } else {
                        if (value.tick() + value.length() > other.tick()) value = until(value, other.tick());
                        break;
                    }
                }
            }
            next.add(value);
            return withEvents(next);
        }

        private static Event until(Event e, int end) {
            return new Event(e.tick(), e.kind(), e.channel(), e.data1(), e.data2(), end - e.tick());
        }
    }
}
