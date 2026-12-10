package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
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

    private static final String[] LABELS = {"Alpha", "Beta", "Gamma", "Delta", "Epsilon"};
    private static final String[] VALUES = {"12", "27", "43", "20", "35"};

    private static final Draw PRICE_LINE = cs -> {
        grid(cs, 90, TASKS);
        text(cs, "Basic", 380, 100);
        text(cs, "Standard", 440, 100);
        text(cs, "Premium", 510, 100);
        text(cs, "4,800.00", 380, 130);
        text(cs, "6,200.00", 440, 130);
        text(cs, "7,900.00", 510, 130);
    };

    @Test
    void balancedIsTheDefault() {
        assertEquals(TableFilter.BALANCED, PdfToXlsx.Options.defaults().tableFilter());
        assertEquals(TableFilter.BALANCED, OfficeConvert.Settings.defaults().tableFilter());
        assertEquals(TableFilter.BALANCED, PdfToXlsx.Options.defaults().withTableFilter(null).tableFilter());
    }

    @Test
    void strictLeavesOutAPriceLineThatBalancedKeeps() throws IOException {
        String balanced = csv(TableFilter.BALANCED, PRICE_LINE);
        assertTrue(balanced.contains("Basic,Standard,Premium"), balanced);
        String strict = csv(TableFilter.STRICT, PRICE_LINE);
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
        String lenient = csv(TableFilter.LENIENT, page);
        assertTrue(lenient.contains("South,\"5,600\",\"7,800\""), lenient);
        String balanced = csv(TableFilter.BALANCED, page);
        assertFalse(balanced.contains("South"), balanced);
        assertTrue(balanced.contains("1.2,Packing,12"), "the ruled table stays: " + balanced);
    }

    @Test
    void theLabelsOfABarChartAreLeftOutButAShadedTableIsKept() throws IOException {
        float[] bars = {40, 95, 120, 70, 110};
        Draw plain = cs -> labelledRows(cs);
        Draw chart = cs -> {
            for (int i = 0; i < bars.length; i++) {
                fill(cs, 130, 291 + i * 20, bars[i], 10);
            }
            labelledRows(cs);
        };
        Draw shaded = cs -> {
            for (int i = 0; i < LABELS.length; i++) {
                fill(cs, 56, 288 + i * 20, 60, 14);
                fill(cs, 326, 288 + i * 20, 30, 14);
            }
            labelledRows(cs);
        };
        assertTrue(csv(TableFilter.BALANCED, plain).contains("Epsilon,35"), "the rows alone read as a table");
        String labels = csv(TableFilter.BALANCED, chart);
        assertFalse(labels.contains("Epsilon"), "bars of different lengths under the labels: " + labels);
        String cells = csv(TableFilter.BALANCED, shaded);
        assertTrue(cells.contains("Epsilon,35"), "cell shading repeats one size per column: " + cells);
    }

    @Test
    void aTableEndingWithTwoRowsOnTheNextPageKeepsThem() throws IOException {
        String[][] first = new String[20][];
        first[0] = TASKS[0];
        for (int r = 1; r < first.length; r++) {
            first[r] = new String[] {"2." + r, "Item " + r, String.valueOf(r + 3)};
        }
        Draw tail = cs -> grid(cs, 60, new String[][] {{"3.1", "Crating", "5"}, {"3.2", "Loading", "9"}});
        assertFalse(csv(TableFilter.BALANCED, tail).contains("Loading"), "two rows alone are not a table");
        String both = csv(TableFilter.BALANCED, cs -> grid(cs, 300, first), tail);
        assertTrue(both.contains("2.19,Item 19,22"), both);
        assertTrue(both.contains("3.2,Loading,9"), "the next page's rows continue the table: " + both);
    }

    @Test
    void settingsCarryTheFilterToTheOutput() throws IOException {
        byte[] pdf = pdf(PRICE_LINE);
        String balanced = officeConvertCsv(pdf, OfficeConvert.Settings.defaults());
        assertTrue(balanced.contains("Basic,Standard,Premium"), balanced);
        String strict = officeConvertCsv(pdf, OfficeConvert.Settings.defaults().tableFilter(TableFilter.STRICT));
        assertFalse(strict.contains("Basic"), strict);
    }

    @Test
    void aSheetPerPageKeepsEveryLineWhateverTheFilter() throws IOException {
        Draw page = cs -> grid(cs, 90, new String[][] {{"Office", "City", "State"}, {"Field", "Denver", "CO"}});
        assertFalse(csv(TableFilter.STRICT, page).contains("Denver"), "a two-row grid of words is no table");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf(page))) {
            PdfToXlsx.convert(doc, out, PdfToXlsx.Options.defaults().withSheets(PdfToXlsx.Sheets.PAGE)
                    .withTableFilter(TableFilter.STRICT));
        }
        String strings = zipEntry(out.toByteArray(), "xl/sharedStrings.xml");
        assertTrue(strings.contains("Denver"), strings);
    }

    private interface Draw {
        void on(PDPageContentStream cs) throws IOException;
    }

    private static void labelledRows(PDPageContentStream cs) throws IOException {
        for (int i = 0; i < LABELS.length; i++) {
            text(cs, LABELS[i], 60, 300 + i * 20);
            text(cs, VALUES[i], 330, 300 + i * 20);
        }
    }

    private static byte[] pdf(Draw... pages) throws IOException {
        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        try (PDDocument doc = new PDDocument()) {
            for (Draw draw : pages) {
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    draw.on(cs);
                }
            }
            doc.save(pdf);
        }
        return pdf.toByteArray();
    }

    private static String csv(TableFilter filter, Draw... pages) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf(pages))) {
            PdfToXlsx.convert(doc, out,
                    PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.CSV).withTableFilter(filter));
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String officeConvertCsv(byte[] pdf, OfficeConvert.Settings settings) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            OfficeConvert.convert(doc, out, OfficeConvert.Format.CSV, settings);
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String zipEntry(byte[] zip, String name) throws IOException {
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (e.getName().equals(name)) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        return "";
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

    /** A light grey rectangle whose top edge is {@code top} points from the top of the page. */
    private static void fill(PDPageContentStream cs, float x, float top, float w, float h) throws IOException {
        cs.setNonStrokingColor(0.85f);
        cs.addRect(x, H - top - h, w, h);
        cs.fill();
        cs.setNonStrokingColor(0f);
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
