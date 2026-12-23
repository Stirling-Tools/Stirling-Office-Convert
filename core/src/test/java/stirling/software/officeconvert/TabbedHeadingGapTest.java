package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.ZipFile;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TabbedHeadingGapTest {

    private static final float SIZE = 8f;
    private static final String[] HEADINGS = {"Region", "Account", "Division", "Activity", "Project", "Amount (excl tax)"};
    private static final float[] GAPS = {28f, 20f, 11f, 18f, 24f};

    @TempDir Path dir;

    @Test
    void aGapJustUnderTheTabWidthInATabbedRowIsATab() throws Exception {
        Path pdf = dir.resolve("headings.pdf");
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font plain = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(bold, 14);
                cs.newLineAtOffset(70, 760);
                cs.showText("Cost allocation");
                cs.setFont(plain, 10);
                cs.newLineAtOffset(0, -24);
                cs.showText("Enter the codes that the invoice amount should be booked against.");
                cs.endText();
                float x = 70;
                for (int i = 0; i < HEADINGS.length; i++) {
                    cs.beginText();
                    cs.setFont(bold, SIZE);
                    cs.newLineAtOffset(x, 690);
                    cs.showText(HEADINGS[i]);
                    cs.endText();
                    if (i < GAPS.length) {
                        x += bold.getStringWidth(HEADINGS[i]) / 1000f * SIZE + GAPS[i];
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        Path docx = dir.resolve("headings.docx");
        PdfToDocx.convert(pdf, docx, PdfToDocx.Options.defaults());
        String xml;
        try (ZipFile zip = new ZipFile(docx.toFile())) {
            xml = new String(zip.getInputStream(zip.getEntry("word/document.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
        String text = xml.replaceAll("<w:tab/>", "\t").replaceAll("<[^>]+>", "");
        assertFalse(text.contains("Division Activity"), text);
        assertTrue(text.contains("Division\tActivity"), text);
        assertTrue(text.contains("Amount (excl tax)"), text);
    }

    @Test
    void aSpreadsheetKeepsAFieldNumberWithItsLabel() throws Exception {
        Path pdf = dir.resolve("fields.pdf");
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font plain = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        String[][] rows = {{"1", "Name of the account holder", "2", "Country of residence"},
                {"3", "Street address and house number", "4", "Postal code"},
                {"5", "Reference number from the notice", "6", "Date of birth"}};
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(bold, 14);
                cs.newLineAtOffset(40, 760);
                cs.showText("Account holder details");
                cs.endText();
                for (int r = 0; r < rows.length; r++) {
                    float y = 720 - r * 30;
                    float second = 300 + r * 25;
                    float[] xs = {40, 40 + 16, second, second + bold.getStringWidth(rows[r][2]) / 1000f * SIZE + 9 + r};
                    for (int c = 0; c < 4; c++) {
                        cs.beginText();
                        cs.setFont(c % 2 == 0 ? bold : plain, SIZE);
                        cs.newLineAtOffset(xs[c], y);
                        cs.showText(rows[r][c]);
                        cs.endText();
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        Path xlsx = dir.resolve("fields.xlsx");
        PdfToXlsx.convert(pdf, xlsx, PdfToXlsx.Options.defaults());
        String strings;
        try (ZipFile zip = new ZipFile(xlsx.toFile())) {
            strings = new String(zip.getInputStream(zip.getEntry("xl/sharedStrings.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(strings.contains("2 Country of residence"), strings);
        assertTrue(strings.contains("6 Date of birth"), strings);
    }
}
