package stirling.software.officeconvert.pdfa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.memory.Admission;

class PdfToPdfATest {

    @TempDir
    Path dir;

    @Test
    void levelsParseFromCommonSpellings() {
        assertEquals(PdfALevel.A2B, PdfALevel.parse("2b"));
        assertEquals(PdfALevel.A1B, PdfALevel.parse("PDF/A-1b"));
        assertEquals(PdfALevel.A3U, PdfALevel.parse("pdfa-3u"));
        assertEquals(PdfALevel.A2B, PdfALevel.parse("2"));
        assertEquals(PdfALevel.A2A, PdfALevel.parse("2a"));
        assertEquals(PdfALevel.A4, PdfALevel.parse("PDF/A-4"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> PdfALevel.parse("5"));
        assertTrue(e.getMessage().contains("1a, 1b, 2a"));
    }

    @Test
    void optionsRejectNonsense() {
        PdfToPdfA.Options o = PdfToPdfA.Options.defaults();
        assertThrows(IllegalArgumentException.class, () -> o.timeout(Duration.ofSeconds(-1)));
        assertThrows(IllegalArgumentException.class, () -> o.maxPages(-1));
        assertThrows(IllegalArgumentException.class, () -> o.flattenDpi(10));
        assertFalse(o.password("secret").toString().contains("secret"));
    }

    @Test
    void aDocumentOverThePageLimitIsRefusedAndNothingIsWritten() throws Exception {
        Path in = dir.resolve("many.pdf");
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < 5; i++) {
                d.addPage(new PDPage());
            }
            d.save(in.toFile());
        }
        Path out = dir.resolve("out.pdf");
        PdfToPdfA.TooManyPages e = assertThrows(PdfToPdfA.TooManyPages.class,
                () -> PdfToPdfA.convert(in, out, PdfToPdfA.Options.defaults().maxPages(4)));
        assertEquals(5, e.pages());
        assertEquals(4, e.limit());
        assertEquals("The PDF has 5 pages, more than the limit of 4", e.getMessage());
        assertFalse(Files.exists(out));
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(List.of("many.pdf"), files.map(p -> p.getFileName().toString()).toList());
        }
    }

    @Test
    void anOpenDocumentOverThePageLimitIsRefusedWithTheCounts() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (PDDocument d = new PDDocument()) {
            for (int i = 0; i < 3; i++) {
                d.addPage(new PDPage());
            }
            PdfToPdfA.TooManyPages e = assertThrows(PdfToPdfA.TooManyPages.class,
                    () -> PdfToPdfA.convert(d, bytes, PdfToPdfA.Options.defaults().maxPages(2)));
            assertEquals(3, e.pages());
            assertEquals(2, e.limit());
        }
        assertEquals(0, bytes.size());
    }

    @Test
    void aConversionTakingTheLastSlotDoesNotWaitOnItself() throws Exception {
        Path in = dir.resolve("plain.pdf");
        try (PDDocument d = new PDDocument()) {
            d.addPage(new PDPage());
            d.save(in.toFile());
        }
        int slots = Math.max(2, 2 * Runtime.getRuntime().availableProcessors());
        List<Admission.Ticket> held = new ArrayList<>();
        try {
            for (int i = 0; i < slots - 1; i++) {
                held.add(Admission.jvm().enter(0));
            }
            PdfToPdfA.convert(in, dir.resolve("out.pdf"), PdfToPdfA.Options.defaults().timeout(Duration.ofSeconds(10)));
        } finally {
            held.forEach(Admission.Ticket::close);
        }
        assertTrue(Files.exists(dir.resolve("out.pdf")));
    }

    @Test
    void levelARefusesAnUntaggedFileAndFixesATaggedOne() throws Exception {
        Path plain = Samples.write(dir, "s01_std14_unembedded");
        IOException e = assertThrows(IOException.class, () -> PdfToPdfA.convert(plain, dir.resolve("a.pdf"),
                PdfToPdfA.Options.defaults().level(PdfALevel.A2A)));
        assertTrue(e.getMessage().contains("tagged"), e.getMessage());
        Path tagged = Samples.write(dir, "s21_tagged");
        Path out = dir.resolve("tagged.pdf");
        PdfToPdfA.Result r = PdfToPdfA.convert(tagged, out, PdfToPdfA.Options.defaults().level(PdfALevel.A1A));
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("Paragraph")), r.warnings().toString());
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            var root = d.getDocumentCatalog().getStructureTreeRoot().getCOSObject();
            var roles = root.getCOSDictionary(org.apache.pdfbox.cos.COSName.getPDFName("RoleMap"));
            assertEquals("NonStruct", roles.getNameAsString("Paragraph"));
            assertEquals(null, roles.getDictionaryObject("P"));
            assertTrue(d.getDocumentCatalog().getMarkInfo().isMarked());
        }
        VeraPdf.assertCompliant(out, PdfALevel.A1A);
    }

    @Test
    void levelAOnAnUntaggedFileFallsBackToLevelBWhenAllowedAndSaysSo() throws Exception {
        Path plain = Samples.write(dir, "s01_std14_unembedded");
        Path out = dir.resolve("fallback.pdf");
        PdfToPdfA.Result r = PdfToPdfA.convert(plain, out,
                PdfToPdfA.Options.defaults().level(PdfALevel.A2A).levelFallback(true));
        assertEquals(PdfALevel.A2A, r.level());
        assertEquals(PdfALevel.A2B, r.achievedLevel());
        assertEquals(2, r.achievedPart());
        assertEquals("B", r.achievedConformance());
        assertTrue(r.levelReduced());
        assertTrue(r.warnings().stream().anyMatch(w -> w.startsWith(
                "Converted to PDF/A-2b instead of the requested PDF/A-2a: The PDF has no tagged structure")),
                r.warnings().toString());
        VeraPdf.assertCompliant(out, PdfALevel.A2B);
    }

    @Test
    void levelAWithContentOutsideTheStructureFallsBackWithTheReason() throws Exception {
        Path tagged = Samples.write(dir, "s21_tagged");
        Path loose = dir.resolve("loose.pdf");
        try (PDDocument d = Loader.loadPDF(tagged.toFile())) {
            try (var cs = new org.apache.pdfbox.pdmodel.PDPageContentStream(d, d.getPage(0),
                    org.apache.pdfbox.pdmodel.PDPageContentStream.AppendMode.APPEND, false)) {
                cs.addRect(10, 10, 20, 20);
                cs.fill();
                cs.beginText();
                cs.setFont(new org.apache.pdfbox.pdmodel.font.PDType1Font(
                        org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA), 12);
                cs.showText("loose");
                cs.endText();
            }
            d.save(loose.toFile());
        }
        assertThrows(IOException.class, () -> PdfToPdfA.convert(loose, dir.resolve("refused.pdf"),
                PdfToPdfA.Options.defaults().level(PdfALevel.A1A)));
        Path out = dir.resolve("loose-b.pdf");
        PdfToPdfA.Result r = PdfToPdfA.convert(loose, out,
                PdfToPdfA.Options.defaults().level(PdfALevel.A1A).levelFallback(true));
        assertEquals(PdfALevel.A1B, r.achievedLevel());
        assertTrue(r.warnings().stream().anyMatch(w -> w.startsWith("Converted to PDF/A-1b instead of the requested "
                + "PDF/A-1a: PDF/A-1a needs every piece of content tagged") && w.contains("text outside")),
                r.warnings().toString());
        VeraPdf.assertCompliant(out, PdfALevel.A1B);
    }

    @Test
    void aMetLevelIsTheAchievedLevel() throws Exception {
        Path tagged = Samples.write(dir, "s21_tagged");
        PdfToPdfA.Result r = PdfToPdfA.convert(tagged, dir.resolve("met.pdf"),
                PdfToPdfA.Options.defaults().level(PdfALevel.A2A).levelFallback(true));
        assertEquals(PdfALevel.A2A, r.achievedLevel());
        assertEquals("A", r.achievedConformance());
        assertFalse(r.levelReduced());
    }

    @Test
    void aBrokenStructureTreeEntryIsSkipped() throws Exception {
        Path tagged = Samples.write(dir, "s21_tagged");
        Path broken = dir.resolve("broken-tags.pdf");
        try (PDDocument d = Loader.loadPDF(tagged.toFile())) {
            var root = d.getDocumentCatalog().getStructureTreeRoot().getCOSObject();
            var kids = new org.apache.pdfbox.cos.COSArray();
            kids.add(org.apache.pdfbox.cos.COSNull.NULL);
            kids.add(root.getDictionaryObject(org.apache.pdfbox.cos.COSName.K));
            root.setItem(org.apache.pdfbox.cos.COSName.K, kids);
            d.save(broken.toFile());
        }
        Path out = dir.resolve("broken-tags-a.pdf");
        PdfToPdfA.convert(broken, out, PdfToPdfA.Options.defaults().level(PdfALevel.A2A));
        VeraPdf.assertCompliant(out, PdfALevel.A2A);
    }

    @Test
    void aSlowConversionTimesOut() throws Exception {
        Path in = Samples.write(dir, "s01_std14_unembedded");
        Path out = dir.resolve("out.pdf");
        assertThrows(PdfToPdfA.TimedOut.class,
                () -> PdfToPdfA.convert(in, out, PdfToPdfA.Options.defaults().timeout(Duration.ofNanos(1))));
        assertFalse(Files.exists(out));
    }

    @Test
    void anInterruptedCallerStopsAtOnce() throws Exception {
        Path in = Samples.write(dir, "s01_std14_unembedded");
        Path out = dir.resolve("out.pdf");
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread t = new Thread(() -> {
            Thread.currentThread().interrupt();
            try {
                PdfToPdfA.convert(in, out, PdfToPdfA.Options.defaults());
            } catch (Throwable e) {
                thrown.set(e);
            }
        });
        t.start();
        t.join();
        assertTrue(thrown.get() instanceof InterruptedIOException, String.valueOf(thrown.get()));
        assertFalse(Files.exists(out));
    }

    @Test
    void notAPdfFailsWithAReason() throws Exception {
        Path in = dir.resolve("text.pdf");
        Files.writeString(in, "hello");
        IOException e = assertThrows(IOException.class, () -> PdfToPdfA.convert(in, dir.resolve("o.pdf")));
        assertTrue(e.getMessage().contains("not a PDF"), e.getMessage());
    }

    @Test
    void anOpenDocumentConvertsToAStream() throws Exception {
        Path in = Samples.write(dir, "s17_all_in_one");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PdfToPdfA.Result r;
        try (PDDocument d = Loader.loadPDF(in.toFile())) {
            r = PdfToPdfA.convert(d, bytes, PdfToPdfA.Options.defaults().level(PdfALevel.A3B));
        }
        assertEquals(PdfALevel.A3B, r.level());
        assertEquals(1, r.pages());
        Path out = dir.resolve("out.pdf");
        Files.write(out, bytes.toByteArray());
        VeraPdf.assertCompliant(out, PdfALevel.A3B);
    }

    @Test
    void aConvertedFileConvertsAgainUnchangedInLookAndStaysCompliant() throws Exception {
        Converted.convert(dir, "s08_cmyk_lab_separation", PdfALevel.A2B);
        Path first = Converted.out(dir, "s08_cmyk_lab_separation", PdfALevel.A2B);
        Path second = dir.resolve("again.pdf");
        PdfToPdfA.Result r = PdfToPdfA.convert(first, second, PdfToPdfA.Options.defaults());
        assertTrue(r.substitutedFonts().isEmpty());
        VeraPdf.assertCompliant(second, PdfALevel.A2B);
        assertEquals(Converted.text(first), Converted.text(second));
    }
}
