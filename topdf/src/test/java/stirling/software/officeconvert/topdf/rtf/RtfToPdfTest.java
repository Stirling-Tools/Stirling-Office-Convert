package stirling.software.officeconvert.topdf.rtf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.TreeSet;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.testing.NoNetwork;

class RtfToPdfTest {

    @TempDir
    Path dir;

    private Path pdf(String name, String rtf) throws IOException {
        Path in = Files.write(dir.resolve(name), rtf.getBytes(StandardCharsets.ISO_8859_1));
        Path out = dir.resolve(name + ".pdf");
        OfficeToPdf.convert(in, out, OfficeToPdf.Options.defaults().timeout(Duration.ofMinutes(2)));
        return out;
    }

    private String convert(String name, String rtf) throws IOException {
        try (PDDocument doc = Loader.loadPDF(pdf(name, rtf).toFile())) {
            return doc.getNumberOfPages() + "\n" + new PDFTextStripper().getText(doc);
        }
    }

    @Test
    void aContentsEntryJumpsToItsHeading() throws IOException {
        String rtf = "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Arial;}}\\pard{\\field\\fldedit"
                + "{\\*\\fldinst { TOC \\\\o \"1-3\" \\\\h }}{\\fldrslt {\\field"
                + "{\\*\\fldinst { HYPERLINK \\\\l \"_Toc1\" }{{\\*\\datafield 08d0c9ea}}}{\\fldrslt {Chapter one\\tab}"
                + "{\\field{\\*\\fldinst { PAGEREF _Toc1 \\\\h }}{\\fldrslt {2}}}}}\\par}}"
                + "\\pard\\page %sChapter one%s\\par}";
        try (PDDocument doc = Loader.loadPDF(pdf("toc.rtf",
                rtf.formatted("{\\*\\bkmkstart _Toc1}", "{\\*\\bkmkend _Toc1}")).toFile())) {
            assertEquals(2, doc.getNumberOfPages());
            Set<Integer> targets = new TreeSet<>();
            for (PDAnnotation a : doc.getPage(0).getAnnotations()) {
                if (a instanceof PDAnnotationLink link && link.getDestination() instanceof PDPageDestination d) {
                    targets.add(doc.getPages().indexOf(d.getPage()));
                }
            }
            assertEquals(Set.of(1), targets, "the contents entry links to the page of its heading");
            String text = doc.getNumberOfPages() + "\n" + new PDFTextStripper().getText(doc);
            assertEquals(convert("plain.rtf", rtf.replace("%s", "")), text, "bookmarks leave the pages as they were");
        }
    }

    @Test
    void bookmarksInAPageFieldOrASymbolFontCanBeJumpedTo() throws IOException {
        String head = "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Arial;}{\\f1\\ftech\\fcharset2 Symbol;}}\\pard{\\field"
                + "{\\*\\fldinst HYPERLINK \\\\l \"target\"}{\\fldrslt go}}\\par\\pard\\page ";
        String[] places = {"{\\field{\\*\\fldinst PAGE}{\\fldrslt {\\*\\bkmkstart target}2}}",
            "{\\f1 {\\*\\bkmkstart target}abc}"};
        for (int i = 0; i < places.length; i++) {
            Path out = pdf("mark" + i + ".rtf", head + places[i] + "\\par}");
            try (PDDocument doc = Loader.loadPDF(out.toFile())) {
                PDAnnotationLink link = (PDAnnotationLink) doc.getPage(0).getAnnotations().get(0);
                PDPageDestination d = (PDPageDestination) link.getDestination();
                assertEquals(1, doc.getPages().indexOf(d.getPage()), places[i]);
            }
        }
    }

