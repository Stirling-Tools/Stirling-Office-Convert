package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.image.BufferedImage;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AlternateContentStylesTest {

    @TempDir
    Path dir;

    private static final String HEAD = "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
            + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill"
            + " patternType=\"gray125\"/></fill></fills><borders count=\"2\"><border/>";

    private static final String TAIL = "</borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\""
            + " borderId=\"0\"/></cellStyleXfs><cellXfs count=\"2\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\""
            + " borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\""
            + " applyBorder=\"1\"/></cellXfs>";

    private static final String BORDER = "<border><top style=\"thick\"/></border>";

    private static final String SHEET = "<sheetData><row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Top</t></is></c>"
            + "</row><row r=\"2\"><c r=\"A2\" s=\"1\" t=\"inlineStr\"><is><t>Ruled</t></is></c></row></sheetData>";

    private int[] pixels(String name, String borders) throws Exception {
        byte[] xlsx = new RawXlsx().styles(HEAD + borders + TAIL).sheet("S", SHEET).bytes();
        XlsxTesting.convert(dir, name, xlsx);
        try (PDDocument doc = Loader.loadPDF(dir.resolve(name + ".pdf").toFile())) {
            BufferedImage img = new PDFRenderer(doc).renderImage(0, 1.5f);
            return img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
        }
    }

    @Test
    void aStyleInsideAlternateContentKeepsItsFallback() throws Exception {
        int[] plain = pixels("plain.xlsx", BORDER);
        int[] wrapped = pixels("wrapped.xlsx", "<mc:AlternateContent"
                + " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"><mc:Choice Requires=\"hs\">"
                + "<border><bottom style=\"thick\"/></border></mc:Choice><mc:Fallback>" + BORDER
                + "</mc:Fallback></mc:AlternateContent>");
        assertArrayEquals(plain, wrapped);
    }

    @Test
    void aStartTagPaddedWithManySpacesStillConverts() throws Exception {
        String pad = " ".repeat(20_000);
        int[] plain = pixels("plain-pad.xlsx", BORDER);
        int[] padded = pixels("padded.xlsx", "<mc:AlternateContent" + pad
                + " xmlns:mc=\"http://schemas.openxmlformats.org/markup-compatibility/2006\"" + pad + "><mc:Choice"
                + " Requires=\"hs\"><border><bottom style=\"thick\"/></border></mc:Choice><mc:Fallback" + pad + ">"
                + "<border" + pad + "><top style=\"thick\"" + pad + "/></border></mc:Fallback></mc:AlternateContent>");
        assertArrayEquals(plain, padded);
    }

    @Test
    void theKeptFallbackKeepsTheNamespacesItWasDeclaredIn() {
        String xml = "<x:styleSheet xmlns:x=\"S\"><x:borders><mc:AlternateContent xmlns:mc=\"M\"><mc:Choice"
                + " Requires=\"a\"><border/></mc:Choice><mc:Fallback xmlns=\"S\"><border><top/></border><border"
                + " xmlns=\"T\"/></mc:Fallback></mc:AlternateContent></x:borders></x:styleSheet>";
        String out = new String(WorkbookModel.withoutAlternateContent(xml.getBytes(StandardCharsets.ISO_8859_1)),
                StandardCharsets.ISO_8859_1);
        assertEquals("<x:styleSheet xmlns:x=\"S\"><x:borders><border xmlns=\"S\" xmlns:mc=\"M\"><top/></border><border"
                + " xmlns=\"T\" xmlns:mc=\"M\"/></x:borders></x:styleSheet>", out);
    }

    @Test
    void aGreaterThanSignInsideAQuotedValueStaysInTheValue() {
        String xml = "<x:styleSheet xmlns:x=\"S\"><mc:AlternateContent xmlns:mc=\"M\"><mc:Choice Requires=\"a\"/>"
                + "<mc:Fallback xmlns=\"S\"><numFmt numFmtId=\"164\" formatCode=\"[>100]0;0\"/></mc:Fallback>"
                + "</mc:AlternateContent></x:styleSheet>";
        String out = new String(WorkbookModel.withoutAlternateContent(xml.getBytes(StandardCharsets.ISO_8859_1)),
                StandardCharsets.ISO_8859_1);
        assertEquals("<x:styleSheet xmlns:x=\"S\"><numFmt numFmtId=\"164\" formatCode=\"[>100]0;0\" xmlns=\"S\""
                + " xmlns:mc=\"M\"/></x:styleSheet>", out);
    }

    @Test
    void aFallbackThatWouldRepeatAHugeNamespaceIsLeftAsStored() {
        byte[] xml = ("<styleSheet xmlns=\"S\"><mc:AlternateContent xmlns:mc=\"M\"><mc:Fallback xmlns:big=\""
                + "u".repeat(65_536) + "\">" + "<border/>".repeat(20_000)
                + "</mc:Fallback></mc:AlternateContent></styleSheet>").getBytes(StandardCharsets.ISO_8859_1);
        assertSame(xml, WorkbookModel.withoutAlternateContent(xml));
    }

    private static String strip(String xml) {
        return new String(WorkbookModel.withoutAlternateContent(xml.getBytes(StandardCharsets.ISO_8859_1)),
                StandardCharsets.ISO_8859_1);
    }

    private static final String REAL_BLOCK = "<mc:AlternateContent xmlns:mc=\"M\"><mc:Choice Requires=\"a\"><border/>"
            + "</mc:Choice><mc:Fallback><border><top/></border></mc:Fallback></mc:AlternateContent>";

    @Test
    void anAlternateContentTagInsideACommentIsNotMarkup() {
        String xml = "<styleSheet xmlns=\"S\"><!-- <mc:AlternateContent> --><fonts count=\"1\"><font/></fonts>"
                + "<borders>" + REAL_BLOCK + "</borders><cellXfs count=\"1\"><xf/></cellXfs>"
                + "<!-- </mc:AlternateContent> --></styleSheet>";
        assertEquals("<styleSheet xmlns=\"S\"><!-- <mc:AlternateContent> --><fonts count=\"1\"><font/></fonts>"
                + "<borders><border xmlns:mc=\"M\"><top/></border></borders><cellXfs count=\"1\"><xf/></cellXfs>"
                + "<!-- </mc:AlternateContent> --></styleSheet>", strip(xml));
    }

    @Test
    void anAlternateContentTagInsideCdataIsNotMarkup() {
        String xml = "<styleSheet xmlns=\"S\"><x><![CDATA[<mc:AlternateContent>]]></x><fonts count=\"1\"><font/>"
                + "</fonts><borders>" + REAL_BLOCK + "</borders><cellXfs count=\"1\"><xf/></cellXfs>"
                + "<x><![CDATA[</mc:AlternateContent>]]></x></styleSheet>";
        assertEquals("<styleSheet xmlns=\"S\"><x><![CDATA[<mc:AlternateContent>]]></x><fonts count=\"1\"><font/>"
                + "</fonts><borders><border xmlns:mc=\"M\"><top/></border></borders><cellXfs count=\"1\"><xf/>"
                + "</cellXfs><x><![CDATA[</mc:AlternateContent>]]></x></styleSheet>", strip(xml));
    }

    @Test
    void aCommentedTagInTheFallbackDoesNotHideTheNamespacesOfTheElementAfterIt() {
        String xml = "<x:styleSheet xmlns:x=\"S\"><x:borders><mc:AlternateContent xmlns:mc=\"M\"><mc:Choice"
                + " Requires=\"a\"><border/></mc:Choice><mc:Fallback xmlns=\"S\"><!-- <border> --><border/>"
                + "</mc:Fallback></mc:AlternateContent></x:borders></x:styleSheet>";
        assertEquals("<x:styleSheet xmlns:x=\"S\"><x:borders><!-- <border> --><border xmlns=\"S\" xmlns:mc=\"M\"/>"
                + "</x:borders></x:styleSheet>", strip(xml));
    }

    @Test
    void anAlternateContentNestedInAChoiceClosesAtItsOwnEndTag() {
        String xml = "<styleSheet xmlns=\"S\"><mc:AlternateContent xmlns:mc=\"M\"><mc:Choice Requires=\"a\">"
                + "<mc:AlternateContent><mc:Choice Requires=\"b\"><a/></mc:Choice><mc:Fallback><b/></mc:Fallback>"
                + "</mc:AlternateContent></mc:Choice><mc:Fallback><c/></mc:Fallback></mc:AlternateContent><d/>"
                + "</styleSheet>";
        assertEquals("<styleSheet xmlns=\"S\"><c xmlns:mc=\"M\"/><d/></styleSheet>", strip(xml));
    }

    @Test
    void stylesInADeclaredSingleByteEncodingKeepTheirBytes() {
        Charset cp1252 = Charset.forName("windows-1252");
        String head = "<?xml version=\"1.0\" encoding=\"windows-1252\"?><styleSheet><numFmts count=\"1\"><numFmt"
                + " numFmtId=\"164\" formatCode=\"\u20ac#,##0\"/></numFmts>";
        byte[] xml = (head + "<mc:AlternateContent xmlns:mc=\"m\"><mc:Choice Requires=\"x\"><a/></mc:Choice>"
                + "<mc:Fallback><b/></mc:Fallback></mc:AlternateContent></styleSheet>").getBytes(cp1252);
        assertEquals(head + "<b xmlns:mc=\"m\"/></styleSheet>", new String(WorkbookModel.withoutAlternateContent(xml), cp1252));
    }
}
