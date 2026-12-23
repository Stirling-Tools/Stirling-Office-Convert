package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RuledSectionTablesTest {

    private static final PDType1Font FONT = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final float[] X = {60, 90, 400, 450};
    private static final float ROW = 16;

    @TempDir Path dir;

    @Test
    void shortSectionsRuledLikeALongerOneAreKept() throws IOException {
        List<String> lines = csv(PdfToXlsx.Sheets.TABLE);
        assertTrue(lines.contains("1.4,Fourth service line,7"), lines.toString());
        assertTrue(lines.contains("2.1,Hosted service line,1"), lines.toString());
        assertTrue(lines.contains("3.1,Training line,12"), lines.toString());
    }

    @Test
    void aShortBoxWithItsOwnColumnsIsStillLeftOut() throws IOException {
        List<String> lines = csv(PdfToXlsx.Sheets.TABLE);
        assertFalse(lines.stream().anyMatch(l -> l.contains("Reference")), lines.toString());
    }

    @Test
    void everySectionLineReachesTheSheet() throws IOException {
        List<String> lines = csv(PdfToXlsx.Sheets.TABLE);
        assertEquals(3, lines.stream().filter(l -> l.startsWith("Description")).count(), lines.toString());
    }

    private List<String> csv(PdfToXlsx.Sheets sheets) throws IOException {
        Path out = dir.resolve("out.csv");
        OfficeConvert.convert(makePdf(), out, OfficeConvert.Format.CSV,
                OfficeConvert.Settings.defaults().sheets(sheets));
        return Files.readAllLines(out, StandardCharsets.UTF_8);
    }

    private Path makePdf() throws IOException {
        Path pdf = dir.resolve("sections.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.setLineWidth(0.6f);
                letterhead(cs, 790);
                float top = 740;
                top = section(cs, top, "1. Licences", new String[][] {
                    {"1.1", "First service line", "1"}, {"1.2", "Second service line", "3"},
                    {"1.3", "Third service line", "3"}, {"1.4", "Fourth service line", "7"}}) - 12;
                top = section(cs, top, "2. Hosting", new String[][] {{"2.1", "Hosted service line", "1"}}) - 12;
                section(cs, top, "3. Training", new String[][] {{"3.1", "Training line", "12"}});
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private static void letterhead(PDPageContentStream cs, float top) throws IOException {
        float[] x = {300, 380, 520};
        float bottom = top - 2 * ROW;
        for (float y : new float[] {top, top - ROW, bottom}) {
            cs.moveTo(x[0], y);
            cs.lineTo(x[2], y);
        }
        for (float v : x) {
            cs.moveTo(v, top);
            cs.lineTo(v, bottom);
        }
        cs.stroke();
        text(cs, BOLD, 8, x[0] + 4, top - 12, "Reference");
        text(cs, FONT, 8, x[1] + 4, top - 12, "Q-2041");
        text(cs, BOLD, 8, x[0] + 4, top - ROW - 12, "Issued");
        text(cs, FONT, 8, x[1] + 4, top - ROW - 12, "March");
    }

    private static float section(PDPageContentStream cs, float top, String title, String[][] items)
            throws IOException {
        int rows = items.length + 2;
        float bottom = top - rows * ROW;
        for (int r = 0; r <= rows; r++) {
            cs.moveTo(X[0], top - r * ROW);
            cs.lineTo(X[3], top - r * ROW);
        }
        cs.moveTo(X[0], top);
        cs.lineTo(X[0], bottom);
        cs.moveTo(X[3], top);
        cs.lineTo(X[3], bottom);
        cs.moveTo(X[2], top - ROW);
        cs.lineTo(X[2], bottom);
        cs.moveTo(X[1], top - 2 * ROW);
        cs.lineTo(X[1], bottom);
        cs.stroke();
        text(cs, BOLD, 11, X[0] + 4, top - 12, title);
        text(cs, BOLD, 8, X[0] + 4, top - ROW - 12, "Description");
        text(cs, BOLD, 8, X[2] + 4, top - ROW - 12, "Qty");
        for (int i = 0; i < items.length; i++) {
            float y = top - (i + 2) * ROW - 12;
            for (int c = 0; c < 3; c++) {
                text(cs, FONT, 8, X[c] + 4, y, items[i][c]);
            }
        }
        return bottom;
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
