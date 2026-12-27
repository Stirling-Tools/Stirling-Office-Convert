package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.font.FontFace;
import stirling.software.officeconvert.topdf.font.FontLibrary;
import stirling.software.officeconvert.topdf.font.FontSet;
import stirling.software.officeconvert.topdf.testing.TestFonts;

class PptTextShadowTest {

    @TempDir
    Path dir;

    @Test
    void shadowedTextCastsAShadowWithoutASecondCopyOfTheText() throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setText("Shadow");
            box.setAnchor(new Rectangle2D.Double(100, 100, 400, 100));
            for (HSLFTextParagraph p : box.getTextParagraphs()) {
                for (HSLFTextRun r : p.getTextRuns()) {
                    r.setFontSize(44.0);
                    r.setFontColor(Color.WHITE);
                    r.setShadowed(true);
                }
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("shadow.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("shadow.pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            int dark = 0;
            for (int y = 100; y < 200; y++) {
                for (int x = 100; x < 500; x++) {
                    dark += (img.getRGB(x, y) & 0xFF) < 235 ? 1 : 0;
                }
            }
            assertTrue(dark > 50, "shadow pixels: " + dark);
            assertEquals("Shadow", new PDFTextStripper().getText(d).strip());
        }
    }

    private int[] ink(String text, String family, boolean bold, boolean italic, boolean shadowed,
            OfficeToPdf.Options options) throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setText(text);
            box.setAnchor(new Rectangle2D.Double(100, 100, 500, 100));
            for (HSLFTextParagraph p : box.getTextParagraphs()) {
                for (HSLFTextRun r : p.getTextRuns()) {
                    r.setFontSize(44.0);
                    r.setFontFamily(family);
                    r.setBold(bold);
                    r.setItalic(italic);
                    r.setFontColor(shadowed ? Color.WHITE : Color.BLACK);
                    r.setShadowed(shadowed);
                }
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("ink.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("ink.pdf");
        OfficeToPdf.convert(in, pdf, options);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            int left = Integer.MAX_VALUE;
            int right = -1;
            int count = 0;
            for (int y = 90; y < 210; y++) {
                for (int x = 90; x < 620; x++) {
                    if ((img.getRGB(x, y) & 0xFF) < 200) {
                        left = Math.min(left, x);
                        right = Math.max(right, x);
                        count++;
                    }
                }
            }
            return new int[] {left, right, count};
        }
    }

    private void shadowMatchesText(String text, String family, boolean bold, boolean italic) throws IOException {
        shadowMatchesText(text, family, bold, italic, OfficeToPdf.Options.defaults());
    }

    private OfficeToPdf.Options isolated(Path fonts) {
        return OfficeToPdf.Options.defaults().fonts(FontSet.builder().directory(fonts).systemFonts(false).build());
    }

    private void shadowMatchesText(String text, String family, boolean bold, boolean italic,
            OfficeToPdf.Options options) throws IOException {
        int[] text0 = ink(text, family, bold, italic, false, options);
        int[] shadow = ink(text, family, bold, italic, true, options);
        assertTrue(shadow[2] > text0[2] / 20, "shadow" + Arrays.toString(shadow) + " text " + Arrays.toString(text0));
        assertTrue(shadow[1] - text0[1] >= 0 && shadow[1] - text0[1] <= 4,
                "shadow ends at " + shadow[1] + ", text at " + text0[1]);
    }

    @Test
    void textThatNeedsShapingCastsAShadow() throws IOException {
        shadowMatchesText("été שלום", "Liberation Sans", false, false);
    }

    @Test
    void charactersFromAFallbackFontCastAShadow() throws IOException {
        shadowMatchesText("中文中文", "Liberation Sans", false, false);
    }

    @Test
    void aSyntheticStyleIsAppliedToTheShadow() throws IOException {
        Path fonts = Files.createDirectories(dir.resolve("regular-only"));
        Files.write(fonts.resolve("Plain.ttf"), TestFonts.renamed("Shadow Plain"));
        FontFace face = FontLibrary.of(List.of(fonts)).find("Shadow Plain", true, true);
        assertTrue(face.syntheticBold() && face.syntheticItalic(), face.family());
        shadowMatchesText("Shadow", "Shadow Plain", true, true, isolated(fonts));
    }

    @Test
    void aNarrowStandInIsAppliedToTheShadow() throws IOException {
        Path fonts = Files.createDirectories(dir.resolve("bundled-only"));
        FontFace face = FontLibrary.of(List.of(fonts)).find("Arial Narrow", false, false);
        assertTrue(face.glyphStretch() < 0.9f || face.scaledPerGlyph(), face.family());
        shadowMatchesText("MMMMMM", "Arial Narrow", false, false, isolated(fonts));
    }

    @Test
    void aFittedSymbolCastsAShadowOfItsOwnSize() throws IOException {
        Path fonts = Files.createDirectories(dir.resolve("symbols"));
        FontFace face = FontLibrary.of(List.of(fonts)).find("Wingdings", false, false);
        assertTrue(face.symbolFit(0xF0A7) != null, face.family());
        shadowMatchesText("", "Wingdings", false, false, isolated(fonts));
    }

    @Test
    void aLongSyntheticBoldLineCastsItsShadowQuickly() throws IOException {
        Path fonts = Files.createDirectories(dir.resolve("long-bold"));
        Files.write(fonts.resolve("Plain.ttf"), TestFonts.renamed("Shadow Plain"));
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setText("The quick brown fox jumps over the lazy dog. ".repeat(9));
            box.setWordWrap(false);
            box.setAnchor(new Rectangle2D.Double(20, 100, 680, 40));
            for (HSLFTextParagraph p : box.getTextParagraphs()) {
                for (HSLFTextRun r : p.getTextRuns()) {
                    r.setFontSize(8.0);
                    r.setFontFamily("Shadow Plain");
                    r.setBold(true);
                    r.setShadowed(true);
                }
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("long.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("long.pdf");
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> OfficeToPdf.convert(in, pdf, isolated(fonts)));
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            assertTrue(new PDFTextStripper().getText(d).contains("lazy dog"));
        }
    }
}
