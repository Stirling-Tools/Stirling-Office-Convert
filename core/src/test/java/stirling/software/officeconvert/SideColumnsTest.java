package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipFile;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A quote whose option prices are boxed separately beside a stack of section tables, each price
 * box one tall cell over a group of sections. Tables-only output must keep those prices as
 * columns of the table; layouts that only resemble it must come out as they did before.
 */
class SideColumnsTest {

    private static final PDFont REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDFont BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final float LEFT = 70;
    private static final float[] TABLE_EDGES = {LEFT, 100, 467, 512};
    private static final float[][] OPTIONS = {{517, 571}, {575, 629}, {634, 688}};
    private static final float[][] TOUCHING = {{513, 567}, {571, 625}, {630, 684}};
    private static final float ROW = 12.6f;

    @TempDir Path dir;

    @Test
    void pricesBoxedBesideTheSectionsBecomeColumns() throws IOException {
        String csv = csv(quote(true));
        assertEquals(List.of(
                "Phase 1: Discovery,,,Basic,Standard,Premium",
                "Ref,,Hours,\"4,800.00\",\"6,200.00\",\"7,900.00\"",
                "1.1,Discovery workshop,8,,,",
                "1.2,Document audit,16,,,",
                "Phase 2: Design,,,,,",
                "Ref,,Hours,,,",
                "2.1,Solution architecture,12,,,",
                "2.2,Workflow design,10,,,",
                "Phase 3: Build,,,Basic,Standard,Premium",
                "Ref,,Hours,\"6,300.00\",\"8,100.00\",\"9,700.00\"",
                "3.1,Server install,14,,,",
                "3.2,Template build,20,,,"), csv.lines().toList());
    }

    @Test
    void aPriceBoxIsOneMergedCellOverTheSectionsItCovers() throws IOException {
        Path xlsx = dir.resolve("quote.xlsx");
        PdfToXlsx.convert(quote(true), xlsx, PdfToXlsx.Options.defaults().withSheets(PdfToXlsx.Sheets.TABLE));
        String sheet;
        try (ZipFile zip = new ZipFile(xlsx.toFile())) {
            assertEquals(null, zip.getEntry("xl/worksheets/sheet2.xml"), "one sheet for the whole quote");
            sheet = new String(zip.getInputStream(zip.getEntry("xl/worksheets/sheet1.xml")).readAllBytes(),
                    StandardCharsets.UTF_8);
        }
        assertTrue(sheet.contains("<mergeCell ref=\"D2:D8\"/>"), sheet);
        assertTrue(sheet.contains("<mergeCell ref=\"D10:D12\"/>"), sheet);
    }

    @Test
    void anOptionColumnTouchingTheTablesComesOutTheSame() throws IOException {
        assertEquals(csv(quote(true)), csv(quote(true, TOUCHING)));
    }

    @Test
    void oneColumnOfMergedPriceBoxesIsKept() throws IOException {
        String csv = csv(quote(false, new float[][] {OPTIONS[0]}));
        assertEquals(List.of(
                "Phase 1: Discovery,,,",
                "Ref,,Hours,\"4,800.00\"",
                "1.1,Discovery workshop,8,",
                "1.2,Document audit,16,",
                "Phase 2: Design,,,",
                "Ref,,Hours,",
                "2.1,Solution architecture,12,",
                "2.2,Workflow design,10,",
                "Phase 3: Build,,,Basic",
                "Ref,,Hours,\"6,300.00\"",
                "3.1,Server install,14,",
                "3.2,Template build,20,"), csv.lines().toList());
    }

    @Test
    void tallBoxesOffTheRowLinesAreNotTaken() throws IOException {
        Path pdf = page(cs -> {
            table(cs, 100, new String[][] {{"Ref", "Task", "Hours"}, {"1", "Audit", "8"}, {"2", "Design", "12"},
                {"3", "Build", "20"}, {"4", "Test", "6"}, {"5", "Launch", "4"}});
            box(cs, 520, 106, 580, 140);
            text(cs, REGULAR, "Approved", 526, 123);
            box(cs, 520, 150, 580, 170);
            text(cs, REGULAR, "Signed", 526, 160);
        });
        assertEquals(List.of("Ref,Task,Hours", "1,Audit,8", "2,Design,12", "3,Build,20", "4,Test,6", "5,Launch,4"),
                csv(pdf).lines().toList());
    }

    @Test
    void openBandsBetweenBoxesStayOnTheirOwnRows() throws IOException {
        String csv = csv(quote(false));
        assertTrue(csv.lines().anyMatch(l -> l.equals("Phase 3: Build,,,Basic,Standard,Premium")), csv);
    }

    @Test
    void wordsBesideATableAreNotTakenIntoIt() throws IOException {
        Path pdf = page(cs -> {
            table(cs, 100, new String[][] {{"Ref", "Task", "Hours"}, {"1", "Audit", "8"}, {"2", "Design", "12"}});
            String[] side = {"Contact", "Ada Example", "Skills", "Scanning"};
            for (int i = 0; i < side.length; i++) {
                text(cs, REGULAR, side[i], 540, 100 + i * ROW + ROW / 2);
            }
        });
        String csv = csv(pdf);
        assertEquals(List.of("Ref,Task,Hours", "1,Audit,8", "2,Design,12"), csv.lines().toList());
    }

