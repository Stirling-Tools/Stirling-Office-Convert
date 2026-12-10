package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import stirling.software.officeconvert.PdfToXlsx.TableFilter;

/** Each table filter keeps what the one below it keeps, and a little more or less at the edges. */
class TableFilterTest {

    private static final PDFont FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final float H = 842;

    private static final String[][] TASKS = {{"Ref", "Task", "Hours"}, {"1.1", "Survey", "8"}, {"1.2", "Packing", "12"}};

    @Test
    void balancedIsTheDefault() {
        assertEquals(TableFilter.BALANCED, PdfToXlsx.Options.defaults().tableFilter());
        assertEquals(TableFilter.BALANCED, OfficeConvert.Settings.defaults().tableFilter());
        assertEquals(TableFilter.BALANCED, PdfToXlsx.Options.defaults().withTableFilter(null).tableFilter());
    }

    @Test
    void strictLeavesOutAPriceLineThatBalancedKeeps() throws IOException {
        Draw page = cs -> {
            grid(cs, 90, TASKS);
            text(cs, "Basic", 380, 100);
            text(cs, "Standard", 440, 100);
            text(cs, "Premium", 510, 100);
            text(cs, "4,800.00", 380, 130);
            text(cs, "6,200.00", 440, 130);
            text(cs, "7,900.00", 510, 130);
        };
        String balanced = csv(page, TableFilter.BALANCED);
        assertTrue(balanced.contains("Basic,Standard,Premium"), balanced);
        String strict = csv(page, TableFilter.STRICT);
        assertFalse(strict.contains("Basic"), strict);
        assertTrue(strict.contains("1.2,Packing,12"), "the ruled table stays: " + strict);
    }

    @Test
    void lenientKeepsATwoLineBlockOfFiguresThatBalancedLeavesOut() throws IOException {
        Draw page = cs -> {
            grid(cs, 90, TASKS);
            text(cs, "North", 60, 220);
            text(cs, "1,200", 200, 220);
            text(cs, "3,400", 300, 220);
            text(cs, "South", 60, 235);
            text(cs, "5,600", 200, 235);
            text(cs, "7,800", 300, 235);
        };
        String lenient = csv(page, TableFilter.LENIENT);
        assertTrue(lenient.contains("South,\"5,600\",\"7,800\""), lenient);
        String balanced = csv(page, TableFilter.BALANCED);
        assertFalse(balanced.contains("South"), balanced);
        assertTrue(balanced.contains("1.2,Packing,12"), "the ruled table stays: " + balanced);
    }

    private interface Draw {
        void on(PDPageContentStream cs) throws IOException;
    }

    private static String csv(Draw draw, TableFilter filter) throws IOException {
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
            PdfToXlsx.convert(doc, out,
                    PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.CSV).withTableFilter(filter));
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
