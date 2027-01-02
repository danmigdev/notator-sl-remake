package nsl;

import java.util.Locale;
import nsl.Song.*;

/** Shared title and information rows. Anchor the position and tempo to the right edge. */
final class InfoBar {
    // Approximate free event slots at startup in the 1 MiB observation.
    // This is a display estimate, never a limit on the Java project.
    private static final int EMPTY_FREE = 47_362;
    private final Studio s;
    private final Raster r;
    private final int extra;

    InfoBar(Studio studio,Raster raster) {
        s=studio;
        r=raster;
        extra=r.width-Display.BASE;
    }

    void draw() {
        title();
        int tick=s.tick();
        r.fill(0,42,1,39,true);
        r.frame(0,50,50,24);
        String free=Integer.toString(freeSlots());
        r.large(49-free.length()*8,51,free,false);
        r.tiny(13,67,"FREE",false);
        field(56,43,"ARRANGE");
        r.large(64,51,s.song.arrange()?"ON":"--",false);
        r.on(53,48,49,28,s::arrange);
        field(107,43,"SyncDEL");
        r.on(104,48,49,28,s.display::unavailable);
        field(158,49+extra,"");
        r.tiny(170+extra/2,67,"SYNC",false);
        r.large(159+extra/2,51,"intern",false);
        r.on(155,48,55+extra,28,s.display::unavailable);

        int x=215+extra;
        field(x,64,"TEMPO");
        r.large(x,51,String.format(Locale.ROOT,"%3d.0000",s.song.bpm()),false);
        r.hit(x-3,48,70,28,c -> s.tempo(c.delta()*(c.shift()?10:1)));
        field(x+72,37,"FORMAT");
        r.large(x+72,51,"1/"+s.denominator,false);
        r.hit(x+69,48,43,28,c -> s.stepChanged(Studio.clamp(c.right()?s.denominator/2:s.denominator*2,1,64)));
        field(x+117,54,"SIGNATURE");
        r.large(x+117,51,String.format(Locale.ROOT,"%2d/",s.song.beats()),false);
        r.large(x+152,51,"4",false);
        field(x+179,104,"");
        elapsed(x+179,tick);
        counter(x+285,tick);
        edge();
    }

    private int freeSlots() {
        int used=s.recorded();
        for (Pattern pattern : s.song.patterns().values()) {
            for (Lane lane : pattern.tracks()) {
                if (!lane.events().isEmpty() || !lane.name().isEmpty()) used+=8;
                for (Event event : lane.events()) used+=event.kind()==Kind.NOTE?2:1;
            }
        }
        return Math.max(0,EMPTY_FREE-used);
    }

    private void title() {
        r.fill(0,19,r.width,23,true);
        r.fill(1,20,20,20,false);
        r.fill(24,20,r.width-46,20,false);
        r.dots(24,21,r.width-46,19);
        r.fill(32,24,567+extra,14,false);
        r.fill(46,23,553+extra,1,false);
        r.fill(33,38,152,3,false);
        r.fill(621+extra,20,19,20,false);
        for (int i=0;i<11;i++) {
            int y=24+i, d=Math.abs(5-i);
            if (d>=3) r.fill(11-(d==5?2:1),y,d==5?5:3,1,true);
            else if (d>0) r.fill(11,y,1,1,true);
            if (d<=3) {
                int n=d<2?2:1;
                r.fill(8,y,n,1,true);
                r.fill(15-n,y,n,1,true);
            }
            int x=r.width-12;
            if (d>0) {
                int n=d==5?3:d>=3?2:1;
                r.fill(x,y,n,1,true);
                r.fill(x+7-n,y,n,1,true);
            }
            if (d<=1) r.fill(x+2,y,3,1,true);
            else if (d<=3) r.fill(x+3,y,1,1,true);
        }
        r.fill(21,20,1,1,false);
        r.fill(r.width-22,20,1,1,false);
        r.fill(1,40,1,1,false);
        r.fill(24,40,1,1,false);
        r.fill(r.width-19,40,1,1,false);
        r.on(0,19,23,22,() -> {
            if (s.editor) s.showEditor(false);
            else s.fileCommand.accept("Quit");
        });
        r.on(r.width-20,19,20,22,s.display::wide);
        if (s.editor) {
            String name=s.lane().name().isEmpty()?"* New *":s.lane().name();
            r.large(32,22,String.format(Locale.ROOT,"%2d %.18s",s.track+1,name),false);
        }
        // The modeled application and original authors. The host frame identifies the remake.
        r.large(222+extra/2,22,"N O T A T O R   3.0",false);
        r.large(406+extra,22,"(c) 1990 Lengeling/Adam",false);
    }