    @Test
    void oneLineOfValuesBesideATableIsNotEnough() throws IOException {
        Path pdf = page(cs -> {
            table(cs, 100, new String[][] {{"Ref", "Task", "Hours"}, {"1", "Audit", "8"}, {"2", "Design", "12"}});
            text(cs, REGULAR, "Net", 540, 100 + ROW * 1.5f);
            text(cs, REGULAR, "4,800.00", 600, 100 + ROW * 1.5f);
        });
        assertFalse(csv(pdf).contains("4,800.00"));
    }

    private String csv(Path pdf) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            PdfToXlsx.convert(doc, out, PdfToXlsx.Options.defaults().withFormat(PdfToXlsx.Format.CSV));
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private interface Draw {
        void on(PDPageContentStream cs) throws IOException;
    }

    private Path page(Draw draw) throws IOException {
        Path pdf = dir.resolve("page-" + System.nanoTime() + ".pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle(830, 520));
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                draw.on(cs);
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private Path quote(boolean headedFirst) throws IOException {
        return quote(headedFirst, OPTIONS);
    }

    /**
     * Three sections; the first two share one tall price box per option, the third has its own.
     * Each option column is boxed on its own at {@code options}, right of the section tables.
     * With {@code headedFirst} false the first band carries no option names.
     */
    private Path quote(boolean headedFirst, float[][] options) throws IOException {
        return page(cs -> {
            float y = 60;
            float boxTop = 0;
            String[][] sections = {
                {"Phase 1: Discovery", "1.1", "Discovery workshop", "8", "1.2", "Document audit", "16"},
                {"Phase 2: Design", "2.1", "Solution architecture", "12", "2.2", "Workflow design", "10"},
                {"Phase 3: Build", "3.1", "Server install", "14", "3.2", "Template build", "20"}};
            String[][] prices = {{"4,800.00", "6,200.00", "7,900.00"}, {"6,300.00", "8,100.00", "9,700.00"}};
            for (int s = 0; s < sections.length; s++) {
                String[] sec = sections[s];
                fill(cs, new Color(0x9F, 0xCF, 0x63), LEFT, y, TABLE_EDGES[3], y + 2 * ROW);
                text(cs, BOLD, sec[0], LEFT + 4, y + ROW);
                if (s != 1 && (headedFirst || s != 0)) {
                    for (float[] o : options) {
                        fill(cs, new Color(0x9F, 0xCF, 0x63), o[0], y, o[1], y + 2 * ROW);
                    }
                    String[] names = {"Basic", "Standard", "Premium"};
                    for (int c = 0; c < options.length; c++) {
                        text(cs, BOLD, names[c], options[c][0] + 6, y + ROW);
                    }
                }
                y += 2 * ROW + 1;
                if (s != 1) {
                    boxTop = y;
                }
                table(cs, y, new String[][] {{"Ref", "", "Hours"}, {sec[1], sec[2], sec[3]}, {sec[4], sec[5], sec[6]}});
                y += 3 * ROW;
                if (s >= 1) {
                    String[] p = prices[s - 1];
                    for (int c = 0; c < options.length; c++) {
                        box(cs, options[c][0], boxTop, options[c][1], y);
                        text(cs, REGULAR, p[c], options[c][0] + 8, (boxTop + y) / 2);
                    }
                }
                y += 4;
            }
        });
    }

    private static void table(PDPageContentStream cs, float top, String[][] rows) throws IOException {
        box(cs, TABLE_EDGES[0], top, TABLE_EDGES[3], top + rows.length * ROW);
        for (int r = 1; r < rows.length; r++) {
            line(cs, TABLE_EDGES[0], top + r * ROW, TABLE_EDGES[3], top + r * ROW);
        }
        line(cs, TABLE_EDGES[1], top + ROW, TABLE_EDGES[1], top + rows.length * ROW);
        line(cs, TABLE_EDGES[2], top, TABLE_EDGES[2], top + rows.length * ROW);
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < rows[r].length; c++) {
                if (!rows[r][c].isEmpty()) {
                    text(cs, r == 0 ? BOLD : REGULAR, rows[r][c], TABLE_EDGES[c] + 4, top + r * ROW + ROW / 2);
                }
            }
        }
    }

    private static final float PAGE_HEIGHT = 520;

    private static void fill(PDPageContentStream cs, Color c, float x0, float top, float x1, float bottom)
            throws IOException {
        cs.setNonStrokingColor(c);
        cs.addRect(x0, PAGE_HEIGHT - bottom, x1 - x0, bottom - top);
        cs.fill();
    }

    private static void box(PDPageContentStream cs, float x0, float top, float x1, float bottom) throws IOException {
        cs.setStrokingColor(Color.BLACK);
        cs.setLineWidth(0.75f);
        cs.addRect(x0, PAGE_HEIGHT - bottom, x1 - x0, bottom - top);
        cs.stroke();
    }

    private static void line(PDPageContentStream cs, float x0, float y0, float x1, float y1) throws IOException {
        cs.setStrokingColor(Color.BLACK);
        cs.setLineWidth(0.5f);
        cs.moveTo(x0, PAGE_HEIGHT - y0);
        cs.lineTo(x1, PAGE_HEIGHT - y1);
        cs.stroke();
    }

    /** Text whose vertical centre is at {@code middle}, measured from the top of the page. */
    private static void text(PDPageContentStream cs, PDFont font, String s, float x, float middle) throws IOException {
        cs.beginText();
        cs.setNonStrokingColor(Color.BLACK);
        cs.setFont(font, 8);
        cs.newLineAtOffset(x, PAGE_HEIGHT - middle - 3);
        cs.showText(s);
        cs.endText();
    }
}
