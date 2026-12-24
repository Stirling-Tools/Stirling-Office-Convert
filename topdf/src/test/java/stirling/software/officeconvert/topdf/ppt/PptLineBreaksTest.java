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

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.apache.poi.sl.usermodel.VerticalAlignment;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class PptLineBreaksTest {

    private static final String LINE_BREAKS = new String(new char[] {11, 11});

    @TempDir
    Path dir;

    private int firstInk(String text) throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setText(text);
            box.setAnchor(new Rectangle2D.Double(100, 50, 400, 400));
            box.setVerticalAlignment(VerticalAlignment.TOP);
            for (HSLFTextParagraph p : box.getTextParagraphs()) {
                for (HSLFTextRun r : p.getTextRuns()) {
                    r.setFontSize(20.0);
                    r.setFontColor(Color.BLACK);
                }
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("breaks.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("breaks.pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            for (int y = 50; y < 450; y++) {
                for (int x = 100; x < 500; x++) {
                    if ((img.getRGB(x, y) & 0xFF) < 128) {
                        return y;
                    }
                }
            }
            return -1;
        }
    }

    @Test
    void eachLineBreakOnAnEmptyLineAddsALine() throws IOException {
        int plain = firstInk("X");
        int line = firstInk("\u000BX") - plain;
        int two = firstInk("\u000B\u000BX") - plain;
        int three = firstInk("\u000B\u000B\u000BX") - plain;
        assertTrue(line > 15, "one break " + line);
        assertTrue(Math.abs(two - 2 * line) <= 2 && Math.abs(three - 3 * line) <= 2,
                line + " " + two + " " + three);
    }

    @Test
    void aBlankLineInADecoratedRunHasNoUnderlineOrStrike() throws IOException {
        assertEquals(ink(LINE_BREAKS, false), ink(LINE_BREAKS, true));
    }

    @Test
    void aLineOfTypedSpacesKeepsItsUnderline() throws IOException {
        String spaces = LINE_BREAKS.charAt(0) + "      " + LINE_BREAKS.charAt(0);
        assertTrue(ink(spaces, true) > ink(spaces, false) + 20);
    }

    @Test
    void aLineOfOneTypedSpaceKeepsItsUnderline() throws IOException {
        String space = LINE_BREAKS.charAt(0) + " " + LINE_BREAKS.charAt(0);
        assertTrue(ink(space, true) > ink(space, false) + 4);
    }

    @Test
    void aLineOfOneTypedNoBreakSpaceKeepsItsUnderline() throws IOException {
        String space = LINE_BREAKS.charAt(0) + "\u00A0" + LINE_BREAKS.charAt(0);
        assertTrue(ink(space, true) > ink(space, false) + 4);
    }

    @Test
    void blankLinesAroundATypedNoBreakSpaceStayPlain() throws IOException {
        String mixed = LINE_BREAKS + "\u00A0" + LINE_BREAKS;
        String single = LINE_BREAKS.charAt(0) + "\u00A0" + LINE_BREAKS.charAt(0);
        assertEquals(ink(single, true) - ink(single, false), ink(mixed, true) - ink(mixed, false), 4);
    }

    private int ink(String middle, boolean decorated) throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setText("X");
            box.setAnchor(new Rectangle2D.Double(100, 50, 400, 400));
            box.setVerticalAlignment(VerticalAlignment.TOP);
            HSLFTextRun breaks = box.appendText(middle, false);
            breaks.setUnderlined(decorated);
            breaks.setStrikethrough(decorated);
            HSLFTextRun last = box.appendText("X", false);
            last.setUnderlined(false);
            last.setStrikethrough(false);
            for (HSLFTextParagraph p : box.getTextParagraphs()) {
                for (HSLFTextRun r : p.getTextRuns()) {
                    r.setFontSize(20.0);
                    r.setFontColor(Color.BLACK);
                }
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("decorated.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("decorated.pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            int dark = 0;
            for (int y = 50; y < 450; y++) {
                for (int x = 100; x < 500; x++) {
                    dark += (img.getRGB(x, y) & 0xFF) < 128 ? 1 : 0;
                }
            }
            return dark;
        }
    }
}
