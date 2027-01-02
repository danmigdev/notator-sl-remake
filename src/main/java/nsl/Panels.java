package nsl;

import nsl.Song.*;
import java.util.List;
import java.util.Locale;

import static nsl.Studio.clamp;

/** Reconstructed fragments. See docs/display.md for evidence and unverified regions. */
final class Panels {
    private final Studio s;
    private final Song song;
    private final Raster r;
    private final int w;
    private final int tick;
    private static final String[] PARAMS = {"CHANNEL","QUANTIZE","GROOVE","TRANSPOS","VELOCITY",
            "COMPRESS","LOOP","DELAY","LOWEST","HIGHEST","GHOST OF"};

    Panels(Studio s,Raster r) {
        this.s = s;
        this.song = s.song;
        this.r = r;
        w = r.width;
        tick = s.tick();
    }

    void draw() {
        info();
        if (s.editor) editor();
        else {
            int split = 196 + (w - Display.BASE)/2;
            arrangement(split);
            pattern(split);
            parameters(w-217);
            transport(w-121);
        }
    }

    private void info() {
        int count = 0;
        for (Pattern p : song.patterns().values())
            for (Lane lane : p.tracks())
                for (Event e : lane.events()) count += e.kind() == Kind.NOTE ? 2 : 1;
        r.box(4,23,66,Integer.toString(Math.max(0,500000-count-s.recorded())),"FREE",false);
        r.box(73,23,65,song.arrange() ? "ON" : "--","ARRANGE",song.arrange());
        r.on(73,23,65,29,s::arrange);
        r.box(141,23,w-582,s.editor ? "EDIT" : Integer.toString(song.active()),s.editor ? "MAIN" : "PATTERN",false);
        r.on(141,23,w-582,29,() -> s.showEditor(!s.editor));
        int x = w-438;
        r.box(x,23,72,song.bpm()+".0000","TEMPO",false);
        r.hit(x,23,72,29,c -> s.tempo(c.delta()*(c.shift()?10:1)));
        r.box(x+75,23,44,"1/"+s.denominator,"FORMAT",false);
        r.hit(x+75,23,44,29,c -> s.stepChanged(clamp(c.right()?s.denominator/2:s.denominator*2,1,64)));
        r.box(x+122,23,62,song.beats()+" / 4","SIGNATURE",false);
        long ms = Math.max(0,tick) * 60000L / (song.ppq()*song.bpm());
        String elapsed = tick < 0 ? "COUNT "+((song.ppq()-1-tick)/song.ppq())
                : String.format(Locale.ROOT,"%02d %02d %02d.%03d",ms/3600000,ms/60000%60,ms/1000%60,ms%1000);
        r.box(x+187,23,112,elapsed,"h   min   sec  ms",false);
        r.frame(w-136,23,14,29);
        r.stipple(w-134,25,10,25);
        r.on(w-136,23,14,29,() -> s.seek(tick % song.bar() == 0 ? 0 : tick / song.bar() * song.bar()));
        r.box(w-122,23,118,position(tick),"BAR   /4   16   "+song.ppq()*4,s.transport.running());
        r.hit(w-122,23,118,29,c -> {
            int[] amounts = {song.bar(), song.ppq(), song.ppq()/4, 1};
            if (c.shift() || c.y()>=40) s.goTo();
            else s.seek(tick+c.delta()*amounts[Math.min(3,(c.x()-w+122)/30)]);
        });
    }

    private String position(int at) {
        int within = Math.floorMod(at,song.bar());
        return String.format(Locale.ROOT,"%4d %2d %2d %2d",Math.floorDiv(at,song.bar())+1,within/song.ppq()+1,
                within/(song.ppq()/4)%4+1,within%(song.ppq()/4)+1);
    }

