package nsl;

import nsl.Song.Clip;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.util.Locale;

/** Main-page arrangement and mute strip. Logical coordinates from the blank Atari capture. */
final class ArrangementPanel {
    static final int ROWS = 13;
    private static final int TOP = 101;
    private final Studio s;
    private final Raster r;

    ArrangementPanel(Studio s, Raster r) {
        this.s = s;
        this.r = r;
    }

    void draw(int width) {
        int extra = width - 218;
        r.fill(0,82,width,318,false);
        r.fill(0,82,1,318,true);
        r.fill(width-1,82,1,318,true);
        r.fill(0,399,width,1,true);
        r.stipple(3,382,width-6,17);
        header(extra);
        rows(extra);
        muteStrip(extra);
        controls(extra);
        parameters(extra);
    }

    private void header(int extra) {
        r.frame(2,83,214+extra,18);
        r.dots(3,84,41,16);
        r.fill(8,89,31,5,false);
        r.tiny(14,89,"BAR",false);
        int middle = extra / 2;
        r.large(53+middle,84,"ARRANGE",false);
        r.on(44,84,67+extra,16,s::arrange);
        r.dots(111+extra,84,5,16);
        for (int i=0;i<4;i++) {
            int x = 120+extra+18*i;
            r.large(x,84,String.valueOf((char)('A'+i)),false);
            r.dots(x+13,84,1,16);
        }
        r.dots(187+extra,84,28,16);
        r.fill(190+extra,89,25,5,false);
        r.tiny(190+extra,89,"MUTE",false);
    }

    private void rows(int extra) {
        var clips = s.song.clips();
        int right = 187+extra;
        r.fill(2,TOP,1,209,true);
        r.fill(right,TOP,1,209,true);
        r.fill(2,309,right-1,1,true);
        if (clips.isEmpty()) wordmark();
        for (int i=0;i<ROWS;i++) {
            int index = s.firstClip+i, y = TOP+16*i;
            // The initial line is a visual prompt only. No arrangement is created on load.
            boolean placeholder = clips.isEmpty() && i == 0;
            if (placeholder || index < clips.size()) {
                Clip clip = placeholder ? null : clips.get(index);
                boolean selected = placeholder || s.entry == index;
                int pattern = placeholder ? 1 : clip.pattern();
                int bar = placeholder ? 1 : 1 + clip.start()/s.song.bar();
                int chain = placeholder ? 0 : clip.chain()-'a';
                String name = s.song.pattern(pattern).name();
                if (name.isBlank()) name = "pattern:";
                if (selected) r.fill(3,y,right-3,16,true);
                r.large(3,y,String.format(Locale.ROOT,"%4d",bar),selected);
                field(43,y,72+extra,name,selected);
                for (int j=0;j<3;j++) {
                    for (int dy=1;dy<16;dy+=2) r.fill(133+extra+18*j,y+dy,1,1,!selected);
                }
                r.large(117+extra+18*chain,y,String.format(Locale.ROOT,"%2d",pattern),selected);
            }
            r.hit(3,y,right-3,16,c -> {
                if (s.recording()) return;
                boolean adding = index >= clips.size();
                if (!adding) select(s,index);
                if (c.count()==2) s.editEntry(adding);
            });
        }
    }

    /** Keep full 8-pixel cells inside the field, including fallback glyphs. */
    private void field(int x, int y, int width, String text, boolean inverted) {
        int end = Math.min(text.length(),width/8);
        if (end>0 && Character.isHighSurrogate(text.charAt(end-1))) end--;
        r.large(x,y,text.substring(0,end),inverted);
    }

    private static void select(Studio s, int index) {
        s.entry = index;
        s.firstClip = Studio.clamp(s.firstClip,index-ROWS+1,index);
        s.choosePattern(s.song.clips().get(index).pattern());
    }

    /** F1/F2 move the arrange cursor without seeking the main counter (PDF p. 146). */
    static void move(Studio s, int delta) {
        if (s.recording() || s.song.clips().isEmpty()) return;
        select(s,Studio.clamp(s.entry+delta,0,s.song.clips().size()-1));
    }

    private void muteStrip(int extra) {
        int x = 191+extra;
        r.stipple(x-3,TOP,3,255);
        r.fill(x,TOP,1,255,true);
        r.fill(x+23,TOP,1,255,true);
        for (int i=0;i<16;i++) {
            int track = i, y = TOP+16*i, height = Math.min(16,356-y);
            boolean hidden = s.current().tracks().get(i).hidden();
            if (hidden) r.fill(x+1,y,22,height,true);
            r.tiny(x+6,y+5,String.format(Locale.ROOT,"%2d",i+1),hidden);
            // Temporary use of Hide. Automatable mutes are separate (PDF pp. 42–43).
            r.on(x+1,y,22,height,() -> {
                if (s.recording()) return;
                s.chooseTrack(track);
                s.hideTrack();
            });
        }
    }

