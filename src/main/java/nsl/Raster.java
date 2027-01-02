package nsl;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Logical monochrome pixels and hit rectangles share exactly the same coordinates. */
final class Raster {
    record Click(int x,int y,int count,boolean right,boolean shift) {
        int delta() { return right ? -1 : 1; }
    }
    record Target(Rectangle rect, Consumer<Click> action) {}
    final List<Target> targets = new ArrayList<>();
    final Graphics2D g;
    final int width;

    Raster(Graphics2D g,int width) {
        this.g = g;
        this.width = width;
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_OFF);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_OFF);
    }

    void fill(int x,int y,int w,int h,boolean black) {
        g.setColor(black ? Color.BLACK : Color.WHITE);
        g.fillRect(x,y,w,h);
    }
    void frame(int x,int y,int w,int h) {
        fill(x,y,w,h,false);
        g.setColor(Color.BLACK);
        g.drawRect(x,y,w-1,h-1);
    }
    void text(int x,int y,int w,int h,String label,boolean small,boolean inverted,boolean center) {
        var copy = (Graphics2D) g.create(x,y,w,h);
        copy.setColor(inverted ? Color.WHITE : Color.BLACK);
        Lettering.draw(copy,label,w,h,small,center);
        copy.dispose();
    }
    void line(int x,int y,int w,String label,boolean inverted) { text(x,y,w,16,label,false,inverted,false); }
    void small(int x,int y,int w,int h,String label,boolean inverted) { text(x,y,w,h,label,true,inverted,true); }
    void large(int x,int y,String label,boolean inverted) {
        g.setColor(inverted ? Color.WHITE : Color.BLACK);
        CellFont.draw(g,x,y,label,false);
    }
    void tiny(int x,int y,String label,boolean inverted) {
        g.setColor(inverted ? Color.WHITE : Color.BLACK);
        CellFont.draw(g,x,y,label,true);
    }
    void dots(int x,int y,int w,int h) {
        fill(x,y,w,h,false);
        g.setColor(Color.BLACK);
        for (int j=y|1;j<y+h;j+=2)
            for (int i=x|1;i<x+w;i+=2) g.fillRect(i,j,1,1);
    }
    void hit(int x,int y,int w,int h,Consumer<Click> action) {
        targets.add(new Target(new Rectangle(x,y,w,h),action));
    }
    void on(int x,int y,int w,int h,Runnable action) { hit(x,y,w,h,c -> action.run()); }
    void box(int x,int y,int w,String value,String label,boolean selected) {
        frame(x,y,w,29);
        if (selected) fill(x+1,y+1,w-2,16,true);
        text(x+1,y+1,w-2,16,value,false,selected,true);
        small(x+1,y+17,w-2,11,label,false);
    }
    void key(int x,int y,int w,int h,String label,String shortcut,boolean down,Runnable action) {
        fill(x+2,y+2,w-2,h-2,true);
        frame(x,y,w-2,h-2);
        if (down) fill(x+1,y+1,w-4,h-4,true);
        if (!shortcut.isEmpty() && h>=26) text(x+2,y+1,w-6,9,shortcut,true,down,false);
        int y1 = shortcut.isEmpty() || h<26 ? 0 : 8;
        text(x+1,y+1+y1,w-4,h-4-y1,label,label.length()*8>w-4,down,true);
        on(x,y,w,h,action);
    }
    void stipple(int x,int y,int w,int h) {
        fill(x,y,w,h,false);
        g.setColor(Color.BLACK);
        for (int j = y; j < y+h; j++)
            for (int i = x + ((x+j)&1); i < x+w; i+=2) g.fillRect(i,j,1,1);
    }
}
