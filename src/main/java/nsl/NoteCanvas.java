package nsl;

import nsl.Song.*;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.BitSet;

/** Two views of one event list. The listener owns all mutations and validation. */
public final class NoteCanvas extends JComponent implements Scrollable {
    public interface Listener {
        void select(int eventIndex);
        void add(int tick, int pitch);
        void move(int eventIndex, int tick, int pitch, boolean copy);
        void remove(int eventIndex);
        default void stepChanged(int denominator) {}
    }

    // Logical pixels estimated from the resampled illustrations on PDF pp. 94–102 and 130.
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 10);
    private static final int RULER = 18, ROW = 12, HALF_SPACE = 3, PARTBOX = 68;
    private static final int[] NATURAL = {0, 2, 4, 5, 7, 9, 11};
    private static final int[] DEGREE = {0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6};

    private final Listener listener;
    private Song song;
    private Lane lane;
    private int selected = -1, cursor = -1, step, beatWidth, extent, lastTick, longest;
    private boolean score;
    private final BitSet occupied = new BitSet();
    private final int[] bars = new int[Song.MAX_BARS + 1];

    private int dragging = -1, previewTick, previewPitch = -1;
    private boolean fromPartbox;
    private Point anchor;

    public NoteCanvas(Listener listener) {
        this.listener = listener;
        setOpaque(true);
        setBackground(Color.WHITE);
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                boolean inside = editable(e);
                boolean onNote = inside && hitTest(e.getPoint()) >= 0;
                setCursor(Cursor.getPredefinedCursor(onNote || durationAt(e) != 0 ? Cursor.HAND_CURSOR
                        : inside ? Cursor.CROSSHAIR_CURSOR : Cursor.DEFAULT_CURSOR));
                int pitch = inside && !score && !onNote ? pitchAt(e.getY(), e.isAltDown()) : -1;
                int tick = pitch < 0 ? 0 : insertionTick(e.getX());
                if (pitch != previewPitch || tick != previewTick) {
                    previewPitch = pitch;
                    previewTick = tick;
                    repaint();
                }
            }

            @Override public void mouseExited(MouseEvent e) {
                if (dragging < 0 && !fromPartbox) {
                    previewPitch = -1;
                    repaint();
                }
            }

            @Override public void mousePressed(MouseEvent e) {
                fromPartbox = false;
                int denominator = durationAt(e);
                if (denominator != 0) {
                    listener.stepChanged(denominator);
                    fromPartbox = SwingUtilities.isLeftMouseButton(e);
                    return;
                }
                if (!editable(e)) return;
                previewPitch = -1;
                repaint();
                int hit = hitTest(e.getPoint());
                if (SwingUtilities.isRightMouseButton(e)) {
                    if (hit >= 0) listener.remove(hit);
                    else if (score) listener.add(insertionTick(e.getX()), pitchAt(e.getY(), e.isAltDown()));
                } else if (SwingUtilities.isLeftMouseButton(e)) {
                    if (hit < 0) {
                        listener.add(insertionTick(e.getX()), pitchAt(e.getY(), e.isAltDown()));
                    } else {
                        dragging = hit;
                        anchor = e.getPoint();
                        listener.select(hit);
                    }
                }
            }

            @Override public void mouseDragged(MouseEvent e) {
                if (fromPartbox) {
                    previewPitch = editable(e) ? pitchAt(e.getY(), e.isAltDown()) : -1;
                    previewTick = insertionTick(e.getX());
                    repaint();
                    return;
                }
                if (dragging < 0 || anchor.distance(e.getPoint()) < 3) return;
                preview(e);
                Rectangle view = viewport();
                if (e.getX() < view.x + gutter()) view.x -= beatWidth / 4;
                if (e.getX() >= view.x + view.width) view.x += beatWidth / 4;
                if (e.getY() < view.y + RULER) view.y -= ROW;
                if (e.getY() >= view.y + view.height) view.y += ROW;
                scrollRectToVisible(view);
                repaint();
            }

            @Override public void mouseReleased(MouseEvent e) {
                if (fromPartbox) {
                    fromPartbox = false;
                    previewPitch = -1;
                    if (editable(e)) listener.add(insertionTick(e.getX()), pitchAt(e.getY(), e.isAltDown()));
                    repaint();
                    return;
                }
                if (dragging < 0) return;
                int index = dragging;
                boolean moved = anchor.distance(e.getPoint()) >= 3;
                if (moved) preview(e);
                dragging = -1;
                if (moved) listener.move(index, previewTick, previewPitch, e.isShiftDown());
                previewPitch = -1;
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    public void update(Song song, Lane lane, int selectedIndex, int stepTicks, boolean scoreMode) {
        boolean recenter = this.song == null || score != scoreMode;
        boolean layout = recenter || lane != this.lane || step != stepTicks
                || song.ppq() != this.song.ppq() || song.beats() != this.song.beats();
        boolean reveal = layout || selectedIndex != selected;
        if (layout) {
            dragging = -1;
            previewPitch = -1;
            fromPartbox = false;
        }
        this.song = song;
        this.lane = lane;
        this.selected = selectedIndex;
        this.step = stepTicks;
        this.score = scoreMode;
        if (layout) layoutBars();
        extent = Math.max(Math.max(48 * song.ppq(), song.right()), lastTick + 2 * song.bar());
        revalidate();
        if (recenter) centerView();
        if (reveal && dragging < 0 && selected >= 0) revealSelection();
        repaint();
    }

    // Automatic rests (p. 111), with compact empty bars as on pp. 94–95.
    // The precise spacing algorithm is unavailable. Widths here are estimates.
    private void layoutBars() {
        occupied.clear();
        lastTick = longest = 0;
        for (Song.Event event : lane.events()) {
            lastTick = Math.max(lastTick, event.tick() + event.length());
            if (event.kind() != Kind.NOTE) continue;
            longest = Math.max(longest, event.length());
            int tick = displayTick(event);
            occupied.set(tick / song.ppq(), 1 + (tick + event.length() - 1) / song.ppq());
        }
        beatWidth = Math.max(score ? 40 : 64, Math.min(256, (score ? 12 : 8) * song.ppq() / step));
        for (int i = 0; i < Song.MAX_BARS; i++) {
            int width = score && emptyBar(i) ? Math.max(28, beatWidth / 2) : beatWidth;
            bars[i + 1] = bars[i] + width * song.beats();
        }
    }

    private boolean emptyBar(int bar) {
        int next = occupied.nextSetBit(bar * song.beats());
        return next < 0 || next >= (bar + 1) * song.beats();
    }

    public void setCursor(int tick, boolean follow) {
        if (song == null) return;
        int old = cursor;
        cursor = tick;
        if (tick >= extent) {
            extent = tick + 2 * song.bar();
            revalidate();
        }
        if (follow && tick >= 0 && dragging < 0 && !fromPartbox) reveal(x(tick), -1);
        if (old >= 0) repaint(x(old) - 6, 0, 13, getHeight());
        if (cursor >= 0) repaint(x(cursor) - 6, 0, 13, getHeight());
    }

    private Rectangle viewport() {
        // The host paints an offscreen JViewport. There may be no native peer.
        return getParent() instanceof JViewport view ? view.getViewRect() : getVisibleRect();
    }

    public void centerView() {
        if (song == null || !(getParent() instanceof JViewport view)) return;
        Rectangle r = view.getViewRect();
        r.y = y(score ? 71 : 60) - (score ? r.height * 3 / 8 : (r.height + RULER) / 2);
        view.setViewPosition(new Point(r.x, Math.max(0, Math.min(r.y, getPreferredSize().height - r.height))));
    }

    private void revealSelection() {
        Song.Event event = lane.events().get(selected);
        reveal(x(displayTick(event)), event.kind() == Kind.NOTE ? y(event.data1()) : -1);
    }

    private void reveal(int px, int py) {
        if (!(getParent() instanceof JViewport view)) return;
        Rectangle r = view.getViewRect();
        if (r.width <= gutter() || r.height <= RULER) return;
        if (px < r.x + gutter() + 8 || px >= r.x + r.width - 12) {
            r.x = px - gutter() - r.width / 6;
        }
        if (py >= 0 && (py < r.y + RULER + ROW || py >= r.y + r.height - ROW)) {
            r.y = py - (r.height + RULER) / 2;
        }
        Dimension size = getPreferredSize();
        view.setViewPosition(new Point(Math.max(0, Math.min(r.x, size.width - r.width)),
                Math.max(0, Math.min(r.y, size.height - r.height))));
    }

    @Override public Dimension getPreferredSize() {
        if (song == null) return getPreferredScrollableViewportSize();
        return new Dimension(x(Math.min(extent, song.maxTick())) + 24, y(0) + (score ? 54 : ROW / 2));
    }

    @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension(640, 200); }
    @Override public boolean getScrollableTracksViewportWidth() { return false; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
    @Override public int getScrollableUnitIncrement(Rectangle r, int axis, int direction) {
        return axis == SwingConstants.HORIZONTAL ? beatWidth / 4 : score ? 2 * HALF_SPACE : ROW;
    }
    @Override public int getScrollableBlockIncrement(Rectangle r, int axis, int direction) {
        return axis == SwingConstants.HORIZONTAL ? r.width - gutter() : r.height - RULER;
    }

    private int gutter() { return score ? 114 : 48; }
    private int origin() { return gutter() + (score ? 14 : 1); }
    private int displayTick(Song.Event event) {
        return event.kind() == Kind.NOTE ? lane.quantized(event.tick(), song.ppq()) : event.tick();
    }
    private int ticks(int pixels) {
        int bar = Arrays.binarySearch(bars, pixels);
        if (bar < 0) bar = Math.max(0, -bar - 2);
        bar = Math.min(bar, Song.MAX_BARS - 1);
        return bar * song.bar() + (int) Math.round((double) (pixels - bars[bar]) * song.bar()
                / (bars[bar + 1] - bars[bar]));
    }
    int x(int tick) {
        int bar = Math.max(0, Math.min(tick / song.bar(), Song.MAX_BARS - 1));
        return origin() + bars[bar] + (int) Math.round((double) (tick - bar * song.bar())
                * (bars[bar + 1] - bars[bar]) / song.bar());
    }

    private static int degree(int pitch) { return pitch / 12 * 7 + DEGREE[pitch % 12]; }
    private static boolean sharp(int pitch) { return NATURAL[DEGREE[pitch % 12]] != pitch % 12; }
    int y(int pitch) {
        return RULER + (score ? 54 + (degree(127) - degree(pitch)) * HALF_SPACE
                : (127 - pitch) * ROW + ROW / 2);
    }

    private int snapped(int px) {
        int tick = Math.round((float) ticks(px - origin()) / step) * step;
        return Math.max(0, Math.min(tick, song.maxTick() - step));
    }

    private int insertionTick(int px) {
        // Matrix cells own their entire width. Staff entries snap to the nearest onset.
        if (score) return snapped(px);
        int cell = (int) ((long) (px - origin()) * song.ppq() / (beatWidth * step));
        return Math.max(0, Math.min(cell * step, song.maxTick() - step));
    }

    private int pitchAt(int py, boolean accidental) {
        if (!score) return Math.max(0, Math.min(127, 127 - Math.floorDiv(py - RULER, ROW)));
        int d = Math.max(0, Math.min(degree(127), Math.round((float) (y(0) - py) / HALF_SPACE)));
        int pitch = d / 7 * 12 + NATURAL[d % 7];
        return accidental && pitch < 127 && sharp(pitch + 1) ? pitch + 1 : pitch;
    }

    private boolean editable(MouseEvent e) {
        Rectangle view = viewport();
        return song != null && isEnabled() && e.getX() >= view.x + gutter()
                && e.getY() >= view.y + RULER && e.getX() < x(song.maxTick()) && view.contains(e.getPoint());
    }

    private int durationAt(MouseEvent e) {
        if (!score || !isEnabled()) return 0;
        Rectangle view = viewport();
        int px = e.getX() - view.x - 12, py = e.getY() - paletteTop(view);
        if (px < 0 || px >= 48 || py < 0 || py >= 56) return 0;
        int slot = py / 28 * 3 + px / 16;
        if (slot == 5 && (SwingUtilities.isRightMouseButton(e) || step * 32 == song.ppq() * 4)) return 64;
        return 1 << slot;
    }

    private int paletteTop(Rectangle view) {
        return view.y + Math.min(125, view.height - 65);
    }

    private void preview(MouseEvent e) {
        Song.Event note = lane.events().get(dragging);
        int dx = e.getX() - anchor.x, dy = e.getY() - anchor.y;
        previewTick = Math.abs(dx) < 3 ? note.tick() : snapped(x(displayTick(note)) + dx);
        previewTick = Math.min(previewTick, song.maxTick() - note.length());
        previewPitch = pitchAt(y(note.data1()) + dy, e.isAltDown());
        if (score && !e.isAltDown() && degree(previewPitch) == degree(note.data1())) {
            previewPitch = note.data1();
        }
    }

    private int noteWidth(int length) { return Math.max(4, x(length) - origin() - 1); }

    // Lanes are sorted on raw ticks. Include sustained notes plus a beat of slack
    // for snapped starts and the space occupied by the head and accidental.
    private int firstEvent(int tick) {
        int lo = 0, hi = lane.events().size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (lane.events().get(mid).tick() < tick) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    private int firstVisible(int left) { return firstEvent(ticks(left - origin()) - longest - song.ppq()); }
    private int pastVisible(int right) { return firstEvent(ticks(right - origin()) + song.ppq()); }

    private int hitTest(Point p) {
        if (selected >= 0 && hits(lane.events().get(selected), p)) return selected;
        int first = firstVisible(p.x);
        for (int i = pastVisible(p.x) - 1; i >= first; i--) {
            if (hits(lane.events().get(i), p)) return i;
        }
        return -1;
    }

    private boolean hits(Song.Event event, Point p) {
        if (event.kind() != Kind.NOTE) return false;
        int dx = p.x - x(displayTick(event)), dy = p.y - y(event.data1());
        return score ? Math.abs(dx) <= 5 && Math.abs(dy) <= 2
                : dx >= 0 && dx < noteWidth(event.length()) && dy >= -ROW / 2 && dy < ROW / 2;
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            // All geometry is in logical pixels, including glyphs, selection and cursor.
            // Scaling and inverse pointer mapping belong to the enclosing display.
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
            Rectangle view = viewport();
            g.clip(view);
            g.setColor(Color.WHITE);
            g.fill(view);
            if (song == null) return;
            g.setColor(Color.BLACK);
            g.setFont(MONO);
            if (score) {
                partbox(g, view);
                staff(g, view);
                if (previewPitch >= 0) controlLine(g, view);
            } else {
                matrix(g, view);
            }

            int left = view.x + gutter(), right = view.x + view.width;
            int top = view.y + RULER, bottom = view.y + view.height;
            g.clipRect(left, top, right - left, bottom - top);
            int end = pastVisible(right);
            for (int i = firstVisible(left); i < end; i++) {
                if (i != selected) paintEvent(g, i);
            }
            if (selected >= 0) paintEvent(g, selected);
            if (previewPitch >= 0) {
                int px = x(lane.quantized(previewTick, song.ppq()));
                int py = y(previewPitch);
                int length = dragging >= 0 ? lane.events().get(dragging).length() : step - 1;
                if (score) note(g, px, py, previewPitch, length, -1);
                else g.drawRect(px, py - ROW / 2 + 1, noteWidth(length) - 1, ROW - 3);
            }
            if (cursor >= 0) {
                int px = x(cursor);
                int start = score ? y(77) - 2 : top;
                int stop = score ? y(64) + 2 : bottom;
                for (int py = start; py < stop; py += 3) g.drawLine(px, py, px, py + 1);
            }
        } finally {
            g.dispose();
        }
    }

    // The full Matrix chapter is missing. This horizontal view remains provisional.
    private void matrix(Graphics2D g, Rectangle view) {
        int left = view.x + gutter(), right = view.x + view.width;
        int top = view.y + RULER, bottom = view.y + view.height;
        g.drawString("MATRIX", view.x + 5, top - 5);
        g.drawLine(left - 1, view.y, left - 1, bottom);
        g.drawLine(view.x, top - 1, right, top - 1);
        for (int pitch = 0; pitch < 128; pitch++) {
            int py = y(pitch), start = py - ROW / 2;
            if (start + ROW < top || start > bottom) continue;
            if (sharp(pitch)) {
                g.fillRect(view.x, Math.max(top, start), gutter() - 9, Math.min(ROW, start + ROW - top));
                g.setColor(Color.WHITE);
            }
            if (start >= top) g.drawString(Song.pitch(pitch), view.x + 5, py + 4);
            g.setColor(Color.BLACK);
            int edge = start + ROW - 1;
            if (pitch % 12 == 0) g.drawLine(view.x, edge, right, edge);
            else for (int px = left; px < right; px += 4) g.fillRect(px, edge, 1, 1);
        }
        int first = Math.max(0, ticks(left - origin()));
        for (int t = first / step * step; x(t) < right; t += step) {
            if (x(t) < left || t % song.ppq() == 0) continue;
            int px = x(t);
            for (int py = top; py < bottom; py += 4) g.fillRect(px, py, 1, 1);
        }
        for (int beat = first / song.ppq(); x(beat * song.ppq()) < right; beat++) {
            int px = x(beat * song.ppq());
            if (px < left) continue;
            boolean bar = beat % song.beats() == 0;
            g.fillRect(px, view.y, bar ? 2 : 1, view.height);
            String label = Integer.toString(1 + beat / song.beats());
            if (!bar) label += "." + (beat % song.beats() + 1);
            g.drawString(label, px + 5, top - 5);
        }
    }

    // Fixed partbox on the left of the stave (pp. 94–96, 101). Only the duration
    // family is editable. Six visible cells, with the last shared by 32 and 64.
    private void partbox(Graphics2D g, Rectangle view) {
        int left = view.x, top = view.y, height = view.height;
        int first = paletteTop(view);
        g.drawLine(left, top, left, top + height);
        g.drawLine(left + 11, top, left + 11, top + height);
        int thumb = Math.min(height - 24, Math.max(0, top - RULER) * height / getHeight());
        for (int dy = 0; dy < height; dy++) {
            if (dy >= thumb && dy < thumb + 24) continue;
            for (int dx = 1 + (dy & 1); dx < 11; dx += 2) g.fillRect(left + dx, top + dy, 1, 1);
        }
        Graphics2D a = (Graphics2D) g.create();
        a.clipRect(left + 12, top, PARTBOX - 12, first - top);
        a.translate(left + 16, first - 95);
        smallText(a, "CHORD", 0, 7);
        smallText(a, "TEXT", 0, 16);
        smallText(a, "LYRICS", 0, 25);
        a.setFont(new Font(Font.SERIF, Font.BOLD | Font.ITALIC, 14));
        a.drawString("4", 0, 38);
        a.drawString("4", 0, 49);
        a.drawPolygon(new int[]{23, 27, 23, 19}, new int[]{30, 37, 44, 37}, 4);
        a.drawLine(23, 29, 23, 45);
        a.drawLine(18, 37, 28, 37);
        a.fillRect(2, 53, 3, 21);
        a.drawLine(7, 53, 7, 73);
        a.fillRect(10, 59, 2, 2);
        a.fillRect(10, 65, 2, 2);
        a.setFont(new Font(Font.SERIF, Font.ITALIC, 12));
        a.drawString("Ped.", 16, 59);
        a.drawOval(21, 64, 6, 5);
        a.drawOval(27, 64, 6, 5);
        a.setFont(new Font(Font.SERIF, Font.ITALIC, 16));
        a.drawString("p", 4, 84);
        a.drawArc(0, 87, 16, 12, 15, 150);
        a.fillRect(7, 91, 2, 2);
        a.drawLine(23, 90, 39, 86);
        a.drawLine(23, 90, 39, 94);
        a.dispose();
        int denominator = 4 * song.ppq() / step;
        for (int i = 0; i < 6; i++) {
            int px = left + 20 + i % 3 * 16;
            int py = first + i / 3 * 28;
            int value = i == 5 && denominator == 64 ? 64 : 1 << i;
            if (value == denominator) g.drawRect(px - 8, py, 15, 27);
            head(g, px, py + 5, value < 4);
            if (value > 1) g.drawLine(px - 4, py + 6, px - 4, py + 25);
            if (value >= 8) flags(g, px - 4, py + 25, 1, Integer.numberOfTrailingZeros(value) - 2);
        }
        smallText(g, String.valueOf(Math.max(1, lane.channel())), left + 15, first + 64);
    }

    private static void smallText(Graphics2D g, String text, int x, int y) {
        Graphics2D small = (Graphics2D) g.create();
        small.translate(x, y);
        small.setFont(MONO);
        small.drawString(text, 0, 0);
        small.dispose();
    }

    private void controlLine(Graphics2D g, Rectangle view) {
        int left = view.x, top = view.y;
        g.setColor(Color.WHITE);
        g.fillRect(left, top, view.width, RULER);
        g.setColor(Color.BLACK);
        g.drawRect(left, top, view.width - 1, RULER - 1);
        g.setFont(MONO.deriveFont(12f));
        g.drawString(dragging >= 0 ? "TRANSPOSE" : "insert event", left + 75, top + 13);
        g.fillRect(left + 179, top + 2, 112, 14);
        g.setColor(Color.WHITE);
        g.drawString(song.position(previewTick), left + 186, top + 13);
        g.setColor(Color.BLACK);
        g.drawString("NOTE", left + 302, top + 13);
        g.drawString(Integer.toString(Math.max(1, lane.channel())), left + 365, top + 13);
        g.fillRect(left + 392, top + 2, 36, 14);
        g.setColor(Color.WHITE);
        g.drawString(Song.pitch(previewPitch), left + 395, top + 13);
        g.setColor(Color.BLACK);
        int length = dragging >= 0 ? lane.events().get(dragging).length() : step - 1;
        g.drawString(song.duration(length), left + 510, top + 13);
    }

    private void staff(Graphics2D g, Rectangle view) {
        int left = view.x + PARTBOX + 2, right = view.x + view.width;
        int top = y(77), bottom = y(64);
        for (int py = top; py <= bottom; py += 2 * HALF_SPACE) g.drawLine(left, py, right, py);
        g.drawLine(left, top, left, bottom);
        String name = lane.name().isBlank() && !lane.events().isEmpty() ? "* NEW *" : lane.name();
        smallText(g, name, left + 4, top - 15);
        clef(g, left + 4, y(67));
        g.setFont(new Font(Font.SERIF, Font.BOLD | Font.ITALIC, song.beats() < 10 ? 16 : 12));
        String beats = String.valueOf(song.beats());
        g.drawString(beats, left + 36 - g.getFontMetrics().stringWidth(beats) / 2, top + 11);
        g.setFont(new Font(Font.SERIF, Font.BOLD | Font.ITALIC, 16));
        g.drawString("4", left + 31, bottom - 1);
        g.setFont(MONO);
        int start = Math.max(0, ticks(view.x) / song.bar());
        for (int bar = start; bar < Song.MAX_BARS; bar++) {
            int tick = bar * song.bar(), line = x(tick) - 14;
            if (line > right) break;
            if (line >= view.x + gutter() && bar > 0) g.drawLine(line, top, line, bottom);
            if (line >= view.x + gutter()) {
                smallText(g, Integer.toString(bar + 1), line - (bar == 0 ? 9 : 3), top - 3);
            }
            if (emptyBar(bar)) {
                int center = (line + x(tick + song.bar()) - 14) / 2;
                if (center >= view.x + gutter()) g.fillRect(center - 4, top + 6, 8, 4);
            } else {
                for (int beat = 0; beat < song.beats(); beat++) {
                    int px = x(tick + beat * song.ppq());
                    if (px >= view.x + gutter() && !occupied.get(bar * song.beats() + beat)) {
                        quarterRest(g, px, y(71));
                    }
                }
            }
        }
    }

    // Compact original monochrome glyphs. Staff spacing is six logical pixels.
    private static void clef(Graphics2D g, int x, int y) {
        var path = new java.awt.geom.Path2D.Double();
        path.moveTo(6, 4);
        path.curveTo(-1, -1, 5, -8, 11, -5);
        path.curveTo(20, -1, 15, 8, 8, 8);
        path.curveTo(1, 8, -2, 3, 0, -3);
        path.curveTo(3, -11, 17, -16, 11, -25);
        path.curveTo(9, -23, 6, -20, 7, -13);
        path.lineTo(11, 11);
        path.curveTo(12, 18, 4, 19, 3, 14);
        path.lineTo(4, 13);
        path.curveTo(4, 18, 11, 17, 10, 12);
        path.lineTo(6, -13);
        path.curveTo(5, -21, 7, -25, 11, -28);
        path.curveTo(20, -15, 4, -10, 2, -1);
        path.curveTo(0, 3, 4, 7, 8, 7);
        path.curveTo(15, 7, 16, 0, 11, -2);
        path.curveTo(6, -4, 3, 0, 6, 4);
        g.translate(x, y);
        g.fill(path);
        g.drawLine(6, -17, 10, 12);
        g.drawArc(3, 8, 7, 9, 180, 192);
        g.fillOval(3, 11, 5, 5);
        g.translate(-x, -y);
    }

    private static void quarterRest(Graphics2D g, int x, int y) {
        g.drawLine(x - 2, y - 9, x + 3, y - 4);
        g.fillPolygon(new int[]{x + 3, x + 3, x, x + 3, x - 3},
                new int[]{y - 5, y - 1, y + 1, y + 5, y - 1}, 5);
        g.drawArc(x - 3, y + 3, 6, 6, 35, 205);
        g.fillRect(x - 3, y + 4, 3, 3);
    }

    private static void head(Graphics2D g, int px, int py, boolean hollow) {
        g.fillRect(px - 4, py, 8, 2);
        g.fillRect(px - 3, py - 1, 8, 2);
        g.fillRect(px - 1, py - 2, 5, 1);
        g.fillRect(px - 3, py + 2, 5, 1);
        if (hollow) {
            g.setColor(Color.WHITE);
            g.fillRect(px, py - 1, 3, 1);
            g.fillRect(px - 2, py, 5, 1);
            g.fillRect(px - 2, py + 1, 3, 1);
            g.setColor(Color.BLACK);
        }
    }

    private static void flags(Graphics2D g, int x, int y, int dir, int count) {
        for (int i = 0; i < count; i++) {
            int fy = y - dir * i * 4;
            g.fillPolygon(new int[]{x, x + 5, x + 5, x},
                    new int[]{fy, fy - dir * 4, fy - dir * 6, fy - dir * 3}, 4);
            if (i == count - 1) g.drawLine(x + 5, fy - dir * 5, x + 5, fy - dir * 8);
        }
    }

    private void paintEvent(Graphics2D g, int i) {
        Song.Event event = lane.events().get(i);
        if (event.kind() != Kind.NOTE) return;
        int px = x(displayTick(event)), py = y(event.data1());
        if (score) {
            note(g, px, py, event.data1(), event.length(), i);
            if (i == selected) g.drawRect(px - 6, py - 4, 12, 8);
        } else {
            int width = noteWidth(event.length());
            g.fillRect(px, py - ROW / 2 + 1, width, ROW - 2);
            if (i == selected) {
                g.setColor(Color.WHITE);
                g.drawRect(px + 1, py - ROW / 2 + 2, width - 3, ROW - 5);
                g.setColor(Color.BLACK);
            }
        }
    }

    private int flagsFor(int length) {
        int n = 0;
        while (n < 4 && ((length + 1) << n) < song.ppq()) n++;
        return n;
    }

    private void note(Graphics2D g, int px, int py, int pitch, int length, int index) {
        for (int line = y(64) + 6; line <= py; line += 6) g.drawLine(px - 7, line, px + 7, line);
        for (int line = y(77) - 6; line >= py; line -= 6) g.drawLine(px - 7, line, px + 7, line);
        if (sharp(pitch)) {
            g.drawLine(px - 10, py - 5, px - 10, py + 6);
            g.drawLine(px - 7, py - 6, px - 7, py + 5);
            g.drawLine(px - 12, py - 1, px - 5, py - 3);
            g.drawLine(px - 12, py + 3, px - 5, py + 1);
        }
        head(g, px, py, length + 1 >= 2 * song.ppq());
        if (length + 1 >= 4 * song.ppq()) return;
        int dir = py > y(71) ? -1 : 1;
        int stem = px - dir * 4, tip = py + dir * 21;
        g.drawLine(stem, py, stem, tip);
        int count = flagsFor(length);
        if (count == 0) return;
        if (index >= 0 && linked(index, index + 1)) {
            Song.Event next = lane.events().get(index + 1);
            int end = x(displayTick(next)) - dir * 4;
            for (int n = 0; n < count; n++) {
                int from = tip - dir * n * 4, to = y(next.data1()) + dir * (21 - n * 4);
                g.drawLine(stem, from, end, to);
                g.drawLine(stem, from - dir, end, to - dir);
            }
        } else if (index < 1 || !linked(index - 1, index)) {
            flags(g, stem, tip, dir, count);
        }
    }

    // P. 113. Only simple contiguous groups within one beat are handled here.
    private boolean linked(int i, int j) {
        if (j >= lane.events().size()) return false;
        Song.Event first = lane.events().get(i), next = lane.events().get(j);
        if (first.kind() != Kind.NOTE || next.kind() != Kind.NOTE) return false;
        int t = displayTick(first), u = displayTick(next);
        return u > t && t / song.ppq() == u / song.ppq()
                && Math.abs(u - t - first.length()) <= 1
                && flagsFor(first.length()) == flagsFor(next.length())
                && (first.data1() < 71) == (next.data1() < 71);
    }
}
