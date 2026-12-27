package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherRecord;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class PptDefaultLinesTest {

    @TempDir
    Path dir;

    @Test
    void aShapeWithoutItsOwnLineSettingTakesTheDocumentDefaultLine() throws IOException {
        int dark = topEdge(9525);
        assertTrue(dark > 200 && dark < 600, "the top edge is drawn: " + dark);
    }

    @Test
    void theDocumentDefaultLineKeepsItsWidth() throws IOException {
        int dark = topEdge(76200);
        assertTrue(dark > 1000, "the top edge is 6pt thick: " + dark);
    }

    private int topEdge(int width) throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (EscherRecord r : show.getDocumentRecord().getPPDrawingGroup().getDggContainer()) {
                if (r instanceof AbstractEscherOptRecord o) {
                    o.removeEscherProperty(EscherPropertyTypes.LINESTYLE__NOLINEDRAWDASH);
                    o.removeEscherProperty(EscherPropertyTypes.LINESTYLE__COLOR);
                    o.addEscherProperty(new EscherSimpleProperty(EscherPropertyTypes.LINESTYLE__NOLINEDRAWDASH, 0x80008));
                    o.addEscherProperty(new EscherSimpleProperty(EscherPropertyTypes.LINESTYLE__COLOR, 0));
                    o.removeEscherProperty(EscherPropertyTypes.LINESTYLE__LINEWIDTH);
                    o.addEscherProperty(new EscherSimpleProperty(EscherPropertyTypes.LINESTYLE__LINEWIDTH, width));
                    o.sortProperties();
                }
            }
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setText("Boxed");
            box.setAnchor(new Rectangle2D.Double(100, 100, 300, 100));
            box.getEscherOptRecord().removeEscherProperty(EscherPropertyTypes.LINESTYLE__NOLINEDRAWDASH);
            box.getEscherOptRecord().removeEscherProperty(EscherPropertyTypes.LINESTYLE__COLOR);
            box.getEscherOptRecord().removeEscherProperty(EscherPropertyTypes.LINESTYLE__LINEWIDTH);
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("lines.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("lines.pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            int dark = 0;
            for (int x = 120; x < 380; x++) {
                for (int y = 97; y < 104; y++) {
                    dark += (img.getRGB(x, y) & 0xFF) < 128 ? 1 : 0;
                }
            }
            return dark;
        }
    }
}
