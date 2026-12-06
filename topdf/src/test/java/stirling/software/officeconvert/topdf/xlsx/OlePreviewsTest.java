package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OlePreviewsTest {

    @TempDir
    Path dir;

    @Test
    void anEmbeddedObjectPrintsItsPreviewPicture() throws Exception {
        assertTrue(previewDrawn(""), "the preview picture is drawn");
    }

    @Test
    void aNonPrintingEmbeddedObjectLeavesItsPreviewOut() throws Exception {
        assertFalse(previewDrawn(" print=\"0\""), "the preview picture is left out");
        assertFalse(previewDrawn(" print=\"false\""), "the preview picture is left out");
    }

    private boolean previewDrawn(String print) throws Exception {
        BufferedImage red = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 20; x++) {
            for (int y = 0; y < 20; y++) {
                red.setRGB(x, y, 0xFF0000);
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(red, "png", png);
        String marker = "<xdr:col>%d</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>%d</xdr:row><xdr:rowOff>0</xdr:rowOff>";
        String sheet = "<sheetData><row r=\"1\">" + RawXlsx.inline("A1", "Object") + "</row></sheetData>"
                + "<oleObjects><mc:AlternateContent xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\">"
                + "<mc:Choice Requires=\"x14\"><oleObject progId=\"Package\" shapeId=\"1025\" r:id=\"rIdO\">"
                + "<objectPr defaultSize=\"0\"" + print + " r:id=\"rIdP\"><anchor moveWithCells=\"1\""
                + " xmlns:xdr=\"http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing\"><from>"
                + String.format(marker, 1, 2) + "</from><to>" + String.format(marker, 4, 10) + "</to></anchor></objectPr>"
                + "</oleObject></mc:Choice><mc:Fallback><oleObject progId=\"Package\" shapeId=\"1025\" r:id=\"rIdO\"/>"
                + "</mc:Fallback></mc:AlternateContent></oleObjects>";
        byte[] xlsx = new RawXlsx().sheet("S", sheet).binary("xl/media/image1.png", "png", "image/png", png.toByteArray())
                .rel("xl/worksheets/sheet1.xml", "rIdP", "image", "../media/image1.png").bytes();
        XlsxTesting.convert(dir, "ole" + print.length() + ".xlsx", xlsx);
        try (PDDocument doc = Loader.loadPDF(dir.resolve("ole" + print.length() + ".xlsx.pdf").toFile())) {
            BufferedImage page = new PDFRenderer(doc).renderImage(0, 1f);
            boolean found = false;
            for (int y = 0; y < page.getHeight() && !found; y++) {
                for (int x = 0; x < page.getWidth() && !found; x++) {
                    found = (page.getRGB(x, y) & 0xFFFFFF) == 0xFF0000;
                }
            }
            return found;
        }
    }
}