    private void arrangement(int width) {
        r.frame(4,56,width-8,340);
        r.small(5,57,width-10,15,"ARRANGE   POSITION    PATTERN",false);
        r.fill(4,73,width-8,1,true);
        for (int i=0; i<16; i++) {
            int row = i+s.firstClip, y = 74+16*i;
            boolean selected = row == s.entry;
            if (row < song.clips().size()) {
                Clip c = song.clips().get(row);
                String label = String.format(Locale.ROOT,"%c %s %2d %s",c.chain(),position(c.start()),
                        c.pattern(),song.pattern(c.pattern()).name());
                r.fill(5,y,width-10,16,selected);
                r.line(5,y,width-10,label,selected);
            }
            r.hit(5,y,width-10,16,c -> {
                if (row < song.clips().size()) {
                    s.entry = row;
                    if (c.count() == 2) s.editEntry(false);
                    else s.choosePattern(song.clips().get(row).pattern());
                } else if (c.count() == 2) s.editEntry(true);
            });
        }
        r.fill(4,332,width-8,1,true);
        String length = s.entry >= 0 ? song.duration(song.clips().get(s.entry).length()) : "--";
        r.small(6,335,width-12,16,"LENGTH   " + length,false);
        int third = (width-18)/3;
        r.key(9,356,third,33,"INSERT","Ins",false,() -> s.editEntry(true));
        r.key(9+third,356,third,33,"CHANGE","",false,() -> s.editEntry(s.entry<0));
        r.key(9+2*third,356,third,33,"DELETE","Del",false,s::delete);
    }

    private String value(int which,Lane lane) {
        return switch (which) {
            case 0 -> lane.channel()==0 ? "A" : "A "+lane.channel();
            case 1 -> Integer.toString(lane.quantize() == 0 ? song.ppq()*4 : lane.quantize());
            case 3 -> lane.transpose()==0 ? "" : ""+lane.transpose();
            case 4 -> lane.velocity()==0 ? "" : ""+lane.velocity();
            case 6 -> lane.loop()==0 ? "" : ""+lane.loop();
            case 7 -> lane.delay()==0 ? "" : ""+lane.delay();
            default -> "";
        };
    }

    private void pattern(int x) {
        int width = w-221-x;
        r.frame(x,56,width,340);
        r.small(x,57,43,15,"STATUS",false);
        r.line(x+47,57,width-104,"Pattern:"+String.format(Locale.ROOT,"%2d",song.active()),false);
        r.small(x+width-59,57,57,15,PARAMS[s.parameter],false);
        r.hit(x+40,57,width-40,16,c -> {
            if (c.shift()) s.renamePattern();
            else s.choosePattern(song.active()+c.delta());
        });
        r.fill(x,73,width,1,true);
        for (int i=0;i<16;i++) {
            int y = 74+16*i;
            Lane t = s.current().tracks().get(i);
            boolean selected = s.track==i;
            boolean used = !t.events().isEmpty() || !t.name().isEmpty();
            r.fill(x+1,y,width-2,16,selected);
            if (used || t.hidden()) r.fill(x+1,y,23,16,true);
            if (t.hidden()) r.line(x+7,y,12,"*",true);
            r.line(x+26,y,19,String.format(Locale.ROOT,"%2d",i+1),selected);
            r.line(x+45,y,width-135,used && t.name().isBlank() ? "**NEW**" : t.name(),selected);
            if (s.parameter==0 && t.channel()==0) r.small(x+width-91,y+2,49,12,"original",selected);
            r.line(x+width-40,y,39,value(s.parameter,t),selected);
            int index = i;
            r.hit(x+1,y,width-2,16,c -> {
                s.chooseTrack(index);
                if (c.x() < x+24) s.hideTrack();
                else if (c.x() >= x+width-40) s.adjust(s.parameter,c.delta());
                else if (c.count()==2) s.parameters();
            });
        }
        r.fill(x+24,74,1,256,true);
        r.fill(x,332,width,1,true);
        r.small(x+1,335,width-2,12,"PATTERN NAME",false);
        r.text(x+4,348,width-8,17,s.current().name(),false,false,true);
        r.on(x,333,width,33,s::renamePattern);
        r.fill(x,367,width,1,true);
        r.small(x+1,368,width-2,10,"SONG",false);
        r.text(x+4,378,width-8,16,song.title(),false,false,true);
    }

    private void parameters(int x) {
        r.frame(x,56,92,340);
        r.text(x+1,57,90,16,"TRACK: "+(s.track+1),false,false,true);
        r.on(x,56,92,18,s::parameters);
        r.fill(x,73,92,1,true);
        for (int i=0;i<PARAMS.length;i++) {
            int y = 74+i*17, index=i;
            boolean active = i==s.parameter;
            r.fill(x+1,y,90,17,active);
            r.text(x+2,y,53,16,PARAMS[i],true,active,false);
            r.text(x+54,y,36,16,value(i,s.lane()),false,active,true);
            if (List.of(0,1,3,4,6,7).contains(i))
                r.hit(x+1,y,90,17,c -> s.adjust(index,c.delta()));
            else r.on(x+1,y,90,17,s.display::unavailable);
        }
        r.key(x+3,265,33,32,"RMG","",false,s.display::unavailable);
        r.key(x+38,265,52,32,"EDIT","",false,() -> s.showEditor(true));
        r.key(x+3,300,87,30,"DO QUANTIZE","",false,s.display::unavailable);
        r.key(x+3,333,42,29,"SOLO","",s.soloing,s::solo);
        r.key(x+47,333,43,29,"HIDE","",s.lane().hidden(),s::hideTrack);
        r.key(x+3,365,87,28,"DEFAULT","",false,s.display::unavailable);
    }

