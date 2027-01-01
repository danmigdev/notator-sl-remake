package nsl;

import nsl.Song.*;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;

/** Two views of one event list. The listener owns all mutations and validation. */
public final class NoteCanvas extends JComponent implements Scrollable {
    public interface Listener {
        void select(int eventIndex);
        void add(int tick, int pitch);
        void move(int eventIndex, int tick, int pitch, boolean copy);
        void remove(int eventIndex);
    }

    private static final Color PAPER = new Color(0xfaf9f3), SOFT = new Color(0xe8ece8);
    private static final Color INK = new Color(0x202e32), TEAL = new Color(0x006b63);
    private static final Color ORANGE = new Color(0xcc552b), MUTED = new Color(0x546765);
    private static final Color FINE = new Color(0xdce1db), BEAT = new Color(0xbfcac4);
    private static final Color BAR = new Color(0x8c9e96);
    private static final Font MONO = new Font(Font.MONOSPACED, Font.PLAIN, 11);
    private static final Font BOLD = MONO.deriveFont(Font.BOLD);
    private static final int RULER = 24, ROW = 16, HALF_SPACE = 6;
    private static final int[] NATURAL = {0, 2, 4, 5, 7, 9, 11};
    private static final int[] DEGREE = {0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6};

    private final Listener listener;
    private Song song;
    private Lane lane;
    private int selected = -1, cursor = -1, step, beatWidth, extent, lastTick, longest;
    private boolean score;

    private int dragging = -1, previewTick, previewPitch = -1;
    private Point anchor;

