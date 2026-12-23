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

/** Each level keeps every grid a stricter level keeps; the levels differ only at the edges. */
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
    void proseSplitAtItsGuttersIsLeftOutByStrictAndBalancedButNotLenient() throws IOException {
        String[][] prose = new String[16][];
        for (int r = 0; r < prose.length; r++) {
            prose[r] = new String[] {"The contractor shall provide " + r, "written notice to the officer",
                    "before any work begins on site"};
        }
        Draw page = cs -> grid(cs, 90, new float[] {40, 220, 400, 580}, prose);
        assertTrue(csv(TableFilter.LENIENT, page).contains("before any work begins on site"), "sixteen rows pass");
        assertFalse(csv(TableFilter.BALANCED, page).contains("written notice"), "under twenty rows of prose");
        assertFalse(csv(TableFilter.STRICT, page).contains("written notice"), "strict is never looser");
    }

    @Test
    void figuresGroupedWithAnApostropheOrASpaceCountAsNumbers() throws IOException {
        Draw page = cs -> grid(cs, 90, new String[][] {{"Name", "Region", "Amount"}, {"Alpha", "North", "1'200"},
                {"Beta", "South", "3 400"}});
        String balanced = csv(TableFilter.BALANCED, page);
        assertTrue(balanced.contains("Beta,South"), balanced);
    }

    @Test
    void figuresWithAUnitCountAsNumbers() throws IOException {
        Draw page = cs -> grid(cs, 90, new String[][] {{"Item", "Grade", "Weight"}, {"Crate", "Pine", "12 kg"},
                {"Pallet", "Oak", "30 kg"}});
        String balanced = csv(TableFilter.BALANCED, page);
        assertTrue(balanced.contains("Pallet,Oak"), balanced);
    }

    @Test
    void figuresWithACurrencyCodeASpacedPercentOrAnUppercaseUnitCountAsNumbers() throws IOException {
        String[][][] tables = {
                {{"Name", "Region", "Amount"}, {"Alpha", "North", "CHF 1,200"}, {"Beta", "South", "CHF 3,400"}},
                {{"Name", "Region", "Rate"}, {"Alpha", "North", "12 %"}, {"Beta", "South", "30 %"}},
                {{"Item", "Grade", "Power"}, {"Motor", "Small", "12 MW"}, {"Pump", "Large", "30 MW"}}};
        for (String[][] rows : tables) {
            String balanced = csv(TableFilter.BALANCED, cs -> grid(cs, 90, rows));
            assertTrue(balanced.contains(rows[2][0] + "," + rows[2][1]), balanced);
        }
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
        assertFalse(csv(TableFilter.STRICT, chart).contains("Epsilon"), "strict is never looser");
        assertTrue(csv(TableFilter.LENIENT, chart).contains("Epsilon,35"), "lenient keeps a chart's labels");
        String cells = csv(TableFilter.BALANCED, shaded);
        assertTrue(cells.contains("Epsilon,35"), "cell shading repeats one size per column: " + cells);
    }

    @Test
    void aHeaderRowShadedCellByCellIsNotABarChart() throws IOException {
        assertKeptEverywhere(cs -> shadeRow(cs, 0));
    }

    @Test
    void aShadedHeaderAndTotalsRowAreNotABarChart() throws IOException {
        assertKeptEverywhere(cs -> {
            shadeRow(cs, 0);
            shadeRow(cs, INVOICE.length - 1);
        });
    }

    @Test
    void aFewHighlightedCellsAreNotABarChart() throws IOException {
        assertKeptEverywhere(cs -> {
            fill(cs, INVOICE_X[0], 90 + 18, INVOICE_X[1] - INVOICE_X[0], 18);
            fill(cs, INVOICE_X[2], 90 + 2 * 18, INVOICE_X[3] - INVOICE_X[2], 18);
            fill(cs, INVOICE_X[4], 90 + 3 * 18, INVOICE_X[5] - INVOICE_X[4], 18);
        });
    }

    @Test
    void shadingBehindTheTextInsideShadedCellsIsNotABarChart() throws IOException {
        assertKeptEverywhere(cs -> {
            for (int r = 0; r < INVOICE.length; r++) {
                shadeRow(cs, r);
            }
            for (int c = 0; c + 1 < INVOICE_X.length; c++) {
                fill(cs, INVOICE_X[c], 90 + 4, INVOICE_X[c + 1] - INVOICE_X[c], 10);
            }
        });
    }

    @Test
    void anUnruledTableWithAShadedHeaderAndStripesIsNotABarChart() throws IOException {
        Draw page = cs -> {
            for (int row : new int[] {0, 2, 4}) {
                float top = 89.5f + row * 20;
                shadeUnruledHeader(cs, new float[] {top, top, top});
            }
            regionRows(cs);
        };
        for (TableFilter filter : TableFilter.values()) {
            String out = csv(filter, page);
            assertTrue(out.contains("West,\"4,100\",\"16,400.00\""), filter + ": " + out);
        }
    }

    @Test
    void statusChipsInAStripedRuledTableAreNotABarChart() throws IOException {
        float[] chips = {30, 42, 55};
        assertKeptEverywhere(cs -> {
            for (int r = 0; r < INVOICE.length; r += 2) {
                shadeRow(cs, r);
            }
            for (int i = 0; i < chips.length; i++) {
                fill(cs, INVOICE_X[1] + 4, 90 + (i + 1) * 18 + 4, chips[i], 10);
            }
        });
    }

    @Test
    void barsDrawnInsideARuledGridAreStillABarChart() throws IOException {
        float[] x = {60, 140, 400};
        String[][] rows = new String[LABELS.length][];
        for (int i = 0; i < rows.length; i++) {
            rows[i] = new String[] {LABELS[i], VALUES[i]};
        }
        float[] bars = {40, 95, 120, 70, 110};
        Draw chart = cs -> {
            for (int i = 0; i < bars.length; i++) {
                fill(cs, x[1] + 20, 90 + i * 18 + 4, bars[i], 10);
            }
            grid(cs, 90, x, rows);
        };
        assertTrue(csv(TableFilter.BALANCED, cs -> grid(cs, 90, x, rows)).contains("Epsilon,35"),
                "the grid alone is a table");
        String out = csv(TableFilter.BALANCED, chart);
        assertFalse(out.contains("Epsilon"), "bars stop short of the cell edges: " + out);
    }

    @Test
    void anUnruledHeaderBandWithOneWideColumnIsStillOneBand() throws IOException {
        String[][] rows = {{"Description", "Qty", "Unit", "Total"},
                {"Managed network switch, 48 ports, rack kit", "2", "410.00", "820.00"},
                {"Wireless access point, ceiling mount, PoE", "6", "180.00", "1080.00"},
                {"Uninterruptible power supply, 1500 VA unit", "1", "520.00", "520.00"},
                {"Patch cables, category 6, two metre lengths", "40", "3.50", "140.00"},
                {"Rack shelf, cantilever, two unit, steel black", "3", "45.00", "135.00"}};
        float[] x = {60, 300, 380, 450};
        float[][] header = {{56, 230}, {290, 66}, {370, 64}, {440, 60}};
        Draw page = cs -> {
            for (float[] h : header) {
                fill(cs, h[0], 89.5f, h[1], 16);
            }
            for (int r = 0; r < rows.length; r++) {
                for (int c = 0; c < x.length; c++) {
                    text(cs, rows[r][c], x[c], 100 + r * 20);
                }
            }
        };
        for (TableFilter filter : TableFilter.values()) {
            String out = csv(filter, page);
            assertTrue(out.contains("Patch cables"), filter + ": " + out);
        }
    }

    @Test
    void anUnruledHeaderBandOffByAFractionOfAPointIsStillOneBand() throws IOException {
        Draw page = cs -> {
            shadeUnruledHeader(cs, new float[] {90.56f, 90.66f, 90.56f});
            regionRows(cs);
        };
        for (TableFilter filter : TableFilter.values()) {
            String out = csv(filter, page);
            assertTrue(out.contains("West,\"4,100\",\"16,400.00\""), filter + ": " + out);
        }
    }

    @Test
    void anUnruledHeaderBandKeepsItsTableBesideAHighlightedCell() throws IOException {
        Draw page = cs -> {
            shadeUnruledHeader(cs, new float[] {89.5f, 89.5f, 89.5f});
            fill(cs, 196, 89.5f + 3 * 20, 110, 16);
            regionRows(cs);
        };
        for (TableFilter filter : TableFilter.values()) {
            String out = csv(filter, page);
            assertTrue(out.contains("West,\"4,100\",\"16,400.00\""), filter + ": " + out);
        }
    }

    @Test
    void aBackgroundBehindTheTableDoesNotBreakTheHeaderBand() throws IOException {
        Draw page = cs -> {
            cs.setNonStrokingColor(0.96f);
            cs.addRect(50, H - 85 - 130, 360, 130);
            cs.fill();
            cs.setNonStrokingColor(0f);
            shadeUnruledHeader(cs, new float[] {89.5f, 89.5f, 89.5f});
            regionRows(cs);
        };
        for (TableFilter filter : TableFilter.values()) {
            String out = csv(filter, page);
            assertTrue(out.contains("West,\"4,100\",\"16,400.00\""), filter + ": " + out);
        }
    }

    @Test
    void barsSharingOneTopInABodyRowAreNotAHeaderBand() throws IOException {
        Draw page = cs -> {
            float top = 89.5f + 2 * 20;
            fill(cs, 60, top, 20, 16);
            fill(cs, 90, top, 35, 16);
            fill(cs, 135, top, 50, 16);
            fill(cs, 195, top, 70, 16);
            regionRows(cs);
        };
        String out = csv(TableFilter.BALANCED, page);
        assertFalse(out.contains("West"), "bars of different lengths in a body row: " + out);
    }

    @Test
    void barsAlongTheTopThatDoNotMatchTheColumnsAreNotAHeaderBand() throws IOException {
        Draw page = cs -> {
            fill(cs, 62, 90.5f, 30, 16);
            fill(cs, 100, 90.5f, 40, 16);
            fill(cs, 210, 90.5f, 60, 16);
            regionRows(cs);
        };
        String out = csv(TableFilter.BALANCED, page);
        assertFalse(out.contains("West"), "two bars sit in the first column: " + out);
    }

    private static final String[][] REGIONS = {{"Region", "Units", "Revenue"}, {"North", "1,200", "4,800.00"},
            {"South", "3,400", "13,600.00"}, {"East", "2,900", "11,600.00"}, {"West", "4,100", "16,400.00"},
            {"Central", "1,700", "6,800.00"}};

    private static final float[] REGION_X = {60, 200, 330};

    /** An unruled table, one row every 20 points from a baseline 100 points down. */
    private static void regionRows(PDPageContentStream cs) throws IOException {
        for (int r = 0; r < REGIONS.length; r++) {
            for (int c = 0; c < REGION_X.length; c++) {
                text(cs, REGIONS[r][c], REGION_X[c], 100 + r * 20);
            }
        }
    }

    /** One fill per column behind the header text, each at its own top. */
    private static void shadeUnruledHeader(PDPageContentStream cs, float[] tops) throws IOException {
        float[] x = {56, 196, 326};
        float[] w = {120, 110, 70};
        for (int c = 0; c < x.length; c++) {
            fill(cs, x[c], tops[c], w[c], 16);
        }
    }

    private static final float[] INVOICE_X = {40, 170, 260, 370, 410, 480, 560};

    private static final String[][] INVOICE = {{"Type", "Brand", "Model", "Qty", "Unit", "Total"},
            {"LAPTOP", "DELL", "PRO 16", "5", "920.00", "4600.00"},
            {"BAG", "SWISS PEAK", "BAG BPM", "7", "36.00", "252.00"},
            {"PHONE", "SAMSUNG", "A36 5G", "11", "220.00", "2420.00"},
            {"SCREEN", "DELL", "P2425H", "3", "140.00", "420.00"},
            {"TOTAL", "", "", "26", "", "7692.00"}};

    /** One fill per cell of an invoice row, each as wide as its column. */
    private static void shadeRow(PDPageContentStream cs, int row) throws IOException {
        for (int c = 0; c + 1 < INVOICE_X.length; c++) {
            fill(cs, INVOICE_X[c], 90 + row * 18, INVOICE_X[c + 1] - INVOICE_X[c], 18);
        }
    }

    private static void assertKeptEverywhere(Draw shading) throws IOException {
        Draw page = cs -> {
            shading.on(cs);
            grid(cs, 90, INVOICE_X, INVOICE);
        };
        for (TableFilter filter : TableFilter.values()) {
            String out = csv(filter, page);
            assertTrue(out.contains("SCREEN,DELL,P2425H,3,140.00,420.00"), filter + ": " + out);
        }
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
    void aTitleBoxLeftOutAboveATablesTailDoesNotCostTheTail() throws IOException {
        String[][] first = new String[20][];
        first[0] = TASKS[0];
        for (int r = 1; r < first.length; r++) {
            first[r] = new String[] {"2." + r, "Item " + r, String.valueOf(r + 3)};
        }
        Draw titled = cs -> {
            grid(cs, 40, new float[] {60, 200, 360}, new String[][] {{"Annex", "Schedule"}, {"Part", "Two"}});
            grid(cs, 120, new String[][] {{"3.1", "Crating", "5"}, {"3.2", "Loading", "9"}});
        };
        String both = csv(TableFilter.BALANCED, cs -> grid(cs, 300, first), titled);
        assertFalse(both.contains("Annex"), "the title box is no table: " + both);
        assertTrue(both.contains("3.2,Loading,9"), "the rows under it continue the table: " + both);
    }

    @Test
    void aTableKeptAboveATablesTailDoesNotCostTheTail() throws IOException {
        String[][] first = new String[20][];
        first[0] = TASKS[0];
        for (int r = 1; r < first.length; r++) {
            first[r] = new String[] {"2." + r, "Item " + r, String.valueOf(r + 3)};
        }
        Draw priced = cs -> {
            grid(cs, 40, new float[] {60, 180, 300, 420},
                    new String[][] {{"Basic", "Standard", "Premium"}, {"4,800", "6,200", "7,900"}});
            grid(cs, 120, new String[][] {{"3.1", "Crating", "5"}, {"3.2", "Loading", "9"}});
        };
        String both = csv(TableFilter.BALANCED, cs -> grid(cs, 300, first), priced);
        assertTrue(both.contains("4,800"), "the price line is kept: " + both);
        assertTrue(both.contains("3.2,Loading,9"), "the rows under it continue the table: " + both);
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
        grid(cs, top, new float[] {60, 120, 300, 360}, rows);
    }

    /** A ruled grid whose column edges are {@code x}, one column fewer than edges. */
    private static void grid(PDPageContentStream cs, float top, float[] x, String[][] rows) throws IOException {
        int cols = x.length - 1;
        float row = 18;
        cs.setLineWidth(0.75f);
        cs.addRect(x[0], H - top - rows.length * row, x[cols] - x[0], rows.length * row);
        for (int r = 1; r < rows.length; r++) {
            cs.moveTo(x[0], H - top - r * row);
            cs.lineTo(x[cols], H - top - r * row);
        }
        for (int c = 1; c < cols; c++) {
            cs.moveTo(x[c], H - top);
            cs.lineTo(x[c], H - top - rows.length * row);
        }
        cs.stroke();
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < cols; c++) {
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
