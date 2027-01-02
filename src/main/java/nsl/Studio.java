package nsl;

import nsl.Song.*;
import nsl.Song.Event;
import javax.sound.midi.InvalidMidiDataException;
import javax.sound.midi.MidiUnavailableException;
import javax.swing.*;
import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;

/** Song commands and editor state. Only the source song participates in undo. */
final class Studio implements NoteCanvas.Listener {
    private final Deque<Song> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    final Transport transport;
    final NoteCanvas canvas = new NoteCanvas(this);
    final JViewport notes = new JViewport();
    final Display display;
    private final Timer timer = new Timer(40, e -> updateClock());
    Song song = Song.blank("Untitled",192,4);
    int track, selected = -1, entry = -1, editTick, denominator = 16, velocity = 96;
    int firstEvent, firstClip, parameter;
    boolean score = true, editor, soloing, catchPlay = true;
    MidiInput input;
    int countBars = 1;
    boolean monitor = true, click = true;
    private MidiTake take;
    private boolean merging, pausedTake;
    private int armed;
    private long nextDeviceCheck;
    Consumer<String> fileCommand = command -> {};
    Runnable changed = () -> {};

    Studio(Transport transport) {
        this.transport = transport;
        notes.setScrollMode(JViewport.SIMPLE_SCROLL_MODE);
        notes.setView(canvas);
        display = new Display(this);
        refresh();
    }
    Pattern current() { return song.pattern(song.active()); }
    Lane lane() { return current().tracks().get(track); }
    int step() { return song.ppq() * 4 / denominator; }
    int soloTrack() { return soloing ? track : -1; }
    int tick() { return transport.tick(); }
    boolean recording() { return take != null; }
    int recorded() { return take == null ? 0 : take.count(); }

    void refresh() {
        if (selected >= lane().events().size()) selected = -1;
        if (entry >= song.clips().size()) entry = -1;
        firstEvent = clamp(firstEvent,0,Math.max(0,lane().events().size()-1));
        firstClip = clamp(firstClip,0,Math.max(0,song.clips().size()-1));
        canvas.update(song,lane(),selected,step(),score);
        canvas.setCursor(transport.running() ? tick() : editTick,false);
        display.repaint();
    }

    static int clamp(int n,int min,int max) { return Math.max(min,Math.min(max,n)); }

    void open(Path file,boolean midi) throws IOException {
        String name=file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        boolean allowed=midi ? name.endsWith(".mid") || name.endsWith(".midi") : name.endsWith(".nsl");
        if (!allowed) throw new IOException("Unsupported file. Choose " + (midi ? ".mid or .midi" : ".nsl"));
        // Read and validate before touching playback, the undo history or the current document.
        Song next = midi ? Midi.read(file) : ProjectFiles.open(file);
        load(next);
    }

    void load(Song next) {
        close();
        transport.seek(0);
        undo.clear();
        redo.clear();
        selected = entry = -1;
        track = editTick = firstEvent = firstClip = 0;
        editor = soloing = false;
        replace(next);
        notes.setViewPosition(new Point());
        canvas.centerView();
    }

    private void change(Song next) {
        if (recording() || next == null || next.equals(song)) return;
        remember();
        replace(next);
    }

    private void remember() {
        undo.push(song);
        if (undo.size() > 80) undo.removeLast();
        redo.clear();
    }

    private void replace(Song next) {
        song = next;
        refresh();
        if (transport.running()) play(false);
        changed.run();
    }

    void history(boolean forward) {
        if (recording()) return;
        var source = forward ? redo : undo;
        if (source.isEmpty()) return;
        (forward ? undo : redo).push(song);
        selected = entry = -1;
        editTick = 0;
        replace(source.pop());
    }

