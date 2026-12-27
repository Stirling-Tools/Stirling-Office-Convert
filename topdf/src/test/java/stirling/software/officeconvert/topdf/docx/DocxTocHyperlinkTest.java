package stirling.software.officeconvert.topdf.docx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DocxTocHyperlinkTest {

    @TempDir
    Path dir;

    private static String link(String text) {
        return "<w:hyperlink w:anchor=\"_Toc1\"><w:r><w:rPr><w:rStyle w:val=\"Hyperlink\"/><w:sz w:val=\"48\"/>"
                + "</w:rPr><w:t>" + text + "</w:t></w:r></w:hyperlink>";
    }

    @Test
    void tableOfContentsLinksDoNotTakeTheHyperlinkStyle() throws IOException {
        String body = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\">"
                + " TOC \\o \"1-3\" \\h \\z \\u </w:instrText></w:r><w:r><w:fldChar w:fldCharType=\"separate\"/></w:r>"
                + link("Contents") + "</w:p><w:p><w:r><w:fldChar w:fldCharType=\"end\"/></w:r></w:p>"
                + "<w:p>" + link("Elsewhere") + "</w:p>";
        String style = "<w:style w:type=\"character\" w:styleId=\"Hyperlink\"><w:name w:val=\"Hyperlink\"/>"
                + "<w:rPr><w:color w:val=\"0000FF\"/><w:u w:val=\"single\"/></w:rPr></w:style>";
        byte[] docx = new DocxDoc().styles(style).body(body).bytes();
        DocxDoc.Rendered r = DocxDoc.render(dir, "toc", docx);
        float toc = -1;
        float other = -1;
        for (DocxDoc.Word w : r.words()) {
            if (w.text().startsWith("Contents")) {
                toc = w.y();
            } else if (w.text().startsWith("Elsewhere")) {
                other = w.y();
            }
        }
        assertTrue(toc > 0 && other > 0, toc + " " + other);
        try (PDDocument d = Loader.loadPDF(r.pdf().toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            assertEquals(0, blue(img, toc));
            assertTrue(blue(img, other) > 20);
        }
    }

    @Test
    void delimitersInsideARunSwitchTheHyperlinkStyleForTheTextAfterThem() throws IOException {
        String rPr = "<w:rPr><w:rStyle w:val=\"Hyperlink\"/><w:sz w:val=\"48\"/></w:rPr>";
        String body = "<w:p><w:r><w:fldChar w:fldCharType=\"begin\"/></w:r><w:r><w:instrText xml:space=\"preserve\">"
                + " TOC \\o \"1-3\" \\h \\z \\u </w:instrText></w:r><w:r>" + rPr + "<w:fldChar w:fldCharType=\"separate\"/>"
                + "<w:t>Contents</w:t></w:r></w:p><w:p><w:r>" + rPr + "<w:fldChar w:fldCharType=\"end\"/>"
                + "<w:t>Elsewhere</w:t></w:r></w:p>";
        String style = "<w:style w:type=\"character\" w:styleId=\"Hyperlink\"><w:name w:val=\"Hyperlink\"/>"
                + "<w:rPr><w:color w:val=\"0000FF\"/><w:u w:val=\"single\"/></w:rPr></w:style>";
        DocxDoc.Rendered r = DocxDoc.render(dir, "tocrun", new DocxDoc().styles(style).body(body).bytes());
        float toc = -1;
        float other = -1;
        for (DocxDoc.Word w : r.words()) {
            if (w.text().startsWith("Contents")) {
                toc = w.y();
            } else if (w.text().startsWith("Elsewhere")) {
                other = w.y();
            }
        }
        assertTrue(toc > 0 && other > 0, toc + " " + other);
        try (PDDocument d = Loader.loadPDF(r.pdf().toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            assertEquals(0, blue(img, toc));
            assertTrue(blue(img, other) > 20);
        }
    }

    @Test
    void aSimpleTableOfContentsFieldDropsTheHyperlinkStyleToo() throws IOException {
        String body = "<w:p><w:fldSimple w:instr=\" TOC \\o &quot;1-3&quot; \\h \">" + link("Contents")
                + "</w:fldSimple></w:p><w:p>" + link("Elsewhere") + "</w:p>";
        String style = "<w:style w:type=\"character\" w:styleId=\"Hyperlink\"><w:name w:val=\"Hyperlink\"/>"
                + "<w:rPr><w:color w:val=\"0000FF\"/><w:u w:val=\"single\"/></w:rPr></w:style>";
        DocxDoc.Rendered r = DocxDoc.render(dir, "tocsimple", new DocxDoc().styles(style).body(body).bytes());
        float toc = -1;
        float other = -1;
        for (DocxDoc.Word w : r.words()) {
            if (w.text().startsWith("Contents")) {
                toc = w.y();
            } else if (w.text().startsWith("Elsewhere")) {
                other = w.y();
            }
        }
        assertTrue(toc > 0 && other > 0, toc + " " + other);
        try (PDDocument d = Loader.loadPDF(r.pdf().toFile())) {
            BufferedImage img = new PDFRenderer(d).renderImageWithDPI(0, 72);
            assertEquals(0, blue(img, toc));
            assertTrue(blue(img, other) > 20);
        }
    }

    private static int blue(BufferedImage img, float baseline) {
        int n = 0;
        for (int y = Math.max(0, (int) baseline - 24); y < Math.min(img.getHeight(), (int) baseline + 6); y++) {
            for (int x = 0; x < img.getWidth(); x++) {
                int p = img.getRGB(x, y);
                if ((p & 0xFF) > 150 && (p >> 16 & 0xFF) < 90 && (p >> 8 & 0xFF) < 90) {
                    n++;
                }
            }
        }
        return n;
    }
}
