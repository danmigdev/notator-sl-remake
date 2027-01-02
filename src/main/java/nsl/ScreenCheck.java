package nsl;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.FutureTask;

/** Compare an entire logical display. Never resize, crop or mask the reference. */
final class ScreenCheck {
    private ScreenCheck() {}

    static BufferedImage render(String page) {
        Studio s = new Studio(new Transport());
        try {
            s.display.setSize(Display.BASE,Display.HEIGHT);
            s.display.zoomTo(1);
            switch (page) {
                case "main" -> s.showEditor(false);
                case "score" -> s.showScore(true);
                case "matrix" -> s.showScore(false);
                default -> throw new IllegalArgumentException("Expected main, score or matrix");
            }
            return s.display.frame();
        } finally { s.close(); }
    }

    static int compare(BufferedImage actual,BufferedImage reference,Path output) throws IOException {
        int w = actual.getWidth(), h = actual.getHeight();
        if (reference.getWidth()!=w || reference.getHeight()!=h)
            throw new IOException("Size mismatch. Reference is "+reference.getWidth()+"x"+reference.getHeight()
                    +", application is "+w+"x"+h);
        BufferedImage diff = new BufferedImage(w,h,BufferedImage.TYPE_BYTE_BINARY);
        int errors = 0;
        for (int y=0;y<h;y++) {
            for (int x=0;x<w;x++) {
                if (actual.getRGB(x,y)!=reference.getRGB(x,y)) {
                    diff.setRGB(x,y,0xffffffff);
                    errors++;
                }
            }
        }
        if (errors>0) write(diff,output);
        return errors;
    }

    private static void write(BufferedImage image,Path output) throws IOException {
        try (var stream = Files.newOutputStream(output,java.nio.file.StandardOpenOption.CREATE_NEW)) {
            if (!ImageIO.write(image,"png",stream)) throw new IOException("No PNG encoder available");
        }
    }

    static void run(String[] args) throws Exception {
        if (args[0].equals("--capture") && args.length==3 || args[0].equals("--compare") && args.length==4) {
            var task = new FutureTask<>(() -> render(args[1]));
            SwingUtilities.invokeAndWait(task);
            BufferedImage image = task.get();
            Path path = Path.of(args[2]);
            if (args[0].equals("--capture")) {
                write(image,path);
                return;
            }
            BufferedImage reference = ImageIO.read(path.toFile());
            if (reference == null) throw new IOException("Cannot read reference image");
            int errors = compare(image,reference,Path.of(args[3]));
            System.out.println(errors+" differing pixels in "+args[1]);
            if (errors!=0) throw new IOException("Pixel differences saved to "+args[3]);
            return;
        }
        throw new IllegalArgumentException("Use --capture PAGE OUTPUT.png or --compare PAGE REFERENCE.png DIFF.png");
    }
}
