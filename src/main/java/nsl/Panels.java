package nsl;

import nsl.Song.*;
import java.util.Locale;

final class Panels {
    private final Studio s;
    private final Song song;
    private final Raster r;
    private final int w;
    static final String[] PARAMS = {"CHANNEL","QUANTIZE","GROOVE","TRANSPOS","VELOCITY",
            "COMPRESS","LOOP","DELAY","LOWEST","HIGHEST","GHOST OF"};

    Panels(Studio s,Raster r) {
        this.s=s;
        song=s.song;
        this.r=r;
        w=r.width;
    }

    void draw() {
        new InfoBar(s,r).draw();
        if (s.editor) editor();
        else {
            int split=218+(w-Display.BASE)/2;
            r.fill(0,81,w-130,1,true);
            r.fill(w-127,81,108,1,true);
            new ArrangementPanel(s,r).draw(split);
            pattern(split);
            new MainControls(s,r).draw();
        }
    }

    private void pattern(int x) {
        int end=w-217, width=end-x;
        r.fill(x,82,width+2,317,false);
        r.fill(x,82,1,317,true);
        r.fill(end,82,2,317,true);
        r.fill(x,399,width+2,1,true);
        r.fill(x+2,83,width-3,1,true);
        r.fill(x+2,84,1,16,true);
        r.fill(end-2,84,1,16,true);
        r.dots(x+3,84,47,16);
        r.dots(end-62,84,60,16);
        r.fill(x+6,89,36,6,false);
        r.tiny(x+6,89,"STATUS",false);
        int title=x+58+(width-205)/2;
        r.large(title,84,"Pattern:",false);
        r.large(title+65,84,String.format(Locale.ROOT,"%2d",song.active()),false);
        String label=PARAMS[s.parameter];
        int param=end-32-3*label.length();
        r.fill(param,89,6*label.length(),6,false);
        r.tiny(param,89,label,false);
        r.hit(x+50,84,width-112,16,c -> {
            if (c.shift()) s.renamePattern();
            else s.choosePattern(song.active()+c.delta());
        });
        r.on(end-62,84,60,16,s::parameters);
        r.fill(x+27,100,width-28,1,true);
        for (int i=0;i<16;i++) {
            int y=100+16*i;
            Lane lane=s.current().tracks().get(i);
            boolean selected=s.track==i;
            boolean used=!lane.events().isEmpty() || !lane.name().isEmpty();
            if (selected) r.fill(x+27,y,width-29,16,true);
            if (used || lane.hidden()) r.fill(x+1,y,25,16,true);
            if (lane.hidden()) r.large(x+9,y,"*",true);
            r.large(x+27,y,String.format(Locale.ROOT,"%2d",i+1),selected);
            String name=used && lane.name().isBlank() ? "**NEW**" : lane.name();
            r.large(x+51,y,name.substring(0,Math.min(name.length(),(width-99)/8)),selected);
            String value=s.parameterValue(s.parameter,lane);
            if (value.equals("orig")) r.tiny(end-32,y+5,value,selected);
            else {
                if (s.parameter==0) r.large(end-39,y,"A",selected);
                r.large(end-7-value.length()*8,y,value,selected);
            }
            int index=i;
            r.hit(x+1,y,width-2,16,c -> {
                if (s.recording()) return;
                s.chooseTrack(index);
                if (c.x()<x+26) s.hideTrack();
                else if (c.x()>=end-41) s.adjust(s.parameter,c.delta());
                else if (c.count()==2) s.parameters();
            });
        }
        for (int y=100;y<356;y+=2) r.fill(x+26,y,1,1,true);
        r.stipple(x+3,356,width-5,43);
        indicator(x+3,end-126,"MIDI THRU");
        indicator(end-124,end-64,"OVERFLOW");
        indicator(end-62,end-2,"SMPTE");
    }

    private void indicator(int x,int end,String label) {
        r.fill(x,359,end-x,26,true);
        int top=label.equals("OVERFLOW")?376:375;
        r.fill(x+2,top,end-x-4,383-top,false);
        r.tiny(x+(end-x)/2-3*label.length(),377,label,false);
        r.on(x,359,end-x,26,s.display::unavailable);
    }

