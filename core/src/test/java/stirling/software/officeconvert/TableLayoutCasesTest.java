package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TableLayoutCasesTest {

    private static final PDType1Font FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final float HEIGHT = PDRectangle.A4.getHeight();

    @TempDir Path dir;

    @Test
    void leftAlignedHeadersSitOverTheirRightAlignedNumbers() throws Exception {
        List<String> lines = tables(write("columns.pdf", cs -> {
            String[] head = {"#", "Date", "Region", "Product", "Units", "Revenue (USD)"};
            float[] at = {47, 91.3f, 192.7f, 269.6f, 371, 431.6f};
            for (int c = 0; c < head.length; c++) {
                text(cs, FONT, 9, at[c], 129.3f, head[c]);
            }
            String[] regions = {"South", "Central", "East", "West", "North"};
            String[] products = {"Sprocket", "Gizmo Lite", "Widget A", "Gadget Pro", "Flange XL"};
            for (int r = 0; r < 30; r++) {
                float y = 140.4f + r * 11.1f;
                text(cs, FONT, 9, 47, y, String.valueOf(r + 1));
                text(cs, FONT, 9, 91.3f, y, String.format(Locale.ROOT, "2026-%02d-%02d", r % 12 + 1, r % 28 + 1));
                text(cs, FONT, 9, 192.7f, y, regions[r % regions.length]);
                text(cs, FONT, 9, 269.6f, y, products[(r * 3) % products.length]);
                rightAligned(cs, 422.5f, y, String.valueOf(40 + r * 13 % 450));
                rightAligned(cs, 548.3f, y, String.format(Locale.ROOT, "%,.2f", 700 + r * 271.37));
            }
        }));
        assertEquals("#,Date,Region,Product,Units,Revenue (USD)", lines.getFirst());
        assertTrue(lines.stream().skip(1).allMatch(l -> columns(l) == 6), lines::toString);
    }

    @Test
    void registerWithTheSameMergeOnEveryRowStaysOneRuledTable() throws Exception {
        float[] xs = {57, 88, 149, 210, 235, 258, 281, 317, 346, 489, 514, 567};
        int rows = 24;
        List<String> lines = tables(write("register.pdf", cs -> {
            float top = 96;
            float pitch = 19;
            for (int r = 0; r <= rows; r++) {
                line(cs, xs[0], top + r * pitch, xs[xs.length - 1], top + r * pitch);
            }
            for (int c = 0; c < xs.length; c++) {
                boolean nameSplit = c == 2;
                line(cs, xs[c], top, xs[c], nameSplit ? top + pitch : top + rows * pitch);
            }
            String[] head = {"No", "Name", "Contact", "Kind", "Lane", "Step", "Time", "Flag", "Notes", "Class", "Date"};
            for (int c = 0; c < head.length; c++) {
                text(cs, BOLD, 8, xs[c] + 3, top + 13, head[c]);
            }
            for (int r = 1; r < rows; r++) {
                float y = top + r * pitch + 13;
                text(cs, BOLD, 8, xs[0] + 3, y, String.valueOf(700 + r));
                if (r % 4 == 1) {
                    text(cs, BOLD, 8, xs[1] + 30, y, "Sample Entry");
                    text(cs, FONT, 8, xs[3] + 3, y, "AB");
                    text(cs, FONT, 8, xs[10] + 3, y, "01/15/2026");
                }
            }
        }));
        assertTrue(lines.getFirst().startsWith("No,"), lines::toString);
        assertEquals(rows, lines.size(), lines::toString);
    }

    @Test
    void sectionHeadingsInsideARuledTableStayInTheTable() throws Exception {
        List<String> lines = tables(write("sections.pdf", cs -> {
            float left = 40;
            float right = 380;
            float mid = 340;
            float y = 100;
            for (int s = 1; s <= 3; s++) {
                line(cs, left, y, right, y);
                text(cs, BOLD, 13, left + 3, y + 15, s + ". Section heading number " + s);
                y += 20;
                line(cs, left, y, right, y);
                text(cs, BOLD, 8, left + 3, y + 10, "Description");
                text(cs, BOLD, 8, mid + 3, y + 10, "Qty");
                y += 13;
                for (int i = 1; i <= 3; i++) {
                    line(cs, left, y, right, y);
                    line(cs, mid, y, mid, y + 13);
                    text(cs, FONT, 8, left + 3, y + 10, s + "." + i + " Line item " + i);
                    text(cs, FONT, 8, mid + 3, y + 10, String.valueOf(i + 2));
                    y += 13;
                }
            }
            line(cs, left, y, right, y);
            line(cs, left, 100, left, y);
            line(cs, right, 100, right, y);
        }));
        for (int s = 1; s <= 3; s++) {
            String heading = s + ". Section heading number " + s;
            assertTrue(lines.stream().anyMatch(l -> l.startsWith(heading)), lines::toString);
        }
    }

    @Test
    void columnBoxesDrawnApartJoinIntoOneTable() throws Exception {
        List<String> lines = tables(write("panel.pdf", cs -> {
            float[] lefts = {370, 417, 464};
            float[] levels = {76, 96, 140, 160, 200, 220, 260};
            String[] prices = {"£15,000", "£4,500", "£1,250"};
            for (int b = 0; b < lefts.length; b++) {
                float l = lefts[b];
                float r = l + 43;
                for (float y : levels) {
                    line(cs, l, y, r, y);
                }
                line(cs, l, levels[0], l, levels[levels.length - 1]);
                line(cs, r, levels[0], r, levels[levels.length - 1]);
                for (int k = 0; k < prices.length; k++) {
                    text(cs, BOLD, 8, l + 8, levels[2 * k] + 13, "YEAR " + (b + 1));
                    text(cs, FONT, 8, l + 6, (levels[2 * k + 1] + levels[2 * k + 2]) / 2f + 3, prices[k]);
                }
            }
        }));
        assertTrue(lines.contains("YEAR 1,YEAR 2,YEAR 3"), lines::toString);
    }

    @Test
    void rowsInsideAShadedBandStayApart() throws Exception {
        List<String> lines = tables(write("striped.pdf", cs -> {
            float[] at = {82, 160, 240, 300, 360, 420};
            for (int r = 0; r < 9; r++) {
                float b = 120 + r * 12.2f;
                boolean shaded = r / 3 != 1;
                if (shaded) {
                    int inBand = r % 3;
                    float top = inBand == 0 ? b - 9.2f : b - 13.4f;
                    float bottom = inBand == 2 ? b + 3f : b - 1.4f;
                    fill(cs, 80, top, 470, bottom, 0.8f, 0.92f, 1f);
                }
                boolean subtotal = r == 3;
                String[] v = {subtotal ? "" : "Item " + (r + 1), subtotal ? "Subtotal" : "C-" + (100 + r),
                    subtotal ? "" : r % 2 == 0 ? "North" : "South",
                    String.format(Locale.ROOT, "%.1f", 40 + r * 1.3), String.format(Locale.ROOT, "%.1f", 7.5 + r * 0.1),
                    String.format(Locale.ROOT, "%.2f", 120 + r * 3.7)};
                for (int c = 0; c < v.length; c++) {
                    if (!v[c].isEmpty()) {
                        text(cs, FONT, 8, at[c], b, v[c]);
                    }
                }
            }
        }));
        assertEquals(9, lines.size(), lines::toString);
        assertEquals(",Subtotal,,43.9,7.8,131.10", lines.get(3), lines::toString);
        assertTrue(lines.get(4).startsWith("Item 5,C-104,North,"), lines::toString);
    }

    @Test
    void aRowDrawnInsideAnOutlineStaysInTheTable() throws Exception {
        List<String> lines = tables(write("outlined.pdf", cs -> {
            float[] at = {82, 160, 240, 300, 360, 420};
            for (int r = 0; r < 8; r++) {
                float b = 120 + r * 12.2f;
                if (r == 5) {
                    roundedOutline(cs, 78, b - 9, 470, b + 4);
                }
                String[] v = {"Item " + (r + 1), "C-" + (100 + r), r % 2 == 0 ? "North" : "South",
                    String.format(Locale.ROOT, "%.1f", 40 + r * 1.3), String.format(Locale.ROOT, "%.1f", 7.5 + r * 0.1),
                    String.format(Locale.ROOT, "%.2f", 120 + r * 3.7)};
                for (int c = 0; c < v.length; c++) {
                    text(cs, FONT, 8, at[c], b, v[c]);
                }
            }
        }));
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("Item 6,C-105,South,")), lines::toString);
        assertEquals(8, lines.size(), lines::toString);
    }

    private interface Drawing {
        void draw(PDPageContentStream cs) throws IOException;
    }

    private Path write(String name, Drawing drawing) throws IOException {
        Path pdf = dir.resolve(name);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.setLineWidth(0.7f);
                drawing.draw(cs);
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private List<String> tables(Path pdf) throws IOException {
        Path csv = dir.resolve(pdf.getFileName() + ".csv");
        OfficeConvert.convert(pdf, csv, OfficeConvert.Format.CSV,
                OfficeConvert.Settings.defaults().sheets(PdfToXlsx.Sheets.TABLE));
        return Files.readAllLines(csv, StandardCharsets.UTF_8).stream().filter(l -> !l.isBlank()).toList();
    }

    private static int columns(String csvLine) {
        int n = 1;
        boolean quoted = false;
        for (char ch : csvLine.toCharArray()) {
            if (ch == '"') {
                quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                n++;
            }
        }
        return n;
    }

    private static void text(PDPageContentStream cs, PDType1Font font, float size, float x, float baseline, String s)
            throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, HEIGHT - baseline);
        cs.showText(s);
        cs.endText();
    }

    private static void rightAligned(PDPageContentStream cs, float right, float baseline, String s) throws IOException {
        text(cs, FONT, 9, right - FONT.getStringWidth(s) / 1000f * 9, baseline, s);
    }

    private static void fill(PDPageContentStream cs, float x1, float top, float x2, float bottom, float r, float g, float b)
            throws IOException {
        cs.setNonStrokingColor(r, g, b);
        cs.addRect(x1, HEIGHT - bottom, x2 - x1, bottom - top);
        cs.fill();
        cs.setNonStrokingColor(0f, 0f, 0f);
    }

    private static void roundedOutline(PDPageContentStream cs, float x1, float top, float x2, float bottom) throws IOException {
        float k = 3;
        float yTop = HEIGHT - top;
        float yBottom = HEIGHT - bottom;
        cs.moveTo(x1 + k, yTop);
        cs.lineTo(x2 - k, yTop);
        cs.curveTo(x2, yTop, x2, yTop, x2, yTop - k);
        cs.lineTo(x2, yBottom + k);
        cs.curveTo(x2, yBottom, x2, yBottom, x2 - k, yBottom);
        cs.lineTo(x1 + k, yBottom);
        cs.curveTo(x1, yBottom, x1, yBottom, x1, yBottom + k);
        cs.lineTo(x1, yTop - k);
        cs.curveTo(x1, yTop, x1, yTop, x1 + k, yTop);
        cs.closePath();
        cs.stroke();
    }

    private static void line(PDPageContentStream cs, float x1, float y1, float x2, float y2) throws IOException {
        cs.moveTo(x1, HEIGHT - y1);
        cs.lineTo(x2, HEIGHT - y2);
        cs.stroke();
    }
}
