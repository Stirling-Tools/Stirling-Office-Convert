package stirling.software.officeconvert.topdf.pptx;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.apache.poi.sl.usermodel.PictureData.PictureType;
import org.apache.poi.xslf.usermodel.XSLFPictureData;
import org.apache.poi.xslf.usermodel.XSLFPictureShape;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.testing.Fixtures;

// A 100 pt box at (400, 300) with a 20 pt black outline, so its outer corner is at (390, 290)
class PptxLineJoinTest {

    private static final String MITER = "<a:miter lim=\"800000\"/>";

    private static final String STYLE = "<p:style><a:lnRef idx=\"2\"><a:srgbClr val=\"000000\"/></a:lnRef>"
            + "<a:fillRef idx=\"0\"><a:srgbClr val=\"000000\"/></a:fillRef><a:effectRef idx=\"0\">"
            + "<a:srgbClr val=\"000000\"/></a:effectRef><a:fontRef idx=\"minor\"><a:srgbClr val=\"000000\"/>"
            + "</a:fontRef></p:style>";

    @TempDir
    Path dir;

    @Test
    void aMiterJoinOnTheShapeLineKeepsTheCornerSquare() throws IOException {
        BufferedImage img = render("miter", Decks.slideXml(box(line(MITER), "")));
        assertTrue(dark(img, 391, 350), "the edge is drawn");
        assertTrue(dark(img, 392, 292), "the corner is filled out to its point");
    }

    @Test
    void roundAndUnnamedJoinsStayRound() throws IOException {
        for (String join : new String[] {"<a:round/>", ""}) {
            BufferedImage img = render("round" + join.length(), Decks.slideXml(box(line(join), "")));
            assertTrue(dark(img, 391, 350), "the edge is drawn");
            assertTrue(dark(img, 394, 294), "the round corner reaches here");
            assertFalse(dark(img, 392, 292), "the corner is rounded off");
        }
    }

    @Test
    void aBevelJoinCutsTheCornerStraight() throws IOException {
        BufferedImage img = render("bevel", Decks.slideXml(box(line("<a:bevel/>"), "")));
        assertTrue(dark(img, 396, 296), "inside the cut corner");
        assertFalse(dark(img, 394, 294), "a round corner would reach here");
        assertFalse(dark(img, 392, 292), "the corner is cut off");
    }

    @Test
    void aMiterPastItsLimitIsCut() throws IOException {
        BufferedImage img = render("limit", Decks.slideXml(box(line("<a:miter lim=\"100000\"/>"), "")));
        assertTrue(dark(img, 396, 296), "inside the cut corner");
        assertFalse(dark(img, 392, 292), "a square corner is longer than the limit allows");
    }

    @Test
    void aMiterLimitCanBeAPercentageWithDecimals() throws IOException {
        for (String lim : new String[] {"800%", "800.5%"}) {
            BufferedImage img = render("percent" + lim.length(),
                    Decks.slideXml(box(line("<a:miter lim=\"" + lim + "\"/>"), "")));
            assertTrue(dark(img, 392, 292), lim + " fills the corner out to its point");
        }
        BufferedImage low = render("low", Decks.slideXml(box(line("<a:miter lim=\"100.5%\"/>"), "")));
        assertFalse(dark(low, 392, 292), "a square corner is longer than the limit allows");
    }

    @Test
    void theThemeLineGivesTheJoinWhenTheShapeNamesNone() throws IOException {
        assertTrue(dark(render("theme", themed(box(line(""), STYLE))), 392, 292), "the theme line is mitered");
        assertFalse(dark(render("own", themed(box(line("<a:round/>"), STYLE))), 392, 292), "the shape's join wins");
        assertFalse(dark(render("plain", themed(box(line(""), ""))), 392, 292), "no style, no theme line");
    }

    @Test
    void pictureFramesKeepTheirJoin() throws IOException {
        byte[] pptx = Decks.deck(ppt -> {
            XSLFPictureData data = ppt.addPicture(red(), PictureType.PNG);
            XSLFPictureShape pic = ppt.createSlide().createPicture(data);
            pic.setAnchor(new Rectangle2D.Double(400, 300, 100, 100));
        });
        Fixtures.Zip z = Fixtures.edit(pptx);
        z.insertBefore("ppt/slides/slide1.xml", "</p:spPr>", line(MITER));
        BufferedImage img = render("picture", z.bytes());
        assertTrue(dark(img, 391, 350), "the frame is drawn");
        assertTrue(dark(img, 392, 292), "the frame corner is filled out to its point");
    }

    // The same deck with a miter join on every line of the theme
    private static byte[] themed(String shapes) {
        Fixtures.Zip z = Fixtures.edit(Decks.slideXml(shapes));
        String theme = z.text("ppt/theme/theme1.xml");
        String dash = "<a:prstDash val=\"solid\"/>";
        String mitered = theme.replace(dash + "</a:ln>", dash + MITER + "</a:ln>");
        assertNotEquals(theme, mitered, "the theme lines were found");
        return z.put("ppt/theme/theme1.xml", mitered).bytes();
    }

    private static String line(String join) {
        return "<a:ln xmlns:a=\"" + Decks.A + "\" w=\"254000\"><a:solidFill><a:srgbClr val=\"000000\"/></a:solidFill>"
                + join + "</a:ln>";
    }

    private static String box(String ln, String style) {
        return "<p:sp " + Decks.NS + "><p:nvSpPr><p:cNvPr id=\"20\" name=\"Box\"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>"
                + "<p:spPr><a:xfrm><a:off x=\"5080000\" y=\"3810000\"/><a:ext cx=\"1270000\" cy=\"1270000\"/></a:xfrm>"
                + "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/>" + ln + "</p:spPr>" + style + "</p:sp>";
    }

    private BufferedImage render(String name, byte[] pptx) throws IOException {
        return Decks.convert(dir, name + ".pptx", pptx).render(0, 144);
    }

    private static boolean dark(BufferedImage img, double xPt, double yPt) {
        int rgb = img.getRGB((int) (xPt * 2), (int) (yPt * 2));
        return (rgb & 0xFF) < 128 && ((rgb >> 8) & 0xFF) < 128 && ((rgb >> 16) & 0xFF) < 128;
    }

    private static byte[] red() {
        BufferedImage b = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                b.setRGB(x, y, Color.RED.getRGB());
            }
        }
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            ImageIO.write(b, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
