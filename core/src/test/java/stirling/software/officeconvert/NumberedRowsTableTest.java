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

class NumberedRowsTableTest {

    private static final PDType1Font FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final float[] X = {47, 91, 193, 270, 407, 513};

    @TempDir Path dir;

    @Test
    void rowNumberColumnKeepsTheTable() throws Exception {
        Path csv = dir.resolve("out.csv");
        OfficeConvert.convert(makePdf(), csv, OfficeConvert.Format.CSV,
                OfficeConvert.Settings.defaults().sheets(PdfToXlsx.Sheets.TABLE));
        List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8).stream().filter(l -> !l.isBlank()).toList();
        assertEquals(20, lines.size());
        assertEquals("1,2026-01-10,South,Gizmo Lite,100,\"1,000.00\"", lines.getFirst());
    }

    @Test
    void contentsWithLeadersStayAList() throws Exception {
        Path csv = dir.resolve("toc.csv");
        OfficeConvert.convert(makeContents(), csv, OfficeConvert.Format.CSV,
                OfficeConvert.Settings.defaults().sheets(PdfToXlsx.Sheets.TABLE));
        assertEquals(List.of(), Files.readAllLines(csv, StandardCharsets.UTF_8).stream().filter(l -> !l.isBlank()).toList());
    }

    private Path makeContents() throws IOException {
        Path pdf = dir.resolve("toc.pdf");
        String[] titles = {"Introduction", "Structure", "Mathematics", "Lists", "Figures", "Theorems", "Verbatim", "Index"};
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                for (int r = 0; r < titles.length; r++) {
                    float y = 700 - r * 14;
                    place(cs, 72, y, String.valueOf(r + 1));
                    place(cs, 90, y, titles[r]);
                    for (float x = 200; x < 480; x += 12) {
                        place(cs, x, y, ".");
                    }
                    place(cs, 500, y, String.valueOf(r + 2));
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private static void place(PDPageContentStream cs, float x, float y, String text) throws IOException {
        cs.beginText();
        cs.setFont(FONT, 10);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    private Path makePdf() throws IOException {
        Path pdf = dir.resolve("numbered.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                for (int r = 0; r < 20; r++) {
                    String[] v = {String.valueOf(r + 1), "2026-01-" + (10 + r), r % 2 == 0 ? "South" : "Central",
                        r % 3 == 0 ? "Gizmo Lite" : "Sprocket", String.valueOf(100 + r * 7),
                        String.format(Locale.ROOT, "%,.2f", 1000 + r * 517.3)};
                    for (int c = 0; c < v.length; c++) {
                        cs.beginText();
                        cs.setFont(FONT, 9);
                        cs.newLineAtOffset(X[c], 711 - r * 14);
                        cs.showText(v[c]);
                        cs.endText();
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }
}
