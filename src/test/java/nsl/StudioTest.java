package nsl;

import nsl.Song.*;
import nsl.Song.Event;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sound.midi.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class StudioTest {
    @TempDir Path temp;

    @Test void unsupportedAndDamagedFilesLeaveDocumentSelectionAndUndoIntact() throws Exception {
        Path valid=temp.resolve("project.NSL");
        ProjectFiles.save(valid,Song.blank("Valid",384,3));
        // A renamed modern project would parse successfully without the extension guard.
        String[] names={"AUTOLOAD.SON","song.son","test.PAT","track.unknown"};
        for (String name : names) java.nio.file.Files.copy(valid,temp.resolve(name));
        Path damaged=java.nio.file.Files.writeString(temp.resolve("broken.nsl"),"{");
        SwingUtilities.invokeAndWait(() -> {
            var studio=new Studio(new Transport());
            try {
                studio.chooseTrack(4);
                var previous=studio.song;
                studio.add(0,60);
                var before=studio.song;
                for (String name : names) {
                    Path unsupported=temp.resolve(name);
                    assertThrows(IOException.class,() -> studio.open(unsupported,false));
                    assertThrows(IOException.class,() -> studio.open(unsupported,true));
                }
                assertThrows(IOException.class,() -> studio.open(damaged,false));
                assertSame(before,studio.song);
                assertEquals(4,studio.track);
                assertEquals(0,studio.selected);
                studio.history(false);
                assertSame(previous,studio.song);
                assertDoesNotThrow(() -> studio.open(valid,false));
                assertEquals("Valid",studio.song.title());
            } finally { studio.close(); }
        });
    }

    private static void click(Display d,int x,int y,int button) {
        d.frame();
        var l = d.layoutForView();
        int screenX = l.x() + (int)((x+0.5)*l.scaledWidth()/l.width());
        int screenY = l.y() + (int)((y+0.5)*l.scaledHeight()/400);
        for (int kind : new int[]{MouseEvent.MOUSE_PRESSED,MouseEvent.MOUSE_RELEASED})
            d.dispatchEvent(new MouseEvent(d,kind,0,0,screenX,screenY,1,false,button));
    }

    private static void press(Display display,int key) {
        KeyEvent event=new KeyEvent(display,KeyEvent.KEY_PRESSED,0,0,key,KeyEvent.CHAR_UNDEFINED);
        for (var listener : display.getKeyListeners()) listener.keyPressed(event);
    }

    @Test void allZoomLevelsPreserveTargetsAndWideScreenAddsSpace() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Studio s = new Studio(new Transport());
            Display d=s.display;
            d.setSize(1440,800);
            for (boolean wide : new boolean[]{false,true}) {
                if (wide) d.wide();
                int w = wide ? 720 : 640;
                for (int i=0;i<6;i++) {
                    d.zoomTo(i);
                    var layout=d.layoutForView();
                    assertEquals(w,layout.width());
                    assertEquals(BufferedImage.TYPE_BYTE_BINARY,d.frame().getType());
                    assertEquals(w,d.frame().getWidth());
                    assertEquals(400,d.frame().getHeight());
                    assertEquals(-1,layout.logicalX(layout.x()-1));
                    assertEquals(0,layout.logicalX(layout.x()));
                    assertEquals(w-1,layout.logicalX(layout.x()+layout.scaledWidth()-1));
                    assertEquals(w,layout.logicalX(layout.x()+layout.scaledWidth()));
                    click(d,w-69,155,1);
                    assertTrue(s.song.cycle());
                    click(d,w-20,182,1);
                    assertFalse(s.song.cycle());
                    click(d,w-428,48,1);
                    assertEquals(121,s.song.bpm());
                    click(d,w-359,75,3);
                    assertEquals(120,s.song.bpm());
                    click(d,w-155,277,1);
                    if (s.lane().name().isEmpty()) click(d,w/2+32,232,1);
                    assertTrue(s.editor);
                    click(d,12,90,1);
                    assertFalse(s.editor);
                }
            }
            d.wide();
            d.zoomTo(0);
            assertEquals(640,d.frame().getWidth());
            s.close();
        });
    }

    @Test void scaledMenuSelectsWideLayoutAndResetsToOriginalPixels() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var s=new Studio(new Transport());
            var d=s.display;
            d.setSize(1800,800);
            int[] original=d.frame().getRGB(0,0,640,400,null,0,640);
            click(d,33,7,1);
            click(d,38,136,1);
            assertEquals(900,d.frame().getWidth());
            click(d,33,7,1);
            click(d,38,136,1);
            assertArrayEquals(original,d.frame().getRGB(0,0,640,400,null,0,640));
            s.close();
        });
    }

    @Test void newTrackQuestionBlocksOtherCommandsAndOnlyInitializesOnce() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var s=new Studio(new Transport());
            try {
                Display d=s.display;
                d.setSize(1280,800);
                Song original=s.song;
                press(d,KeyEvent.VK_E);
                press(d,KeyEvent.VK_C);
                click(d,255,54,1);
                assertFalse(s.editor);
                click(d,272,236,1);
                assertSame(original,s.song);
                press(d,KeyEvent.VK_E);
                press(d,KeyEvent.VK_ESCAPE);
                assertFalse(s.editor);
                assertSame(original,s.song);
                press(d,KeyEvent.VK_E);
                press(d,KeyEvent.VK_ENTER);
                assertTrue(s.editor);
                assertEquals("* New *",s.lane().name());
                assertTrue(s.lane().events().isEmpty());
                press(d,KeyEvent.VK_E);
                assertFalse(s.editor);
                press(d,KeyEvent.VK_E);
                assertTrue(s.editor);
                press(d,KeyEvent.VK_ENTER);
                s.history(false);
                assertSame(original,s.song);
            } finally { s.close(); }
        });
    }

    @Test void positionColumnsAreSeparateAndResetInTwoSteps() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var s=new Studio(new Transport());
            try {
                Display d=s.display;
                d.setSize(1600,800);
                for (int w : new int[]{640,800}) {
                    if (w!=640) d.wide();
                    int[] unit={768,192,48,1};
                    int[] start={517,549,573,597};
                    int[] end={548,572,596,620};
                    for (int i=0;i<4;i++) {
                        click(d,w-640+start[i],51,1);
                        assertEquals(unit[i],s.tick());
                        click(d,w-640+end[i],66,3);
                        assertEquals(0,s.tick());
                    }
                    s.seek(2*768+191);
                    click(d,w-131,57,1);
                    assertEquals(2*768,s.tick());
                    click(d,w-131,57,1);
                    assertEquals(0,s.tick());
                }
            } finally { s.close(); }
        });
    }

    @Test void trackRowsAndArrangementCursorUseTheirOwnColumns() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var s=new Studio(new Transport());
            try {
                Display d=s.display;
                d.setSize(1440,800);
                click(d,305,115,1);
                assertEquals(0,s.track);
                click(d,305,116,1);
                assertEquals(1,s.track);
                click(d,305,355,1);
                assertEquals(15,s.track);
                assertTrue(s.song.clips().isEmpty());
                click(d,411,348,1);
                assertEquals(2,s.lane().channel());
                click(d,495,109,3);
                assertEquals(1,s.lane().channel());
                click(d,225,348,1);
                assertTrue(s.lane().hidden());
                click(d,201,348,1);
                assertFalse(s.lane().hidden());
                for (int i=0;i<15;i++) s.putClip(-1,new Clip('a',i+1,768*i,768));
                assertEquals(2,s.firstClip);
                s.seek(72);
                click(d,115,101,1);
                assertEquals(2,s.entry);
                press(d,KeyEvent.VK_F1);
                assertEquals(1,s.entry);
                assertEquals(1,s.firstClip);
                press(d,KeyEvent.VK_F2);
                assertEquals(3,s.song.active());
                assertEquals(72,s.tick());
            } finally { s.close(); }
        });
    }

    @Test void scaledDividerDragLeavesTheScoreAndEventSelectionIntact() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var s=new Studio(new Transport());
            try {
                Display d=s.display;
                d.setSize(1500,800);
                d.zoomTo(2);
                d.wide();
                s.showScore(true);
                s.add(0,60);
                var before=s.song;
                var layout=d.layoutForView();
                d.frame();
                assertEquals(210,d.divider);
                int x=layout.x()+300;
                int[] kinds={MouseEvent.MOUSE_PRESSED,MouseEvent.MOUSE_DRAGGED,MouseEvent.MOUSE_RELEASED};
                for (int kind:kinds) {
                    int y=layout.y()+(kind==MouseEvent.MOUSE_PRESSED?315:375);
                    d.dispatchEvent(new MouseEvent(d,kind,0,0,x,y,1,false,MouseEvent.BUTTON1));
                }
                d.frame();
                assertEquals(250,d.divider);
                assertEquals(128,s.notes.getHeight());
                assertSame(before,s.song);
                assertEquals(0,s.selected);
                assertTrue(s.score);
            } finally { s.close(); }
        });
    }

    @Test void editArrangeSaveReopenExchangeAndPlay() throws Exception {
        CountDownLatch noteReceived=new CountDownLatch(1);
        var sink=new Receiver() {
            public void close() {}
            public void send(MidiMessage m,long t) {
                if (m instanceof ShortMessage message && message.getCommand()==ShortMessage.NOTE_ON
                        && message.getData1()==60 && message.getData2()>0) noteReceived.countDown();
            }
        };
        var transport=new Transport(sink);
        try {
            SwingUtilities.invokeAndWait(() -> {
                var s=new Studio(transport);
                Display d=s.display;
                d.setSize(1280,800);
                click(d,491,281,1);
                click(d,351,231,1);
                assertTrue(s.editor);
                d.frame();
                Point p=s.notes.getViewPosition();
                click(d,s.canvas.x(0)-p.x,s.canvas.y(60)-p.y+d.divider+22,1);
                assertEquals(48,s.editTick);
                assertEquals(new Event(0,Kind.NOTE,1,60,96,47),s.lane().events().get(0));
                click(d,90,d.divider+12,1);
                assertFalse(s.score);
                s.move(0,48,60,true);
                assertEquals(2,s.lane().events().size());
                s.remove(1);
                s.history(false);
                assertEquals(2,s.lane().events().size());
                s.history(true);
                assertEquals(1,s.lane().events().size());
                s.put(-1,new Event(12,Kind.CONTROL,1,7,80,0));
                s.put(1,new Event(24,Kind.CONTROL,1,7,92,0));
                s.put(-1,new Event(50,Kind.PROGRAM,1,5,0,0));
                s.showEditor(false);
                s.putClip(-1,new Clip('a',1,0,768));
                s.arrange();
                try {
                    Path file=temp.resolve("session.nsl"), midi=temp.resolve("session.mid");
                    ProjectFiles.save(file,s.song);
                    Song original=s.song;
                    s.load(Song.blank("Next",384,3));
                    s.load(ProjectFiles.open(file));
                    assertEquals(original,s.song);
                    ProjectFiles.exportMidi(midi,s.song);
                    assertEquals(s.lane().events(),Midi.read(midi).pattern(1).tracks().get(0).events());
                } catch (IOException e) { throw new UncheckedIOException(e); }
                s.start();
                assertTrue(transport.running());
            });
            assertTrue(noteReceived.await(4,TimeUnit.SECONDS));
        } finally { SwingUtilities.invokeAndWait(transport::close); }
    }
}