    @Test
    void notesRestartInASectionThatBeginsOnTheSamePage() throws IOException {
        String note = "{\\super\\chftn}{\\footnote\\pard{\\super\\chftn} Note.}\\par";
        for (String restart : new String[] {"\\ftnrestart", ""}) {
            String text = convert("sections" + restart.length() + ".rtf", "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Arial;}}"
                    + restart + "\\pard Aaa" + note + "\\pard Bbb" + note + "\\sect\\sbknone\\pard Ccc" + note + "}")
                    .replaceAll("\\s+", "");
            assertTrue(text.startsWith("1") && text.contains("Aaa1") && text.contains("Bbb2"), text);
            assertTrue(text.contains(restart.isEmpty() ? "Ccc3" : "Ccc1"), text);
        }
    }

    @Test
    void anRtfFileConverts() throws IOException {
        String text = convert("letter.rtf", "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Arial;}}\\pard Dear reader,\\par"
                + "\\pard\\qc Centred caf\\'e9\\page Second page\\par}");
        assertTrue(text.startsWith("2\n"), text);
        assertTrue(text.contains("Dear reader,") && text.contains("Centred caf\u00e9") && text.contains("Second page"),
                text);
    }

    @Test
    void notesAreNumberedInTheFormatTheFileAsksFor() throws IOException {
        String text = convert("notes.rtf", "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Arial;}}\\ftnnrlc\\ftnstart3\\aftnnar"
                + "\\pard Body{\\super\\chftn}{\\footnote\\pard{\\super\\chftn} Foot note.}\\par"
                + "\\pard Last{\\super\\chftn}{\\footnote\\ftnalt\\pard{\\super\\chftn} End note.}\\par}")
                .replaceAll("\\s+", "");
        assertTrue(text.contains("iiiFootnote.") && text.contains("Bodyiii"), text);
        assertTrue(text.contains("1Endnote.") && text.contains("Last1"), text);
    }

    @Test
    void aDocThatIsReallyRtfConverts() throws IOException {
        assertEquals(OfficeToPdf.Format.DOCX, OfficeToPdf.Format.of(Files.write(dir.resolve("old.doc"),
                "{\\rtf1 x}".getBytes(StandardCharsets.US_ASCII))));
        String text = convert("saved.doc", "{\\rtf1\\ansi Saved as doc\\par}");
        assertTrue(text.contains("Saved as doc"), text);
    }

    @Test
    void linksAndIncludedPicturesAreNeverFetched() throws IOException {
        try (NoNetwork net = NoNetwork.start()) {
            String rtf = "{\\rtf1\\ansi\\pard{\\field{\\*\\fldinst HYPERLINK \"" + net.url("/a") + "\"}{\\fldrslt link}}"
                    + "{\\field{\\*\\fldinst INCLUDEPICTURE \"" + net.url("/p.png") + "\" \\\\d}{\\fldrslt kept}}"
                    + "{\\field{\\*\\fldinst INCLUDETEXT \"" + net.uncPath("x.rtf") + "\"}{\\fldrslt cached}}"
                    + "{\\*\\template " + net.url("/t.dot") + "}\\par}";
            String text = convert("links.rtf", rtf);
            assertTrue(text.contains("linkkeptcached"), text);
            net.assertNothingConnected();
        }
    }

    @Test
    void emptyAndBrokenRtfStillGiveAPage() throws IOException {
        String text = convert("empty.rtf", "{\\rtf1}");
        assertTrue(text.startsWith("1\n"), text);
        String broken = convert("broken.rtf", "{\\rtf1\\ansi{\\fonttbl{\\f0 A;}}\\pard text {\\b more");
        assertTrue(broken.contains("text more"), broken);
        assertFalse(broken.isEmpty());
        IOException e = assertThrows(IOException.class, () -> convert("fake.rtf", "{b{\\fi0 not rtf}"));
        assertTrue(e.getMessage().contains("not an RTF document"), e.getMessage());
    }

    @Test
    void deeplyNestedMathIsCutInsteadOfFailingTheDocument() throws IOException {
        String math = "{\\mmath{\\*\\moMath" + "{\\mf{\\mnum ".repeat(900) + "{\\mr x}" + "}}".repeat(900) + "}}";
        String text = convert("deep.rtf", "{\\rtf1\\ansi\\pard before " + math + " after\\par}");
        assertTrue(text.contains("before") && text.contains("after"), text);
    }
}
