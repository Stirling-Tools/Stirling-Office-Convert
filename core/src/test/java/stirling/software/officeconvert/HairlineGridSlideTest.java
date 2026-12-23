package stirling.software.officeconvert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HairlineGridSlideTest {

    private static final float RULE = 0.48f;

    @TempDir Path dir;

    @Test
    void anEmptyGridOfThinFilledRulesIsDrawnAsBlackLines() throws Exception {
        Path pdf = dir.resolve("grid.pdf");
        float[] cols = {70.8f, 297.36f, 523.92f};
        float[] rows = {505f, 480f, 455f, 430f};
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
                PDType1Font plain = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
                cs.beginText();
                cs.setFont(bold, 16);
                cs.newLineAtOffset(70.8f, 720);
                cs.showText("Monthly costs");
                cs.setFont(plain, 10);
                cs.newLineAtOffset(0, -30);
                cs.showText("Fill in one line for each cost and its amount before sending the form on.");
                cs.newLineAtOffset(0, -200);
                cs.setFont(bold, 8);
                cs.showText("Cost");
                cs.endText();
                cs.setNonStrokingColor(0f);
                for (int r = 0; r < rows.length; r++) {
                    float y = rows[r];
                    for (int c = 0; c < cols.length; c++) {
                        rule(cs, cols[c], y, RULE, RULE);
                        if (c + 1 < cols.length) {
                            rule(cs, cols[c] + RULE, y, cols[c + 1] - cols[c] - RULE, RULE);
                        }
                        if (r + 1 < rows.length) {
                            rule(cs, cols[c], rows[r + 1] + RULE, RULE, y - rows[r + 1] - RULE);
                        }
                    }
                }
            }
            doc.save(pdf.toFile());
        }
        Path out = dir.resolve("grid.pptx");
        PdfToPptx.convert(pdf, out, PdfToPptx.Options.defaults());
        Map<String, byte[]> files = SlideFixtures.parts(Files.readAllBytes(out));
        String slide = SlideFixtures.text(files, "ppt/slides/slide1.xml");
        assertEquals(0, count(slide, "<p:pic>"), slide);
        List<long[]> lines = new ArrayList<>();
        Matcher m = Pattern.compile("<p:cxnSp>.*?<a:off x=\"(\\d+)\" y=\"(\\d+)\"/><a:ext cx=\"(\\d+)\" cy=\"(\\d+)\"/>"
                + ".*?<a:ln w=\"(\\d+)\"[^>]*><a:solidFill><a:srgbClr val=\"000000\"/>").matcher(slide);
        while (m.find()) {
            lines.add(new long[] {Long.parseLong(m.group(3)), Long.parseLong(m.group(4)), Long.parseLong(m.group(5))});
        }
        long across = lines.stream().filter(l -> l[1] == 0 && Math.abs(l[0] - Math.round(453.6 * 12700)) <= 12700).count();
        long down = lines.stream().filter(l -> l[0] == 0 && Math.abs(l[1] - Math.round(75.48 * 12700)) <= 12700).count();
        assertEquals(rows.length, across, slide);
        assertEquals(cols.length, down, slide);
        assertTrue(lines.stream().allMatch(l -> Math.abs(l[2] - RULE * 12700) <= 300), slide);
    }

    @Test
    void aThinFilledUnderlineBelowLinkTextStaysATextUnderline() throws Exception {
        Path pdf = dir.resolve("underlined.pdf");
        String link = "Read the full guidance online";
        float x = 70.8f;
        float base = 640f;
        float size = 9f;
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDType1Font plain = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            float width = plain.getStringWidth(link) / 1000f * size;
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 16);
                cs.newLineAtOffset(x, 720);
                cs.showText("Further information");
                cs.setFont(plain, 10);
                cs.newLineAtOffset(0, -30);
                cs.showText("These notes explain where to find the full rules and who to contact with questions.");
                cs.endText();
                cs.setNonStrokingColor(0f, 0f, 1f);
                cs.beginText();
                cs.setFont(plain, size);
                cs.newLineAtOffset(x, base);
                cs.showText(link);
                cs.endText();
                rule(cs, x, base - 1.4f, width, 0.36f);
                cs.setNonStrokingColor(0.75f);
                rule(cs, x, 600f, 450f, RULE);
                rule(cs, x, 560f, 450f, RULE);
                rule(cs, x, 520f, 450f, RULE);
            }
            doc.save(pdf.toFile());
        }
        Path out = dir.resolve("underlined.pptx");
        PdfToPptx.convert(pdf, out, PdfToPptx.Options.defaults());
        String slide = SlideFixtures.text(SlideFixtures.parts(Files.readAllBytes(out)), "ppt/slides/slide1.xml");
        assertTrue(slide.contains("u=\"sng\""), slide);
        assertEquals(0, count(slide, "<p:cxnSp>(?:(?!</p:cxnSp>).)*?0000FF"), slide);
        assertEquals(0, count(slide, "<p:pic>"), slide);
        assertTrue(count(slide, "<p:cxnSp>") >= 3, slide);
    }

    @Test
    void aThinRectangleThatIsBothFilledAndStrokedKeepsItsStroke() throws Exception {
        String slide = convert("filled-and-stroked", cs -> {
            heading(cs);
            grid(cs, (r, c) -> {
                if (r == 1 && c == 0) {
                    cs.setStrokingColor(1f, 0f, 0f);
                    cs.setLineWidth(0.3f);
                    cs.addRect(70.8f + RULE, 480f, 297.36f - 70.8f - RULE, RULE);
                    cs.fillAndStroke();
                    return true;
                }
                return false;
            });
        });
        assertEquals(1, count(slide, "<p:pic>"), slide);
        List<long[]> lines = lines(slide);
        assertTrue(lines.stream().noneMatch(l -> l[3] == 0 && Math.abs(l[0] - Math.round(70.8 * 12700)) <= 12700
                && Math.abs(l[1] - Math.round((841.89 - 480) * 12700)) <= 2 * 12700), slide);
    }

    @Test
    void aRuleSegmentPaintedBeforeCoveringArtStaysUnderIt() throws Exception {
        String slide = convert("covered", cs -> {
            heading(cs);
            grid(cs, (r, c) -> {
                if (r == 0 && c == 1) {
                    cs.setNonStrokingColor(1f, 0f, 0f);
                    cs.addRect(150f, 495f, 60f, 20f);
                    cs.fill();
                    cs.setNonStrokingColor(0f);
                }
                return false;
            });
        });
        int line = slide.indexOf("<p:cxnSp>");
        int picture = slide.indexOf("<p:pic>");
        assertTrue(line > 0 && picture > line, slide);
        long[] first = lines(slide).getFirst();
        assertTrue(first[2] < Math.round(230 * 12700), slide);
    }

    private interface Cell {
        boolean replace(int r, int c) throws IOException;
    }

    private static void grid(PDPageContentStream cs, Cell cell) throws IOException {
        float[] cols = {70.8f, 297.36f, 523.92f};
        float[] rows = {505f, 480f, 455f, 430f};
        cs.setNonStrokingColor(0f);
        for (int r = 0; r < rows.length; r++) {
            float y = rows[r];
            for (int c = 0; c < cols.length; c++) {
                rule(cs, cols[c], y, RULE, RULE);
                if (c + 1 < cols.length && !cell.replace(r, c)) {
                    rule(cs, cols[c] + RULE, y, cols[c + 1] - cols[c] - RULE, RULE);
                }
                if (r + 1 < rows.length) {
                    rule(cs, cols[c], rows[r + 1] + RULE, RULE, y - rows[r + 1] - RULE);
                }
            }
        }
    }

    private static List<long[]> lines(String slide) {
        List<long[]> out = new ArrayList<>();
        Matcher m = Pattern.compile("<p:cxnSp>.*?<a:off x=\"(\\d+)\" y=\"(\\d+)\"/><a:ext cx=\"(\\d+)\" cy=\"(\\d+)\"/>",
                Pattern.DOTALL).matcher(slide);
        while (m.find()) {
            out.add(new long[] {Long.parseLong(m.group(1)), Long.parseLong(m.group(2)), Long.parseLong(m.group(3)),
                Long.parseLong(m.group(4))});
        }
        return out;
    }

    @Test
    void aClippedThinFillIsDrawnNoWiderThanItsClip() throws Exception {
        String slide = convert("clipped", cs -> {
            heading(cs);
            cs.saveGraphicsState();
            cs.addRect(200f, 590f, 50f, 20f);
            cs.clip();
            cs.setNonStrokingColor(0f);
            rule(cs, 100f, 600f, 300f, RULE);
            cs.restoreGraphicsState();
            cs.setNonStrokingColor(0.75f);
            rule(cs, 70.8f, 560f, 450f, RULE);
        });
        Matcher m = Pattern.compile("<p:cxnSp>.*?<a:ext cx=\"(\\d+)\" cy=\"(\\d+)\"/>.*?val=\"000000\"", Pattern.DOTALL)
                .matcher(slide);
        while (m.find()) {
            assertTrue(Long.parseLong(m.group(1)) <= Math.round(51 * 12700), slide);
        }
    }

    @Test
    void aRuleThinnerThanAQuarterPointKeepsItsWeight() throws Exception {
        String slide = convert("fine-rule", cs -> {
            heading(cs);
            float t = 0.2f;
            float[] cols = {70.8f, 297.36f, 523.92f};
            float[] rows = {505f, 480f, 455f, 430f};
            cs.setNonStrokingColor(0f);
            for (int r = 0; r < rows.length; r++) {
                for (int c = 0; c < cols.length; c++) {
                    rule(cs, cols[c], rows[r], t, t);
                    if (c + 1 < cols.length) {
                        rule(cs, cols[c] + t, rows[r], cols[c + 1] - cols[c] - t, t);
                    }
                    if (r + 1 < rows.length) {
                        rule(cs, cols[c], rows[r + 1] + t, t, rows[r] - rows[r + 1] - t);
                    }
                }
            }
        });
        Matcher m = Pattern.compile("<p:cxnSp>(?:(?!</p:cxnSp>).)*?<a:ln w=\"(\\d+)\"[^>]*><a:solidFill><a:srgbClr val=\"000000\"",
                Pattern.DOTALL).matcher(slide);
        assertTrue(m.find(), slide);
        assertEquals(Math.round(0.2f * 12700), Long.parseLong(m.group(1)), 300, slide);
    }

    private interface Draw {
        void on(PDPageContentStream cs) throws IOException;
    }

    private String convert(String name, Draw draw) throws Exception {
        Path pdf = dir.resolve(name + ".pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                draw.on(cs);
            }
            doc.save(pdf.toFile());
        }
        Path out = dir.resolve(name + ".pptx");
        PdfToPptx.convert(pdf, out, PdfToPptx.Options.defaults());
        return SlideFixtures.text(SlideFixtures.parts(Files.readAllBytes(out)), "ppt/slides/slide1.xml");
    }

    private static void heading(PDPageContentStream cs) throws IOException {
        cs.beginText();
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 16);
        cs.newLineAtOffset(70.8f, 720);
        cs.showText("Quarterly summary");
        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 10);
        cs.newLineAtOffset(0, -30);
        cs.showText("The figures below are drawn as ruled lines and coloured blocks on the page.");
        cs.endText();
    }

    private static void rule(PDPageContentStream cs, float x, float y, float w, float h) throws IOException {
        cs.addRect(x, y, w, h);
        cs.fill();
    }

    private static int count(String xml, String regex) {
        Matcher m = Pattern.compile(regex, Pattern.DOTALL).matcher(xml);
        int n = 0;
        while (m.find()) {
            n++;
        }
        return n;
    }
}
