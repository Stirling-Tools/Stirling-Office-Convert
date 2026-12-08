package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Path;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.poi.ss.util.CellRangeAddress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrintRangesTest {

    @TempDir
    Path dir;

    @Test
    void printAreasReachingTheSheetEdgeStopAtTheUsedRange() {
        assertEquals(new CellRangeAddress(0, 6, 0, 2), PrintRanges.range("Sheet1!$A:$IV", 6, 2));
        assertEquals(new CellRangeAddress(0, 6, 0, 2), PrintRanges.range("$1:$65536", 6, 2));
        assertEquals(new CellRangeAddress(0, 6, 0, 2), PrintRanges.range("$A$1:$XFD$1048576", 6, 2));
        assertEquals(new CellRangeAddress(0, 20, 0, 9), PrintRanges.range("A1:J21", 6, 2));
        assertEquals(new CellRangeAddress(0, 1, 0, 256), PrintRanges.range("A1:IW2", 6, 2));
        assertEquals(new CellRangeAddress(0, 99_999, 0, 0), PrintRanges.range("A1:A100000", 6, 2));
        assertEquals(new CellRangeAddress(0, 6, 0, 3), PrintRanges.range("$A:$IV", 6, 0, 3));
    }

    @Test
    void aWholeColumnPrintAreaKeepsAFilledColumnStyle() throws Exception {
        String styles = "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills"
                + " count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/>"
                + "</fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFFF0000\"/></patternFill></fill></fills>"
                + "<borders count=\"1\"><border/></borders><cellStyleXfs count=\"1\"><xf/></cellStyleXfs><cellXfs"
                + " count=\"2\"><xf/><xf fillId=\"2\" applyFill=\"1\"/></cellXfs>";
        String sheet = "<cols><col min=\"4\" max=\"4\" width=\"10\" style=\"1\" customWidth=\"1\"/></cols><sheetData>"
                + "<row r=\"1\">" + RawXlsx.inline("A1", "Hi") + "</row></sheetData>";
        byte[] xlsx = new RawXlsx().styles(styles).sheet("S", sheet).workbookExtra("<definedNames><definedName"
                + " name=\"_xlnm.Print_Area\" localSheetId=\"0\">S!$A:$IV</definedName></definedNames>").bytes();
        XlsxTesting.convert(dir, "colstyle.xlsx", xlsx);
        try (PDDocument doc = Loader.loadPDF(dir.resolve("colstyle.xlsx.pdf").toFile())) {
            BufferedImage page = new PDFRenderer(doc).renderImage(0, 1f);
            boolean red = false;
            for (int y = 0; y < page.getHeight() && !red; y++) {
                for (int x = 0; x < page.getWidth() && !red; x++) {
                    red = (page.getRGB(x, y) & 0xFFFFFF) == 0xFF0000;
                }
            }
            assertTrue(red, "the styled column is printed");
        }
    }
}