    void settings(int bpm,boolean cycle,boolean arrange,int pattern) {
        change(song.settings(bpm,song.left(),song.right(),cycle,arrange,pattern));
    }
    void tempo(int amount) { settings(clamp(song.bpm()+amount,20,300),song.cycle(),song.arrange(),song.active()); }
    void choosePattern(int number) {
        selected = -1;
        editTick = firstEvent = 0;
        settings(song.bpm(),song.cycle(),song.arrange(),clamp(number,1,99));
        canvas.setCursor(0,true);
    }
    void chooseTrack(int index) {
        if (recording() || index < 0 || index >= 16 || index == track) return;
        track = index;
        selected = -1;
        editTick = firstEvent = 0;
        refresh();
        if (soloing && transport.running()) play(false);
    }
    void showEditor(boolean enabled) {
        editor = enabled;
        if (editor) {
            display.layoutNotes();
            canvas.centerView();
        }
        refresh();
    }
    void showScore(boolean enabled) {
        score = enabled;
        showEditor(true);
    }
    void cycle() { settings(song.bpm(),!song.cycle(),song.arrange(),song.active()); }
    void arrange() { settings(song.bpm(),song.cycle(),!song.arrange(),song.active()); }
    void hideTrack() { setLane(lane().toggleHide()); }
    void solo() {
        if (recording()) return;
        soloing = !soloing;
        refresh();
        if (transport.running()) play(false);
    }
    void parameters() {
        Lane next = Forms.track(display,lane(),track + 1);
        if (next != null) setLane(next);
    }
    // An empty track shows its insertion channel. Recorded data with no
    // override must retain each event's original MIDI channel.
    private static int displayedChannel(Lane lane) {
        return lane.events().isEmpty() ? Math.max(1,lane.channel()) : lane.channel();
    }

    String parameterValue(int which,Lane lane) {
        int value = switch (which) {
            case 0 -> displayedChannel(lane);
            case 1 -> lane.quantize()==0 ? song.ppq()*4 : lane.quantize();
            case 3 -> lane.transpose();
            case 4 -> lane.velocity();
            case 6 -> lane.loop();
            case 7 -> lane.delay();
            default -> 0;
        };
        if (value==0) return which==0 ? "orig" : "";
        return Integer.toString(value);
    }

    void adjust(int which,int delta) {
        parameter = which;
        Lane t = lane();
        int q = t.quantize();
        if (which == 1) {
            var grids = List.of(0,64,32,16,8,4);
            q = grids.get(clamp(grids.indexOf(q)+delta,0,grids.size()-1));
        }
        int channel=which==0 ? clamp(displayedChannel(t)+delta,0,16) : t.channel();
        setLane(new Lane(t.name(),channel,q,
                clamp(t.transpose()+(which==3?delta:0),-96,96),clamp(t.velocity()+(which==4?delta:0),-126,126),
                clamp(t.delay()+(which==7?delta:0),-1536,1536),clamp(t.loop()+(which==6?delta:0),0,256),
                t.hidden(),t.events()));
    }
    void renamePattern() {
        Pattern next = Forms.pattern(display,current());
        if (next != null) change(song.withPattern(next));
    }
    void locators() { change(Forms.locators(display,song)); }
    void setLane(Lane next) { change(song.withPattern(current().withTrack(track,next))); }

    void initializeTrack() {
        Lane t=lane();
        if (t.name().isEmpty() && t.events().isEmpty())
            setLane(new Lane("* New *",t.channel(),t.quantize(),t.transpose(),t.velocity(),t.delay(),
                    t.loop(),t.hidden(),t.events()));
    }

    @Override public void stepChanged(int value) {
        denominator = value;
        refresh();
    }

    @Override public void select(int index) {
        selected = index;
        if (index >= 0) {
            editTick = lane().events().get(index).tick();
            if (index < firstEvent || index >= firstEvent + Display.ROWS)
                firstEvent = Math.max(0,index - Display.ROWS / 2);
        }
        refresh();
    }

    @Override public void add(int tick, int pitch) {
        put(-1, new Event(tick,Kind.NOTE,Math.max(1,lane().channel()),pitch,velocity,Math.max(1,step()-1)));
    }
    @Override public void move(int index,int tick,int pitch,boolean copy) {
        Event e = lane().events().get(index);
        put(copy ? -1 : index,e.moved(tick,pitch));
    }
    @Override public void remove(int index) {
        if (index < 0) return;
        var next = new ArrayList<>(lane().events());
        next.remove(index);
        setLane(lane().withEvents(next));
        select(Math.min(index,next.size()-1));
    }

    void put(int index,Event value) {
        if (recording() || value == null) return;
        try {
            Lane next = lane().edit(index,value);
            setLane(next);
            int i = next.events().indexOf(value);
            if (i < 0) { // A same-pitch successor may have shortened this note.
                for (Event e : next.events()) {
                    if (e.kind() == value.kind() && e.tick() == value.tick() && e.data1() == value.data1()
                            && e.channel() == value.channel()) { i = next.events().indexOf(e); break; }
                }
            }
            select(i);
            if (index < 0) editTick = Math.min(song.maxTick()-step(),value.tick()+step());
            refresh();
        } catch (IllegalArgumentException ex) { Forms.error(display,ex); }
    }

