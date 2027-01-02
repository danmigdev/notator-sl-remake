package nsl;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class Main {
    private final JFrame window = new JFrame();
    private final Studio studio = new Studio(new Transport());
    private Song saved = studio.song;
    private Path project;
    private Path directory;

    public static void main(String[] args) throws Exception {
        if (args.length > 0 && (args[0].equals("--capture") || args[0].equals("--compare"))) {
            ScreenCheck.run(args);
            return;
        }
        if (args.length == 1 && args[0].equals("--check")) {
            SwingUtilities.invokeAndWait(() -> {
                var app = new Studio(new Transport());
                try {
                    app.display.setSize(640,400);
                    app.display.frame();
                    app.showEditor(true);
                    app.display.frame();
                    if (Midi.render(app.song,-1).getResolution() != 192)
                        throw new IllegalStateException("Unexpected MIDI resolution");
                    System.out.println("Main page, editor and Java Sound sequence ready.");
                } finally { app.close(); }
            });
            return;
        }
        SwingUtilities.invokeLater(() -> new Main().show());
    }

    private void show() {
        studio.fileCommand = this::command;
        studio.changed = this::title;
        var scroll = new JScrollPane(studio.display);
        scroll.setBorder(null);
        scroll.setWheelScrollingEnabled(false);
        window.setContentPane(scroll);
        window.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        window.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { command("Quit"); }
        });
        Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        window.setMinimumSize(new Dimension(560,380));
        window.setSize(Math.min(1296,bounds.width),Math.min(840,bounds.height));
        window.setLocationRelativeTo(null);
        title();
        window.setVisible(true);
        studio.display.requestFocusInWindow();
    }

    private void title() {
        String name = project == null ? studio.song.title() : project.getFileName().toString();
        window.setTitle((dirty() ? "* " : "") + name + "   —   Notator SL Remake");
    }

    private boolean dirty() { return !studio.song.equals(saved); }

    private void command(String name) {
        try {
            if (studio.recording()) studio.stop();
            switch (name) {
                case "New song" -> {
                    if (!allowReplace()) return;
                    Song next = Forms.newSong(window);
                    if (next != null) {
                        studio.load(next);
                        saved=next;
                        project=null;
                        title();
                    }
                }
                case "Open project", "Import MIDI" -> {
                    if (!allowReplace()) return;
                    boolean midi = name.startsWith("Import");
                    Path path = choose(false,midi);
                    if (path == null) return;
                    if (midi && JOptionPane.showConfirmDialog(window,
                            "Import notes, controls and programs into one pattern.\nOnly the first tempo and meter are kept. Continue?",
                            name,JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
                    studio.open(path,midi);
                    saved=midi ? null : studio.song;
                    project=midi ? null : path;
                    title();
                }
                case "Save project", "Save as" -> save(name.equals("Save as"));
                case "Export MIDI" -> {
                    Path path = choose(true,true);
                    if (path != null) ProjectFiles.exportMidi(path,studio.song);
                }
                case "Quit" -> {
                    if (!allowReplace()) return;
                    studio.close();
                    window.dispose();
                }
            }
        } catch (IOException | IllegalArgumentException e) {
            Forms.error(window,e);
        } finally {
            studio.display.requestFocusInWindow();
        }
    }

    private boolean allowReplace() throws IOException {
        if (!dirty()) return true;
        int answer = JOptionPane.showConfirmDialog(window,"Save changes before continuing?",
                "Unsaved song",JOptionPane.YES_NO_CANCEL_OPTION);
        return answer == JOptionPane.NO_OPTION || answer == JOptionPane.YES_OPTION && save(false);
    }

    private boolean save(boolean as) throws IOException {
        Path path = as || project == null ? choose(true,false) : project;
        if (path == null) return false;
        ProjectFiles.save(path,studio.song);
        project = path;
        saved = studio.song;
        title();
        return true;
    }

    private Path choose(boolean writing,boolean midi) throws IOException {
        var chooser = new JFileChooser(directory==null ? null : directory.toFile());
        String ext = midi ? ".mid" : ".nsl";
        chooser.setAcceptAllFileFilterUsed(false);
        var filter = midi ? new FileNameExtensionFilter("Standard MIDI File","mid","midi")
                : new FileNameExtensionFilter("Remake project (.nsl)","nsl");
        chooser.setFileFilter(filter);
        chooser.setDialogTitle((writing ? "Save " : "Open ")+filter.getDescription());
        if (writing) chooser.setSelectedFile(new java.io.File("Song"+ext));
        int result = writing ? chooser.showSaveDialog(window) : chooser.showOpenDialog(window);
        if (result != JFileChooser.APPROVE_OPTION) return null;
        Path file = chooser.getSelectedFile().toPath().toAbsolutePath();
        directory = file.getParent();
        if (writing && !filter.accept(file.toFile())) file = file.resolveSibling(file.getFileName()+ext);
        if (Files.isDirectory(file) || !filter.accept(file.toFile())) throw new IOException("Choose a "+ext+" file");
        if (writing && Files.exists(file) && JOptionPane.showConfirmDialog(window,
                "Replace " + file.getFileName() + "?","Confirm save",JOptionPane.YES_NO_OPTION)
                != JOptionPane.YES_OPTION) return null;
        return file;
    }
}
