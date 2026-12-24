package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.util.Matrix;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TickBoxInTableTest {

    private static final PDType1Font FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final float RULE = 0.48f;
    private static final float[] COLS = {70.8f, 354f, 468f, 523.92f};
    private static final float[] ROWS = {675f, 647.16f, 619.32f, 591.48f};
    private static final String[][] LABELS = {
        {"Account holder", "Reference number", "Private"},
        {"Street address", "Postcode and town", ""},
        {"Contact person", "Telephone", ""},
    };

    private static final String BOX = "<a:ext cx=\"2159\\d\\d\" cy=\"2159\\d\\d\"/>";

    @TempDir Path dir;

    @Test
    void aTickBoxInACellDoesNotSplitTheTableGrid() throws Exception {
        Path pdf = makePdf();
        Path docx = dir.resolve("form.docx");
        PdfToDocx.convert(pdf, docx, PdfToDocx.Options.defaults());
        String xml;
        try (ZipFile zip = new ZipFile(docx.toFile())) {
            xml = new String(zip.getInputStream(zip.getEntry("word/document.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
        Matcher grid = Pattern.compile("<w:tblGrid>(.*?)</w:tblGrid>").matcher(xml);
        assertTrue(grid.find(), xml);
        assertEquals(COLS.length - 1, count(grid.group(1), "<w:gridCol "), grid.group(1));
        assertEquals(ROWS.length - 1, count(xml, "<w:tr[ >]"), xml);
        assertEquals(1, count(xml, BOX), xml);
    }

    @Test
    void aTickBoxInASlideTableCellIsDrawnAsABoxNotAGridColumn() throws Exception {
        Path pdf = makePdf();
        Path pptx = dir.resolve("form.pptx");
        PdfToPptx.convert(pdf, pptx, PdfToPptx.Options.defaults());
        String xml;
        try (ZipFile zip = new ZipFile(pptx.toFile())) {
            xml = new String(zip.getInputStream(zip.getEntry("ppt/slides/slide1.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
        Matcher grid = Pattern.compile("<a:tblGrid>(.*?)</a:tblGrid>").matcher(xml);
        assertTrue(grid.find(), xml);
        assertEquals(COLS.length - 1, count(grid.group(1), "<a:gridCol "), grid.group(1));
        assertEquals(1, count(xml, BOX), xml);
    }

    @Test
    void aTickBoxWithMixedSideColoursKeepsEachSideColour() throws Exception {
        Path pdf = makePdf(true);
        Path docx = dir.resolve("mixed.docx");
        PdfToDocx.convert(pdf, docx, PdfToDocx.Options.defaults());
        String xml;
        try (ZipFile zip = new ZipFile(docx.toFile())) {
            xml = new String(zip.getInputStream(zip.getEntry("word/document.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
        assertEquals(0, count(xml, BOX), xml);
        assertEquals(1, count(xml, "<a:srgbClr val=\"FF0000\"/>"), xml);
    }

    @Test
    void aTickBoxInAShadedTableIsDrawnOverTheShading() throws Exception {
        Path pdf = makePdf(false, 0.95f);
        Path docx = dir.resolve("shaded.docx");
        PdfToDocx.convert(pdf, docx, PdfToDocx.Options.defaults());
        String word;
        try (ZipFile zip = new ZipFile(docx.toFile())) {
            word = new String(zip.getInputStream(zip.getEntry("word/document.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(word.contains("w:fill=\"F2F2F2\""), word);
        assertEquals(1, count(word, "<wp:anchor [^>]*behindDoc=\"0\"[^>]*>(?:(?!</wp:anchor>).)*?" + BOX), word);

        Path pptx = dir.resolve("shaded.pptx");
        PdfToPptx.convert(pdf, pptx, PdfToPptx.Options.defaults());
        String slide;
        try (ZipFile zip = new ZipFile(pptx.toFile())) {
            slide = new String(zip.getInputStream(zip.getEntry("ppt/slides/slide1.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
        Matcher box = Pattern.compile(BOX).matcher(slide);
        assertTrue(box.find(), slide);
        assertTrue(box.start() > slide.indexOf("</p:graphicFrame>"), "the shaded table covers the tick box");
    }

    private static int count(String xml, String regex) {
        Matcher m = Pattern.compile(regex).matcher(xml);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }

    private Path makePdf() throws IOException {
        return makePdf(false);
    }

    private Path makePdf(boolean mixed) throws IOException {
        return makePdf(mixed, 1f);
    }

    private Path makePdf(boolean mixed, float shade) throws IOException {
        Path pdf = dir.resolve(mixed ? "mixed.pdf" : shade < 1 ? "shaded.pdf" : "form.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 14);
                cs.newLineAtOffset(COLS[0], 720);
                cs.showText("Payment details");
                cs.endText();
                if (shade < 1) {
                    cs.setNonStrokingColor(shade);
                    cs.addRect(COLS[0], ROWS[ROWS.length - 1], COLS[COLS.length - 1] - COLS[0],
                            ROWS[0] - ROWS[ROWS.length - 1]);
                    cs.fill();
                    cs.setNonStrokingColor(0f);
                }
                for (int r = 0; r < LABELS.length; r++) {
                    for (int c = 0; c < LABELS[r].length; c++) {
                        if (LABELS[r][c].isEmpty()) {
                            continue;
                        }
                        cs.beginText();
                        cs.setFont(FONT, 8);
                        cs.newLineAtOffset(COLS[c] + 5, ROWS[r] - 8.5f);
                        cs.showText(LABELS[r][c]);
                        cs.endText();
                    }
                }
                cs.setNonStrokingColor(0f);
                for (float y : ROWS) {
                    cs.addRect(COLS[0], y, COLS[COLS.length - 1] - COLS[0] + RULE, RULE);
                    cs.fill();
                }
                for (float x : COLS) {
                    cs.addRect(x, ROWS[ROWS.length - 1], RULE, ROWS[0] - ROWS[ROWS.length - 1]);
                    cs.fill();
                }
                cs.saveGraphicsState();
                cs.setLineWidth(1f);
                cs.transform(new Matrix(1, 0, 0, 1, COLS[2] + 4.6f, ROWS[1]));
                if (mixed) {
                    float[][] sides = {{0, 17f, 17f, 17f}, {17f, 17f, 17f, 0}, {17f, 0, 0, 0}, {0, 0, 0, 17f}};
                    for (int k = 0; k < sides.length; k++) {
                        cs.setStrokingColor(k == 0 ? 1f : 0f, 0f, 0f);
                        cs.moveTo(sides[k][0], sides[k][1]);
                        cs.lineTo(sides[k][2], sides[k][3]);
                        cs.stroke();
                    }
                } else {
                    cs.moveTo(0, 0);
                    cs.lineTo(17f, 0);
                    cs.lineTo(17f, 17f);
                    cs.lineTo(0, 17f);
                    cs.closePath();
                    cs.stroke();
                }
                cs.restoreGraphicsState();
                if (shade < 1) {
                    // Painted last, so the table sits above everything drawn before its final cell text.
                    cs.beginText();
                    cs.setFont(FONT, 8);
                    cs.newLineAtOffset(COLS[2] + 5, ROWS[2] - 8.5f);
                    cs.showText("Yes");
                    cs.endText();
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }
}
