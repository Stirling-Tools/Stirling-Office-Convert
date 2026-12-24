package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.poi.common.usermodel.fonts.FontGroup;
import org.apache.poi.hslf.usermodel.HSLFFontInfo;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.apache.poi.sl.usermodel.TabStop;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class PptTabStopsTest {

    @TempDir
    Path dir;

    private int firstInk(String... runs) throws IOException {
        return firstInk(100, 160, 20, p -> {}, runs);
    }

    private int firstInk(int top, int bottom, double size, Consumer<HSLFTextParagraph> setup, String... runs)
            throws IOException {
        Path pdf = convert(size, setup, runs);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            for (int x = 0; x < img.getWidth(); x++) {
                for (int y = top; y < bottom; y++) {
                    if ((img.getRGB(x, y) & 0xFF) < 128) {
                        return x;
                    }
                }
            }
            return -1;
        }
    }

    private Path convert(double size, Consumer<HSLFTextParagraph> setup, String... runs) throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setAnchor(new Rectangle2D.Double(50, 100, 600, 100));
            box.setLeftInset(0);
            box.setText(runs[0]);
            HSLFTextParagraph p = box.getTextParagraphs().get(0);
            for (int i = 1; i < runs.length; i++) {
                box.appendText(runs[i], false).setBold(i % 2 == 1);
            }
            for (HSLFTextRun r : p.getTextRuns()) {
                r.setFontSize(size);
                r.setFontFamily("Liberation Sans");
                r.setFontColor(Color.BLACK);
            }
            setup.accept(p);
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("tabs.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("tabs.pdf");
        OfficeToPdf.convert(in, pdf);
        return pdf;
    }

    @Test
    void tabsMoveTextToTheNextInchStop() throws IOException {
        int x = firstInk("\t\tX");
        assertTrue(x > 50 + 139 && x < 50 + 150, "x=" + x);
    }

    @Test
    void tabsInLaterRunsContinueFromTheEarlierOnes() throws IOException {
        int x = firstInk("\t\t", "\t\t", "X");
        assertTrue(x > 50 + 283 && x < 50 + 294, "x=" + x);
    }

    @Test
    void aTabFromTheLeftMarginStopsAtTheNearStop() throws IOException {
        int x = firstInk(100, 160, 20, p -> {
            p.setLeftMargin(70.0);
            p.setIndent(0.0);
        }, "\tX");
        assertTrue(x > 50 + 71 && x < 50 + 82, "x=" + x);
    }

    @Test
    void aLineBreakInAnEarlierRunStartsTheTabsAgain() throws IOException {
        int x = firstInk(130, 200, 20, p -> {}, "WWWWWWWWWW\u000B", "\tX");
        assertTrue(x > 50 + 67 && x < 50 + 82, "x=" + x);
    }

    @Test
    @Timeout(60)
    void manyTabsToAFarStopStillDrawTheTextInTheBox() throws IOException {
        Path pdf = convert(1, p -> p.addTabStops(4000, TabStop.TabStopType.LEFT), "\t".repeat(3000) + "X");
        List<Float> xs = xOfX(pdf);
        assertEquals(1, xs.size(), "xs=" + xs);
        assertTrue(xs.get(0) >= 50 && xs.get(0) < 650, "xs=" + xs);
    }

    @Test
    void aTabAfterAWordWiderThanTheBoxIsMeasuredFromTheWordsLastLine() throws IOException {
        // 40 Ws of 18.9pt: 29 fit the indented first line, so the last ends at 208pt, before the 300pt stop.
        List<Float> xs = xOfX(convert(20, p -> p.addTabStops(300, TabStop.TabStopType.LEFT), "W".repeat(40), "\tX"));
        assertEquals(1, xs.size(), "xs=" + xs);
        assertEquals(50 + 300, xs.get(0), 8, "xs=" + xs);
    }

    @Test
    void eastAsianTextBeforeATabIsMeasuredInItsOwnFont() throws IOException {
        // Box-drawing characters are East Asian to POI: 132pt in the mono font, 156pt in the Latin one.
        List<Float> xs = xOfX(convert(20, PptTabStopsTest::monoEastAsian, "\u2500".repeat(11), "\tX"));
        assertEquals(1, xs.size(), "xs=" + xs);
        assertEquals(50 + 144, xs.get(0), 8, "xs=" + xs);
    }

    @Test
    void aTabInsideAnEastAsianRunIsFilledWithThatFontsSpaces() throws IOException {
        // Same text in one run: the 12pt mono spaces after it must fill the gap, not the 5.6pt Latin ones.
        List<Float> xs = xOfX(convert(20, PptTabStopsTest::monoEastAsian, "\u2500".repeat(3) + "\tX"));
        assertEquals(1, xs.size(), "xs=" + xs);
        assertEquals(50 + 72, xs.get(0), 8, "xs=" + xs);
    }

    @Test
    void aWordOverTwoRunsWrapsAsOneWordBeforeATab() throws IOException {
        List<Float> xs = xOfX(convert(20, p -> p.addTabStops(300, TabStop.TabStopType.LEFT), "W".repeat(20),
                "W".repeat(20), "\tX"));
        assertEquals(1, xs.size(), "xs=" + xs);
        assertEquals(50 + 300, xs.get(0), 8, "xs=" + xs);
    }

    @Test
    void theOtherStopTypesPlaceTheTextTheyMove() throws IOException {
        // X is 13.3pt wide and W 18.9pt; spaces of 5.6pt fill the gap, so each lands within half of one.
        assertEquals(50 + 300 - 13.3f, stopped(TabStop.TabStopType.RIGHT, "\tWWX"), 4);
        assertEquals(50 + 300 - 13.3f, stopped(TabStop.TabStopType.RIGHT, "\t", "WW", "X"), 4);
        assertEquals(50 + 300 - 6.7f, stopped(TabStop.TabStopType.CENTER, "\tWXW"), 4);
        assertEquals(50 + 300 - 13.3f, stopped(TabStop.TabStopType.DECIMAL, "\tWX.55"), 4);
        assertEquals(50 + 300 - 13.3f, stopped(TabStop.TabStopType.DECIMAL, "\tWX"), 4);
    }

    @Test
    void spacesAfterATabInAnEastAsianRunCountTowardsARightStop() throws IOException {
        // Three 12pt mono spaces; as Latin spaces they would be 19pt narrower.
        List<Float> xs = xOfX(convert(20, p -> {
            monoEastAsian(p);
            p.addTabStops(300, TabStop.TabStopType.RIGHT);
        }, "\u2500".repeat(3) + "\t   X"));
        assertEquals(1, xs.size(), "xs=" + xs);
        assertEquals(50 + 300 - 13.3f, xs.get(0), 7, "xs=" + xs);
    }

    private float stopped(TabStop.TabStopType type, String... runs) throws IOException {
        List<Float> xs = xOfX(convert(20, p -> p.addTabStops(300, type), runs));
        assertEquals(1, xs.size(), "xs=" + xs);
        return xs.get(0);
    }

    private static void monoEastAsian(HSLFTextParagraph p) {
        HSLFTextRun first = p.getTextRuns().get(0);
        // POI's setter also changes the Latin font, so set that one last.
        first.setFontInfo(new HSLFFontInfo("Liberation Mono"), FontGroup.EAST_ASIAN);
        first.setFontInfo(new HSLFFontInfo("Liberation Sans"), FontGroup.LATIN);
        assertEquals("Liberation Mono", first.getFontFamily(FontGroup.EAST_ASIAN));
        assertEquals("Liberation Sans", first.getFontFamily(FontGroup.LATIN));
    }

    private static List<Float> xOfX(Path pdf) throws IOException {
        List<Float> xs = new ArrayList<>();
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            new PDFTextStripper() {
                @Override
                protected void writeString(String text, List<TextPosition> positions) {
                    positions.stream().filter(t -> t.getUnicode().equals("X")).forEach(t -> xs.add(t.getXDirAdj()));
                }
            }.getText(d);
        }
        return xs;
    }
}