    void editEvent(boolean adding) {
        if (!editor) showEditor(true);
        if (!adding && selected < 0) return;
        Event e = adding ? new Event(Math.min(song.maxTick()-step(),editTick),Kind.NOTE,
                Math.max(1,lane().channel()),60,velocity,step()-1) : lane().events().get(selected);
        put(adding ? -1 : selected,Forms.event(display,song,e,adding));
    }
    void editEntry(boolean adding) {
        if (!adding && entry < 0) return;
        int from = song.clips().stream().filter(c -> c.chain() == 'a').mapToInt(Clip::end).max().orElse(0);
        if (from >= song.maxTick()) from = 0;
        Clip initial = adding ? new Clip('a',song.active(),from,Math.min(song.maxTick()-from,song.bar()*4))
                : song.clips().get(entry);
        Clip value = Forms.entry(display,song,initial);
        if (value != null) putClip(adding ? -1 : entry,value);
    }
    void putClip(int index,Clip clip) {
        var entries = new ArrayList<>(song.clips());
        if (index >= 0) entries.remove(index);
        if (clip != null) entries.add(clip);
        try {
            change(song.withClips(entries));
            entry = clip == null ? -1 : song.clips().indexOf(clip);
            if (entry >= 0) firstClip = clamp(firstClip,entry-ArrangementPanel.ROWS+1,entry);
        } catch (IllegalArgumentException ex) { Forms.error(display,ex); }
    }
    void insert() { if (editor) editEvent(true); else editEntry(true); }
    void modify() { if (editor) editEvent(false); else editEntry(false); }
    void delete() { if (editor) remove(selected); else if (entry >= 0) putClip(entry,null); }

    void copySelected() {
        if (recording()) return;
        if (editor && selected>=0) {
            Event source=lane().events().get(selected);
            int next=source.tick()+Math.max(step(),source.length());
            Event copy=next+source.length()<=song.maxTick() ? source.moved(next,source.data1()) : source;
            put(-1,Forms.event(display,song,copy,true));
        } else if (!editor && entry>=0) {
            Clip source=song.clips().get(entry);
            Clip copy=source.end()+source.length()<=song.maxTick()
                    ? new Clip(source.chain(),source.pattern(),source.end(),source.length()) : source;
            Clip target=Forms.entry(display,song,copy);
            if (target!=null) putClip(-1,target);
        } else display.notice(editor ? "Select an event to copy." : "Select an arrangement entry to copy.");
    }

    void goTo() {
        Integer position = Forms.position(display,song,tick());
        if (position != null) seek(position);
    }
    void seek(int position) {
        if (recording()) return;
        position = clamp(position,0,song.maxTick());
        transport.seek(position);
        editTick = position;
        updateClock();
        canvas.setCursor(position,true);
    }
    void start() {
        if (recording()) finishTake(false);
        play(true);
    }
    void stop() {
        if (recording()) finishTake(false);
        else transport.stop();
        updateClock();
    }
    void pause() {
        if (recording()) {
            pausedTake = !pausedTake;
            if (pausedTake) transport.pause();
            else transport.resume();
            updateClock();
            return;
        }
        if (transport.running()) { transport.pause(); updateClock(); }
        else play(false);
    }

    boolean selectInput() {
        if (recording()) return false;
        var choices = MidiInput.available();
        if (choices.isEmpty()) {
            display.notice("No MIDI input is available. Connect a MIDI keyboard\nand try MIDI > Recording input again.");
            return false;
        }
        var port = new JComboBox<>(choices.toArray(MidiInput[]::new));
        if (input != null) {
            for (MidiInput item : choices)
                if (item.toString().equals(input.toString())) port.setSelectedItem(item);
        }
        var bars = Forms.number(countBars,0,4);
        var thru = new JCheckBox("Monitor through Java Sound",monitor);
        var metronome = new JCheckBox("Metronome",click);
        int answer = JOptionPane.showConfirmDialog(display,
                new Object[]{"MIDI input",port,"Count-in bars",bars,thru,metronome},
                "Recording input",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE);
        if (answer != JOptionPane.OK_OPTION) return false;
        input = (MidiInput) port.getSelectedItem();
        countBars = Forms.value(bars);
        monitor = thru.isSelected();
        click = metronome.isSelected();
        return true;
    }

