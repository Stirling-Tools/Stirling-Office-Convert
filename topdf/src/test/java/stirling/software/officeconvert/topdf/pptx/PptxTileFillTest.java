package stirling.software.officeconvert.topdf.pptx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.testing.Fixtures;

class PptxTileFillTest {

    @TempDir
    Path dir;

    @Test
    void aPictureFillWithNeitherStretchNorTileIsTiledAtItsOwnSize() throws IOException {
        BufferedImage stripes = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                stripes.setRGB(x, y, (x < 8 ? Color.RED : Color.BLUE).getRGB());
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(stripes, "png", png);
        String sp = "<p:sp " + Decks.NS + "><p:nvSpPr><p:cNvPr id=\"7\" name=\"Tiled\"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>"
                + "<p:spPr><a:xfrm><a:off x=\"1270000\" y=\"1270000\"/><a:ext cx=\"1270000\" cy=\"1270000\"/></a:xfrm>"
                + "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:blipFill><a:blip r:embed=\"rIdP\"/></a:blipFill>"
                + "</p:spPr></p:sp>";
        Fixtures.Zip z = Fixtures.edit(Decks.slideXml(sp));
        z.put("ppt/media/stripes.png", png.toByteArray());
        z.defaultType("png", "image/png");
        z.relationship("/ppt/slides/slide1.xml", "rIdP", Fixtures.REL + "image", "../media/stripes.png", false);
        BufferedImage img = Decks.convert(dir, "tiled.pptx", z.bytes()).render(0, 72);
        assertEquals(Color.RED.getRGB(), img.getRGB(103, 150));
        assertEquals(Color.BLUE.getRGB(), img.getRGB(109, 150));
        assertEquals(Color.RED.getRGB(), img.getRGB(115, 150));
    }

    @Test
    void aTiledPictureFillRepeatsOnlyItsSourceRectangle() throws IOException {
        BufferedImage stripes = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                stripes.setRGB(x, y, (x < 8 ? Color.RED : Color.BLUE).getRGB());
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(stripes, "png", png);
        String sp = "<p:sp " + Decks.NS + "><p:nvSpPr><p:cNvPr id=\"7\" name=\"Tiled\"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>"
                + "<p:spPr><a:xfrm><a:off x=\"1270000\" y=\"1270000\"/><a:ext cx=\"1270000\" cy=\"1270000\"/></a:xfrm>"
                + "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:blipFill><a:blip r:embed=\"rIdP\"/>"
                + "<a:srcRect l=\"50000\"/></a:blipFill></p:spPr></p:sp>";
        Fixtures.Zip z = Fixtures.edit(Decks.slideXml(sp));
        z.put("ppt/media/stripes.png", png.toByteArray());
        z.defaultType("png", "image/png");
        z.relationship("/ppt/slides/slide1.xml", "rIdP", Fixtures.REL + "image", "../media/stripes.png", false);
        BufferedImage img = Decks.convert(dir, "cropped.pptx", z.bytes()).render(0, 72);
        for (int x = 101; x < 170; x += 2) {
            assertEquals(Color.BLUE.getRGB(), img.getRGB(x, 150), "x=" + x);
        }
    }
}
