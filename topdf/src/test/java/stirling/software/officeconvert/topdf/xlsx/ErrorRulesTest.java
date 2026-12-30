package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.testing.Fixtures;

class ErrorRulesTest {

    private static final String STYLES = "<numFmts count=\"1\"><numFmt numFmtId=\"170\" formatCode=\";;;\"/></numFmts><fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Arial\"/></font></fonts>"
            + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill"
            + " patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellXfs count=\"2\">"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/><xf numFmtId=\"170\" fontId=\"0\""
            + " fillId=\"0\" borderId=\"0\" applyNumberFormat=\"1\"/></cellXfs><dxfs count=\"1\"><dxf><fill>"
            + "<patternFill><bgColor rgb=\"FFFFC7CE\"/></patternFill></fill></dxf></dxfs>";

    private static final String COLS = "<cols><col min=\"1\" max=\"4\" width=\"20\" customWidth=\"1\"/></cols>";

    @TempDir
    Path dir;

    private static String hidden(String ref) {
        return "<c r=\"" + ref + "\" s=\"1\" t=\"str\"><v>abc</v></c>";
    }

    private static String error(String ref, String code) {
        return "<c r=\"" + ref + "\" t=\"e\"><v>" + code + "</v></c>";
    }

    private BufferedImage convert(String name, String sheet) throws Exception {
        Path in = Fixtures.write(dir, name + ".xlsx", new RawXlsx().styles(STYLES).sheet("S", sheet).bytes());
        Path out = dir.resolve(name + ".pdf");
        OfficeToPdf.convert(in, out);
        return XlsxContentTest.page(out);
    }

    private boolean filled(BufferedImage img, String word, String name) throws Exception {
        int[] at = XlsxContentTest.find(img, word, dir.resolve(name + ".pdf"));
        Color c = XlsxContentTest.at(img, at[0] - 2, at[1]);
        return c.getGreen() < 220;
    }

    @Test
    void errorRulesMatchErrorCells() throws Exception {
        String cf = "<conditionalFormatting sqref=\"A2:A5\"><cfRule type=\"containsErrors\" dxfId=\"0\" priority=\"1\">"
                + "<formula>ISERROR(A2)</formula></cfRule></conditionalFormatting><conditionalFormatting"
                + " sqref=\"B2:B5\"><cfRule type=\"notContainsErrors\" dxfId=\"0\" priority=\"2\">"
                + "<formula>NOT(ISERROR(B2))</formula></cfRule></conditionalFormatting>";
        String data = "<sheetData><row r=\"2\">" + error("A2", "#DIV/0!") + error("B2", "#REF!") + "</row><row r=\"3\">"
                + RawXlsx.number("A3", 0, "5") + RawXlsx.number("B3", 0, "11") + "</row><row r=\"4\">"
                + error("A4", "#N/A") + error("B4", "#VALUE!") + "</row><row r=\"5\">" + RawXlsx.inline("A5", "plain")
                + RawXlsx.inline("B5", "words") + "</row></sheetData>";
        BufferedImage img = convert("kinds", COLS + data + cf);
        assertEquals(true, filled(img, "#DIV/0!", "kinds"), "containsErrors on #DIV/0!");
        assertEquals(false, filled(img, "5", "kinds"), "containsErrors on a number");
        assertEquals(true, filled(img, "#N/A", "kinds"), "containsErrors on #N/A");
        assertEquals(false, filled(img, "plain", "kinds"), "containsErrors on text");
        assertEquals(false, filled(img, "#REF!", "kinds"), "notContainsErrors on #REF!");
        assertEquals(true, filled(img, "11", "kinds"), "notContainsErrors on a number");
        assertEquals(false, filled(img, "#VALUE!", "kinds"), "notContainsErrors on #VALUE!");
        assertEquals(true, filled(img, "words", "kinds"), "notContainsErrors on text");
    }

