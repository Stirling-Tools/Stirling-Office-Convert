package stirling.software.officeconvert.topdf.pptx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.testing.Fixtures;

class PptxListStyleColourTest {

    private static final String SHAPE = "<p:sp " + Decks.NS + "><p:nvSpPr><p:cNvPr id=\"4\" name=\"Box\"/><p:cNvSpPr txBox=\"1\"/><p:nvPr/>"
        + "</p:nvSpPr><p:spPr><a:xfrm><a:off x=\"635000\" y=\"635000\"/><a:ext cx=\"5080000\" cy=\"1270000\"/>"
        + "</a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/></p:spPr><p:style><a:lnRef idx=\"0\">"
        + "<a:schemeClr val=\"accent1\"/></a:lnRef><a:fillRef idx=\"3\"><a:schemeClr val=\"accent1\"/></a:fillRef>"
        + "<a:effectRef idx=\"0\"><a:schemeClr val=\"accent1\"/></a:effectRef><a:fontRef idx=\"minor\">"
        + "<a:schemeClr val=\"lt1\"/></a:fontRef></p:style><p:txBody><a:bodyPr wrap=\"square\"/><a:lstStyle>"
        + "<a:lvl1pPr><a:defRPr sz=\"4000\"><a:solidFill><a:srgbClr val=\"FF0000\"/></a:solidFill></a:defRPr>"
        + "</a:lvl1pPr></a:lstStyle><a:p><a:pPr algn=\"l\"/><a:r><a:rPr lang=\"en-US\"><a:effectLst/>"
        + "<a:latin typeface=\"+mn-lt\"/></a:rPr><a:t>Red text</a:t></a:r></a:p></p:txBody></p:sp>";

    @TempDir
    Path dir;

    @Test
    void theShapesListStyleColourBeatsItsStyleFontColour() throws IOException {
        assertTrue(red(Decks.convert(dir, "colour.pptx", Decks.slideXml(SHAPE))) > 50);
    }

    @Test
    void aMasterShapesListStyleColourBeatsItsStyleFontColour() throws IOException {
        Fixtures.Zip z = Fixtures.edit(Decks.deck(ppt -> ppt.createSlide()));
        z.insertBefore("ppt/slideMasters/slideMaster1.xml", "</p:spTree>", SHAPE);
        int red = red(Decks.convert(dir, "master.pptx", z.bytes()));
        assertTrue(red > 50, "red pixels " + red);
    }

    private static int red(Decks.Converted c) throws IOException {
        BufferedImage img = c.render(0, 72);
        int red = 0;
        for (int y = 50; y < 150; y++) {
            for (int x = 50; x < 450; x++) {
                int p = img.getRGB(x, y);
                if ((p >> 16 & 0xFF) > 200 && (p >> 8 & 0xFF) < 80 && (p & 0xFF) < 80) {
                    red++;
                }
            }
        }
        return red;
    }
}
