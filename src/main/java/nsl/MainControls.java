package nsl;

import java.util.Locale;

/** Main-page track parameters and transport, anchored to the right of the logical screen. */
final class MainControls {
    private final Studio s;
    private final Raster r;
    private final int dx;

    MainControls(Studio s,Raster r) {
        this.s = s;
        this.r = r;
        dx = r.width - Display.BASE;
    }

    void draw() {
        r.fill(dx+425,82,84,317,false);
        r.stipple(dx+509,82,112,317);
        r.fill(dx+509,82,1,317,true);
        r.fill(dx+510,84,2,315,true);
        r.fill(dx+620,82,1,317,true);
        r.fill(dx+425,399,196,1,true);
        parameters();
        parameterKeys();
        locators();
        transport();
    }

    private void parameters() {
        r.frame(dx+426,83,82,18);
        r.dots(dx+427,84,80,16);
        r.fill(dx+435,84,64,16,false);
        r.large(dx+435,84,String.format(Locale.ROOT,"TRACK:%2d",s.track+1),false);
        r.on(dx+426,83,82,17,s::parameters);
        var lane = s.lane();
        for (int i=0; i<Panels.PARAMS.length; i++) {
            int y = 100+16*i, index = i;
            boolean selected = i == s.parameter;
            if (selected) r.fill(dx+427,y,80,16,true);
            r.tiny(dx+427,y+5,Panels.PARAMS[i],selected);
            String value = s.parameterValue(i,lane);
            if (i==0) r.large(dx+475,y,"A",selected);
            // Five tall cells for a signed delay fit beside its five small label cells.
            if (value.equals("orig")) r.tiny(dx+483,y+5,value,selected);
            else r.large(dx+507-8*value.length(),y,value,selected);
            switch (i) {
                case 0,1,3,4,6,7 -> r.hit(dx+427,y,80,16,c -> s.adjust(index,c.delta()));
                default -> r.on(dx+427,y,80,16,s.display::unavailable);
            }
        }
    }

    private void parameterKeys() {
        key(426,276,458,307,Face.PLAIN,false);
        r.tiny(dx+434,289,"RMG",false);
        r.on(dx+426,276,31,32,s.display::unavailable);
        key(456,276,507,307,Face.PLAIN,false);
        r.large(dx+466,284,"EDIT",false);
        r.on(dx+457,276,51,32,s.display::requestEditor);
        key(426,308,507,338,Face.PLAIN,false);
        r.tiny(dx+434,321,"DO QUANTIZE",false);
        r.on(dx+426,308,82,31,s.display::unavailable);
        key(426,341,467,366,Face.PLAIN,s.soloing);
        r.tiny(dx+435,351,"SOLO",s.soloing);
        r.on(dx+426,341,42,24,s::solo);
        key(468,341,506,366,Face.PLAIN,s.lane().hidden());
        r.tiny(dx+476,351,"HIDE",s.lane().hidden());
        r.on(dx+468,341,39,24,s::hideTrack);
        key(426,365,507,389,Face.PLAIN,false);
        r.tiny(dx+446,375,"DEFAULT",false);
        r.on(dx+426,365,82,25,s.display::unavailable);
    }

    private void locators() {
        r.fill(dx+514,82,107,70,true);
        locator(84,16,s.song.left(),"LEFT LOCATOR");
        locator(116,17,s.song.right(),"RIGHT LOCATOR");

        r.fill(dx+514,155,55,28,true);
        r.fill(dx+517,158,49,22,false);
        r.large(dx+528,158,"--",false);
        r.tiny(dx+518,174,"AUTODROP",false);
        r.on(dx+514,155,55,28,s.display::unavailable);
        boolean cycle = s.song.cycle();
        r.fill(dx+571,155,50,28,true);
        r.fill(dx+574,158,46,22,false);
        if (cycle) r.fill(dx+574,158,46,15,true);
        r.large(dx+586,158,cycle ? "ON" : "--",cycle);
        r.tiny(dx+582,174,"CYCLE",false);
        r.on(dx+571,155,50,28,s::cycle);
    }

    private void locator(int y,int labelHeight,int tick,String label) {
        int beat = s.song.ppq();
        String position = String.format(Locale.ROOT,"%4d %2d %2d %2d",
                tick/s.song.bar()+1, tick/beat%s.song.beats()+1, tick/(beat/4)%4+1, tick%(beat/4)+1);
        r.fill(dx+517,y,104,16,false);
        r.large(dx+517,y,position,false);
        r.dots(dx+517,y+16,103,labelHeight);
        int x = dx+569-3*label.length();
        r.fill(x,y+21,6*label.length(),6,false);
        r.tiny(x,y+21,label,false);
        r.on(dx+514,y,107,16,s::locators);
        r.on(dx+514,y+16,107,labelHeight,() -> s.seek(tick));
    }

