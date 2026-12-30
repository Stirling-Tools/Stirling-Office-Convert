package stirling.software.officeconvert.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.OfficeConvert;
import stirling.software.officeconvert.PdfToPptx;
import stirling.software.officeconvert.testing.Workers;

class PdfToPptSettingsTest {

    @TempDir static Path dir;
    static Path deck;

    @BeforeAll
    static void deck() throws IOException {
        deck = dir.resolve("deck.pdf");
        try (PDDocument doc = new PDDocument()) {
            for (String title : new String[] {"First page", "Second page", "Third page"}) {
                PDPage page = new PDPage(new PDRectangle(720, 540));
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 32);
                    cs.newLineAtOffset(60, 440);
                    cs.showText(title);
                    cs.endText();
                }
            }
            doc.save(deck.toFile());
        }
    }

    private static String text(HSLFSlideShow show) {
        StringBuilder all = new StringBuilder();
        show.getSlides().forEach(slide -> slide.getTextParagraphs()
                .forEach(box -> all.append(HSLFTextParagraph.getRawText(box)).append('\n')));
        return all.toString();
    }

    @Test
    void settingsAreMappedToTheSameSlideOptions() {
        OfficeConvert.Settings settings = OfficeConvert.Settings.defaults().pages(2, 3).password("secret").tables(false)
                .pictureFallback(true).figureDpi(96f);
        assertEquals(new PdfToPptx.Options(2, 3, false, 96f, "secret", true, settings.pictures()), settings.slides());
    }

    @Test
    void aFileIsConvertedWithThePagesTheSettingsChoose() throws IOException {
        Path ppt = dir.resolve("chosen.ppt");
        PdfToPpt.convert(deck, ppt, OfficeConvert.Settings.defaults().pages(2, 3));
        try (InputStream in = Files.newInputStream(ppt); HSLFSlideShow show = new HSLFSlideShow(in)) {
            assertEquals(2, show.getSlides().size());
            String text = text(show);
            assertFalse(text.contains("First page"), text);
            assertTrue(text.contains("Second page") && text.contains("Third page"), text);
        }
    }

    @Test
    void aLoadedPdfReachesTheCallersStreamOnlyFromTheCallingThread() throws IOException {
        Set<Thread> writers = ConcurrentHashMap.newKeySet();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        OutputStream out = new OutputStream() {
            @Override
            public void write(int b) {
                writers.add(Thread.currentThread());
                bytes.write(b);
            }

            @Override
            public void write(byte[] b, int off, int len) {
                writers.add(Thread.currentThread());
                bytes.write(b, off, len);
            }
        };
        try (PDDocument doc = Loader.loadPDF(deck.toFile())) {
            PdfToPpt.convert(doc, out, OfficeConvert.Settings.defaults());
        }
        assertEquals(Set.of(Thread.currentThread()), writers);
        try (HSLFSlideShow show = new HSLFSlideShow(new ByteArrayInputStream(bytes.toByteArray()))) {
            assertEquals(3, show.getSlides().size());
            assertTrue(text(show).contains("First page"));
        }
    }

    @Test
    void theSettingsTimeoutStopsTheConversionAndWritesNothing() throws Exception {
        Path pdf = dir.resolve("slow.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            PDStream content = new PDStream(doc);
            try (OutputStream os = content.createOutputStream(COSName.FLATE_DECODE)) {
                os.write("q Q ".repeat(4_000_000).getBytes(StandardCharsets.ISO_8859_1));
            }
            page.setContents(content);
            doc.save(pdf.toFile());
        }
        OfficeConvert.Settings settings = OfficeConvert.Settings.defaults().timeout(Duration.ofMillis(100));
        Set<Thread> before = Workers.named("office-convert");
        Set<Path> parts = parts();

        Path ppt = dir.resolve("slow.ppt");
        assertThrows(OfficeConvert.TimedOut.class, () -> PdfToPpt.convert(pdf, ppt, settings));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            assertThrows(OfficeConvert.TimedOut.class, () -> PdfToPpt.convert(doc, bytes, settings));
            // a stopped worker may still read the document, so it ends before the document closes
            Workers.awaitNew(before, "office-convert");
        }

        assertEquals(0, bytes.size());
        assertFalse(Files.exists(ppt));
        try (Stream<Path> left = Files.list(dir)) {
            assertTrue(left.noneMatch(p -> p.getFileName().toString().endsWith(".part")), "a partial file was left");
        }
        assertEquals(parts, parts(), "a partial file was left in the temporary folder");
    }

    // Where the part file for a stream waits, since a stream has no folder of its own
    private static Set<Path> parts() throws IOException {
        try (Stream<Path> files = Files.list(Path.of(System.getProperty("java.io.tmpdir")))) {
            return files.filter(p -> p.getFileName().toString().matches("office-convert-.*\\.part"))
                    .collect(Collectors.toSet());
        }
    }
}
