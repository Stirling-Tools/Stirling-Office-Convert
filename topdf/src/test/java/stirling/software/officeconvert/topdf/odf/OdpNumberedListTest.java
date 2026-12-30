package stirling.software.officeconvert.topdf.odf;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class OdpNumberedListTest {

    private static final String STYLES = OdfFixtures.styles("",
            "<style:page-layout style:name=\"PM1\"><style:page-layout-properties fo:page-width=\"28cm\""
            + " fo:page-height=\"15.75cm\"/></style:page-layout>",
            "<style:master-page style:name=\"Default\" style:page-layout-name=\"PM1\"/>");

    @TempDir
    Path dir;

    @Test
    void aStartValueRestartsTheListAndTheItemsAfterItCountOn() throws IOException {
        String items = "";
        String[][] list = {{"", "Aaa"}, {"", "Bbb"}, {"10", "Ccc"}, {"", "Ddd"}, {"", "Eee"}, {"1", "Fff"}, {"", "Ggg"}};
        for (String[] i : list) {
            items += "<text:list-item" + (i[0].isEmpty() ? "" : " text:start-value=\"" + i[0] + "\"") + "><text:p>" + i[1]
                    + "</text:p></text:list-item>";
        }
        String text = convert("restart", items);
        for (String line : new String[] {"1.Aaa", "2.Bbb", "10.Ccc", "11.Ddd", "12.Eee", "1.Fff", "2.Ggg"}) {
            assertTrue(text.contains(line), line + " in " + text);
        }
    }

    private String convert(String name, String items) throws IOException {
        String auto = "<text:list-style style:name=\"L1\"><text:list-level-style-number text:level=\"1\""
                + " style:num-format=\"1\" style:num-suffix=\".\"><style:list-level-properties"
                + " text:min-label-width=\"1cm\"/></text:list-level-style-number></text:list-style>";
        String page = "<draw:page draw:name=\"Steps\" draw:master-page-name=\"Default\"><draw:frame svg:x=\"1cm\""
                + " svg:y=\"1cm\" svg:width=\"20cm\" svg:height=\"12cm\"><draw:text-box><text:list"
                + " text:style-name=\"L1\">" + items + "</text:list></draw:text-box></draw:frame></draw:page>";
        Path odp = OdfFixtures.write(dir, name + ".odp", OdfFixtures.odf(OdfFixtures.PRESENTATION,
                OdfFixtures.content(auto, "<office:presentation>" + page + "</office:presentation>"), STYLES));
        Path pdf = dir.resolve(name + ".pdf");
        OfficeToPdf.convert(odp, pdf);
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            return new PDFTextStripper().getText(doc).replaceAll("\\s+", "");
        }
    }

    @Test
    void numberedListsKeepTheirNumbers() throws IOException {
        String auto = "<text:list-style style:name=\"L1\"><text:list-level-style-number text:level=\"1\""
                + " style:num-format=\"1\" style:num-suffix=\".\"><style:list-level-properties"
                + " text:min-label-width=\"0.6cm\"/></text:list-level-style-number></text:list-style>";
        String page = "<draw:page draw:name=\"Steps\" draw:master-page-name=\"Default\"><draw:frame svg:x=\"1cm\""
                + " svg:y=\"4cm\" svg:width=\"20cm\" svg:height=\"8cm\"><draw:text-box><text:list"
                + " text:style-name=\"L1\"><text:list-item><text:p>First</text:p></text:list-item><text:list-item>"
                + "<text:p>Second</text:p></text:list-item></text:list></draw:text-box></draw:frame></draw:page>";
        Path odp = OdfFixtures.write(dir, "steps.odp", OdfFixtures.odf(OdfFixtures.PRESENTATION,
                OdfFixtures.content(auto, "<office:presentation>" + page + "</office:presentation>"), STYLES));
        String slide = OdfFixtures.rewrite(odp).get("ppt/slides/slide1.xml");
        assertTrue(slide.contains("<a:buAutoNum type=\"arabicPeriod\"/>"), slide);
        Path pdf = dir.resolve("steps.pdf");
        OfficeToPdf.convert(odp, pdf);
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            String text = new PDFTextStripper().getText(doc).replaceAll("\\s+", "");
            assertTrue(text.contains("1.First") && text.contains("2.Second"), text);
        }
    }
}
