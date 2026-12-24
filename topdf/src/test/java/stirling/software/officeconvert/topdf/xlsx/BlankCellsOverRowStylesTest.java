package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Arrays;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BlankCellsOverRowStylesTest {

    @TempDir
    Path dir;

    private static final String STYLES = "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
            + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill"
            + " patternType=\"gray125\"/></fill></fills><borders count=\"2\"><border/><border><top style=\"thick\"/>"
            + "</border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\""
            + " borderId=\"0\"/></cellStyleXfs><cellXfs count=\"3\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\""
            + " borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\""
            + " applyBorder=\"1\"/><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\""
            + " applyNumberFormat=\"1\"/></cellXfs>";

    private static final String TOP = "<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Left</t></is></c><c r=\"B1\""
            + " t=\"inlineStr\"><is><t>Right</t></is></c></row>";

    private static final String BOTTOM = "<row r=\"3\"><c r=\"A3\" t=\"inlineStr\"><is><t>End</t></is></c></row>";

    private int[] pixels(String name, String row2) throws Exception {
        byte[] xlsx = new RawXlsx().styles(STYLES).sheet("S", "<sheetData>" + TOP + row2 + BOTTOM + "</sheetData>")
                .bytes();
        XlsxTesting.convert(dir, name, xlsx);
        try (PDDocument doc = Loader.loadPDF(dir.resolve(name + ".pdf").toFile())) {
            BufferedImage img = new PDFRenderer(doc).renderImage(0, 1.5f);
            return img.getRGB(0, 0, img.getWidth(), img.getHeight(), null, 0, img.getWidth());
        }
    }

    @Test
    void plainBlankCellsHideTheBorderOfTheirRowStyle() throws Exception {
        int[] bare = pixels("bare.xlsx", "<row r=\"2\"/>");
        int[] ruled = pixels("ruled.xlsx", "<row r=\"2\" s=\"1\" customFormat=\"1\"/>");
        int[] covered = pixels("covered.xlsx", "<row r=\"2\" s=\"1\" customFormat=\"1\"><c r=\"A2\" s=\"2\"/>"
                + "<c r=\"B2\" s=\"2\"/></row>");
        assertFalse(Arrays.equals(bare, ruled));
        assertArrayEquals(bare, covered);
    }

    @Test
    void aPlainBlankFarAlongARuledRowStillWidensThePrintedRange() throws Exception {
        String row = "<row r=\"1\" s=\"1\" customFormat=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Left</t></is></c>"
                + "<c r=\"AD1\" s=\"2\"/></row>";
        byte[] xlsx = new RawXlsx().styles(STYLES).sheet("S", "<sheetData>" + row + "</sheetData>").bytes();
        int pages = XlsxTesting.convert(dir, "wide.xlsx", xlsx).pages().size();
        assertTrue(pages >= 2, "pages " + pages);
    }

    @Test
    void aPlainBlankOverAColumnStyleLeavesAnEmptyRowsHeightAlone() throws Exception {
        String cols = "<cols><col min=\"1\" max=\"1\" width=\"10\" style=\"1\"/></cols>";
        float bare = endTop("bare-col.xlsx", cols + "<sheetData>" + TOP + "<row r=\"2\" ht=\"60\"/>" + BOTTOM
                + "</sheetData>");
        float covered = endTop("covered-col.xlsx", cols + "<sheetData>" + TOP + "<row r=\"2\" ht=\"60\">"
                + "<c r=\"A2\" s=\"2\"/></row>" + BOTTOM + "</sheetData>");
        assertTrue(Math.abs(bare - covered) < 0.5, bare + " vs " + covered);
    }

    private float endTop(String name, String sheet) throws Exception {
        XlsxTesting.convert(dir, name, new RawXlsx().styles(STYLES).sheet("S", sheet).bytes());
        float[] top = {-1};
        try (PDDocument doc = Loader.loadPDF(dir.resolve(name + ".pdf").toFile())) {
            new org.apache.pdfbox.text.PDFTextStripper() {
                @Override
                protected void writeString(String text, java.util.List<org.apache.pdfbox.text.TextPosition> p) {
                    if (text.startsWith("End")) {
                        top[0] = p.get(0).getYDirAdj();
                    }
                }
            }.getText(doc);
        }
        return top[0];
    }
}
