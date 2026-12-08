package stirling.software.officeconvert.pdfa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSInteger;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UndefinedResourcesTest {

    @TempDir
    Path dir;

    @Test
    void aFormWithItsOwnResourcesGetsTheColourSpaceItUsesFromThePage() throws Exception {
        RawPdf r = RawPdf.page("/ColorSpace<</CS0[/CalGray<</WhitePoint[0.9505 1 1.089]>>]>>/XObject<</X0 5 0 R>>",
                "q /X0 Do Q");
        r.add(RawPdf.stream("/Type/XObject/Subtype/Form/BBox[0 0 595 842]/Resources<<>>",
                "/CS0 cs 0.5 sc 10 10 50 50 re f"));
        Path in = Hostile.write(dir, "form-inherits", r);
        Path out = dir.resolve("form-inherits-out.pdf");
        PdfToPdfA.convert(in, out, PdfToPdfA.Options.defaults());
        VeraPdf.assertCompliant(out, PdfALevel.A2B);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            COSDictionary xobjects = (COSDictionary) d.getPage(0).getResources().getCOSObject()
                    .getDictionaryObject(COSName.XOBJECT);
            COSStream form = (COSStream) xobjects.getDictionaryObject(COSName.getPDFName("X0"));
            COSDictionary res = (COSDictionary) form.getDictionaryObject(COSName.RESOURCES);
            COSDictionary spaces = (COSDictionary) res.getDictionaryObject(COSName.COLORSPACE);
            assertTrue(spaces != null && spaces.containsKey(COSName.getPDFName("CS0")), String.valueOf(res));
        }
    }

    @Test
    void formsSharingTheirResourcesEachGetTheirOwnPagesColourSpace() throws Exception {
        RawPdf r = new RawPdf();
        r.add("<</Type/Catalog/Pages 2 0 R>>");
        r.add("<</Type/Pages/Kids[3 0 R 7 0 R]/Count 2>>");
        r.add("<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Resources<</ColorSpace<</CS0[/CalGray"
                + "<</WhitePoint[0.9505 1 1.089]>>]>>/XObject<</X0 5 0 R>>>>/Contents 4 0 R>>");
        r.add(RawPdf.stream("", "q /X0 Do Q"));
        r.add(RawPdf.stream("/Type/XObject/Subtype/Form/BBox[0 0 595 842]/Resources 6 0 R",
                "/CS0 cs 0.5 sc 10 10 50 50 re f"));
        r.add("<<>>");
        r.add("<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Resources<</ColorSpace<</CS0[/CalRGB"
                + "<</WhitePoint[0.9505 1 1.089]>>]>>/XObject<</X1 8 0 R>>>>/Contents 9 0 R>>");
        r.add(RawPdf.stream("/Type/XObject/Subtype/Form/BBox[0 0 595 842]/Resources 6 0 R",
                "/CS0 cs 0.5 0.5 0.5 sc 10 10 50 50 re f"));
        r.add(RawPdf.stream("", "q /X1 Do Q"));
        Path in = Hostile.write(dir, "shared-form-resources", r);
        Path out = dir.resolve("shared-form-resources-out.pdf");
        PdfToPdfA.convert(in, out, PdfToPdfA.Options.defaults());
        VeraPdf.assertCompliant(out, PdfALevel.A2B);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            String[] expected = {"CalGray", "CalRGB"};
            for (int p = 0; p < 2; p++) {
                COSDictionary xobjects = (COSDictionary) d.getPage(p).getResources().getCOSObject()
                        .getDictionaryObject(COSName.XOBJECT);
                COSStream form = (COSStream) xobjects.getDictionaryObject(COSName.getPDFName("X" + p));
                COSDictionary res = (COSDictionary) form.getDictionaryObject(COSName.RESOURCES);
                COSDictionary spaces = (COSDictionary) res.getDictionaryObject(COSName.COLORSPACE);
                Object space = spaces == null ? null : spaces.getDictionaryObject(COSName.getPDFName("CS0"));
                assertTrue(space instanceof org.apache.pdfbox.cos.COSArray a && expected[p].equals(a.getName(0)),
                        p + ": " + res);
            }
        }
    }

    @Test
    void aDeeplyNestedFormWithPrivateResourcesKeepsItsFlattenedParts() throws Exception {
        RawPdf r = new RawPdf();
        r.add("<</Type/Catalog/Pages 2 0 R>>");
        r.add("<</Type/Pages/Kids[3 0 R 7 0 R]/Count 2>>");
        r.add("<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Resources<</XObject<</X0 5 0 R>>>>/Contents 4 0 R>>");
        r.add(RawPdf.stream("", "q /X0 Do Q"));
        r.add(RawPdf.stream("/Type/XObject/Subtype/Form/BBox[0 0 595 842]/Resources 6 0 R", "10 10 50 50 re f"));
        r.add("<<>>");
        r.add("<</Type/Page/Parent 2 0 R/MediaBox[0 0 595 842]/Resources<</ColorSpace<</CS0[/CalRGB"
                + "<</WhitePoint[0.9505 1 1.089]>>]>>/XObject<</X1 8 0 R>>>>/Contents 9 0 R>>");
        r.add(RawPdf.stream("/Type/XObject/Subtype/Form/BBox[0 0 595 842]/Resources 6 0 R",
                "q ".repeat(29) + "/CS0 cs 0.5 0.5 0.5 sc 10 10 50 50 re f" + " Q".repeat(29)));
        r.add(RawPdf.stream("", "q /X1 Do Q"));
        Path in = Hostile.write(dir, "nested-shared-resources", r);
        Path out = dir.resolve("nested-shared-resources-out.pdf");
        PdfToPdfA.convert(in, out, PdfToPdfA.Options.defaults().level(PdfALevel.A1B));
        VeraPdf.assertCompliant(out, PdfALevel.A1B);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            COSDictionary xobjects = (COSDictionary) d.getPage(1).getResources().getCOSObject()
                    .getDictionaryObject(COSName.XOBJECT);
            COSStream form = (COSStream) xobjects.getDictionaryObject(COSName.getPDFName("X1"));
            COSDictionary res = (COSDictionary) form.getDictionaryObject(COSName.RESOURCES);
            COSDictionary own = (COSDictionary) res.getDictionaryObject(COSName.XOBJECT);
            List<Object> tokens = new org.apache.pdfbox.pdfparser.PDFStreamParser(
                    new org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject(form)).parse();
            for (int i = 1; i < tokens.size(); i++) {
                if (tokens.get(i) instanceof Operator op && "Do".equals(op.getName())
                        && tokens.get(i - 1) instanceof COSName name) {
                    assertTrue(own != null && own.containsKey(name), name + " in " + res);
                }
            }
        }
    }

    private static RawPdf selfReferencingType3() {
        RawPdf r = RawPdf.page("/ExtGState<<>>/Font<</F0 5 0 R/F1<</Type/Font/Subtype/Type1/BaseFont/Helvetica"
                + "/Encoding/WinAnsiEncoding>>>>",
                "/G0 gs 0 0 1 rg 10 10 50 50 re f BT /F0 18 Tf 72 700 Td <01> Tj /Missing 12 Tf 72 650 Td (gone) Tj "
                        + "(also) ' /F1 12 Tf 72 600 Td (kept) Tj ET /Nothing Do");
        r.add("<</Type/Font/Subtype/Type3/FontBBox[0 0 750 750]/FontMatrix[0.001 0 0 0.001 0 0]"
                + "/CharProcs<</g1 6 0 R>>/Encoding<</Type/Encoding/Differences[1/g1]>>/FirstChar 1/LastChar 1"
                + "/Widths[750]>>");
        r.add(RawPdf.stream("", "750 0 0 0 750 750 d1 /G0 gs 0 0 750 750 re f BT /F0 18 Tf (\\001) Tj ET"));
        return r;
    }

    private static String content(PDDocument d) throws Exception {
        try (var in = d.getPage(0).getContents()) {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
        }
    }

    private static String glyph(PDDocument d) throws Exception {
        COSDictionary fonts = (COSDictionary) d.getPage(0).getResources().getCOSObject().getDictionaryObject(COSName.FONT);
        COSDictionary t3 = (COSDictionary) fonts.getDictionaryObject(COSName.getPDFName("F0"));
        COSDictionary procs = (COSDictionary) t3.getDictionaryObject(COSName.CHAR_PROCS);
        StringBuilder b = new StringBuilder();
        for (COSBase v : procs.getValues()) {
            COSStream s = (COSStream) (v instanceof org.apache.pdfbox.cos.COSObject o ? o.getObject() : v);
            try (var in = s.createInputStream()) {
                b.append(new String(in.readAllBytes(), StandardCharsets.ISO_8859_1)).append('\n');
            }
        }
        return b.toString();
    }

    @Test
    void operatorsNamingResourcesThatAreNotDefinedAreRemovedAtEveryLevel() throws Exception {
        Path in = Hostile.write(dir, "undefined", selfReferencingType3());
        for (PdfALevel level : List.of(PdfALevel.A1B, PdfALevel.A2B, PdfALevel.A4)) {
            Path out = dir.resolve("undefined-" + level + ".pdf");
            PdfToPdfA.convert(in, out, PdfToPdfA.Options.defaults().level(level));
            try (PDDocument d = Loader.loadPDF(out.toFile())) {
                String page = content(d);
                assertFalse(page.contains("/G0"), level + ": " + page);
                assertFalse(page.contains("/Missing"), level + ": " + page);
                assertFalse(page.contains("gone"), level + ": " + page);
                assertFalse(page.contains("also"), level + ": " + page);
                assertFalse(page.contains("/Nothing"), level + ": " + page);
                assertTrue(page.contains("kept"), level + ": " + page);
                assertTrue(page.contains("/F0"), level + ": " + page);
                String glyph = glyph(d);
                assertFalse(glyph.contains("Tf"), level + ": " + glyph);
                assertFalse(glyph.contains("/G0"), level + ": " + glyph);
                assertTrue(glyph.contains("re"), level + ": " + glyph);
            }
            assertTrue(Converted.text(out).contains("kept"), level.toString());
        }
    }

    @Test
    void aLineMoveOfTextWithoutAFontIsKept() {
        UndefinedResources u = UndefinedResources.in(
                new ContentGraph.Node(ContentGraph.Kind.FORM, 0, new COSDictionary(), List.of(), new COSDictionary()),
                java.util.Map.of());
        assertEquals(List.of(), u.fix(List.of(COSName.getPDFName("X"), COSInteger.get(9), Operator.getOperator("Tf"))));
        assertEquals(List.of(Operator.getOperator("T*")), u.fix(List.of(new COSString("a"), Operator.getOperator("'"))));
        assertEquals(List.of(COSInteger.ONE, Operator.getOperator("Tw"), new COSFloat(0.5f), Operator.getOperator("Tc"),
                Operator.getOperator("T*")), u.fix(List.of(COSInteger.ONE, new COSFloat(0.5f), new COSString("a"),
                        Operator.getOperator("\""))));
        assertEquals(3, u.removed());
    }
}
