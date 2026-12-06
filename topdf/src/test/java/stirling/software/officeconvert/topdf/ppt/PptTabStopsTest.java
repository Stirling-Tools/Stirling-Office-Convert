package stirling.software.officeconvert.topdf.ppt;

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
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class PptTabStopsTest {

    @TempDir
    Path dir;

    private int firstInk(String... runs) throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setAnchor(new Rectangle2D.Double(50, 100, 600, 60));
            box.setLeftInset(0);
            box.setText(runs[0]);
            HSLFTextParagraph p = box.getTextParagraphs().get(0);
            for (int i = 1; i < runs.length; i++) {
                box.appendText(runs[i], false).setBold(i % 2 == 1);
            }
            for (HSLFTextRun r : p.getTextRuns()) {
                r.setFontSize(20.0);
                r.setFontFamily("Liberation Sans");
                r.setFontColor(Color.BLACK);
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("tabs.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("tabs.pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            for (int x = 0; x < img.getWidth(); x++) {
                for (int y = 100; y < 160; y++) {
                    if ((img.getRGB(x, y) & 0xFF) < 128) {
                        return x;
                    }
                }
            }
            return -1;
        }
    }

    @Test
    void tabsMoveTextToTheNextInchStop() throws IOException {
        int x = firstInk("\t\tX");
        assertTrue(x > 50 + 139 && x < 50 + 150, "x=" + x);
    }

    @Test
    void tabsInLaterRunsContinueFromTheEarlierOnes() throws IOException {
        int x = firstInk("\t\t", "\t\t", "X");
        assertTrue(x > 50 + 283 && x < 50 + 294, "x=" + x);
    }
}
