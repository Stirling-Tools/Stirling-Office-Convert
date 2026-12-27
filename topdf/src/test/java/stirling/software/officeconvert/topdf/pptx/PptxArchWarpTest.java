package stirling.software.officeconvert.topdf.pptx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PptxArchWarpTest {

    @TempDir
    Path dir;

    private static byte[] arch(String warp, int adj) {
        String run = "<a:r><a:rPr lang=\"en-US\" sz=\"2000\"><a:solidFill><a:srgbClr val=\"0000FF\"/></a:solidFill>"
                + "<a:latin typeface=\"Liberation Sans\"/></a:rPr><a:t>HHHH</a:t></a:r>";
        return Decks.slideXml(Decks.textBox(9, 1270000, 1270000, 5080000, 2540000, "<a:bodyPr wrap=\"none\" lIns=\"0\""
                + " tIns=\"0\" rIns=\"0\" bIns=\"0\" fromWordArt=\"1\"><a:prstTxWarp prst=\"" + warp + "\"><a:avLst>"
                + "<a:gd name=\"adj\" fmla=\"val " + adj + "\"/></a:avLst></a:prstTxWarp></a:bodyPr>",
                "<a:p><a:pPr algn=\"ctr\"/>" + run + "</a:p>"));
    }

    private static int lowestInk(BufferedImage img, int x0, int x1) {
        int bottom = -1;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = x0; x < x1; x++) {
                if ((img.getRGB(x, y) & 0xFFFFFF) == 0x0000FF) {
                    bottom = y;
                }
            }
        }
        return bottom;
    }

    private static int highestInk(BufferedImage img, int x0, int x1) {
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = x0; x < x1; x++) {
                if ((img.getRGB(x, y) & 0xFFFFFF) == 0x0000FF) {
                    return y;
                }
            }
        }
        return -1;
    }

    @Test
    void anArchUpStartingAboveTheRightRunsUnderTheBottom() throws IOException {
        BufferedImage img = Decks.convert(dir, "arch-up-wide.pptx", arch("textArchUp", 19_440_000)).render(0, 72);
        int bottom = lowestInk(img, 260, 340);
        assertTrue(bottom > 280 && bottom <= 300, "bottom ink " + bottom);
    }

    @Test
    void anArchDownStartingBelowTheLeftRunsOverTheTop() throws IOException {
        BufferedImage img = Decks.convert(dir, "arch-down-wide.pptx", arch("textArchDown", 8_400_000)).render(0, 72);
        int top = highestInk(img, 260, 340);
        assertTrue(top >= 100 && top < 120, "top ink " + top);
    }
}
