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

import stirling.software.officeconvert.topdf.testing.Fixtures;

class DocxPageColourTest {

    @TempDir
    Path dir;

    @Test
    void aPageColourPrintsWithoutTheDisplayBackgroundSetting() throws IOException {
        Fixtures.Zip z = Fixtures.edit(new DocxDoc().body(DocxDoc.p("Coloured page")).bytes());
        z.put("word/document.xml", z.text("word/document.xml").replace("<w:body>",
                "<w:background w:color=\"FF0000\"/><w:body>"));
        DocxDoc.Rendered r = DocxDoc.render(dir, "colour", z.bytes());
        try (PDDocument d = Loader.loadPDF(r.pdf().toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 36);
            assertEquals(0xFF0000, img.getRGB(5, 5) & 0xFFFFFF);
        }
    }
}