    // Row 3 is empty and row 5 is the last with content, though the rules go on below it
    @Test
    void rulesThatHoldForEmptyCellsFillThemToo() throws Exception {
        String data = "<sheetData><row r=\"2\">" + RawXlsx.inline("A2", "top") + error("B2", "#REF!") + "</row>"
                + "<row r=\"5\">" + RawXlsx.inline("A5", "end") + RawXlsx.inline("C5", "side") + "</row></sheetData>";
        String[] types = {"notContainsErrors", "containsBlanks", "notContainsText", "containsErrors",
            "notContainsBlanks"};
        for (int i = 0; i < types.length; i++) {
            String cf = "<conditionalFormatting sqref=\"A2:B900\"><cfRule type=\"" + types[i] + "\" dxfId=\"0\""
                    + " priority=\"1\" text=\"zzz\"/></conditionalFormatting>";
            BufferedImage img = convert(types[i], COLS + data + cf);
            int[] top = XlsxContentTest.find(img, "top", dir.resolve(types[i] + ".pdf"));
            int[] end = XlsxContentTest.find(img, "end", dir.resolve(types[i] + ".pdf"));
            int middle = (top[1] + end[1]) / 2;
            assertEquals(i < 3, XlsxContentTest.at(img, top[0] + 10, middle).getGreen() < 220, types[i]);
            assertEquals(false, XlsxContentTest.at(img, end[0] + 10, end[1] + 60).getGreen() < 220,
                    types[i] + " below the last row");
            try (PDDocument doc = Loader.loadPDF(dir.resolve(types[i] + ".pdf").toFile())) {
                assertEquals(1, doc.getNumberOfPages(), types[i]);
            }
        }
    }

    @Test
    void aValueItsFormatHidesIsNotBlank() throws Exception {
        String data = "<sheetData><row r=\"2\">" + RawXlsx.inline("A2", "top") + "</row><row r=\"3\">"
                + hidden("A3") + "</row><row r=\"4\">" + hidden("A4") + "</row>"
                + "<row r=\"5\">" + RawXlsx.inline("A5", "end") + "</row></sheetData>";
        for (String type : new String[] {"containsBlanks", "notContainsText"}) {
            String cf = "<conditionalFormatting sqref=\"A3:A4\"><cfRule type=\"" + type + "\" dxfId=\"0\" priority=\"1\""
                    + " text=\"zzz\"/></conditionalFormatting>";
            BufferedImage img = convert("hidden-" + type, COLS + data + cf);
            int[] top = XlsxContentTest.find(img, "top", dir.resolve("hidden-" + type + ".pdf"));
            int[] end = XlsxContentTest.find(img, "end", dir.resolve("hidden-" + type + ".pdf"));
            boolean filled = XlsxContentTest.at(img, top[0] + 10, (top[1] + end[1]) / 2).getGreen() < 220;
            assertEquals(type.equals("notContainsText"), filled, type);
        }
    }

    @Test
    void formulaRulesCanTestForErrors() throws Exception {
        String cf = "<conditionalFormatting sqref=\"A2:A5\"><cfRule type=\"expression\" dxfId=\"0\" priority=\"1\">"
                + "<formula>ISERROR($C2)</formula></cfRule></conditionalFormatting><conditionalFormatting"
                + " sqref=\"B2:B5\"><cfRule type=\"expression\" dxfId=\"0\" priority=\"2\"><formula>ISNA($C2)</formula>"
                + "</cfRule></conditionalFormatting>";
        String[] values = {error("C2", "#DIV/0!"), RawXlsx.number("C3", 0, "5"), error("C4", "#N/A"), ""};
        StringBuilder data = new StringBuilder("<sheetData>");
        for (int i = 2; i <= 5; i++) {
            data.append("<row r=\"").append(i).append("\">").append(RawXlsx.inline("A" + i, "Any" + i))
                    .append(RawXlsx.inline("B" + i, "Na" + i)).append(values[i - 2]).append("</row>");
        }
        BufferedImage img = convert("formulas", COLS + data + "</sheetData>" + cf);
        for (int i = 2; i <= 5; i++) {
            assertEquals(i == 2 || i == 4, filled(img, "Any" + i, "formulas"), "ISERROR beside row " + i);
            assertEquals(i == 4, filled(img, "Na" + i, "formulas"), "ISNA beside row " + i);
        }
    }
}
