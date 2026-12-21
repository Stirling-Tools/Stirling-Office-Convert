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
}
