package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OlePreviewsTest {

    private static final String PLAIN_FALLBACK = "<oleObject progId=\"Package\" shapeId=\"1025\" r:id=\"rIdO\"/>";

    private static final String MARKER = "<xdr:col>%d</xdr:col><xdr:colOff>0</xdr:colOff><xdr:row>%d</xdr:row>"
            + "<xdr:rowOff>0</xdr:rowOff>";

    @TempDir
    Path dir;

    @Test
    void anEmbeddedObjectPrintsItsPreviewPicture() throws Exception {
        assertTrue(has(page("plain", "", PLAIN_FALLBACK, false), 0xFF0000), "the preview picture is drawn");
    }

    @Test
    void aNonPrintingEmbeddedObjectLeavesItsPreviewOut() throws Exception {
        assertFalse(has(page("zero", " print=\"0\"", PLAIN_FALLBACK, false), 0xFF0000), "left out");
        assertFalse(has(page("false", " print=\"false\"", PLAIN_FALLBACK, false), 0xFF0000), "left out");
    }

    @Test
    void onlyOneAlternativeOfAnEmbeddedObjectIsPrinted() throws Exception {
        String fallback = "<oleObject progId=\"Package\" shapeId=\"1025\" r:id=\"rIdO\">" + objectPr("", "rIdB")
                + "</oleObject>";
        BufferedImage page = page("both", "", fallback, false);
        assertTrue(has(page, 0xFF0000), "the chosen preview is drawn");
        assertFalse(has(page, 0x0000FF), "the fallback preview is not drawn over it");
    }

    @Test
    void anAlternativeThatNeedsAnUnknownNamespaceIsPassedOver() throws Exception {
        String fallback = "<oleObject progId=\"Package\" shapeId=\"1025\" r:id=\"rIdO\">" + objectPr("", "rIdB")
                + "</oleObject>";
        BufferedImage page = page("unknown", "", fallback, false, "xmlns:z=\"urn:unknown\" Requires=\"z\"");
        assertFalse(has(page, 0xFF0000), "the alternative that needs urn:unknown is not used");
        assertTrue(has(page, 0x0000FF), "the fallback preview is drawn");
    }

    @Test
    void aWorksheetSavedAsUtf16KeepsItsPreview() throws Exception {
        assertTrue(has(page("wide", "", PLAIN_FALLBACK, true), 0xFF0000), "the preview picture is drawn");
    }

    private static String objectPr(String print, String rel) {
        return "<objectPr defaultSize=\"0\"" + print + " r:id=\"" + rel + "\"><anchor moveWithCells=\"1\""
                + " xmlns:xdr=\"http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing\"><from>"
                + String.format(MARKER, 1, 2) + "</from><to>" + String.format(MARKER, 4, 10) + "</to></anchor></objectPr>";
    }

    private static byte[] png(int rgb) throws Exception {
        BufferedImage img = new BufferedImage(20, 20, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 20; x++) {
            for (int y = 0; y < 20; y++) {
                img.setRGB(x, y, rgb);
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);
        return png.toByteArray();
    }

    private BufferedImage page(String name, String print, String fallback, boolean utf16) throws Exception {
        return page(name, print, fallback, utf16, "Requires=\"x14\"");
    }

    private BufferedImage page(String name, String print, String fallback, boolean utf16, String requires)
            throws Exception {
        String sheet = "<sheetData><row r=\"1\">" + RawXlsx.inline("A1", "Object") + "</row></sheetData>"
                + "<oleObjects><mc:AlternateContent xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\">"
                + "<mc:Choice " + requires + "><oleObject progId=\"Package\" shapeId=\"1025\" r:id=\"rIdO\">"
                + objectPr(print, "rIdP") + "</oleObject></mc:Choice><mc:Fallback>" + fallback
                + "</mc:Fallback></mc:AlternateContent></oleObjects>";
        byte[] xlsx = new RawXlsx().sheet("S", sheet).binary("xl/media/image1.png", "png", "image/png", png(0xFF0000))
                .binary("xl/media/image2.png", "png", "image/png", png(0x0000FF))
                .rel("xl/worksheets/sheet1.xml", "rIdP", "image", "../media/image1.png")
                .rel("xl/worksheets/sheet1.xml", "rIdB", "image", "../media/image2.png").bytes();
        if (utf16) {
            xlsx = utf16Sheet(xlsx);
        }
        XlsxTesting.convert(dir, name + ".xlsx", xlsx);
        try (PDDocument doc = Loader.loadPDF(dir.resolve(name + ".xlsx.pdf").toFile())) {
            return new PDFRenderer(doc).renderImage(0, 1f);
        }
    }

    private static boolean has(BufferedImage page, int rgb) {
        for (int y = 0; y < page.getHeight(); y++) {
            for (int x = 0; x < page.getWidth(); x++) {
                if ((page.getRGB(x, y) & 0xFFFFFF) == rgb) {
                    return true;
                }
            }
        }
        return false;
    }

    private static byte[] utf16Sheet(byte[] xlsx) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(xlsx));
                ZipOutputStream out = new ZipOutputStream(bytes)) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                byte[] data = in.readAllBytes();
                if (e.getName().equals("xl/worksheets/sheet1.xml")) {
                    String xml = new String(data, StandardCharsets.UTF_8).replace("encoding=\"UTF-8\"",
                            "encoding=\"UTF-16\"");
                    data = xml.getBytes(StandardCharsets.UTF_16);
                }
                out.putNextEntry(new ZipEntry(e.getName()));
                out.write(data);
                out.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
}
