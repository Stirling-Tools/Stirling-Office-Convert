package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TextOverArtworkTest {

    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final String[] LINES = {
        "Summer Music Festival", "Saturday 12 July", "Riverside Park", "Gates open 2pm", "Tickets from 15 pounds"};
    private static final Pattern RUN = Pattern.compile("<w:t(?: [^>]*)?>([^<]*)</w:t>");

    @TempDir Path dir;

    @ParameterizedTest
    @ValueSource(ints = {10, 20, 40, 80})
    void shortLinesOverADrawingStayText(int shapes) throws Exception {
        Path pdf = poster(shapes);
        Path docx = dir.resolve("poster.docx");
        PdfToDocx.convert(pdf, docx, PdfToDocx.Options.defaults());
        String text = runs(docx);
        for (String line : LINES) {
            assertTrue(text.contains(line.replace(" ", "")), "\"" + line + "\" is editable text over " + shapes + " shapes");
        }
    }

    private Path poster(int shapes) throws IOException {
        Path pdf = dir.resolve("poster.pdf");
        Random random = new Random(shapes);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                for (int i = 0; i < shapes; i++) {
                    cs.setStrokingColor(random.nextFloat(), random.nextFloat(), random.nextFloat());
                    cs.setNonStrokingColor(random.nextFloat(), random.nextFloat(), random.nextFloat());
                    cs.moveTo(x(random), y(random));
                    cs.curveTo(x(random), y(random), x(random), y(random), x(random), y(random));
                    if (random.nextFloat() < 0.3f) {
                        cs.fillAndStroke();
                    } else {
                        cs.stroke();
                    }
                }
                cs.setNonStrokingColor(0f);
                float baseline = 700;
                for (String line : LINES) {
                    cs.beginText();
                    cs.setFont(BOLD, 20);
                    cs.newLineAtOffset(120, baseline);
                    cs.showText(line);
                    cs.endText();
                    baseline -= 60;
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private static float x(Random random) {
        return 60 + random.nextFloat() * 480;
    }

    private static float y(Random random) {
        return 400 + random.nextFloat() * 380;
    }

    private static String runs(Path docx) throws IOException {
        String xml;
        try (ZipFile zip = new ZipFile(docx.toFile())) {
            xml = new String(zip.getInputStream(zip.getEntry("word/document.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
        StringBuilder text = new StringBuilder();
        Matcher m = RUN.matcher(xml);
        while (m.find()) {
            text.append(m.group(1));
        }
        return text.toString().replaceAll("\\s+", "");
    }
}
