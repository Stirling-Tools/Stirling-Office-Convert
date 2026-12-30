package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GroupedMillionsColumnTest {

    private static final String[][] TABLE = {
        {"Entity", "Staff", "Assets"},
        {"Holding", "12", "1.234.567"},
        {"Nord", "48", "2.345.678"},
        {"Kiosk", "3", "500"},
        {"Depot", "5", "750"},
        {"West", "31", "985.000"},
        {"Stand", "2", "45"},
    };

    @TempDir Path dir;

    @Test
    void smallAmountsBesideDotGroupedMillionsAreNumbers() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(makePdf().toFile())) {
            PdfToXlsx.convert(doc, out, PdfToXlsx.Options.defaults());
        }
        Map<String, byte[]> parts = SpreadsheetPdfs.parts(out.toByteArray());
        String sheet = SpreadsheetPdfs.part(parts, "xl/worksheets/sheet1.xml");
        for (String value : new String[] {"1234567", "2345678", "500", "750", "985000", "45"}) {
            assertTrue(number(sheet, value), value + " is a number: " + sheet);
        }
        String strings = SpreadsheetPdfs.part(parts, "xl/sharedStrings.xml");
        assertFalse(strings.contains(">500<") || strings.contains(">45<"), "no amount left as text: " + strings);
    }

    private static boolean number(String sheet, String value) {
        return Pattern.compile("<c r=\"[A-Z]+[0-9]+\"( s=\"[0-9]+\")?><v>" + Pattern.quote(value) + "</v>").matcher(sheet).find();
    }

    private Path makePdf() throws IOException {
        Path pdf = dir.resolve("assets.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                SpreadsheetPdfs.text(cs, SpreadsheetPdfs.BOLD, 14, 60, 780, "Assets by entity");
                float[] cols = {60, 180, 260, 360};
                float top = 740;
                float rowH = 20;
                for (int r = 0; r <= TABLE.length; r++) {
                    cs.moveTo(cols[0], top - r * rowH);
                    cs.lineTo(cols[cols.length - 1], top - r * rowH);
                }
                for (float x : cols) {
                    cs.moveTo(x, top);
                    cs.lineTo(x, top - TABLE.length * rowH);
                }
                cs.stroke();
                for (int r = 0; r < TABLE.length; r++) {
                    for (int c = 0; c < TABLE[r].length; c++) {
                        SpreadsheetPdfs.text(cs, r == 0 ? SpreadsheetPdfs.BOLD : SpreadsheetPdfs.REGULAR, 10, cols[c] + 4,
                                top - r * rowH - 14, TABLE[r][c]);
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }
}