    void drop() {
        if (recording()) finishTake(true);
        else record(true,true);
    }

    void record(boolean merge,boolean drop) {
        if (recording()) return;
        if (song.arrange() || song.cycle()) {
            display.notice("Recording currently supports individual patterns.\nTurn off Arrange and Cycle first.");
            return;
        }
        if (input == null && !selectInput()) return;
        try {
            beginTake(merge,drop);
        } catch (MidiUnavailableException | InvalidMidiDataException | RuntimeException e) {
            input = null;
            Forms.error(display,e);
        }
    }

    void beginTake(boolean merge,boolean drop) throws MidiUnavailableException,InvalidMidiDataException {
        if (recording()) throw new IllegalStateException("Finish the current take before recording");
        boolean keepPlaying = drop && transport.running();
        int at = tick();
        armed = track;
        merging = merge;
        pausedTake = drop && !keepPlaying;
        if (!keepPlaying) {
            transport.prepareRecord(song,soloTrack(),armed,merge,drop ? 0 : countBars,click);
            if (drop) transport.seek(Math.max(0,at));
        }
        var pending = new MidiTake(lane(),transport::tick,song.maxTick(),monitor ? transport.output() : null);
        try {
            input.open(pending);
            if (!drop) transport.resume();
        } catch (MidiUnavailableException | RuntimeException error) {
            input.close();
            pending.close();
            if (!keepPlaying) {
                transport.pause();
                transport.endClick();
                transport.seek(Math.max(0,at));
            }
            throw error;
        }
        take = pending;
        nextDeviceCheck = System.nanoTime();
        timer.start();
        display.repaint();
    }

    // Drop-out must keep the original backing clock running. Publish one
    // undoable edit without reloading the sequence for the current pass.
    void finishTake(boolean keepPlaying) {
        if (take == null) return;
        if (!keepPlaying) transport.pause();
        transport.endClick();
        List<Event> recorded = take.finish();
        input.close();
        take = null;
        var target = current().tracks().get(armed);
        var events = merging ? new ArrayList<>(target.events()) : new ArrayList<Event>();
        events.addAll(recorded);
        var updated = target.withEvents(events);
        if (!recorded.isEmpty() && target.name().isBlank())
            updated = new Lane("**OK**",target.channel(),target.quantize(),target.transpose(),target.velocity(),
                    target.delay(),target.loop(),target.hidden(),events);
        if (!target.equals(updated)) {
            remember();
            song = song.withPattern(current().withTrack(armed,updated));
            changed.run();
        }
        selected = -1;
        firstEvent = 0;
        if (!transport.running()) timer.stop();
        if (tick() < 0 && !transport.running()) transport.seek(0);
        refresh();
    }
    boolean stopIfDisconnected() {
        if (!recording() || input.connected()) return false;
        finishTake(false);
        input = null;
        return true;
    }
    private void play(boolean start) {
        try {
            if (start) transport.start(song,soloTrack(),entry);
            else transport.play(song,soloTrack(),tick());
            timer.start();
            updateClock();
        } catch (MidiUnavailableException | InvalidMidiDataException | IllegalArgumentException e) {
            transport.pause();
            updateClock();
            Forms.error(display,e);
        }
    }
    private void updateClock() {
        if (recording()) {
            if (System.nanoTime() >= nextDeviceCheck) {
                nextDeviceCheck = System.nanoTime()+500_000_000L;
                if (stopIfDisconnected()) {
                    display.notice("MIDI input disconnected. The take was stopped.\nUse Undo to restore the previous track.");
                } else if (take.count() >= MidiTake.MAX_EVENTS) {
                    finishTake(false);
                    display.notice("The take reached its event limit and has been stopped.");
                }
            }
            if (!pausedTake && !transport.running()) finishTake(false);
        } else if (!transport.running()) timer.stop();
        int pos = Math.max(0,tick());
        if (song.arrange()) {
            for (Clip c : song.clips()) {
                if (c.pattern() == song.active() && c.start() <= pos && c.end() > pos) {
                    pos -= c.start();
                    break;
                }
            }
        }
        canvas.setCursor(pos,catchPlay && editor && transport.running());
        display.repaint();
    }
    void close() {
        if (recording()) finishTake(false);
        timer.stop();
        transport.close();
    }
}
