package nsl;

import nsl.Song.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sound.midi.MidiSystem;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;
import static org.junit.jupiter.api.Assertions.*;

class ProjectFilesTest {
    @TempDir Path temp;

    private static Song fixture() {
        var lane = new Lane("Épreuve", 7, 16, -12, 7, -4, 2, false, List.of(
                new Event(12, Kind.PROGRAM, 5, 9, 0, 0),
                new Event(23, Kind.CONTROL, 4, 1, 21, 0),
                new Event(89, Kind.NOTE, 2, 60, 100, 40)));
        var pattern = new Pattern("Prova", Pattern.blank().withTrack(15, lane).tracks());
        var hidden = Pattern.blank().withTrack(2, lane.toggleHide());
        return new Song("Città", 384, 3, 111, 12, 2304, true, true, 99,
                Map.of(1, pattern, 99, hidden), List.of(new Clip('a', 1, 0, 192), new Clip('d', 99, 0, 384)));
    }

    @Test void savesCompleteVersionedUtf8AndReplacesExistingProject() throws IOException {
        Path path = temp.resolve("prova.nsl");
        Song empty = Song.blank("Blank", 192, 4);
        ProjectFiles.save(path, empty);
        assertEquals(empty, ProjectFiles.open(path));

        ProjectFiles.save(path, fixture());
        assertEquals(fixture(), ProjectFiles.open(path));
        String text = Files.readString(path);
        assertTrue(text.contains("\"version\":1"));
        assertTrue(text.contains("Città"));
        assertTrue(text.contains("Épreuve"));
        assertOnlyFile(path);
    }

    @Test void rejectsBadSyntaxDuplicateKeysWrongTypesAndMissingPrimitiveFields() throws IOException {
        Path path = temp.resolve("changed.nsl");
        ProjectFiles.save(path, fixture());
        String original = Files.readString(path);
        for (String invalid : List.of(
                "null", "[]", "{}", "{broken", "//comment\n" + original, original + "{}",
                original.replace("\"version\":1", "\"version\":2"),
                original.replace("\"version\":1", "\"version\":1,\"version\":1"),
                original.replace("\"version\":1,", ""),
                original.replace("\"song\":{", "\"song\":{\"extra\":1,"),
                original.replace("\"cycle\":true", "\"cycle\":\"true\""),
                original.replace("\"bpm\":111", "\"bpm\":\"111\""),
                original.replace("\"bpm\":111", "\"bpm\":111.25"),
                original.replace("\"bpm\":111", "\"bpm\":4294967407"),
                original.replace("\"hidden\":false,", ""),
                original.replace("\"transpose\":-12,", ""),
                original.replace("\"tick\":89,", ""),
                original.replace("\"start\":0,", ""),
                original.replace("\"tracks\":[", "\"tracks\":[null,"),
                original.replace("\"kind\":\"NOTE\"", "\"kind\":null"),
                original.replace("\"99\":{", "\"099\":{"))) {
            reject(path, original, invalid);
        }
    }

    @Test void validatesModelRangesEnumsAndClipBoundaries() throws IOException {
        Path path = temp.resolve("invalid.nsl");
        ProjectFiles.save(path, fixture());
        String original = Files.readString(path);
        for (String invalid : List.of(
                original.replace("\"bpm\":111", "\"bpm\":0"),
                original.replace("\"ppq\":384", "\"ppq\":480"),
                original.replace("\"kind\":\"NOTE\"", "\"kind\":\"UNKNOWN\""),
                original.replace("\"data2\":100", "\"data2\":0"),
                original.replace("\"chain\":\"d\"", "\"chain\":\"a\""),
                original.replace("\"right\":2304", "\"right\":10"))) {
            reject(path, original, invalid);
        }
    }

    private static void reject(Path path, String original, String invalid) throws IOException {
        assertNotEquals(original, invalid);
        Files.writeString(path, invalid);
        assertThrows(IOException.class, () -> ProjectFiles.open(path));
    }

    @Test void rejectsMalformedUtf8AndOversizedProjects() throws IOException {
        Path path = temp.resolve("latin.nsl");
        ProjectFiles.save(path, fixture());
        byte[] bytes = Files.readAllBytes(path);
        for (int i = 0; i < bytes.length; i++) {
            if (bytes[i] < 0) bytes[i] = (byte) 0xff;
        }
        Files.write(path, bytes);
        assertThrows(IOException.class, () -> ProjectFiles.open(path));
        Path oversized = temp.resolve("oversized.nsl");
        try (FileChannel out = FileChannel.open(oversized, CREATE_NEW, WRITE)) {
            out.position(64L * 1024 * 1024).write(ByteBuffer.wrap(new byte[]{1}));
        }
        assertTrue(assertThrows(IOException.class, () -> ProjectFiles.open(oversized))
                .getMessage().contains("64 MiB"));
    }

    @Test void failedWritePreservesOriginalAndCleansUpTemporaryFile() throws IOException {
        Path path = temp.resolve("keep.nsl");
        ProjectFiles.save(path, fixture());
        byte[] original = Files.readAllBytes(path);
        assertThrows(IOException.class, () -> ProjectFiles.save(path, null));
        assertThrows(IOException.class, () -> ProjectFiles.exportMidi(path, null));
        Song malformed = Song.blank("Invalid " + Character.MIN_HIGH_SURROGATE, 192, 4);
        assertThrows(IOException.class, () -> ProjectFiles.save(path, malformed));
        assertArrayEquals(original, Files.readAllBytes(path));
        assertOnlyFile(path);
    }

    @Test void exportsLinearTypeOneMidiWithPlaybackTransforms() throws Exception {
        Path path = temp.resolve("output.mid");
        Files.writeString(path, "old contents");
        ProjectFiles.exportMidi(path, fixture());
        assertEquals(1, MidiSystem.getMidiFileFormat(path.toFile()).getType());
        var sequence = MidiSystem.getSequence(path.toFile());
        assertEquals(384, sequence.getTickLength());
        assertEquals(2, sequence.getTracks().length);
        var events = Midi.read(path).pattern(1).tracks().get(0).events();
        assertEquals(List.of(
                new Event(8, Kind.PROGRAM, 7, 9, 0, 0),
                new Event(19, Kind.CONTROL, 7, 1, 21, 0),
                new Event(92, Kind.NOTE, 7, 48, 107, 40)), events);
        assertOnlyFile(path);
    }

    private void assertOnlyFile(Path path) throws IOException {
        try (var files = Files.list(temp)) {
            assertEquals(List.of(path), files.toList());
        }
    }
}
