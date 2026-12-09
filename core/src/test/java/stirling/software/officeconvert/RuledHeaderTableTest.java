package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;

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

class RuledHeaderTableTest {

    private static final PDType1Font FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final String[] HEAD = {"Code", "Group", "Name", "Type", "Size", "Price", "Tax", "Count", "Total"};
    private static final float[] X = {60, 140, 200, 300, 345, 405, 470, 530, 570, 640};

    @TempDir Path dir;

    @Test
    void headerWiderThanItsColumnStaysInTheTable() throws Exception {
        Path csv = dir.resolve("out.csv");
        OfficeConvert.convert(makePdf(), csv, OfficeConvert.Format.CSV,
                OfficeConvert.Settings.defaults().sheets(PdfToXlsx.Sheets.TABLE));
        List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8);
        assertEquals(String.join(",", HEAD), lines.getFirst());
        assertEquals("C1001,L1,12 Example Road,A3,48,412.50,61.00,0,500.75", lines.get(1));
        assertEquals(11, lines.stream().filter(l -> !l.isBlank()).count());
    }

    private Path makePdf() throws IOException {
        Path pdf = dir.resolve("rules.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()));
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float top = 420;
                float headH = 28;
                float rowH = 16;
                int rows = 10;
                float bottom = top - headH - rows * rowH - 6;
                text(cs, BOLD, 14, 60, 470, "Item schedule");
                cs.setLineWidth(0.6f);
                for (float y : new float[] {top, top - headH, bottom}) {
                    cs.moveTo(X[0], y);
                    cs.lineTo(X[9], y);
                }
                cs.stroke();
                for (int c = 0; c < 9; c++) {
                    text(cs, BOLD, 8, X[c] + 4, top - 17, HEAD[c]);
                }
                for (int r = 0; r < rows; r++) {
                    String[] v = {"C" + (1001 + r), "L" + (r % 3 + 1), (12 + r) + " Example Road", r % 2 == 0 ? "A3" : "A2",
                        String.valueOf(48 + r * 3), String.format(Locale.ROOT, "%.2f", 412.5 + r * 17.25),
                        String.format(Locale.ROOT, "%.2f", 61.0 + r), String.valueOf(r % 5),
                        String.format(Locale.ROOT, "%.2f", 500.75 + r * 18.4)};
                    for (int c = 0; c < 9; c++) {
                        text(cs, FONT, 8, X[c] + 4, top - headH - (r + 1) * rowH + 2, v[c]);
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private static void text(PDPageContentStream cs, PDType1Font font, float size, float x, float y, String s)
            throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(s);
        cs.endText();
    }
}