    private String position(int at) {
        int within = Math.floorMod(at,song.bar());
        return String.format(Locale.ROOT,"%4d %2d %2d %2d",Math.floorDiv(at,song.bar())+1,within/song.ppq()+1,
                within/(song.ppq()/4)%4+1,within%(song.ppq()/4)+1);
    }

    private void editor() {
        int split = s.display.divider;
        int right = w-81;
        r.frame(0,81,w-19,split-81);
        r.tiny(right-360,84,"BAR   / 4  16  768 STATUS CHANNEL   -1-    -2-   Length/Info",false);
        r.fill(65,90,right-72,3,true);
        r.fill(62,82,1,split-82,true);
        r.fill(right,82,1,split-82,true);
        r.key(2,83,59,16,"MAIN","",false,() -> s.showEditor(false));
        r.key(2,100,59,16,"INSERT","",false,s::insert);
        r.key(2,117,59,16,"EDIT","",false,s::modify);
        r.key(2,134,59,16,"DELETE","",false,s::delete);
        r.key(right+2,83,59,17,"CATCH","",s.catchPlay,() -> s.catchPlay = !s.catchPlay);
        r.key(right+2,101,28,24,"UP","",false,() -> s.select(Math.max(-1,s.selected-1)));
        r.key(right+2,126,28,24,"DN","",false,() -> s.select(Math.min(s.lane().events().size()-1,s.selected+1)));
        r.key(right+31,101,30,49,"SOLO","",s.soloing,s::solo);
        if (split >= 182) {
            r.key(5,151,56,23,"START","0",s.transport.running(),s::start);
            r.key(right+2,151,59,23,"STOP","Enter",!s.transport.running(),s::stop);
        }
        int rows = (split-98)/16;
        if (s.selected >= 0 && s.selected >= s.firstEvent+rows && s.selected < s.firstEvent+Display.ROWS)
            s.firstEvent = s.selected-rows+1;
        for (int i=0;i<rows;i++) {
            int index = s.firstEvent+i, y=98+i*16;
            if (index >= s.lane().events().size()) {
                r.hit(64,y,right-64,16,c -> { if(c.count()==2) s.editEvent(true); });
                continue;
            }
            Event e = s.lane().events().get(index);
            boolean note = e.kind()==Kind.NOTE;
            boolean selected = index==s.selected;
            int at = note ? s.lane().quantized(e.tick(),song.ppq()) : e.tick();
            int x = right-396;
            if (selected) r.fill(x,y,108,16,true);
            r.fill(66,y+3,(x-70)*e.data2()/127,9,true);
            r.line(x,y,108,position(at),selected);
            r.line(x+114,y,70,e.kind().toString(),false);
            r.line(x+188,y,23,Integer.toString(e.channel()),false);
            r.line(x+214,y,40,note ? Song.pitch(e.data1()) : ""+e.data1(),false);
            r.line(x+261,y,32,e.kind()==Kind.PROGRAM ? "" : ""+e.data2(),false);
            r.line(x+300,y,96,note ? song.duration(e.length()) : "",false);
            r.hit(63,y,right-63,16,c -> {
                s.select(index);
                if (c.count()==2) s.modify();
            });
        }
        r.frame(4,split+2,w-8,19);
        r.key(5,split+3,62,17,"SCORE","",s.score,() -> s.showScore(true));
        r.key(69,split+3,63,17,"MATRIX","",!s.score,() -> s.showScore(false));
        r.line(141,split+3,160,"TRACK "+(s.track+1)+"  "+s.lane().name(),false);
        r.line(w-330,split+3,196,"INSERT   "+position(s.editTick),false);
        r.line(w-129,split+3,119,"VELOCITY  "+s.velocity,false);
        r.hit(w-129,split+2,125,18,c -> s.velocity=Studio.clamp(s.velocity+c.delta()*(c.shift()?10:1),1,127));
        s.display.layoutNotes();
        var g = r.g.create(0,split+22,w,400-split-22);
        s.notes.paint(g);
        g.dispose();
    }
}
