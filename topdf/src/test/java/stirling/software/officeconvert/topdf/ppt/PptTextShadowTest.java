package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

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
}