    private void controls(int extra) {
        int left = extra/2;
        int right = extra-left;
        r.fill(2,310,1,22,true);
        r.fill(187+extra,310,1,22,true);
        r.fill(41+left,310,1,22,true);
        r.fill(92+left,310,1,22,true);
        r.fill(143+left,310,1,22,true);
        r.frame(5,312,34+left,18);
        r.dots(6,313,32+left,16);
        r.fill(38+left,313,3,17,true);
        r.fill(6,330,35+left,2,true);
        r.fill(6+left/2,318,31,6,false);
        r.tiny(7+left/2,318,"CATCH",false);
        r.on(3,310,38+left,22,s.display::unavailable);
        arrow(44+left,-1);
        arrow(95+left,1);
        int x = 144+left;
        r.stipple(x,312,41+right,18);
        for (int y=313;y<330;y+=2) r.fill(x,y,41+right,1,true);
        r.fill(x,312,41+right,1,true);
        r.fill(x+12+right/2,318,18,6,false);
        r.tiny(x+12+right/2,318,"CUE",false);
        r.on(x,310,43+right,22,s.display::unavailable);
    }

    private void arrow(int x, int delta) {
        boolean up = delta<0;
        int end = up ? 46 : 45;
        r.frame(x,312,end+1,19);
        r.dots(x+1,313,end-1,17);
        r.fill(x+end,313,49-end,18,true);
        r.fill(x+1,331,48,1,true);
        r.fill(x+1,313,up?14:13,6,false);
        r.fill(x+12,314,up?24:23,16,false);
        r.tiny(x+(up?2:1),313,up?"f1":"f2",false);
        int cx = x+(up?20:19);
        for (int i=0;i<10;i++) {
            int y = up ? 317+i : 326-i;
            if (i<4) {
                r.fill(cx+3-i,y,2,1,true);
                r.fill(cx+3+i,y,2,1,true);
            } else if (i==5) {
                r.fill(cx,y,3,1,true);
                r.fill(cx+5,y,3,1,true);
            } else if (i==9) r.fill(cx+2,y,4,1,true);
            else {
                int side = i==4 ? 0 : 2;
                r.fill(cx+side,y,1,1,true);
                r.fill(cx+7-side,y,1,1,true);
            }
        }
        r.hit(x-2,310,50,22,c -> move(s,delta*c.delta()));
    }

    private void parameters(int extra) {
        int mid = 108+extra/2;
        r.fill(2,332,186+extra,2,true);
        r.fill(2,356,214+extra,2,true);
        r.fill(2,380,214+extra,2,true);
        r.fill(2,334,2,46,true);
        r.fill(mid,334,2,46,true);
        r.fill(186+extra,334,2,22,true);
        r.fill(214+extra,358,2,22,true);
        Clip selected = s.entry >= 0 ? s.song.clips().get(s.entry) : null;
        int start = selected == null ? 0 : selected.start();
        int ppq = s.song.ppq();
        int center = (mid-108)/2;
        int available = mid-4-center;
        field(4+center,334,available,String.format(Locale.ROOT,"%4d %2d %2d %2d",
                start/s.song.bar()+1,start/ppq%s.song.beats()+1,start/(ppq/4)%4+1,start%(ppq/4)+1),false);
        r.tiny(8+center,350,"UP BEAT-",false);
        r.tiny(80+center,350,"CUT+",false);
        r.tiny(mid+12+(extra/4),350,"TRANSPOSE",false);
        if (selected == null) r.large(20+center,358,"no limit",false);
        else field(4+center,358,available,s.song.duration(selected.length()),false);
        r.tiny(14+center,374,"Pattern LENGTH",false);
        r.tiny(mid+13+(extra/4),374,"Pattern DELAY",false);
        r.tiny((ppq==192?182:176)+extra,367,"/"+(ppq*4),false);
        r.on(4,334,mid-4,46,() -> { if (!s.recording()) s.editEntry(s.entry<0); });
        r.on(mid+2,334,184+extra-mid,22,s.display::unavailable);
        r.on(mid+2,358,212+extra-mid,22,s.display::unavailable);
    }

    /** Original pen strokes over a five-line staff, visible behind an empty list. */
    private void wordmark() {
        Graphics2D g = (Graphics2D) r.g.create();
        g.setColor(Color.BLACK);
        for (int i=0;i<5;i++) g.drawLine(23,270+3*i,102,270+3*i);
        sparkle(g,27,256);
        sparkle(g,100,262);
        g.setStroke(new BasicStroke(3f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        g.drawPolyline(new int[]{25,35,33,48},new int[]{284,258,291,254},4);
        g.translate(39,285);
        g.shear(-.23,-.22);
        g.drawOval(0,-11,7,11);
        g.drawLine(12,-19,12,0);
        g.drawLine(8,-10,16,-10);
        g.drawOval(18,-11,7,11);
        g.drawLine(25,-11,25,0);
        g.drawLine(31,-19,31,0);
        g.drawLine(27,-10,35,-10);
        g.drawOval(37,-10,7,10);
        g.drawLine(48,-10,48,0);
        g.drawPolyline(new int[]{48,53,58},new int[]{-4,-10,-9},3);
        g.dispose();
    }

    private static void sparkle(Graphics2D g, int x, int y) {
        g.drawLine(x-3,y-3,x+3,y+3);
        g.drawLine(x-3,y+3,x+3,y-3);
        g.drawLine(x-2,y,x+2,y);
        g.drawLine(x,y-2,x,y+2);
    }
}