    private void transport() {
        boolean recording = s.recording(), running = s.transport.running();
        key(511,193,564,225,Face.DOUBLE,recording);
        r.fill(dx+516,198,34,6,recording);
        r.fill(dx+522,202,32,16,recording);
        r.tiny(dx+518,198,"SPACE",recording);
        r.large(dx+522,202,"DROP",recording);
        r.on(dx+511,193,54,33,s::drop);
        key(569,193,622,225,Face.DOTTED,false);
        r.large(dx+580,202,"UNDO",false);
        r.on(dx+569,193,52,33,() -> s.history(false));

        key(511,235,564,268,Face.LIGHT,false);
        r.fill(dx+515,239,8,7,false);
        r.tiny(dx+516,240,"/",false);
        r.fill(dx+518,244,40,16,false);
        r.large(dx+518,244,"PUNCH",false);
        r.on(dx+511,235,54,34,s.display::unavailable);
        key(565,235,623,268,Face.LIGHT,recording);
        r.fill(dx+569,239,8,7,recording);
        r.fill(dx+570,244,48,16,recording);
        // The keypad legends have thicker strokes than the small parameter text.
        r.fill(dx+571,242,4,1,!recording);
        r.fill(dx+572,241,2,3,!recording);
        for (int i=0; i<4; i+=3) {
            r.fill(dx+571+i,240,1,1,!recording);
            r.fill(dx+571+i,244,1,1,!recording);
        }
        r.large(dx+571,244,"RECORD",recording);
        r.hit(dx+565,235,56,34,c -> s.record(c.right(),false));

        wind(511,277,547,306,-1);
        wind(547,277,581,306,1);
        wind(511,307,547,345,-4);
        wind(547,307,581,345,4);
        key(581,277,622,345,Face.DOTTED,false);
        r.fill(dx+585,281,34,8,false);
        r.tiny(dx+587,282,"Enter",false);
        r.large(dx+586,304,"STOP",false);
        r.hit(dx+581,277,40,69,c -> {
            if (!c.right()) s.stop();
            else if (s.recording()) s.drop();
        });

        key(511,353,581,387,Face.DOTTED,running);
        r.fill(dx+517,358,8,8,running);
        // The Start key uses an unslashed zero.
        r.fill(dx+518,359,3,1,!running);
        r.fill(dx+518,363,3,1,!running);
        r.fill(dx+517,360,1,3,!running);
        r.fill(dx+521,360,1,3,!running);
        r.large(dx+531,363,"START",running);
        r.on(dx+511,353,71,35,s::start);
        key(582,353,621,387,Face.DOTTED,false);
        r.fill(dx+586,357,7,7,false);
        r.fill(dx+588,361,2,2,true);
        r.large(dx+586,363,"CONT",false);
        r.on(dx+582,353,39,35,s::pause);
    }

    private void wind(int x,int y,int right,int bottom,int bars) {
        key(x,y,right,bottom,Face.DOTTED,false);
        boolean forward = bars > 0;
        boolean bracket = Math.abs(bars)==1;
        int n = bracket ? 2 : 3;
        int cap = dx+x+(forward ? 5 : 6);
        r.fill(dx+x+4,y+4,bars==-1 ? 8 : 6,7,false);
        r.fill(cap,y+5,bracket ? 4 : 2,1,true);
        r.fill(cap,y+9,bracket ? 4 : 2,1,true);
        int stem = bracket ? (forward ? 2 : 0) : (forward ? 1 : -1);
        r.fill(cap+stem,y+6,2,3,true);
        int arrow = dx+(forward ? 557 : 522)-(n-2)*4;
        for (int i=0; i<n; i++) {
            for (int j=-4; j<=4; j++) {
                int offset = forward ? 4-Math.abs(j) : Math.abs(j);
                r.fill(arrow+8*i+offset,(y+bottom)/2+j,3,1,true);
            }
        }
        r.on(dx+x,y,right-x,bottom-y+1,() -> s.seek(s.tick()+bars*s.song.bar()));
    }

    private enum Face { PLAIN, DOTTED, LIGHT, DOUBLE }

    /** Inclusive outer edges. The rightmost column is cropped by the scrollbar. */
    private void key(int x,int y,int right,int bottom,Face face,boolean down) {
        int width = Math.min(620,right)-x+1, height = bottom-y+1;
        int w = right-x-7, h = height-8;
        x += dx;
        r.frame(x,y,width,height);
        if (face==Face.DOUBLE) r.fill(x+5,y+5,width-4,height-4,true);
        else r.fill(x+4,y+4,width-5,height-5,true);
        r.frame(x+3,y+3,w+2,h+2);
        if (down) r.fill(x+4,y+4,w,h,true);
        else if (face==Face.DOTTED) r.dots(x+4,y+4,w,h);
        else if (face==Face.LIGHT || face==Face.DOUBLE) {
            int border = face==Face.DOUBLE ? 1 : 0;
            if (border==1) r.frame(x+4,y+4,w,h);
            int left = x+4+border;
            for (int j=(y+4+border)|1; j<y+4+h-border; j+=2)
                for (int i=left+Math.floorMod(2-j-left,4); i<x+4+w-border; i+=4)
                    r.fill(i,j,1,1,true);
        }
    }
}
