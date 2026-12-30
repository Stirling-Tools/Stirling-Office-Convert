package stirling.software.officeconvert.topdf.pptx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.apache.pdfbox.text.TextPosition;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.font.FontSet;
import stirling.software.officeconvert.topdf.testing.Fixtures;

class PptxBulletsTest {

    private static final String HANGING = "marL=\"342900\" indent=\"-342900\"";

    private static final String BULLET = "\u2022";

    @TempDir
    Path dir;

    @Test
    void numbersNeedNoBulletFont() throws IOException {
        StringBuilder p = new StringBuilder();
        for (String t : new String[] {"One", "Two", "Three"}) {
            p.append(para("<a:pPr " + HANGING + "><a:buAutoNum type=\"arabicPeriod\"/></a:pPr>", t));
        }
        String text = text("numbers.pptx", box(10, 914400, "<a:lstStyle/>", p.toString()));
        assertTrue(text.contains("1. One") && text.contains("2. Two") && text.contains("3. Three"), text);
    }

    @Test
    void damagedNumberWithoutBulletFontIsLeftOut() throws IOException {
        String p = para("<a:pPr " + HANGING + "><a:buSzPct val=\"x\"/><a:buAutoNum type=\"arabicPeriod\""
                + " startAt=\"x\"/></a:pPr>", "Kept");
        Decks.Converted c = Decks.convert(dir, "damaged.pptx", Decks.slideXml(box(10, 914400, "<a:lstStyle/>", p)));
        assertEquals(List.of(), c.result().warnings());
        assertEquals("Kept", c.text().strip());
    }

    @Test
    void aDamagedSizeOrColourTheNumberDoesNotUseIsIgnored() throws IOException {
        String damaged = "<a:lstStyle><a:lvl1pPr " + HANGING + "><a:buClr><a:srgbClr val=\"zz\"/></a:buClr>"
                + "<a:buSzPct val=\"x\"/></a:lvl1pPr></a:lstStyle>";
        String p = para("<a:pPr><a:buClrTx/><a:buSzTx/><a:buAutoNum type=\"arabicPeriod\"/></a:pPr>", "One");
        String text = text("unused.pptx", box(10, 914400, damaged, p));
        assertTrue(text.contains("1. One"), text);
    }

    @Test
    void anotherStartValueBeginsAnotherList() throws IOException {
        StringBuilder p = new StringBuilder();
        String[][] items = {{"", "Aa"}, {"", "Bb"}, {" startAt=\"5\"", "Cc"}, {" startAt=\"5\"", "Dd"}, {"", "Ee"}};
        for (String[] i : items) {
            p.append(para("<a:pPr " + HANGING + "><a:buAutoNum type=\"arabicPeriod\"" + i[0] + "/></a:pPr>", i[1]));
        }
        String text = text("starts.pptx", box(10, 914400, "<a:lstStyle/>", p.toString()));
        for (String line : new String[] {"1. Aa", "2. Bb", "5. Cc", "6. Dd", "1. Ee"}) {
            assertTrue(text.contains(line), line + " in " + text);
        }
    }

    @Test
    void ownBulletCharacterReplacesAnInheritedNumber() throws IOException {
        String numbered = "<a:lstStyle><a:lvl1pPr " + HANGING + "><a:buFont typeface=\"+mj-lt\"/>"
                + "<a:buAutoNum type=\"arabicPeriod\"/></a:lvl1pPr></a:lstStyle>";
        String p = para("", "Delta")
                + para("<a:pPr><a:buFont typeface=\"Arial\"/><a:buChar char=\"" + BULLET + "\"/></a:pPr>", "Echo");
        String text = text("mixed.pptx", box(10, 914400, numbered, p));
        assertTrue(text.contains("1. Delta") && text.contains(BULLET + " Echo"), text);
        assertFalse(text.contains("2."), text);
    }

    @Test
    void bulletTurnedOffStaysOffUnderAStrayBulletFont() throws IOException {
        String stray = para("<a:pPr><a:buFont typeface=\"Arial\"/></a:pPr>", "Stray");
        String body = "<p:sp " + Decks.NS + "><p:nvSpPr><p:cNvPr id=\"20\" name=\"Body\"/><p:cNvSpPr/><p:nvPr>"
                + "<p:ph type=\"body\" idx=\"1\"/></p:nvPr></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"914400\""
                + " y=\"914400\"/><a:ext cx=\"5486400\" cy=\"1828800\"/></a:xfrm></p:spPr><p:txBody><a:bodyPr/>"
                + "<a:lstStyle><a:lvl1pPr><a:buNone/></a:lvl1pPr></a:lstStyle>" + stray
                + para("<a:pPr lvl=\"1\"/>", "Kept") + "</p:txBody></p:sp>";
        String text = text("off.pptx", body);
        assertTrue(text.contains("Stray") && text.contains("\u2013 Kept"), text);
        assertFalse(text.contains(BULLET), text);
    }

    @Test
    void bulletFontCanFollowTheText() throws IOException {
        String symbols = "<a:lstStyle><a:lvl1pPr " + HANGING + "><a:buFont typeface=\"Wingdings\" pitchFamily=\"2\""
                + " charset=\"2\"/><a:buChar char=\"&#167;\"/></a:lvl1pPr></a:lstStyle>";
        String p = para("<a:pPr><a:buFontTx/><a:buChar char=\"-\"/></a:pPr>", "Follow");
        String text = text("dash.pptx", box(10, 914400, symbols, p));
        assertTrue(text.contains("- Follow"), text);
    }

