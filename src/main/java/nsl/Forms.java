package nsl;

import nsl.Song.*;
import javax.swing.*;
import java.awt.Component;
import java.awt.GridLayout;
import java.text.ParseException;
import java.util.function.Supplier;

final class Forms {
    private Forms() {}
    private static int lastSize;

    static void scale(double zoom) {
        int size = (int)Math.round(13*zoom);
        if (!java.awt.GraphicsEnvironment.isHeadless()) {
            var screen = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
            size = Math.min(size,Math.min(screen.height/24,screen.width/46));
        }
        size = Math.max(11,size);
        if (lastSize == size) return;
        lastSize = size;
        var font = new javax.swing.plaf.FontUIResource(java.awt.Font.MONOSPACED,java.awt.Font.PLAIN,size);
        for (String widget : new String[]{"Button","Label","TextField","FormattedTextField","OptionPane",
                "Spinner","ComboBox","List","FileChooser","TextArea","ToggleButton","ToolTip","Table","Panel"}) {
            UIManager.put(widget+".font",font);
            UIManager.put(widget+".foreground",java.awt.Color.BLACK);
            UIManager.put(widget+".background",java.awt.Color.WHITE);
            UIManager.put(widget+".selectionForeground",java.awt.Color.WHITE);
            UIManager.put(widget+".selectionBackground",java.awt.Color.BLACK);
        }
        UIManager.put("Button.border",BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(java.awt.Color.BLACK,Math.max(1,size/12)),
                BorderFactory.createEmptyBorder(size/5,size/2,size/5,size/2)));
        UIManager.put("OptionPane.messageFont",font);
        UIManager.put("OptionPane.buttonFont",font);
    }

    static void error(Component parent, Exception e) {
        JOptionPane.showMessageDialog(parent, e.getMessage() == null ? e.toString() : e.getMessage(),
                "Cannot complete the action", JOptionPane.ERROR_MESSAGE);
    }

    static JSpinner number(int value, int lo, int hi) {
        var field = new JSpinner(new SpinnerNumberModel(value, lo, hi, 1));
        field.setEditor(new JSpinner.NumberEditor(field, "0"));
        return field;
    }

    static int value(JSpinner field) { return (int) field.getValue(); }

    private static <T> T ask(Component parent, String title, Supplier<T> submit, Object... fields) {
        JPanel form = new JPanel(new GridLayout(0, 2, 14, 8));
        for (int i = 0; i < fields.length; i += 2) {
            var label = new JLabel((String) fields[i]);
            Component field = (Component) fields[i + 1];
            label.setLabelFor(field);
            form.add(label);
            form.add(field);
        }
        while (JOptionPane.showConfirmDialog(parent, form, title, JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION) {
            try {
                for (Object field : fields) if (field instanceof JSpinner s && s.isEnabled()) s.commitEdit();
                return submit.get();
            } catch (IllegalArgumentException | ParseException e) {
                error(parent, e);
            }
        }
        return null;
    }

    static Song newSong(Component parent) {
        var title = new JTextField("Untitled", 18);
        var ppq = new JComboBox<>(new Integer[]{192,384});
        var beats = number(4,1,16);
        return ask(parent,"New song",
                () -> Song.blank(title.getText().strip(), (int) ppq.getSelectedItem(), value(beats)),
                "Song title", title, "Resolution (PPQ)", ppq, "Quarter beats per bar", beats);
    }

    static Song locators(Component parent, Song s) {
        var left = new JTextField(s.position(s.left()),14);
        var right = new JTextField(s.position(s.right()),14);
        return ask(parent,"Cycle locators", () -> s.settings(s.bpm(), s.parsePosition(left.getText()),
                        s.parsePosition(right.getText()), s.cycle(), s.arrange(), s.active()),
                "Left (included)", left, "Right (excluded)", right,
                "Position format", new JLabel("Bar  Beat  1/16  Pulse"));
    }

    static Integer position(Component parent, Song s, int tick) {
        var pos = new JTextField(s.position(tick),14);
        return ask(parent,"Go to position", () -> s.parsePosition(pos.getText()), "Bar  Beat  1/16  Pulse", pos);
    }

    static Pattern pattern(Component parent, Pattern p) {
        var name = new JTextField(p.name(),20);
        return ask(parent,"Rename pattern", () -> new Pattern(name.getText().strip(),p.tracks()),"Name",name);
    }

    static Lane track(Component parent, Lane t, int number) {
        var name = new JTextField(t.name(),16);
        var channel = new JComboBox<String>();
        channel.addItem("Original");
        for (int i = 1; i <= 16; i++) channel.addItem("Channel " + i);
        channel.setSelectedIndex(t.channel());
        Integer[] grids = {0,4,8,16,32,64};
        var quantize = new JComboBox<String>();
        for (int grid : grids) {
            quantize.addItem(grid == 0 ? "Off" : "1/" + grid);
            if (grid == t.quantize()) quantize.setSelectedIndex(quantize.getItemCount()-1);
        }
        var transpose = number(t.transpose(),-96,96);
        var velocity = number(t.velocity(),-126,126);
        var delay = number(t.delay(),-1536,1536);
        var loop = number(t.loop(),0,256);
        return ask(parent, "Track " + number + " playback parameters", () -> new Lane(
                        name.getText().strip(),channel.getSelectedIndex(),grids[quantize.getSelectedIndex()],
                        value(transpose),value(velocity),value(delay),value(loop),t.hidden(),t.events()),
                "Name", name, "MIDI channel", channel, "Quantize", quantize, "Transpose (semitones)", transpose,
                "Velocity offset", velocity, "Delay (pulses)", delay, "Loop (beats, 0 off)", loop);
    }

    static Event event(Component parent, Song song, Event e, boolean adding) {
        var tick = new JTextField(song.position(e.tick()),16);
        var kind = new JComboBox<>(Kind.values());
        var channel = number(e.channel(),1,16);
        var first = number(e.data1(),0,127);
        var second = number(e.data2(),0,127);
        var length = number(Math.max(1,e.length()),1,song.maxTick());
        var info = new JLabel();
        Runnable update = () -> {
            Kind type = (Kind) kind.getSelectedItem();
            length.setEnabled(type == Kind.NOTE);
            second.setEnabled(type != Kind.PROGRAM);
            info.setText(switch (type) {
                case NOTE -> Song.pitch(value(first)) + " / Velocity 1–127";
                case CONTROL -> "Controller / Value";
                case PROGRAM -> "Program 0–127";
            });
        };
        first.addChangeListener(change -> update.run());
        kind.addActionListener(action -> update.run());
        kind.setSelectedItem(e.kind());
        return ask(parent, adding ? "Add event" : "Edit source event", () -> {
            Kind type = (Kind) kind.getSelectedItem();
            Event result = new Event(song.parsePosition(tick.getText()),type,value(channel),value(first),
                    type == Kind.PROGRAM ? 0 : value(second),type == Kind.NOTE ? value(length) : 0);
            if (result.tick() >= song.maxTick() || result.tick() + result.length() > song.maxTick())
                throw new IllegalArgumentException("Event is outside the song");
            return result;
        }, "Bar  Beat  1/16  Pulse",tick,"Status",kind,"MIDI channel",channel,
                "Data 1 (0–127)",first,"Data 2 (0–127)",second,"Meaning",info,"Length (pulses)",length);
    }

    static Clip entry(Component parent, Song song, Clip entry) {
        var chain = new JComboBox<>(new Character[]{'a','b','c','d'});
        chain.setSelectedItem(entry.chain());
        var pattern = number(entry.pattern(),1,99);
        var start = new JTextField(song.position(entry.start()),14);
        var end = new JTextField(song.position(entry.end()),14);
        return ask(parent,"Arrange entry", () -> {
            int from = song.parsePosition(start.getText());
            return new Clip((char) chain.getSelectedItem(),value(pattern),from,song.parsePosition(end.getText())-from);
        }, "Chain",chain, "Pattern",pattern,"Start (included)",start,"End (excluded)",end,
                "Position format",new JLabel("Bar  Beat  1/16  Pulse"));
    }
}
