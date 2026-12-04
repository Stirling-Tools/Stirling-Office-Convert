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

class SpacedWordsTableTest {

    private static final PDType1Font FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final float SIZE = 6f;
    private static final float WORD_GAP = 3f;
    private static final float[] X = {60, 140, 200, 300, 360, 430};

    @TempDir Path dir;

    @Test
    void wordGapsInsideAPhraseDoNotSplitTheColumn() throws Exception {
        Path csv = dir.resolve("out.csv");
        OfficeConvert.convert(makePdf(), csv, OfficeConvert.Format.CSV,
                OfficeConvert.Settings.defaults().sheets(PdfToXlsx.Sheets.TABLE));
        List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8).stream().filter(l -> !l.isBlank()).toList();
        assertEquals(10, lines.size());
        assertEquals("C1001,L1,12 Example Road,A3,48,412.50", lines.getFirst());
    }

    @Test
    void tightNumberColumnsStaySplit() throws Exception {
        Path csv = dir.resolve("tight.csv");
        OfficeConvert.convert(makeTightPdf(), csv, OfficeConvert.Format.CSV,
                OfficeConvert.Settings.defaults().sheets(PdfToXlsx.Sheets.TABLE));
        List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8).stream().filter(l -> !l.isBlank()).toList();
        assertEquals("Item,Supplementary,Final,Total", lines.getFirst());
        assertEquals("Series 1,1.48E+04,3.42E+04,3.56E+04", lines.get(1));
    }

    private Path makeTightPdf() throws IOException {
        Path pdf = dir.resolve("tight.pdf");
        float size = 11f;
        float pitch = width("3.42E+04", size) + 6.5f;
        float[] cells = {207.6f, 207.6f + pitch, 207.6f + 2 * pitch};
        float[] heads = {167.9f, cells[1] - 2.7f, cells[2] - 2.6f};
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                String[] head = {"Supplementary", "Final", "Total"};
                float top = 760;
                place(cs, 74.4f, top, size, "Item");
                for (int c = 0; c < head.length; c++) {
                    place(cs, heads[c], top, size, head[c]);
                }
                for (int r = 0; r < 26; r++) {
                    float y = top - 14.5f * (r + 1);
                    place(cs, 74.4f, y, size, (r % 2 == 0 ? "Series " : "Sample ") + (r + 1));
                    for (int c = 0; c < cells.length; c++) {
                        double v = r == 0 ? new double[] {14800, 34200, 35600}[c] : 1000.0 * (r * 7 + c * 13 + 5);
                        place(cs, cells[c], y, size, String.format(Locale.ROOT, "%.2E", v));
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private static float width(String text, float size) throws IOException {
        return FONT.getStringWidth(text) / 1000f * size;
    }

    private static void place(PDPageContentStream cs, float x, float y, float size, String phrase) throws IOException {
        for (String word : phrase.split(" ")) {
            cs.beginText();
            cs.setFont(FONT, size);
            cs.newLineAtOffset(x, y);
            cs.showText(word);
            cs.endText();
            x += width(word, size) + 2.5f;
        }
    }

    private Path makePdf() throws IOException {
        Path pdf = dir.resolve("spaced.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth()));
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                words(cs, 60, 470, "Item list");
                for (int r = 0; r < 10; r++) {
                    float y = 420 - r * 16;
                    String[] v = {"C" + (1001 + r), "L" + (r % 3 + 1), (12 + r) + " Example Road", r % 2 == 0 ? "A3" : "A2",
                        String.valueOf(48 + r * 3), String.format(Locale.ROOT, "%.2f", 412.5 + r * 17.25)};
                    for (int c = 0; c < v.length; c++) {
                        words(cs, X[c], y, v[c]);
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private static void words(PDPageContentStream cs, float x, float y, String phrase) throws IOException {
        for (String word : phrase.split(" ")) {
            cs.beginText();
            cs.setFont(FONT, SIZE);
            cs.newLineAtOffset(x, y);
            cs.showText(word);
            cs.endText();
            x += FONT.getStringWidth(word) / 1000f * SIZE + WORD_GAP;
        }
    }
}
