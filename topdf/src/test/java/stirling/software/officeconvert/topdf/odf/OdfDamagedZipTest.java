package stirling.software.officeconvert.topdf.odf;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.Deflater;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class OdfDamagedZipTest {

    // A final block of the reserved type 3, which no inflater accepts
    private static final byte[] BAD_BLOCK = {7};

    private static final String KEPT = "<text:p>Kept text</text:p>";

    private static final String MANIFEST = "META-INF/manifest.xml";

    @TempDir
    Path dir;

    private static String longContent() {
        StringBuilder lost = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            lost.append("<text:p>Lost ").append(i * 7919L).append(' ').append(Integer.toHexString(i * 104729))
                    .append("</text:p>");
        }
        return OdfFixtures.content("", OdfFixtures.text(KEPT + lost));
    }

    private static int u16(byte[] b, int at) {
        return b[at] & 0xff | (b[at + 1] & 0xff) << 8;
    }

    private static int u32(byte[] b, int at) {
        return u16(b, at) | u16(b, at + 2) << 16;
    }

    private static int centralHeader(byte[] zip, String name) {
        int at = u32(zip, zip.length - 6);
        for (int left = u16(zip, zip.length - 12); left > 0; left--) {
            int nameLength = u16(zip, at + 28);
            if (new String(zip, at + 46, nameLength, StandardCharsets.UTF_8).equals(name)) {
                return at;
            }
            at += 46 + nameLength + u16(zip, at + 30) + u16(zip, at + 32);
        }
        throw new IllegalStateException(name);
    }

    private static int localHeader(byte[] zip, String name) {
        return u32(zip, centralHeader(zip, name) + 42);
    }

    // Overwrites the start of the entry's compressed data and leaves its sizes as they were
    private static byte[] withData(byte[] zip, String name, byte[] data) {
        int local = localHeader(zip, name);
        if (data.length > u32(zip, centralHeader(zip, name) + 20)) {
            throw new IllegalStateException("the damaged data must fit the entry");
        }
        byte[] out = zip.clone();
        System.arraycopy(data, 0, out, local + 30 + u16(zip, local + 26) + u16(zip, local + 28), data.length);
        return out;
    }

    // Deflate data that inflates to the text and then runs into a block no inflater accepts
    private static byte[] brokenAfter(String text) {
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try {
            deflater.setInput(text.getBytes(StandardCharsets.UTF_8));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = deflater.deflate(buffer, 0, buffer.length, Deflater.SYNC_FLUSH)) > 0;) {
                out.write(buffer, 0, n);
            }
            out.write(BAD_BLOCK, 0, BAD_BLOCK.length);
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    private Path odt(byte[] zip) throws IOException {
        return OdfFixtures.write(dir, "damaged.odt", zip);
    }

    private static byte[] whole() {
        return OdfFixtures.odf(OdfFixtures.TEXT, OdfFixtures.content("", OdfFixtures.text(KEPT)),
                OdfFixtures.styles("", "", ""));
    }

    private void convertsWholeWithAManifestWarning(byte[] zip) throws IOException {
        Path pdf = dir.resolve("out.pdf");
        OfficeToPdf.Result r = OfficeToPdf.convert(odt(zip), pdf);
        assertFalse(r.truncated(), r.toString());
        assertTrue(String.join("\n", r.warnings()).contains("manifest"), r.warnings().toString());
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            assertTrue(new PDFTextStripper().getText(doc).contains("Kept text"));
        }
    }

    private void keepsTheReadableStart(byte[] zip) throws IOException {
        Path pdf = dir.resolve("out.pdf");
        OfficeToPdf.Result r = OfficeToPdf.convert(odt(zip), pdf);
        assertTrue(r.truncated(), r.toString());
        assertTrue(String.join("\n", r.warnings()).contains("damaged"), r.warnings().toString());
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            assertTrue(new PDFTextStripper().getText(doc).contains("Kept text"));
        }
    }

    @Test
    void aManifestThatDoesNotInflateIsPassedOver() throws IOException {
        convertsWholeWithAManifestWarning(withData(whole(), MANIFEST, BAD_BLOCK));
    }

    @Test
    void aManifestWithABrokenLocalHeaderIsPassedOver() throws IOException {
        byte[] zip = whole();
        zip[localHeader(zip, MANIFEST)] = 'X';
        convertsWholeWithAManifestWarning(zip);
    }

    @Test
    void contentWhoseZipDataBreaksPartWayKeepsItsReadableStart() throws IOException {
        String content = longContent();
        String start = content.substring(0, content.indexOf(KEPT) + KEPT.length() + 300);
        keepsTheReadableStart(withData(OdfFixtures.odf(OdfFixtures.TEXT, content, null), "content.xml",
                brokenAfter(start)));
    }

    @Test
    void contentWhoseZipDataIsCutShortKeepsItsReadableStart() throws IOException {
        byte[] zip = OdfFixtures.odf(OdfFixtures.TEXT, longContent(), null);
        int central = centralHeader(zip, "content.xml");
        int half = u32(zip, central + 20) / 2;
        zip[central + 20] = (byte) half;
        zip[central + 21] = (byte) (half >> 8);
        zip[central + 22] = (byte) (half >> 16);
        zip[central + 23] = (byte) (half >> 24);
        keepsTheReadableStart(zip);
    }

    @Test
    void contentThatDoesNotInflateAtAllFailsWithAPlainReason() throws IOException {
        Path p = odt(withData(whole(), "content.xml", BAD_BLOCK));
        IOException e = assertThrows(IOException.class, () -> OfficeToPdf.convert(p, dir.resolve("x.pdf")));
        assertTrue(e.getMessage().contains("The document is damaged: content.xml cannot be read"), e.toString());
    }

    @Test
    void damagedStylesAreStillLeftOutWithoutLosingTheText() throws IOException {
        Path pdf = dir.resolve("out.pdf");
        OfficeToPdf.convert(odt(withData(whole(), "styles.xml", BAD_BLOCK)), pdf);
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            assertTrue(new PDFTextStripper().getText(doc).contains("Kept text"));
        }
    }
}
