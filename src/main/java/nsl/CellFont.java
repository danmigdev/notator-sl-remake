package nsl;

import java.awt.Graphics2D;
import java.util.HashMap;
import java.util.Map;

/** Hand-drawn fixed-pitch lettering for the measured 8x16 and 6x6 cells.
 * The first two scan lines of a tall cell are blank. Each hex pair describes
 * one row, left to right, with room below the baseline for descenders. */
final class CellFont {
    private static final Map<Character,int[]> TALL = new HashMap<>(), SMALL = new HashMap<>();

    static {
        tall("0123456789",
                "3c7e6666666e766666667e3c","181838381818181818187e7e",
                "3c7e66660c0c181830307e7e","7e7e0c0c18180c0c66667e3c",
                "0c0c1c1c3c3c6c6c7e7e0c0c","7e7e60607c7e060606667e3c",
                "1c3c7060607c7e6666667e3c","7e7e06060c0c181830303030",
                "3c7e66663c3c666666667e3c","3c7e66667e3e0606060e3c38");
        tall("ABCDEFGHIJKLM",
                "183c7e6666667e7e66666666","7c7e66667e7c666666667e7c",
                "3c7e66666060606066667e3c","787c6e6666666666666e7c78",
                "7e7e60607c7c606060607e7e","7e7e60607c7c606060606060",
                "3e7e60606e6e666666667e3c","666666667e7e666666666666",
                "7e7e18181818181818187e7e","1e1e06060606060666667e3c",
                "ccccd8d8f0f0d8d8ccccc6c6","606060606060606060607e7e",
                "c6c6eeeefed6d6c6c6c6c6c6");
        tall("NOPQRSTUVWXYZ",
                "66666676767e7e6e6e666666","3c7e66666666666666667e3c",
                "7c7e666666667e7c60606060","3c7e666666666666666a7c36",
                "f8fcccccccfcf8d8ccccc6c6","3e7e606070381c0e06067e7c",
                "7e7e18181818181818181818","666666666666666666667e3c",
                "66666666666666663c3c1818","c6c6c6c6d6d6d6fefeeec6c6",
                "6666663c3c18183c3c666666","666666663c3c181818181818",
                "7e7e06060c0c181830307e7e");
        tall("abcdefghijklm",
                "0000003c3e063e7e66667e3e","6060607c7e66666666667e7c",
                "0000003c7c60606060607e3e","0606063e7e66666666667e3e",
                "0000003c7e66667e60607e3e","1c3e36307c7c303030303030",
                "0000003e7e666666667e3e067e7c","6060607c7e66666666666666",
                "181800383818181818183c3c","0c0c001c1c0c0c0c0c0c0c0c7c38",
                "c0c0c0ccdcf8f0f8d8cccec6","383818181818181818183c3c",
                "0000006cfefed6d6d6c6c6c6");
        tall("nopqrstuvwxyz",
                "0000003c7e66666666666666","0000003c7e66666666667e3c",
                "0000007c7e66666666667e7c6060","0000003e7e666666667e3e060606",
                "0000007c7e66606060606060","0000003e7e60703c0e067e7c",
                "0018187e7e18181818181e0e","000000666666666666667e3e",
                "00000066666666663c3c1818","000000c6c6d6d6d6fefeeec6",
                "00000066663c18183c666666","0000006666666666667e3e067e7c",
                "0000007e7e0c181830307e7e");
        tall(" .:-/*@()<>+",
                "00","000000000000000018181818","000018181818000018181818",
                "000000007e7e000000000000","0606060c0c18183030606060",
                "18185a7e3c3c7e5a18180000",
                "3c7e66666e6e6e6e60607e3c","060c1c1818181818181c0c06",
                "603038181818181818383060","06060c0c1818303018180c0c",
                "6060303018180c0c18183030","000018187e7e181800000000");
        tall("?","3c7e66660e1c181800001818");
        small("0123456789",
                "0e1315190e","0206020202","1e010e101f","1e010e011e","060a121f02",
                "1e101e011e","0e101e110e","1f01020404","0e110e110e","0e110f010e");
        small("ABCDEFGHIJKLM",
                "0e111f1111","1e111e111e","0f1010100f","1e1111111e","1f101e101f","1f101e1010",
                "0f1013110f","11111f1111","0e0404040e","010101110e","11121c1211","080808080f","111b151111");
        small("NOPQRSTUVWXYZ",
                "1119151311","0e1111110e","1e111e1010","0e1111110e03","1e111e1413","0f100e011e",
                "1f04040404","111111110f","1111110a04","1111151b11","110a040a11","11110a0404","1f0204081f");
        small("abcdefghijklmnopqrstuvwxyz",
                "000e010f0f","10101e111e","000e10100e","01010f110f","000e1f100e","03041e0404","000f110f010e",
                "1016191111","000c04040e","02000602020c","1012141814","0c0404040e","000a1f1511","001e111111",
                "000e11110e","001e111e1010","000f110f0101","000e090808","000e0c030e","040e040402","001111110f",
                "0011110a04","0011151b11","00110a0a11","0011110f011e","001f02081f");
        small(" ./-*:[]()<>+",
                "00","0000000004","03060c1810","00000f0000","150e1f0e15","0004000400",
                "0e0808080e","0e0202020e","0204040402","0804040408","0204080402","0804020408","04041f0404");
    }

    private static void tall(String keys,String... rows) { define(TALL,keys,rows); }
    private static void small(String keys,String... rows) { define(SMALL,keys,rows); }
    private static void define(Map<Character,int[]> font,String keys,String[] patterns) {
        if (patterns.length!=keys.length()) throw new IllegalArgumentException(keys);
        for (int i=0;i<keys.length();i++) {
            String pattern=patterns[i];
            int[] rows=new int[pattern.length()/2];
            for (int j=0;j<rows.length;j++) rows[j]=Integer.parseInt(pattern,2*j,2*j+2,16);
            font.put(keys.charAt(i),rows);
        }
    }

    static void draw(Graphics2D g,int x,int y,String text,boolean small) {
        int advance=small?6:8, bits=small?5:8;
        var font=small?SMALL:TALL;
        for (int i=0;i<text.length();i++,x+=advance) {
            char ch=text.charAt(i);
            int[] rows=font.get(ch);
            if (rows==null) {
                var cell=(Graphics2D)g.create(x,y,advance,small?6:16);
                Lettering.draw(cell,String.valueOf(ch),advance,small?6:16,small,false);
                cell.dispose();
                continue;
            }
            for (int row=0;row<rows.length;row++) {
                for (int col=0;col<bits;col++) {
                    if ((rows[row] & (1<<(bits-col-1)))!=0) g.fillRect(x+col,y+row+(small?0:2),1,1);
                }
            }
        }
    }
}
