package stirling.software.officeconvert.topdf.docx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocxVmlShapeTypeTest {

    @TempDir
    Path dir;

    @Test
    void aShapeTakesTheStrokeAndFillDefaultsOfItsShapeType() throws IOException {
        String body = "<w:p><w:r><w:object><v:shapetype id=\"frame75\" coordsize=\"21600,21600\" o:spt=\"75\""
                + " path=\"m@4@5l@4@11@9@11@9@5xe\" filled=\"f\" stroked=\"f\"/><v:shape id=\"control1\""
                + " style=\"width:195.75pt;height:58.4pt\" type=\"#frame75\"/></w:object></w:r></w:p>";
        DocxDoc.Rendered r = DocxDoc.render(dir, "control", new DocxDoc().body(body).bytes());
        try (PDDocument d = Loader.loadPDF(r.pdf().toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            int ink = 0;
            for (int y = 0; y < img.getHeight(); y++) {
                for (int x = 0; x < img.getWidth(); x++) {
                    if ((img.getRGB(x, y) & 0xFFFFFF) != 0xFFFFFF) {
                        ink++;
                    }
                }
            }
            assertEquals(0, ink);
        }
    }
}
