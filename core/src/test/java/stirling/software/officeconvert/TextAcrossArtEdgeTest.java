package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TextAcrossArtEdgeTest {

    private static final PDType1Font REGULAR = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final PDRectangle SLIDE = new PDRectangle(720, 540);
    private static final String[] TAGLINES = {"Quarterly planning notes", "Garden club newsletter", "Library opening hours"};
    private static final Pattern RUN = Pattern.compile("<w:t(?: [^>]*)?>([^<]*)</w:t>");
    private static final Pattern ANCHOR = Pattern.compile("<wp:anchor\\b([^>]*)>(.*?)</wp:anchor>", Pattern.DOTALL);
    private static final Pattern DESCR = Pattern.compile("descr=\"([^\"]*)\"");

    @TempDir Path dir;

    @Test
    void textRunningOverAnArcStaysWholeAndInFront() throws Exception {
        Path docx = convert(slide(List.of(
                new Text(BOLD, 24, 36, 470, "Garden overview"),
                new Text(REGULAR, 18, 92, 400, "Planting guide for the spring:"),
                new Text(REGULAR, 18, 110, 370, "Seeds go in after the last frost"),
                new Text(REGULAR, 18, 110, 340, "Water twice a week in dry spells"))));
        String xml = documentXml(docx);
        String text = runs(xml);
        assertTrue(text.contains("Gardenoverview"), text);
        assertTrue(text.contains("Plantingguideforthespring:"), text);
        assertNoPictureInFrontWithWords(xml);
    }

    @Test
    void oneWordCutByAnArcStaysOutOfThePicture() throws Exception {
        Path docx = convert(slide(List.of(new Text(BOLD, 22, 92, 280, "Meeting of the garden club"))));
        String xml = documentXml(docx);
        assertTrue(runs(xml).contains("Meetingofthegardenclub"));
        assertNoPictureInFrontWithWords(xml);
    }

    @Test
    void numberInsideADarkBadgeIsWrittenOnce() throws Exception {
        PDDocument doc = new PDDocument();
        Path pdf = dir.resolve("badges.pdf");
        try (doc) {
            for (int n = 1; n <= 3; n++) {
                PDPage page = new PDPage(SLIDE);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    circle(cs, 660.5f, 510f, 10f, 0.6f, 0.6f, 0.6f, 1.2f);
                    circle(cs, 660.5f, 511f, 10f, 0.19f, 0.24f, 0.34f, 0f);
                    cs.setStrokingColor(0.19f, 0.24f, 0.34f);
                    cs.setLineWidth(1f);
                    for (float y = 521; y < 556; y += 2) {
                        cs.moveTo(660.8f, y);
                        cs.lineTo(660.8f, y + 1);
                        cs.stroke();
                    }
                    text(cs, new Text(REGULAR, 10, 260, 512, TAGLINES[n - 1]), 0.65f);
                    cs.beginText();
                    cs.setFont(BOLD, 8);
                    cs.setNonStrokingColor(1f, 1f, 1f);
                    cs.newLineAtOffset(658.5f, 508f);
                    cs.showText(Integer.toString(n));
                    cs.endText();
                    text(cs, new Text(BOLD, 24, 60, 440, "Section " + "ABC".charAt(n - 1) + " heading"), 0f);
                    text(cs, new Text(REGULAR, 16, 60, 400, "Body text for the section on this page goes here."), 0f);
                }
            }
            doc.save(pdf.toFile());
        }
        Path docx = convert(pdf);
        String xml = documentXml(docx);
        String text = runs(xml);
        List<String> descriptions = new ArrayList<>();
        Matcher m = DESCR.matcher(xml);
        while (m.find()) {
            descriptions.add(m.group(1));
        }
        for (int n = 1; n <= 3; n++) {
            String number = Integer.toString(n);
            long pictured = descriptions.stream().filter(d -> d.strip().equals(number)).count();
            long written = runsEqualCount(xml, number) + runsContainingCount(xml, TAGLINES[n - 1].replace(" ", "") + number);
            assertEquals(1, pictured + written, "page " + n + " number appears " + (pictured + written) + " times");
        }
        assertEquals(3, count(text, "Bodytextforthesection"));
    }

    private void assertNoPictureInFrontWithWords(String xml) {
        Matcher m = ANCHOR.matcher(xml);
        int pictures = 0;
        while (m.find()) {
            if (!m.group(2).contains("<pic:pic")) {
                continue;
            }
            pictures++;
            Matcher d = DESCR.matcher(m.group(2));
            String words = d.find() ? d.group(1) : "";
            assertFalse(words.matches("(?s).*\\p{L}{2,}.*"), "picture carries words that stay text: " + words);
            assertTrue(m.group(1).contains("behindDoc=\"1\""), "the arc is drawn behind the text");
        }
        assertEquals(1, pictures, "the arc is kept as one picture");
    }

    private record Text(PDType1Font font, float size, float x, float baseline, String value) {}

    private Path slide(List<Text> lines) throws IOException {
        Path pdf = dir.resolve("slide.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(SLIDE);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.setNonStrokingColor(0.9f, 0.91f, 0.92f);
                cs.moveTo(110, 480);
                cs.curveTo(30, 380, 30, 160, 110, 20);
                cs.curveTo(60, 160, 60, 380, 110, 480);
                cs.closePath();
                cs.fill();
                for (Text t : lines) {
                    text(cs, t, 0.15f);
                }
            }
            doc.save(pdf.toFile());
        }
        return pdf;
    }

    private static void text(PDPageContentStream cs, Text t, float grey) throws IOException {
        cs.beginText();
        cs.setFont(t.font(), t.size());
        cs.setNonStrokingColor(grey, grey, grey);
        cs.newLineAtOffset(t.x(), t.baseline());
        cs.showText(t.value());
        cs.endText();
    }

    private static void circle(PDPageContentStream cs, float cx, float cy, float r, float red, float green, float blue,
            float dy) throws IOException {
        float k = 0.5523f * r;
        float y = cy - dy;
        cs.setNonStrokingColor(red, green, blue);
        cs.moveTo(cx + r, y);
        cs.curveTo(cx + r, y + k, cx + k, y + r, cx, y + r);
        cs.curveTo(cx - k, y + r, cx - r, y + k, cx - r, y);
        cs.curveTo(cx - r, y - k, cx - k, y - r, cx, y - r);
        cs.curveTo(cx + k, y - r, cx + r, y - k, cx + r, y);
        cs.closePath();
        cs.fill();
    }

    private Path convert(Path pdf) throws IOException {
        Path docx = dir.resolve(pdf.getFileName().toString().replace(".pdf", ".docx"));
        PdfToDocx.convert(pdf, docx, PdfToDocx.Options.defaults());
        return docx;
    }

    private static String documentXml(Path docx) throws IOException {
        try (ZipFile zip = new ZipFile(docx.toFile())) {
            return new String(zip.getInputStream(zip.getEntry("word/document.xml")).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String runs(String xml) {
        StringBuilder text = new StringBuilder();
        Matcher m = RUN.matcher(xml);
        while (m.find()) {
            text.append(m.group(1));
        }
        return text.toString().replaceAll("\\s+", "");
    }

    private static long runsEqualCount(String xml, String value) {
        long n = 0;
        Matcher m = RUN.matcher(xml);
        while (m.find()) {
            if (m.group(1).strip().equals(value)) {
                n++;
            }
        }
        return n;
    }

    private static long runsContainingCount(String xml, String part) {
        long n = 0;
        Matcher m = RUN.matcher(xml);
        while (m.find()) {
            n += count(m.group(1).replaceAll("\\s+", ""), part);
        }
        return n;
    }

    private static int count(String text, String part) {
        int n = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + 1)) {
            n++;
        }
        return n;
    }
}
