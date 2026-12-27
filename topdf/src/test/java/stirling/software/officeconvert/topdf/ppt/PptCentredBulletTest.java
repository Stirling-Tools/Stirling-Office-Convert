package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.apache.poi.sl.usermodel.TextParagraph.TextAlign;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class PptCentredBulletTest {

    @TempDir
    Path dir;

    @Test
    void aCentredParagraphKeepsItsBulletBesideTheText() throws IOException {
        int[] edges = edges(show -> {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setAnchor(new Rectangle2D.Double(100, 100, 400, 60));
            return box;
        });
        assertTrue(edges[0] > 220, "bullet at x=" + edges[0]);
    }

    @Test
    void aCentredParagraphInAScaledGroupKeepsItsBulletBesideTheText() throws IOException {
        int[] edges = edges(show -> {
            HSLFGroupShape group = show.createSlide().createGroup();
            group.setAnchor(new Rectangle2D.Double(100, 100, 400, 60));
            group.setInteriorAnchor(new Rectangle2D.Double(0, 0, 800, 120));
            HSLFTextBox box = new HSLFTextBox(group);
            box.setAnchor(new Rectangle2D.Double(0, 0, 800, 120));
            group.addShape(box);
            return box;
        });
        assertTrue(edges[0] > 220 && edges[1] < 400, "ink from x=" + edges[0] + " to " + edges[1]);
    }

    private int[] edges(Function<HSLFSlideShow, HSLFTextBox> make) throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFTextBox box = make.apply(show);
            box.setText("Hello");
            for (HSLFTextParagraph p : box.getTextParagraphs()) {
                p.setBullet(true);
                p.setBulletChar('■');
                p.setTextAlign(TextAlign.CENTER);
                p.setLeftMargin(36.0);
                p.setIndent(0.0);
                for (HSLFTextRun r : p.getTextRuns()) {
                    r.setFontSize(20.0);
                    r.setFontColor(Color.BLACK);
                }
            }
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("bullet.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("bullet.pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            int first = -1;
            int last = -1;
            for (int x = 100; x < 600; x++) {
                for (int y = 100; y < 160; y++) {
                    if ((img.getRGB(x, y) & 0xFF) < 128) {
                        first = first < 0 ? x : first;
                        last = x;
                        break;
                    }
                }
            }
            return new int[] {first, last};
        }
    }
}