    private void transport(int x) {
        r.frame(x,56,117,75);
        r.text(x+1,57,115,19,position(song.left()),false,false,true);
        r.small(x+1,76,115,16,"LEFT LOCATOR",false);
        r.fill(x,92,117,1,true);
        r.text(x+1,93,115,20,position(song.right()),false,false,true);
        r.small(x+1,114,115,16,"RIGHT LOCATOR",false);
        r.on(x,56,117,20,s::locators);
        r.on(x,93,117,21,s::locators);
        r.on(x,76,117,16,() -> s.seek(song.left()));
        r.on(x,114,117,16,() -> s.seek(song.right()));
        r.box(x,135,57,"--","AUTODROP",false);
        r.on(x,135,57,29,s.display::unavailable);
        r.box(x+60,135,57,song.cycle()?"O N":"--","CYCLE",song.cycle());
        r.on(x+60,135,57,29,s::cycle);
        r.key(x,176,56,35,"DROP","SPACE",s.recording(),s::drop);
        r.key(x+60,176,57,35,"UNDO","",false,() -> s.history(false));
        r.key(x,220,56,36,"PUNCH","",false,s.display::unavailable);
        r.key(x+60,220,57,36,"RECORD","*",s.recording(),() -> s.record(false,false));
        r.key(x,267,36,34,"<<","[",false,() -> s.seek(tick-song.bar()));
        r.key(x+37,267,36,34,">>","]",false,() -> s.seek(tick+song.bar()));
        r.key(x,303,36,38,"<<<","(",false,() -> s.seek(tick-4*song.bar()));
        r.key(x+37,303,36,38,">>>",")",false,() -> s.seek(tick+4*song.bar()));
        r.key(x+74,267,43,74,"STOP","Enter",!s.transport.running(),s::stop);
        r.key(x,351,73,44,"START","0",s.transport.running(),s::start);
        r.key(x+74,351,43,44,"CONT",".",false,s::pause);
    }

    private void editor() {
        int split = s.display.divider;
        int right = w-69;
        r.frame(4,56,w-8,split-56);
        r.small(64,57,right-64,11,"BAR BEAT 16 PULSE    STATUS     CHANNEL     -1-       -2-       LENGTH/INFO",false);
        r.fill(4,68,w-8,1,true);
        r.fill(62,56,1,split-56,true);
        r.fill(right,56,1,split-56,true);
        r.key(5,57,56,22,"MAIN","E",false,() -> s.showEditor(false));
        r.key(5,80,56,23,"INSERT","Ins",false,s::insert);
        r.key(5,104,56,22,"EDIT","",false,s::modify);
        r.key(5,127,56,22,"DELETE","Del",false,s::delete);
        r.key(right+2,57,62,20,"CATCH","",s.catchPlay,() -> s.catchPlay = !s.catchPlay);
        r.key(right+2,78,30,31,"UP","",false,() -> s.select(Math.max(-1,s.selected-1)));
        r.key(right+2,110,30,32,"DN","",false,() -> s.select(Math.min(s.lane().events().size()-1,s.selected+1)));
        r.key(right+33,78,31,64,"SOLO","",s.soloing,s::solo);
        if (split >= 182) {
            r.key(5,151,56,23,"START","0",s.transport.running(),s::start);
            r.key(right+2,151,62,23,"STOP","Enter",!s.transport.running(),s::stop);
        }
        int rows = (split-70)/16;
        if (s.selected >= 0 && s.selected >= s.firstEvent+rows && s.selected < s.firstEvent+Display.ROWS)
            s.firstEvent = s.selected-rows+1;
        for (int i=0;i<rows;i++) {
            int index = s.firstEvent+i, y=69+i*16;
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
        r.hit(w-129,split+2,125,18,c -> s.velocity=clamp(s.velocity+c.delta()*(c.shift()?10:1),1,127));
        s.display.layoutNotes();
        var g = r.g.create(0,split+22,w,400-split-22);
        s.notes.paint(g);
        g.dispose();
    }
}
