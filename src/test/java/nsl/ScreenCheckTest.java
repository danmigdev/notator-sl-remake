package nsl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class ScreenCheckTest {
    @TempDir Path temp;

    @Test void allThreeViewsCanBeComparedWithoutAlteringReferences() throws Exception {
        for (String page : new String[]{"main","score","matrix"}) {
            Path out=temp.resolve(page+".png"), diff=temp.resolve("difference.png");
            String[] capture={"--capture",page,out.toString()};
            ScreenCheck.run(capture);
            assertThrows(IOException.class,() -> ScreenCheck.run(capture));
            ScreenCheck.run(new String[]{"--compare",page,out.toString(),diff.toString()});
            assertFalse(Files.exists(diff));
        }
    }

    @Test void everyCornerCountsAndDimensionChangesAreRejected() throws Exception {
        var a=new BufferedImage(640,400,BufferedImage.TYPE_INT_RGB);
        var b=new BufferedImage(640,400,BufferedImage.TYPE_INT_RGB);
        Path diff=temp.resolve("difference.png");
        b.setRGB(0,0,0xffffff);
        b.setRGB(639,399,0x010101);
        assertEquals(2,ScreenCheck.compare(a,b,diff));
        assertEquals(0xffffffff,ImageIO.read(diff.toFile()).getRGB(639,399));
        assertThrows(IOException.class,() -> ScreenCheck.compare(a,b.getSubimage(0,0,639,400),diff));
    }
}