    private void field(int x,int width,String label) {
        r.fill(x-3,48,width+6,28,true);
        r.fill(x,51,width,22,false);
        r.tiny(x+(width-label.length()*6+1)/2,67,label,false);
    }

    private void elapsed(int x,int tick) {
        long ms=Math.max(0,tick)*60_000L/(s.song.ppq()*s.song.bpm());
        String digits=String.format(Locale.ROOT,"%02d %02d.%03d",ms/60000%60,ms/1000%60,ms%1000);
        if (ms>=3600000) digits=String.format(Locale.ROOT,"%02d ",ms/3600000)+digits;
        if (tick<0) {
            r.large(x,51,"COUNT "+((s.song.ppq()-1-tick)/s.song.ppq()),false);
        } else {
            for (int i=0;i<digits.length();i++) {
                char digit=digits.charAt(i);
                int left=x+104-8*(digits.length()-i);
                if (digit=='0') clockZero(left);
                else if (digit!=' ') r.large(left,51,Character.toString(digit),false);
            }
        }
        r.tiny(x+12,67,"h",false);
        r.tiny(x+30,67,"min",false);
        r.tiny(x+61,67,"s",false);
        r.tiny(x+66,67,"ec",false);
        r.tiny(x+90,67,"ms",false);
    }

    private void clockZero(int x) {
        for (int i=0;i<6;i++) {
            for (int y : new int[]{52+i,64-i}) {
                if (i==0) r.fill(x+1,y,5,1,true);
                else {
                    int weight=i>=2 && i<=4?2:1;
                    r.fill(x,y,weight,1,true);
                    r.fill(x+7-weight,y,weight,1,true);
                    if (i==1) r.fill(x+2,y,3,1,true);
                }
            }
        }
    }

    private void counter(int x,int tick) {
        Song song=s.song;
        r.fill(x,48,121,28,true);
        r.fill(x+1,50,15,24,false);
        r.fill(x+3,52,11,20,true);
        r.fill(x+4,53,13,21,true);
        r.dots(x+4,53,9,18);
        r.on(x,48,17,28,() -> s.seek(tick%song.bar()==0?0:Math.floorDiv(tick,song.bar())*song.bar()));
        r.fill(x+17,51,104,22,false);
        if (s.editor || s.transport.running()) r.fill(x+17,51,104,16,true);
        int[] unit={song.bar(),song.ppq(),song.ppq()/4,1};
        String[] legend={"BAR","/ 4","16",Integer.toString(song.ppq()*4)};
        for (int i=0;i<4;i++) {
            int step=unit[i], end=x+49+i*24;
            int value=1+Math.floorDiv(i==0?tick:Math.floorMod(tick,unit[i-1]),step);
            String digits=Integer.toString(value);
            r.large(end-digits.length()*8,51,digits,s.editor || s.transport.running());
            int inset=switch (i) {case 0 -> 6; case 2 -> 7; default -> 0;};
            r.tiny(end-6*legend[i].length()-inset,67,legend[i],false);
            int from=i==0?x+17:end-24;
            r.hit(from,48,end-from,28,c -> {
                if (c.shift() || c.y()>=67) s.goTo();
                else s.seek(tick+c.delta()*step);
            });
        }
    }

    private void edge() {
        int x=r.width-20;
        r.fill(x+1,42,19,358,false);
        r.fill(x,42,2,1,true);
        r.fill(x,43,1,7,true);
        r.fill(x,67,1,332,true);
        for (int y:new int[]{42,63,352,375,398}) {
            r.fill(x+2,y,18,1,true);
            r.fill(x+1,y+1,19,y>=398?1:2,true);
        }
        r.fill(x+1,43,19,2,false);
        for (int i=0;i<10;i++) {
            int bits=new int[]{0x18,0x3c,0x66,0xc3,0x81,0xe7,0x24,0x24,0x24,0x3c}[i];
            for (int k=0;k<8;k++) if ((bits&(128>>k))!=0) {
                r.fill(x+8+k,48+i,1,1,true);
                r.fill(x+8+k,369-i,1,1,true);
            }
        }
        for (int i=0;i<11;i++) {
            r.fill(x+8,382+i,Math.min(7,8-(i+1)/2),1,true);
            if (i>=6) r.fill(x+17-i/2,382+i,i/2-2,1,true);
        }
        r.on(x+1,43,19,21,() -> scroll(-1));
        r.on(x+1,354,19,22,() -> scroll(1));
        r.on(x+1,377,19,22,() -> s.display.zoomTo(0));
    }

    private void scroll(int delta) {
        if (s.editor) s.firstEvent=Studio.clamp(s.firstEvent+delta,0,s.lane().events().size()-1);
        else s.chooseTrack(s.track+delta);
    }
}