    public NoteCanvas(Listener listener) {
        this.listener = listener;
        setOpaque(true);
        setBackground(PAPER);
        setAutoscrolls(true);
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mouseMoved(MouseEvent e) {
                boolean inside = editable(e);
                boolean onNote = inside && hitTest(e.getPoint()) >= 0;
                setCursor(Cursor.getPredefinedCursor(!inside ? Cursor.DEFAULT_CURSOR
                        : onNote ? Cursor.HAND_CURSOR : Cursor.CROSSHAIR_CURSOR));
                int pitch = inside && !onNote ? pitchAt(e.getY(), e.isAltDown()) : -1;
                int tick = pitch < 0 ? 0 : insertionTick(e.getX());
                if (pitch != previewPitch || tick != previewTick) {
                    previewPitch = pitch;
                    previewTick = tick;
                    repaint();
                }
            }

            @Override public void mouseExited(MouseEvent e) {
                if (dragging < 0) {
                    previewPitch = -1;
                    repaint();
                }
            }

            @Override public void mousePressed(MouseEvent e) {
                if (!editable(e)) return;
                previewPitch = -1;
                repaint();
                int hit = hitTest(e.getPoint());
                if (SwingUtilities.isRightMouseButton(e)) {
                    if (hit >= 0) listener.remove(hit);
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
                if (dragging < 0 || anchor.distance(e.getPoint()) < 3) return;
                preview(e);
                Rectangle view = getVisibleRect();
                if (e.getX() < view.x + gutter()) view.x -= beatWidth / 4;
                if (e.getX() >= view.x + view.width) view.x += beatWidth / 4;
                if (e.getY() < view.y + RULER) view.y -= ROW;
                if (e.getY() >= view.y + view.height) view.y += ROW;
                scrollRectToVisible(view);
                repaint();
            }

            @Override public void mouseReleased(MouseEvent e) {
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
        boolean reveal = recenter || lane != this.lane || selectedIndex != selected || step != stepTicks;
        if (lane != this.lane || recenter || step != stepTicks) {
            dragging = -1;
            previewPitch = -1;
        }
        if (lane != this.lane) {
            lastTick = longest = 0;
            for (Song.Event event : lane.events()) {
                lastTick = Math.max(lastTick, event.tick() + event.length());
                longest = Math.max(longest, event.length());
            }
        }
        this.song = song;
        this.lane = lane;
        this.selected = selectedIndex;
        this.step = stepTicks;
        this.score = scoreMode;
        // Keep short steps individually clickable on both grids.
        beatWidth = Math.max(score ? 96 : 72, Math.min(384, (score ? 18 : 8) * song.ppq() / step));
        extent = Math.max(Math.max(12 * song.bar(), song.right()), lastTick + 2 * song.bar());
        revalidate();
        if (recenter) centerView();
        if (reveal && dragging < 0 && selected >= 0) revealSelection();
        repaint();
    }

    public void setCursor(int tick, boolean follow) {
        if (song == null) return;
        int old = cursor;
        cursor = tick;
        if (tick >= extent) {
            extent = tick + 2 * song.bar();
            revalidate();
        }
        if (follow && tick >= 0 && dragging < 0) reveal(x(tick), -1);
        if (old >= 0) repaint(x(old) - 6, 0, 13, getHeight());
        if (cursor >= 0) repaint(x(cursor) - 6, 0, 13, getHeight());
    }

    @Override public void addNotify() {
        super.addNotify();
        // The ruler and keyboard are painted at fixed offsets in the viewport.
        if (getParent() instanceof JViewport view) view.setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        SwingUtilities.invokeLater(() -> {
            centerView();
            if (selected >= 0) revealSelection();
        });
    }

    public void centerView() {
        if (song == null || !(getParent() instanceof JViewport view)) return;
        Rectangle r = view.getViewRect();
        r.y = y(score ? 71 : 60) - (r.height + RULER) / 2;
        view.setViewPosition(new Point(r.x, Math.max(0, r.y)));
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

    @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension(650, 240); }
    @Override public boolean getScrollableTracksViewportWidth() { return false; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
    @Override public int getScrollableUnitIncrement(Rectangle r, int axis, int direction) {
        return axis == SwingConstants.HORIZONTAL ? beatWidth / 4 : score ? 2 * HALF_SPACE : ROW;
    }
    @Override public int getScrollableBlockIncrement(Rectangle r, int axis, int direction) {
        return axis == SwingConstants.HORIZONTAL ? r.width - gutter() : r.height - RULER;
    }

    private int gutter() { return score ? 65 : 52; }
    private int origin() { return gutter() + (score ? 21 : 1); }
    private int displayTick(Song.Event event) {
        return event.kind() == Kind.NOTE ? lane.quantized(event.tick(), song.ppq()) : event.tick();
    }
    private int ticks(int pixels) { return (int) Math.round((double) pixels * song.ppq() / beatWidth); }
    int x(int tick) { return origin() + (int) Math.round((double) tick * beatWidth / song.ppq()); }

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
        Rectangle view = getVisibleRect();
        return song != null && isEnabled() && e.getX() >= view.x + gutter()
                && e.getY() >= view.y + RULER && e.getX() < x(song.maxTick());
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
        return score ? Math.abs(dx) <= 8 && Math.abs(dy) <= 5
                : dx >= 0 && dx < noteWidth(event.length()) && dy >= -ROW / 2 && dy < ROW / 2;
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setColor(PAPER);
            g.fillRect(0, 0, getWidth(), getHeight());
            if (song == null) return;
            Rectangle view = getVisibleRect();
            int left = view.x + gutter(), right = view.x + view.width;
            int top = view.y + RULER, bottom = view.y + view.height;
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            if (!score) piano(g, view);
            grid(g, view);
            if (score) staff(g, view);
            g.setColor(INK);
            g.setFont(BOLD);
            g.drawString(score ? "SCORE" : "KEYS", view.x + 10, top - 8);
            g.setColor(BAR);
            g.drawLine(left - 1, view.y, left - 1, bottom);
            g.drawLine(view.x, top - 1, right, top - 1);
            if (cursor >= 0 && x(cursor) >= left) {
                int px = x(cursor);
                g.setColor(ORANGE);
                g.fillPolygon(new int[]{px - 5, px + 5, px}, new int[]{top - 7, top - 7, top}, 3);
            }
            g.clipRect(left, top, right - left, bottom - top);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int end = pastVisible(right);
            for (int i = firstVisible(left); i < end; i++) {
                if (i != selected) paintEvent(g, lane.events().get(i), false);
            }
            if (selected >= 0) paintEvent(g, lane.events().get(selected), true);
            if (previewPitch >= 0) {
                boolean moving = dragging >= 0;
                g.setComposite(AlphaComposite.SrcOver.derive(moving ? .72f : .38f));
                int length = moving ? lane.events().get(dragging).length() : step - 1;
                note(g, x(lane.quantized(previewTick, song.ppq())), previewPitch, length, moving);
                g.setComposite(AlphaComposite.SrcOver);
            }
            if (cursor >= 0) {
                g.setColor(ORANGE);
                g.drawLine(x(cursor), top, x(cursor), bottom);
            }
        } finally {
            g.dispose();
        }
    }

    private void grid(Graphics2D g, Rectangle view) {
        int left = view.x + gutter(), right = view.x + view.width;
        int top = view.y + RULER, bottom = view.y + view.height;
        g.setColor(SOFT);
        g.fillRect(view.x, view.y, view.width, RULER);
        int first = Math.max(0, ticks(left - origin()));
        if (!score) {
            g.setColor(FINE);
            for (int t = first / step * step; x(t) < right; t += step) {
                if (x(t) >= left) g.drawLine(x(t), top, x(t), bottom);
            }
        }
        for (int beat = first / song.ppq(); x(beat * song.ppq()) < right; beat++) {
            int px = x(beat * song.ppq());
            if (px < left) continue;
            boolean bar = beat % song.beats() == 0;
            g.setColor(bar ? BAR : BEAT);
            g.drawLine(px, view.y, px, score ? top : bottom);
            if (score && bar && y(64) > top) g.drawLine(px, Math.max(top, y(77)), px, y(64));
            g.setFont(bar ? BOLD : MONO);
            g.setColor(bar ? INK : MUTED);
            String label = Integer.toString(1 + beat / song.beats());
            if (!bar) label += "." + (beat % song.beats() + 1);
            g.drawString(label, px + 6, top - 8);
        }
        if (song.cycle()) {
            int start = Math.max(left, x(song.left()));
            g.setColor(TEAL);
            g.fillRect(start, view.y, x(song.right()) - start, 3);
        }
    }

    private void piano(Graphics2D g, Rectangle view) {
        int left = view.x + gutter();
        for (int pitch = 0; pitch < 128; pitch++) {
            int py = y(pitch), top = py - ROW / 2;
            if (top + ROW < view.y || top > view.y + view.height) continue;
            boolean black = sharp(pitch), c = pitch % 12 == 0;
            if (black) {
                g.setColor(SOFT);
                g.fillRect(left, top, view.width, ROW);
                g.setColor(INK);
                g.fillRect(view.x, top + 1, gutter() - 12, ROW - 2);
            }
            g.setColor(c ? BAR : FINE);
            g.drawLine(view.x, top + ROW - 1, view.x + view.width, top + ROW - 1);
            g.setFont(c ? BOLD : MONO);
            g.setColor(black ? PAPER : c ? TEAL : MUTED);
            g.drawString(Song.pitch(pitch), view.x + 7, py + 4);
        }
    }

    private void staff(Graphics2D g, Rectangle view) {
        int center = y(71);
        g.setColor(MUTED);
        for (int py = y(77); py <= y(64); py += 2 * HALF_SPACE) {
            if (py >= view.y + RULER) g.drawLine(view.x, py, view.x + view.width, py);
        }
        Graphics2D clef = (Graphics2D) g.create();
        clef.clipRect(view.x, view.y + RULER, gutter(), view.height);
        clef.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        clef.setColor(INK);
        clef.setFont(new Font(Font.SERIF, Font.BOLD, song.beats() > 9 ? 21 : 28));
        String beats = String.valueOf(song.beats());
        clef.drawString(beats, view.x + 48 - clef.getFontMetrics().stringWidth(beats) / 2, center - 2);
        clef.drawString("4", view.x + 48 - clef.getFontMetrics().stringWidth("4") / 2, center + 22);
        clef.translate(view.x + 19, y(67));
        Path2D path = new Path2D.Double();
        path.moveTo(-2, 6);
        path.curveTo(-11, 0, -6, -10, 2, -9);
        path.curveTo(17, -7, 15, 13, 1, 13);
        path.curveTo(-8, 14, -16, 8, -14, -2);
        path.curveTo(-13, -12, -6, -18, 2, -25);
        path.curveTo(12, -34, 11, -45, 6, -50);
        path.curveTo(-1, -45, -2, -37, -1, -29);
        path.lineTo(6, 19);
        path.curveTo(8, 31, -7, 34, -8, 25);
        clef.setStroke(new BasicStroke(2.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        clef.draw(path);
        clef.fillOval(-11, 19, 8, 8);
        clef.dispose();
    }

    private void paintEvent(Graphics2D g, Song.Event event, boolean active) {
        if (event.kind() != Kind.NOTE) return;
        int px = x(displayTick(event));
        if (g.hitClip(px - 22, 0, score ? 42 : noteWidth(event.length()) + 22, getHeight())) {
            note(g, px, event.data1(), event.length(), active);
        }
    }

    private void note(Graphics2D g, int px, int pitch, int length, boolean active) {
        int py = y(pitch);
        g.setColor(active ? ORANGE : TEAL);
        if (!score) {
            int width = noteWidth(length);
            g.fillRoundRect(px, py - ROW / 2 + 1, width, ROW - 2, 4, 4);
            if (width >= 34) {
                g.setFont(BOLD);
                g.setColor(Color.WHITE);
                g.drawString(Song.pitch(pitch), px + 4, py + 4);
            }
            return;
        }
        for (int line = y(64) + 12; line <= py; line += 12) g.drawLine(px - 11, line, px + 11, line);
        for (int line = y(77) - 12; line >= py; line -= 12) g.drawLine(px - 11, line, px + 11, line);
        if (sharp(pitch)) {
            for (int i : new int[]{-2, 2}) {
                g.drawLine(px - 14 + i, py - 9, px - 14 + i, py + 9);
                g.drawLine(px - 18, py + i + 2, px - 10, py + i - 1);
            }
        }
        int duration = length + 1;
        int ppq = song.ppq();
        if (duration < 4 * ppq) {
            int dir = py > y(71) ? -1 : 1;
            int stem = px - dir * 6;
            g.fillRect(stem, Math.min(py, py + dir * 34), 2, 34);
            for (int flag = 0; flag < 4 && (duration << flag) < ppq; flag++) {
                int fy = py + dir * (34 - flag * 6);
                g.fillPolygon(new int[]{stem, stem + 10, stem + 8, stem},
                        new int[]{fy, fy - dir * 10, fy - dir * 10, fy - dir * 5}, 4);
            }
        }
        g.rotate(-0.3, px, py);
        g.fillOval(px - 7, py - 5, 15, 10);
        if (duration >= ppq * 2) {
            g.setColor(PAPER);
            g.fillOval(px - 4, py - 3, 9, 6);
        }
        g.rotate(0.3, px, py);
    }
}
