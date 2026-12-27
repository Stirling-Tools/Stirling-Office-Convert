package stirling.software.officeconvert.topdf.pptx;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.testing.Fixtures;

class PptxBackgroundColourMapTest {

    private static final String DARK = "<a:overrideClrMapping bg1=\"dk1\" tx1=\"lt1\" bg2=\"dk2\" tx2=\"lt2\""
            + " accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\""
            + " accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/>";

    @TempDir
    Path dir;

    @Test
    void aSlideThatMapsTheBackgroundToDarkGetsADarkBackground() throws IOException {
        Fixtures.Zip z = Fixtures.edit(Decks.slideXml(""));
        String slide = z.text("ppt/slides/slide1.xml");
        String mapped = slide.contains("<a:masterClrMapping/>") ? slide.replace("<a:masterClrMapping/>", DARK)
                : slide.replace("</p:sld>", "<p:clrMapOvr>" + DARK + "</p:clrMapOvr></p:sld>");
        z.put("ppt/slides/slide1.xml", mapped);
        BufferedImage img = Decks.convert(dir, "dark.pptx", z.bytes()).render(0, 72);
        Color c = new Color(img.getRGB(20, 20));
        assertTrue(c.getRed() + c.getGreen() + c.getBlue() < 120, c.toString());
    }

    @Test
    void aBackgroundHueOffsetTurnsTheColourByItsDegrees() throws IOException {
        Color c = background("<p:bgPr><a:solidFill><a:schemeClr val=\"accent2\"><a:hueOff val=\"7200000\"/>"
                + "</a:schemeClr></a:solidFill><a:effectLst/></p:bgPr>", null);
        assertTrue(c.getGreen() > 150 && c.getRed() < 120, c.toString());
    }

    @Test
    void aThemeBackgroundKeepsItsOwnSchemeColourOverTheReferenceColour() throws IOException {
        Color c = background("<p:bgRef idx=\"1001\"><a:schemeClr val=\"accent1\"/></p:bgRef>", "accent2");
        assertTrue(c.getRed() > 150 && c.getBlue() < 120, c.toString());
    }

    private Color background(String bg, String themeColour) throws IOException {
        Fixtures.Zip z = Fixtures.edit(Decks.slideXml(""));
        z.put("ppt/slides/slide1.xml", z.text("ppt/slides/slide1.xml").replace("<p:cSld><p:spTree>",
                "<p:cSld><p:bg>" + bg + "</p:bg><p:spTree>"));
        if (themeColour != null) {
            z.put("ppt/theme/theme1.xml", z.text("ppt/theme/theme1.xml").replace(
                    "<a:bgFillStyleLst><a:solidFill><a:schemeClr val=\"phClr\"/>",
                    "<a:bgFillStyleLst><a:solidFill><a:schemeClr val=\"" + themeColour + "\"/>"));
        }
        BufferedImage img = Decks.convert(dir, "bg.pptx", z.bytes()).render(0, 72);
        return new Color(img.getRGB(20, 20));
    }
}
