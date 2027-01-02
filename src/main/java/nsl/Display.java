package nsl;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;

import static nsl.Studio.clamp;
import static java.awt.event.KeyEvent.*;

/** A logical one-bit framebuffer. Widening changes layout, zoom only changes presentation. */
final class Display extends JComponent implements Scrollable {
    static final int BASE=640, HEIGHT=400, ROWS=7;
    private static final double[] SCALES={0,1,1.5,2,3,4};
    private final Studio s;
    private final List<Menu> menus = new ArrayList<>();
    private int open = -1, hover = -1, scaleIndex;
    private boolean wide, dragging, resizing, createTrack;
    int divider = 210;
    private BufferedImage buffer;
    private List<Raster.Target> targets = List.of();
    private record Command(String label,Runnable invoke) {}
    private record Menu(String name,int x,int width,List<Command> entries) {}
    record Layout(int width,double scale,int x,int y) {
        int scaledWidth() { return (int)Math.round(width*scale); }
        int scaledHeight() { return (int)Math.round(HEIGHT*scale); }
        int logicalX(int px) { return Math.floorDiv((px-x)*width,scaledWidth()); }
        int logicalY(int py) { return Math.floorDiv((py-y)*HEIGHT,scaledHeight()); }
    }

    Display(Studio studio) {
        s = studio;
        setFocusable(true);
        setOpaque(true);
        buildMenus();
        var mouse = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { handle(e); }
            @Override public void mouseDragged(MouseEvent e) { handle(e); }
            @Override public void mouseReleased(MouseEvent e) { handle(e); }
            @Override public void mouseMoved(MouseEvent e) { handle(e); }
            @Override public void mouseExited(MouseEvent e) { handle(e); }
            @Override public void mouseWheelMoved(MouseWheelEvent e) {
                if (createTrack) return;
                Layout l = layoutForView();
                int n=e.getWheelRotation();
                if (e.isControlDown() || e.isMetaDown()) zoom(n<0?1:-1);
                else if (s.editor && l.logicalY(e.getY()) >= divider+22) {
                    Point p=s.notes.getViewPosition();
                    Dimension size=s.notes.getViewSize();
                    if (e.isShiftDown()) p.x=clamp(p.x+48*n,0,size.width-s.notes.getWidth());
                    else p.y=clamp(p.y+32*n,0,size.height-s.notes.getHeight());
                    s.notes.setViewPosition(p);
                } else if (s.editor) s.firstEvent=clamp(s.firstEvent+n,0,s.lane().events().size()-1);
                else s.firstClip=clamp(s.firstClip+n,0,s.song.clips().size()-1);
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent event) { shortcut(event); }
        });
    }

    private Command file(String label) { return new Command(label,() -> s.fileCommand.accept(label)); }
    private void menu(String name,Command... entries) {
        int x=16;
        if (!menus.isEmpty()) {
            Menu previous=menus.get(menus.size()-1);
            x=previous.x+previous.width;
        }
        menus.add(new Menu(name,x,8*name.length()+16,List.of(entries)));
    }

    private void buildMenus() {
        menu("Desk",new Command("Fit window   Ctrl 0",() -> zoomTo(0)),
                new Command("100%",() -> zoomTo(1)),new Command("150%",() -> zoomTo(2)),
                new Command("200%",() -> zoomTo(3)),new Command("300%",() -> zoomTo(4)),
                new Command("400%",() -> zoomTo(5)),new Command("Wide layout",this::wide));
        menu("File",file("New song"),file("Open project"),file("Save project"),file("Save as"),
                file("Import MIDI"),file("Export MIDI"),file("Quit"));
        menu("Functions",new Command("Track parameters",s::parameters),new Command("Pattern name",s::renamePattern),
                new Command("Add arrange entry",() -> s.editEntry(true)),
                new Command("Arrange          A",s::arrange),new Command("Cycle            C",s::cycle),
                new Command("Locators",s::locators),new Command("Go to position",s::goTo));
        menu("Quantize",new Command("Track quantize",s::parameters));
        menu("MIDI",new Command("Start            0",s::start),new Command("Stop         Enter",s::stop),
                new Command("Pause / Continue .",s::pause),new Command("Recording input",s::selectInput),
                new Command("Record replace   *",() -> s.record(false,false)),
                new Command("Record merge     R",() -> s.record(true,false)),
                new Command("Drop         Space",s::drop),new Command("Solo             O",s::solo),
                new Command("Hide             H",s::hideTrack));
        menu("Flags",new Command("Catch            L",() -> s.catchPlay=!s.catchPlay));
        menu("Options",new Command("Keyboard help",() -> notice(
                "E    Main page / event editor\nN    Score      K    Matrix\nInsert    Add entry or event\nDouble-click a row to edit it.\nLeft / right click a value to increase / decrease.\n0    Start    Enter    Stop    .    Pause / Continue\nC    Cycle    A    Arrange    H    Hide    O    Solo\nCtrl + / -    Zoom     Ctrl 0    Fit\nShift + wheel    Scroll time in the editor")),
                new Command("About this build",() -> notice("Notator SL Remake    0.1\nIndependent Java edition.\nProvisional screen measurements from Atari ST emulation.\nAdvanced notation and native Atari files are pending.")));
        menu("Edit",new Command("Event editor     E",this::requestEditor),
                new Command("Score            N",() -> s.showScore(true)),
                new Command("Matrix           K",() -> s.showScore(false)),
                new Command("Insert         Ins",s::insert),new Command("Edit selected",s::modify),
                new Command("Delete         Del",s::delete),new Command("Undo        Ctrl+Z",() -> s.history(false)),
                new Command("Redo        Ctrl+Y",() -> s.history(true)));
        menu("Copy",new Command("Copy selected",s::copySelected));
    }

    void notice(String message) {
        JOptionPane.showMessageDialog(this,message,"Notator SL Remake",JOptionPane.PLAIN_MESSAGE);
    }
    void unavailable() { notice("This function is still under development.\nSee the project roadmap for its current status."); }

    void requestEditor() {
        open=hover=-1;
        if (!s.editor && !s.recording() && s.lane().name().isEmpty() && s.lane().events().isEmpty()) {
            createTrack=true;
            repaint();
        } else s.showEditor(!s.editor);
    }

    private void answerTrack(boolean accept) {
        createTrack=false;
        if (accept) {
            s.initializeTrack();
            s.showEditor(true);
        }
        requestFocusInWindow();
        repaint();
    }

    private void trackPrompt(Raster r) {
        int x=(r.width-238)/2;
        r.frame(x,158,238,102);
        r.fill(x+3,161,235,97,true);
        r.fill(x+4,162,230,94,false);
        for (int i=0;i<15;i++) {
            r.fill(x+12+i,178+2*i,30-2*i,2,true);
            if (i>0 && i<13) r.fill(x+14+i,178+2*i,26-2*i,2,false);
        }
        r.large(x+23,181,"?",false);
        r.large(x+51,177,"Do you want",false);
        r.large(x+51,193,"to create a new track?",false);
        r.fill(x+47,219,64,27,true);
        r.fill(x+49,221,59,22,false);
        r.large(x+55,223,"Cancel",false);
        r.fill(x+118,218,66,29,true);
        r.fill(x+121,221,59,22,false);
        r.large(x+143,223,"OK",false);
    }

    private void shortcut(KeyEvent e) {
        int key=e.getKeyCode();
        Forms.scale(layoutForView().scale);
        if (createTrack) {
            if (key==VK_ENTER || key==VK_ESCAPE) answerTrack(key==VK_ENTER);
            return;
        }
        if (key == VK_ESCAPE && open >= 0) { open=hover=-1; repaint(); return; }
        open=hover=-1;
        if (e.isControlDown() || e.isMetaDown()) {
            switch (key) {
                case VK_N -> s.fileCommand.accept("New song");
                case VK_O -> s.fileCommand.accept("Open project");
                case VK_S -> s.fileCommand.accept(e.isShiftDown() ? "Save as" : "Save project");
                case VK_Z -> s.history(e.isShiftDown());
                case VK_Y -> s.history(true);
                case VK_0,VK_NUMPAD0 -> zoomTo(0);
                case VK_MINUS,VK_SUBTRACT -> zoom(-1);
                case VK_PLUS,VK_EQUALS,VK_ADD -> zoom(1);
            }
        } else {
            switch (key) {
                case VK_E -> requestEditor();
                case VK_N -> s.showScore(true);
                case VK_K -> s.showScore(false);
                case VK_C -> s.cycle();
                case VK_R -> s.record(true,false);
                case VK_MULTIPLY -> s.record(false,false);
                case VK_SPACE -> s.drop();
                case VK_A -> s.arrange();
                case VK_H -> s.hideTrack();
                case VK_O -> s.solo();
                case VK_L -> s.catchPlay=!s.catchPlay;
                case VK_F1,VK_F2 -> {
                    if (!s.editor) ArrangementPanel.move(s,key==VK_F1?-1:1);
                }
                case VK_INSERT -> s.insert();
                case VK_DELETE -> s.delete();
                case VK_BACK_SPACE -> { if(e.isShiftDown()) s.parameters(); else if(s.editor) s.delete(); }
                case VK_ESCAPE -> s.showEditor(false);
                case VK_0,VK_NUMPAD0 -> s.start();
                case VK_ENTER -> {
                    if (s.editor && e.getKeyLocation()!=KEY_LOCATION_NUMPAD) s.showEditor(false);
                    else s.stop();
                }
                case VK_DECIMAL,VK_PERIOD -> s.pause();
                case VK_UP,VK_DOWN -> {
                    int direction = key==VK_UP ? -1 : 1;
                    if (s.editor) s.select(clamp(s.selected+direction,-1,s.lane().events().size()-1));
                    else s.chooseTrack(s.track+direction);
                }
                case VK_LEFT,VK_RIGHT -> s.seek(s.tick()+(key==VK_LEFT?-1:1)*s.song.bar());
            }
        }
        repaint();
    }

    private Dimension extent() {
        if (getParent() instanceof JViewport view && view.getWidth()>0 && view.getHeight()>0)
            return view.getExtentSize();
        return new Dimension(Math.max(BASE,getWidth()),Math.max(HEIGHT,getHeight()));
    }
    private int logicalWidth() {
        Dimension d=extent();
        return wide ? clamp(d.width*HEIGHT/d.height,BASE,2560) : BASE;
    }
    Layout layoutForView() {
        int width=logicalWidth();
        Dimension d=extent();
        double scale=scaleIndex==0 ? Math.min((double)d.width/width,(double)d.height/HEIGHT) : SCALES[scaleIndex];
        int x=Math.max(0,(getWidth()-(int)Math.round(width*scale))/2);
        int y=Math.max(0,(getHeight()-(int)Math.round(HEIGHT*scale))/2);
        return new Layout(width,scale,x,y);
    }
    @Override public Dimension getPreferredSize() {
        if (scaleIndex==0) return extent();
        return new Dimension((int)Math.round(logicalWidth()*SCALES[scaleIndex]),(int)(HEIGHT*SCALES[scaleIndex]));
    }
    @Override public Dimension getPreferredScrollableViewportSize() { return new Dimension(1152,720); }
    @Override public int getScrollableUnitIncrement(Rectangle r,int axis,int dir) { return 32; }
    @Override public int getScrollableBlockIncrement(Rectangle r,int axis,int dir) { return (axis==SwingConstants.HORIZONTAL?r.width:r.height)*3/4; }
    @Override public boolean getScrollableTracksViewportWidth() { return scaleIndex==0 || extent().width>=getPreferredSize().width; }
    @Override public boolean getScrollableTracksViewportHeight() { return scaleIndex==0 || extent().height>=getPreferredSize().height; }
    void wide() { wide=!wide; revalidate(); repaint(); }
    void zoomTo(int index) {
        scaleIndex=clamp(index,0,SCALES.length-1);
        revalidate();
        repaint();
        if (getParent() instanceof JViewport v) v.setViewPosition(new Point());
    }
    private void zoom(int direction) {
        double scale=layoutForView().scale;
        if (direction>0) {
            for (int i=1;i<SCALES.length;i++) if (SCALES[i]>scale) {zoomTo(i);return;}
        } else {
            for (int i=SCALES.length-1;i>=1;i--) if (SCALES[i]<scale) {zoomTo(i);return;}
            zoomTo(0);
        }
    }

    void layoutNotes() {
        int width=logicalWidth(), height=HEIGHT-divider-22;
        boolean initial=s.notes.getWidth()==0;
        s.notes.setSize(width,height);
        s.notes.doLayout();
        if (initial) s.canvas.centerView();
    }

    BufferedImage frame() {
        int width=logicalWidth();
        if (buffer==null || buffer.getWidth()!=width) buffer=new BufferedImage(width,HEIGHT,BufferedImage.TYPE_BYTE_BINARY);
        byte[] pixels=((DataBufferByte)buffer.getRaster().getDataBuffer()).getData();
        int stride=(width+7)/8;
        for (int y=0;y<HEIGHT;y++)
            Arrays.fill(pixels,y*stride,(y+1)*stride,(byte)((y&1)==0 ? 0x55 : 0xaa));
        Graphics2D g=buffer.createGraphics();
        Raster r=new Raster(g,width);
        new Panels(s,r).draw();
        drawMenus(r);
        if (createTrack) trackPrompt(r);
        if (s.recording()) {
            for (int i=0;i<pixels.length;i++) pixels[i]=(byte)~pixels[i];
        }
        targets=r.targets;
        g.dispose();
        return buffer;
    }

    @Override protected void paintComponent(Graphics graphics) {
        Layout l=layoutForView();
        Graphics2D g=(Graphics2D)graphics.create();
        g.setColor(Color.BLACK);
        g.fillRect(0,0,getWidth(),getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(frame(),l.x,l.y,l.scaledWidth(),l.scaledHeight(),null);
        g.dispose();
    }

    private int popupX(Menu menu) { return Math.min(menu.x,logicalWidth()-189); }
    private void drawMenus(Raster r) {
        r.fill(0,0,r.width,19,false);
        r.fill(0,18,r.width,1,true);
        for (int i=0;i<menus.size();i++) {
            var m=menus.get(i);
            if (i==open) r.fill(m.x,0,m.width,18,true);
            r.large(m.x+8,1,m.name,i==open);
        }
        if (open<0) return;
        Menu menu=menus.get(open);
        int x=popupX(menu),height=menu.entries.size()*18+2;
        r.fill(x+2,20,186,height,true);
        r.frame(x,18,186,height);
        for (int i=0;i<menu.entries.size();i++) {
            int y=19+i*18;
            if (i==hover) r.fill(x+1,y,184,18,true);
            boolean check = menu.name.equals("Desk") && (i==scaleIndex || i==6 && wide);
            r.large(x+3,y+1,(check?"* ":"  ")+menu.entries.get(i).label,i==hover);
        }
    }

    private boolean handleMenu(int x,int y,boolean press) {
        if (y>=0 && y<18) {
            open=-1;
            for (int i=0;i<menus.size();i++) {
                Menu m=menus.get(i);
                if (x>=m.x && x<m.x+m.width) open=i;
            }
            hover=-1;
            repaint();
            return true;
        }
        if (open<0) return false;
        Menu m=menus.get(open);
        int left=popupX(m);
        hover=x>=left && x<left+186 && y>=19 && y<19+m.entries.size()*18 ? (y-19)/18 : -1;
        if (press) {
            int index=hover;
            open=hover=-1;
            if (index>=0) m.entries.get(index).invoke.run();
        }
        repaint();
        return true;
    }

    private void handle(MouseEvent e) {
        Layout l=layoutForView();
        int x=l.logicalX(e.getX()), y=l.logicalY(e.getY());
        boolean press=e.getID()==MouseEvent.MOUSE_PRESSED;
        boolean release=e.getID()==MouseEvent.MOUSE_RELEASED;
        if (press) {
            requestFocusInWindow();
            Forms.scale(l.scale);
        }
        if (createTrack) {
            if (press && SwingUtilities.isLeftMouseButton(e)) {
                int left=(l.width-238)/2;
                if (x>=left+47 && x<left+111 && y>=219 && y<246) answerTrack(false);
                if (x>=left+118 && x<left+184 && y>=218 && y<247) answerTrack(true);
            }
            return;
        }
        if (resizing) {
            if (release) resizing=false;
            else divider=clamp(y,150,270);
            repaint();
            return;
        }
        if (!dragging && handleMenu(x,y,press)) return;
        boolean split=s.editor && y>=divider-2 && y<=divider+2;
        setCursor(Cursor.getPredefinedCursor(split ? Cursor.N_RESIZE_CURSOR : Cursor.DEFAULT_CURSOR));
        if (press && split) { resizing=true; return; }
        if (dragging || (s.editor && x>=0 && x<l.width && y>=divider+22 && y<HEIGHT)) {
            Point p=s.notes.getViewPosition();
            if (press) dragging=true;
            if (release) dragging=false;
            s.canvas.dispatchEvent(new MouseEvent(s.canvas,e.getID(),e.getWhen(),e.getModifiersEx(),
                    x+p.x,y-divider-22+p.y,e.getClickCount(),e.isPopupTrigger(),e.getButton()));
            setCursor(s.canvas.getCursor());
            repaint();
        } else if (press) {
            for (var target:targets) {
                if (target.rect().contains(x,y)) {
                    target.action().accept(new Raster.Click(x,y,e.getClickCount(),SwingUtilities.isRightMouseButton(e),e.isShiftDown()));
                    break;
                }
            }
            repaint();
        }
    }
}