    @Test
    void bulletSizeCanFollowTheText() throws IOException {
        List<TextPosition> pos = loudAndQuiet("size.pptx", "<a:buSzTx/>").positions(0);
        List<TextPosition> bullets = glyphs(pos, BULLET);
        assertEquals(2, bullets.size(), "one bullet per box");
        float loudText = glyphs(pos, "L").get(0).getYScale();
        float quietText = glyphs(pos, "Q").get(0).getYScale();
        assertEquals(2 * loudText, bullets.get(0).getYScale(), 0.1, "the inherited size is twice the text");
        assertEquals(quietText, bullets.get(1).getYScale(), 0.1, "buSzTx takes the size of the text");
    }

    @Test
    void bulletColourCanFollowTheText() throws IOException {
        BufferedImage img = loudAndQuiet("colour.pptx", "<a:buClrTx/>").render(0, 144);
        int[] inherited = ink(img, 72);
        int[] follows = ink(img, 216);
        assertTrue(inherited[0] > 20, "the inherited bullet is red: " + inherited[0]);
        assertEquals(0, follows[0], "buClrTx takes the colour of the text");
        assertTrue(follows[1] > 20, "the bullet is still drawn: " + follows[1]);
    }

    // Calibri is wider at the bullet than the font that stands in for it
    @Test
    void bulletOfAStandInFontStaysRound() throws IOException {
        String p = para("<a:pPr " + HANGING + "><a:buClr><a:srgbClr val=\"FF0000\"/></a:buClr>"
                + "<a:buSzPct val=\"400000\"/><a:buFont typeface=\"Calibri\"/><a:buChar char=\"" + BULLET
                + "\"/></a:pPr>", "Round");
        Path in = Fixtures.write(dir, "round.pptx", Decks.slideXml(box(10, 914400, "<a:lstStyle/>", p)));
        Path out = dir.resolve("round.pdf");
        OfficeToPdf.Result r = OfficeToPdf.convert(in, out,
                OfficeToPdf.Options.defaults().fonts(FontSet.builder().systemFonts(false).build()));
        BufferedImage img = new Decks.Converted(out, r).render(0, 288);
        int left = Integer.MAX_VALUE;
        int right = -1;
        int top = Integer.MAX_VALUE;
        int bottom = -1;
        for (int y = 0; y < img.getHeight(); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                Color c = new Color(img.getRGB(x, y));
                if (c.getRed() > 200 && c.getGreen() < 100 && c.getBlue() < 100) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        assertTrue(right > left, "the bullet is drawn");
        assertEquals(1, (right - left + 1) / (double) (bottom - top + 1), 0.1, "as wide as it is high");
    }

    // Two boxes with large red bullets in their list style: the second paragraph sets the given tags itself
    private Decks.Converted loudAndQuiet(String name, String quiet) throws IOException {
        String loud = "<a:lstStyle><a:lvl1pPr " + HANGING + "><a:buClr><a:srgbClr val=\"FF0000\"/></a:buClr>"
                + "<a:buSzPct val=\"200000\"/><a:buFont typeface=\"Arial\"/><a:buChar char=\"" + BULLET + "\"/>"
                + "</a:lvl1pPr></a:lstStyle>";
        String shapes = box(10, 914400, loud, para("", "Loud"))
                + box(11, 2743200, loud, para("<a:pPr>" + quiet + "</a:pPr>", "Quiet"));
        return Decks.convert(dir, name, Decks.slideXml(shapes));
    }

    private String text(String name, String shapes) throws IOException {
        return Decks.convert(dir, name, Decks.slideXml(shapes)).text().replaceAll("\\s+", " ");
    }

    private static String box(int id, long y, String lstStyle, String paragraphs) {
        return Decks.textBox(id, 914400, y, 5486400, 914400, "<a:bodyPr/>", paragraphs).replace("<a:lstStyle/>",
                lstStyle);
    }

    private static String para(String pPr, String text) {
        return "<a:p>" + pPr + Decks.run(text, "sz=\"1800\"") + "</a:p>";
    }

    private static List<TextPosition> glyphs(List<TextPosition> pos, String unicode) {
        List<TextPosition> out = new ArrayList<>();
        for (TextPosition t : pos) {
            if (unicode.equals(t.getUnicode())) {
                out.add(t);
            }
        }
        out.sort((a, b) -> Float.compare(a.getYDirAdj(), b.getYDirAdj()));
        return out;
    }

    // Red and dark pixels in the bullet column of a box whose top is at the given height in points
    private static int[] ink(BufferedImage img, int top) {
        int red = 0;
        int dark = 0;
        for (int y = top * 2; y < (top + 60) * 2; y++) {
            for (int x = 72 * 2; x < 104 * 2; x++) {
                Color c = new Color(img.getRGB(x, y));
                if (c.getRed() > 180 && c.getGreen() < 90 && c.getBlue() < 90) {
                    red++;
                } else if (c.getRed() < 90 && c.getGreen() < 90 && c.getBlue() < 90) {
                    dark++;
                }
            }
        }
        return new int[] {red, dark};
    }
}
