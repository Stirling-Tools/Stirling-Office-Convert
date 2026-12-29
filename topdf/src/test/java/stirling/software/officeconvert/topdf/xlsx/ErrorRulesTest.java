package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.testing.Fixtures;

class ErrorRulesTest {

    private static final String STYLES = "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Arial\"/></font></fonts>"
            + "<fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill"
            + " patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellXfs count=\"1\">"
            + "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellXfs><dxfs count=\"1\"><dxf><fill>"
            + "<patternFill><bgColor rgb=\"FFFFC7CE\"/></patternFill></fill></dxf></dxfs>";

    private static final String COLS = "<cols><col min=\"1\" max=\"4\" width=\"20\" customWidth=\"1\"/></cols>";

    @TempDir
    Path dir;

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
