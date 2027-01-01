package nsl;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import javax.sound.midi.MidiSystem;
import java.io.*;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.file.*;
import java.util.*;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.StandardCopyOption.*;

/** Modern NSL project format. MIDI export is a separate, flattened representation. */
public final class ProjectFiles {
    private ProjectFiles() {}

    private record Project(int version, Song song) {}

    private static final int VERSION = 1;
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private static final Map<Type, Map<String, Type>> FIELDS = recordFields();

    public static void save(Path path, Song song) throws IOException {
        replace(path, song, temp -> {
            try (Writer out = Files.newBufferedWriter(temp, UTF_8)) {
                JSON.toJson(new Project(VERSION, song), out);
                out.write('\n');
            }
            if (Files.size(temp) > MAX_BYTES) throw new IOException("Project exceeds 64 MiB");
        });
    }

    public static void exportMidi(Path path, Song song) throws IOException {
        replace(path, song, temp -> {
            try (var out = new BufferedOutputStream(Files.newOutputStream(temp))) {
                if (MidiSystem.write(Midi.render(song, -1), 1, out) <= 0) {
                    throw new IOException("Could not write a type 1 MIDI file");
                }
            }
        });
    }

    @FunctionalInterface
    private interface WriteFile {
        void write(Path temp) throws IOException;
    }

    private static void replace(Path path, Song song, WriteFile writer) throws IOException {
        if (song == null || path == null) throw new IOException("A destination and song are required");
        Path target = path.toAbsolutePath();
        if (Files.isDirectory(target)) throw new IOException("Choose a file as the destination");
        Path temp = Files.createTempFile(target.getParent(), ".nsl-", ".tmp");
        try {
            writer.write(temp);
            try {
                Files.move(temp, target, ATOMIC_MOVE, REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, REPLACE_EXISTING);
            }
        } catch (RuntimeException e) {
            throw new IOException("Could not save " + target.getFileName() + ": " + e.getMessage(), e);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public static Song open(Path path) throws IOException {
        if (path == null) throw new IOException("A project file is required");
        if (Files.size(path) > MAX_BYTES) throw new IOException("Project exceeds 64 MiB");
        byte[] data;
        try (InputStream input = Files.newInputStream(path)) {
            data = input.readNBytes(MAX_BYTES + 1);
        }
        if (data.length > MAX_BYTES) throw new IOException("Project exceeds 64 MiB");

        // Validate and decode the same snapshot. Gson otherwise accepts missing
        // record fields as zero/false, coerces quoted numbers and ignores extra keys.
        try (JsonReader in = JSON.newJsonReader(new InputStreamReader(
                new ByteArrayInputStream(data), UTF_8.newDecoder()))) {
            validate(in, Project.class);
            if (in.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing project data");
            Project project = JSON.fromJson(new InputStreamReader(new ByteArrayInputStream(data), UTF_8), Project.class);
            if (project.version() != VERSION) throw new IOException("Unsupported project version " + project.version());
            return project.song();
        } catch (RuntimeException e) {
            Throwable reason = e;
            while (reason.getCause() != null) reason = reason.getCause();
            throw new IOException("Invalid project: " + reason.getMessage(), e);
        }
    }

    private static Map<Type, Map<String, Type>> recordFields() {
        var records = new HashMap<Type, Map<String, Type>>();
        for (Class<?> type : List.of(Project.class, Song.class, Song.Pattern.class,
                Song.Lane.class, Song.Event.class, Song.Clip.class)) {
            var fields = new HashMap<String, Type>();
            for (var field : type.getRecordComponents()) fields.put(field.getName(), field.getGenericType());
            records.put(type, Map.copyOf(fields));
        }
        return Map.copyOf(records);
    }

    // The expected record type determines the maximum nesting depth. Reject any
    // unexpected branch before materializing its contents.
    private static void validate(JsonReader in, Type type) throws IOException {
        if (FIELDS.containsKey(type)) {
            Map<String, Type> fields = FIELDS.get(type);
            var missing = new HashSet<>(fields.keySet());
            in.beginObject();
            while (in.hasNext()) {
                String key = in.nextName();
                if (!missing.remove(key)) throw new IOException("Unknown or duplicate field at " + in.getPath());
                validate(in, fields.get(key));
            }
            if (!missing.isEmpty()) throw new IOException("Missing " + missing + " at " + in.getPath());
            in.endObject();
        } else if (type instanceof ParameterizedType container) {
            if (container.getRawType() == List.class) {
                Type item = container.getActualTypeArguments()[0];
                in.beginArray();
                while (in.hasNext()) validate(in, item);
                in.endArray();
            } else {
                // Pattern numbers use canonical decimal object keys, 1 through 99.
                var used = new HashSet<Integer>();
                in.beginObject();
                while (in.hasNext()) {
                    String key = in.nextName();
                    int number = Integer.parseInt(key);
                    if (number < 1 || number > 99 || !key.equals(Integer.toString(number)) || !used.add(number)) {
                        throw new IOException("Invalid or duplicate pattern at " + in.getPath());
                    }
                    validate(in, Song.Pattern.class);
                }
                in.endObject();
            }
        } else if (type == int.class && in.peek() == JsonToken.NUMBER) {
            Integer.parseInt(in.nextString());
        } else if (type == boolean.class && in.peek() == JsonToken.BOOLEAN) {
            in.nextBoolean();
        } else if (type == Song.Kind.class && in.peek() == JsonToken.STRING) {
            Song.Kind.valueOf(in.nextString());
        } else if ((type == String.class || type == char.class) && in.peek() == JsonToken.STRING) {
            String value = in.nextString();
            if ((type == char.class && value.length() != 1) || value.length() > 80
                    || !UTF_8.newEncoder().canEncode(value)) {
                throw new IOException("Invalid text at " + in.getPath());
            }
        } else {
            throw new IOException("Wrong value type at " + in.getPath());
        }
    }
}
