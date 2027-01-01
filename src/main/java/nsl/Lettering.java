package nsl;

import java.awt.*;
import java.util.HashMap;
import java.util.Map;

/**
 * Independent monochrome letterforms for the cropped labels and tall data cells.
 * Each pair of hex digits is one five-pixel row. No ROM or original font asset is used.
 */
final class Lettering {
    private static final Map<Character, int[]> LETTERS = new HashMap<>();
    private static final Font FALLBACK = new Font(Font.MONOSPACED,Font.PLAIN,11);

    static {
        define("0123456789",
                "0e11131519110e","040c040404040e","0e11010204081f","1e01010e01011e","02060a121f0202",
                "1f10101e01011e","0608101e11110e","1f010204080808","0e11110e11110e","0e11110f01020c");
        define("ABCDEFGHIJKLMNOPQRSTUVWXYZ",
                "0e11111f111111","1e11111e11111e","0e11101010110e","1c12111111121c","1f10101e10101f",
                "1f10101e101010","0e11101711110e","1111111f111111","0e04040404040e","0702020202120c",
                "11121418141211","1010101010101f","111b1515111111","11191513111111","0e11111111110e",
                "1e11111e101010","0e11111115120d","1e11111e141211","0f10100e01011e","1f040404040404",
                "1111111111110e","11111111110a04","1111111515150a","11110a040a1111","11110a04040404","1f01020408101f");
        define("abcdefghijklmnopqrstuvwxyz",
                "00000e010f110f","10101e1111111e","00000f1010100f","01010f1111110f","00000e111f100e",
                "0609081c080808","00000f110f010e","10101e11111111","04000c0404040e","0200060202120c",
                "10101214181412","0c04040404040e","00001a15151515","00001e11111111","00000e1111110e",
                "00001e111e1010","00000f110f0101","00001619101010","00000f100e011e","08081e08080906",
                "0000111111110f","00001111110a04","0000111115150a","0000110a040a11","000011110f010e","00001f0204081f");
        define(" .,:;!?'/-+*#<>[]()=|_",
                "00000000000000","00000000000606","00000000000604","00060000000600","00060000000604",
                "04040404040004","0e110102040004","04040000000000","01010204081010","0000001f000000",
                "0004041f040400","000a041f040a00","0a0a1f0a1f0a0a","01020408040201","10080402040810",
                "0e08080808080e","0e02020202020e","02040808080402","08040202020408","00001f001f0000",
                "04040404040404","0000000000001f");
    }

    private static void define(String characters,String... patterns) {
        for (int i=0;i<characters.length();i++) {
            int[] rows=new int[7];
            for (int y=0;y<7;y++) rows[y]=Integer.parseInt(patterns[i].substring(2*y,2*y+2),16);
            LETTERS.put(characters.charAt(i),rows);
        }
    }

    static void draw(Graphics2D g,String label,int w,int h,boolean small,boolean center) {
        int advance=small ? 6 : 8;
        int scale=!small && h>=14 ? 2 : 1;
        int x=center ? Math.max(0,(w-label.length()*advance+advance-5)/2) : 1;
        int top=Math.max(0,(h-7*scale)/2);
        for (int i=0;i<label.length() && x+5<=w;i++,x+=advance) {
            char ch=label.charAt(i);
            int[] data=LETTERS.get(ch);
            if (data==null) {
                g.setFont(FALLBACK);
                g.drawString(String.valueOf(ch),x,top+6*scale);
                continue;
            }
            for (int y=0;y<7;y++) {
                for (int j=0;j<5;j++) {
                    if ((data[y] & (16>>j))!=0) g.fillRect(x+j,top+y*scale,scale,scale);
                }
            }
        }
    }
}
