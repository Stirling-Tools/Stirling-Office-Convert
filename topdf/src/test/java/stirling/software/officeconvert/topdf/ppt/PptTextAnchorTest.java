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
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.apache.poi.sl.usermodel.TextShape;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class PptTextAnchorTest {

    @TempDir
    Path dir;

    @Test
    void aTextBoxWithoutAnAnchorKeepsItsTextAtTheTop() throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setText("Top");
            box.setAnchor(new Rectangle2D.Double(100, 100, 400, 300));
            box.setRunType(TextShape.TextPlaceholder.CENTER_BODY.nativeId);
            box.getEscherOptRecord().removeEscherProperty(EscherPropertyTypes.TEXT__ANCHORTEXT);
            for (HSLFTextParagraph p : box.getTextParagraphs()) {
                for (HSLFTextRun r : p.getTextRuns()) {
                    r.setFontSize(20.0);
                    r.setFontColor(Color.BLACK);
                }
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("anchor.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("anchor.pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            int first = -1;
            for (int y = 100; y < 400 && first < 0; y++) {
                for (int x = 100; x < 500; x++) {
                    if ((img.getRGB(x, y) & 0xFF) < 128) {
                        first = y;
                        break;
                    }
                }
            }
            assertTrue(first >= 100 && first < 130, "first ink row " + first);
        }
    }
}
