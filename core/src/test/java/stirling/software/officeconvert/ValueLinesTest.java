package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

/**
 * Tables-only output keeps lines outside every table that hold two or more separate values, and
 * still leaves out titles and prose.
 */
class ValueLinesTest {

    private static final PDFont FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final float H = 842;

    @Test
    void valuesBesideATableAreKept() throws IOException {
        String csv = csv(cs -> {
            text(cs, "Quote for office move", 60, 60);
            grid(cs, 90, new String[][] {{"Ref", "Task", "Hours"}, {"1.1", "Survey", "8"}, {"1.2", "Packing", "12"}});
            text(cs, "Basic", 380, 100);
            text(cs, "Standard", 440, 100);
            text(cs, "Premium", 510, 100);
            text(cs, "4,800.00", 380, 130);
            text(cs, "6,200.00", 440, 130);
            text(cs, "7,900.00", 510, 130);
        });
        assertTrue(csv.contains("Basic,Standard,Premium"), csv);
        assertTrue(csv.contains("\"4,800.00\",\"6,200.00\",\"7,900.00\""), csv);
        assertTrue(csv.contains("1.2,Packing,12"), csv);
        assertFalse(csv.contains("Quote for office move"), "a title is one run of words: " + csv);
    }

    @Test
    void proseAndSingleValuesAreNotKept() throws IOException {
        String csv = csv(cs -> {
            grid(cs, 90, new String[][] {{"Ref", "Task", "Hours"}, {"1.1", "Survey", "8"}, {"1.2", "Packing", "12"}});
            text(cs, "Prices are valid for thirty days from the date of this quote.", 60, 200);
            text(cs, "22,600.00", 60, 230);
        });
        assertEquals(List.of("Ref,Task,Hours", "1.1,Survey,8", "1.2,Packing,12"), csv.lines().toList());
    }

    @Test
    void aContentsLineWithATabBeforeItsTitleIsNotKept() throws IOException {
        String csv = csv(cs -> {
            grid(cs, 90, new String[][] {{"Ref", "Task", "Hours"}, {"1.1", "Survey", "8"}, {"1.2", "Packing", "12"}});
            String[] titles = {"Introduction", "Structure", "Mathematics", "Lists"};
            for (int r = 0; r < titles.length; r++) {
                float y = 200 + r * 14;
                text(cs, String.valueOf(r + 1), 72, y);
                text(cs, titles[r], 110, y);
                for (float x = 200; x < 480; x += 12) {
                    text(cs, ".", x, y);
                }
                text(cs, String.valueOf(r + 2), 500, y);
            }
        });
        assertEquals(List.of("Ref,Task,Hours", "1.1,Survey,8", "1.2,Packing,12"), csv.lines().toList());
    }

    @Test
    void aWideValueDoesNotPullTwoValuesOfAnotherLineIntoOneColumn() throws IOException {
        String csv = csv(cs -> {
            grid(cs, 90, new String[][] {{"Ref", "Task", "Hours"}, {"1.1", "Survey", "8"}, {"1.2", "Packing", "12"}});
            text(cs, "Alpha", 60, 200);
            text(cs, "Beta", 200, 200);
            text(cs, "Removal of all office furniture and crates", 60, 215);
            text(cs, "Gamma", 360, 215);
            text(cs, "12", 60, 230);
            text(cs, "30", 360, 230);
        });
        assertTrue(csv.contains("Alpha,Beta"), csv);
        assertTrue(csv.contains("Gamma"), csv);
    }

    private interface Draw {
        void on(PDPageContentStream cs) throws IOException;
    }

    private static String csv(Draw draw) throws IOException {
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                draw.on(cs);
            }
            doc.save(pdf);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf.toByteArray())) {
            PdfToXlsx.convert(doc, out, PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.CSV));
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static void grid(PDPageContentStream cs, float top, String[][] rows) throws IOException {
        float[] x = {60, 120, 300, 360};
        float row = 18;
        cs.setLineWidth(0.75f);
        cs.addRect(x[0], H - top - rows.length * row, x[3] - x[0], rows.length * row);
        for (int r = 1; r < rows.length; r++) {
            cs.moveTo(x[0], H - top - r * row);
            cs.lineTo(x[3], H - top - r * row);
        }
        for (int c = 1; c < 3; c++) {
            cs.moveTo(x[c], H - top);
            cs.lineTo(x[c], H - top - rows.length * row);
        }
        cs.stroke();
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < 3; c++) {
                text(cs, rows[r][c], x[c] + 4, top + r * row + 12);
            }
        }
    }

    /** Text whose baseline is {@code y} points from the top of the page. */
    private static void text(PDPageContentStream cs, String s, float x, float y) throws IOException {
        cs.beginText();
        cs.setFont(FONT, 10);
        cs.newLineAtOffset(x, H - y);
        cs.showText(s);
        cs.endText();
    }
}
