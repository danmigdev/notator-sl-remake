package nsl;

import nsl.Song.*;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static java.awt.event.MouseEvent.*;
import static org.junit.jupiter.api.Assertions.*;

class NoteCanvasTest {
    private static final Lane LANE = new Lane("", 1, 16, 0, 0, 0, 0, false, List.of(
            new Event(12, Kind.CONTROL, 1, 7, 95, 0), new Event(45, Kind.NOTE, 1, 60, 75, 47)));
    private static final Song SONG = new Song("Test", 192, 4, 120, 0, 768, true, false, 1,
            Map.of(1, Pattern.blank().withTrack(0, LANE)), List.of());

    private static class Actions implements NoteCanvas.Listener {
        final List<String> log = new ArrayList<>();
        final NoteCanvas canvas = new NoteCanvas(this);

        Actions(boolean score) {
            canvas.update(SONG, LANE, -1, 48, score);
            canvas.setSize(canvas.getPreferredSize());
        }

        public void select(int i) { log.add("select " + i); }
        public void remove(int i) { log.add("remove " + i); }
        public void add(int tick, int pitch) { log.add("add " + tick + " " + pitch); }
        public void move(int i, int tick, int pitch, boolean copy) {
            log.add((copy ? "copy " : "move ") + i + " " + tick + " " + pitch);
        }

        void mouse(int action, int button, int modifiers, int x, int y) {
            canvas.dispatchEvent(new java.awt.event.MouseEvent(canvas, action, 0, modifiers,
                    x, y, 1, false, button));
        }
    }

    @Test void bothViewsUseQuantizedHitPositionsAndRawEventIndexes() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean score : List.of(false, true)) {
                var a = new Actions(score);
                var c = a.canvas;
                a.mouse(MOUSE_PRESSED, BUTTON1, 0, c.x(48), c.y(60));
                a.mouse(MOUSE_RELEASED, BUTTON1, 0, c.x(48), c.y(60));
                a.mouse(MOUSE_PRESSED, BUTTON3, 0, c.x(48), c.y(60));
                a.mouse(MOUSE_PRESSED, BUTTON1, 0, c.x(96) + 2, c.y(67));
                a.mouse(MOUSE_PRESSED, BUTTON1, 0, 10, c.y(60));
                a.mouse(MOUSE_PRESSED, BUTTON1, 0, c.x(96), 10);
                assertEquals(List.of("select 1", "remove 1", "add 96 67"), a.log);
            }
        });
    }

    @Test void draggingPreservesRawTimeForPitchChangesAndShiftCopies() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean score : List.of(false, true)) {
                var a = new Actions(score);
                var c = a.canvas;
                a.mouse(MOUSE_PRESSED, BUTTON1, 0, c.x(48), c.y(60));
                a.mouse(MOUSE_DRAGGED, NOBUTTON, BUTTON1_DOWN_MASK, c.x(48), c.y(64));
                a.mouse(MOUSE_RELEASED, BUTTON1, 0, c.x(48), c.y(64));
                a.mouse(MOUSE_PRESSED, BUTTON1, 0, c.x(48), c.y(60));
                a.mouse(MOUSE_RELEASED, BUTTON1, SHIFT_DOWN_MASK, c.x(192) + 1, c.y(65));
                assertEquals(List.of("select 1", "move 1 45 64", "select 1", "copy 1 192 65"), a.log);
            }
        });
    }

    @Test void scoreAccidentalsAndMidiLimits() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var a = new Actions(true);
            var c = a.canvas;
            a.mouse(MOUSE_PRESSED, BUTTON1, ALT_DOWN_MASK, c.x(0), c.y(60));
            a.mouse(MOUSE_PRESSED, BUTTON1, ALT_DOWN_MASK, c.x(0), c.y(127));
            a.mouse(MOUSE_PRESSED, BUTTON1, 0, c.x(0), c.y(0));
            assertEquals(List.of("add 0 61", "add 0 127", "add 0 0"), a.log);
        });
    }

    @Test void matrixClickUsesWholeCellAndFindsSustainedNotesFromEarlierBars() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var a = new Actions(false);
            var c = a.canvas;
            var sustain = new Event(0, Kind.NOTE, 1, 60, 75, 4 * SONG.bar());
            c.update(SONG, LANE.withEvents(List.of(sustain)), -1, 48, false);
            a.mouse(MOUSE_MOVED, NOBUTTON, 0, c.x(48) - 1, c.y(64));
            a.mouse(MOUSE_PRESSED, BUTTON1, 0, c.x(48) - 1, c.y(64));
            a.mouse(MOUSE_PRESSED, BUTTON1, 0, c.x(SONG.bar() * 3), c.y(60));
            assertEquals(List.of("add 0 64", "select 0"), a.log);
        });
    }

    @Test void viewportFollowsCursorOnRequestAndReturnsToSelectedNote() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean score : List.of(false, true)) {
                var c = new Actions(score).canvas;
                var viewport = new JViewport();
                viewport.setSize(650, 240);
                viewport.setView(c);
                c.centerView();
                Point note = new Point(c.x(48), c.y(60));
                assertTrue(viewport.getViewRect().contains(note));
                c.setCursor(SONG.bar() * 6, false);
                assertTrue(viewport.getViewRect().contains(note));
                c.setCursor(SONG.bar() * 6, true);
                assertTrue(viewport.getViewRect().contains(c.x(SONG.bar() * 6), note.y));
                c.update(SONG, LANE, 1, 48, score);
                Rectangle r = viewport.getViewRect();
                assertTrue(r.contains(note));
                var image = new BufferedImage(r.width, r.height, BufferedImage.TYPE_INT_RGB);
                var g = image.createGraphics();
                try {
                    viewport.paint(g);
                } finally {
                    g.dispose();
                }
                assertEquals(0xcc552b, image.getRGB(note.x - r.x + 2, note.y - r.y) & 0xffffff);
            }
        });
    }
}
