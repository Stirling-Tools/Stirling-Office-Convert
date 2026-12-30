package stirling.software.officeconvert.topdf.odf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.pdf.DocumentInfo;

class OdfMetadataTest {

    @TempDir
    Path dir;

    private static final String NS = OdfFixtures.NS + " xmlns:meta=\"urn:oasis:names:tc:opendocument:xmlns:meta:1.0\""
            + " xmlns:dc=\"http://purl.org/dc/elements/1.1/\"";

    private static final String PROPERTIES = "<meta:initial-creator>Ada Author</meta:initial-creator><dc:creator>"
            + "Eve Editor</dc:creator><dc:title>Budget &amp; &lt;plan&gt; \"final\"</dc:title><dc:subject>Yearly"
            + " figures</dc:subject><meta:keyword>money</meta:keyword><meta:keyword>plans</meta:keyword><dc:language>"
            + "en-GB</dc:language><meta:creation-date>2019-05-06T07:08:09</meta:creation-date>";

    private static final DocumentInfo EXPECTED = new DocumentInfo("Budget & <plan> \"final\"", "Ada Author",
            "Yearly figures", "money, plans", "en-GB");

    private static final String TEXT = OdfFixtures.text("<text:p>Body</text:p>");

    private static String meta(String properties) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><office:document-meta " + NS + "><office:meta>" + properties
                + "</office:meta></office:document-meta>";
    }

    private Path document(String name, String mimetype, String body, String meta) throws IOException {
        Map<String, byte[]> parts = new LinkedHashMap<>();
        parts.put("content.xml", OdfFixtures.content("", body).getBytes(StandardCharsets.UTF_8));
        if (meta != null) {
            parts.put("meta.xml", meta.getBytes(StandardCharsets.UTF_8));
        }
        return OdfFixtures.write(dir, name, OdfFixtures.zip(mimetype, parts));
    }

    private DocumentInfo info(Path in) throws IOException {
        Path pdf = dir.resolve(in.getFileName() + ".pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            PDDocumentInformation i = doc.getDocumentInformation();
            return new DocumentInfo(i.getTitle(), i.getAuthor(), i.getSubject(), i.getKeywords(),
                    doc.getDocumentCatalog().getLanguage());
        }
    }

    @Test
    void aTextDocumentKeepsItsProperties() throws IOException {
        Path p = document("doc.odt", OdfFixtures.TEXT, TEXT, meta(PROPERTIES));
        assertEquals(EXPECTED, info(p));
        Map<String, String> parts = OdfFixtures.rewrite(p);
        assertTrue(parts.get("[Content_Types].xml").contains("<Override PartName=\"/docProps/core.xml\" ContentType="
                + "\"application/vnd.openxmlformats-package.core-properties+xml\"/>"), parts.get("[Content_Types].xml"));
    }

    @Test
    void aSpreadsheetKeepsItsProperties() throws IOException {
        String sheet = "<office:spreadsheet><table:table table:name=\"Data\"><table:table-row><table:table-cell"
                + " office:value-type=\"string\"><text:p>Body</text:p></table:table-cell></table:table-row>"
                + "</table:table></office:spreadsheet>";
        assertEquals(EXPECTED, info(document("book.ods", OdfFixtures.SPREADSHEET, sheet, meta(PROPERTIES))));
    }

    @Test
    void aPresentationKeepsItsProperties() throws IOException {
        String slides = "<office:presentation><draw:page draw:name=\"One\"><draw:frame svg:x=\"1cm\" svg:y=\"1cm\""
                + " svg:width=\"10cm\" svg:height=\"2cm\"><draw:text-box><text:p>Body</text:p></draw:text-box>"
                + "</draw:frame></draw:page></office:presentation>";
        assertEquals(EXPECTED, info(document("deck.odp", OdfFixtures.PRESENTATION, slides, meta(PROPERTIES))));
    }

    @Test
    void aFlatDocumentKeepsItsProperties() throws IOException {
        String flat = "<?xml version=\"1.0\"?><office:document " + NS + " office:mimetype=\"" + OdfFixtures.TEXT
                + "\"><office:meta>" + PROPERTIES + "</office:meta><office:body>" + TEXT + "</office:body>"
                + "</office:document>";
        assertEquals(EXPECTED, info(OdfFixtures.write(dir, "flat.fodt", flat.getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void theLastEditorIsTheAuthorWhenNoFirstAuthorIsNamed() throws IOException {
        Path p = document("edited.odt", OdfFixtures.TEXT, TEXT, meta("<meta:initial-creator> </meta:initial-creator>"
                + "<dc:creator>Eve Editor</dc:creator>"));
        assertEquals(DocumentInfo.EMPTY.author("Eve Editor"), info(p));
    }

    @Test
    void aDocumentThatNamesNoPropertiesGetsNoPropertiesPart() throws IOException {
        String rels = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n<Relationships xmlns=\"http://"
                + "schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://"
                + "schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\""
                + "word/document.xml\"/></Relationships>";
        Path none = document("none.odt", OdfFixtures.TEXT, TEXT, null);
        Path dates = document("dates.odt", OdfFixtures.TEXT, TEXT, meta("<meta:creation-date>2019-05-06T07:08:09"
                + "</meta:creation-date><dc:date>2021-03-04T10:00:00</dc:date><dc:title> </dc:title>"));
        for (Path p : List.of(none, dates)) {
            Map<String, String> parts = OdfFixtures.rewrite(p);
            assertFalse(parts.containsKey("docProps/core.xml"), parts.keySet().toString());
            assertEquals(rels, parts.get("_rels/.rels"));
            assertEquals(DocumentInfo.EMPTY, info(p));
        }
    }

    @Test
    void damagedPropertiesAreNotReportedAsLostContent() throws IOException {
        Path p = document("cut.odt", OdfFixtures.TEXT, TEXT, "<?xml version=\"1.0\"?><office:document-meta " + NS
                + "><office:meta><dc:title>Kept</dc:title><dc:subject>Cut");
        Path pdf = dir.resolve("cut.pdf");
        OfficeToPdf.Result r = OfficeToPdf.convert(p, pdf);
        assertFalse(r.truncated(), r.toString());
        assertFalse(String.join("\n", r.warnings()).contains("damaged"), r.warnings().toString());
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            assertEquals("Kept", doc.getDocumentInformation().getTitle());
        }
    }
}
