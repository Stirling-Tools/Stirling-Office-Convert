package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TableStyleBordersTest {

    @TempDir
    Path dir;

    private static final int SCALE = 2;

    private static final Color LEFT = Color.RED;

    private static final Color RIGHT = Color.GREEN;

    private static final Color TOP = Color.BLUE;

    private static final Color BOTTOM = Color.MAGENTA;

    private static final Color VERTICAL = Color.CYAN;

    private static final Color HORIZONTAL = Color.YELLOW;

    private static final List<Color> LINES = List.of(LEFT, RIGHT, TOP, BOTTOM, VERTICAL, HORIZONTAL);

    // Outer lines outrank inner ones, so an outer line given to an inner edge wins that edge and shows
    private static final String BORDER = "<border>" + side("left", "thick", LEFT) + side("right", "thick", RIGHT)
            + side("top", "thick", TOP) + side("bottom", "thick", BOTTOM) + side("vertical", "medium", VERTICAL)
            + side("horizontal", "medium", HORIZONTAL) + "</border>";

    private static String side(String name, String style, Color c) {
        return "<" + name + " style=\"" + style + "\"><color rgb=\"" + String.format("%08X", c.getRGB()) + "\"/></"
                + name + ">";
    }

    // Converts an A1:C<rows> table whose style gives the six-colour border to one part of it
    private Path table(String name, String part, String flags, int rows) throws Exception {
        String styles = "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts><fills"
                + " count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill"
                + " patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs"
                + " count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"1\"><xf/></cellXfs><dxfs count=\"1\"><dxf>"
                + BORDER + "</dxf></dxfs><tableStyles count=\"1\"><tableStyle name=\"Edges\" pivot=\"0\" count=\"1\">"
                + "<tableStyleElement type=\"" + part + "\" dxfId=\"0\"/></tableStyle></tableStyles>";
        StringBuilder data = new StringBuilder("<sheetData>");
        for (int r = 1; r <= rows; r++) {
            data.append("<row r=\"").append(r).append("\">");
            for (char c = 'A'; c <= 'C'; c++) {
                data.append(RawXlsx.inline("" + c + r, "" + Character.toLowerCase(c) + r));
            }
            data.append("</row>");
        }
        data.append("</sheetData><tableParts count=\"1\"><tablePart r:id=\"rIdT\"/></tableParts>");
        RawXlsx x = new RawXlsx().styles(styles).sheet("S", data.toString())
                .part("xl/tables/table1.xml", "application/vnd.openxmlformats-officedocument.spreadsheetml.table+xml",
                        "<table xmlns=\"" + RawXlsx.MAIN + "\" id=\"1\" name=\"T1\" displayName=\"T1\" ref=\"A1:C"
                                + rows + "\"><tableColumns count=\"3\"><tableColumn id=\"1\" name=\"a1\"/>"
                                + "<tableColumn id=\"2\" name=\"b1\"/><tableColumn id=\"3\" name=\"c1\"/>"
                                + "</tableColumns><tableStyleInfo name=\"Edges\"" + flags + "/></table>")
                .rel("xl/worksheets/sheet1.xml", "rIdT", "table", "../tables/table1.xml");
        XlsxTesting.convert(dir, name, x.bytes());
        return dir.resolve(name + ".pdf");
    }

    private static BufferedImage render(Path pdf) throws Exception {
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            return new PDFRenderer(d).renderImageWithDPI(0, 72 * SCALE);
        }
    }

    // The first border colour met when walking from a cell's text in one direction
    private static Color walk(BufferedImage img, Path pdf, String cell, int dx, int dy) throws Exception {
        int[] at = XlsxContentTest.find(img, cell, pdf);
        int x = at[0] * SCALE;
        int y = at[1] * SCALE;
        while (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) {
            Color c = new Color(img.getRGB(x, y));
            if (LINES.contains(c)) {
                return c;
            }
            x += dx;
            y += dy;
        }
        return null;
    }

    @Test
    void aTableStyleDrawsOuterLinesAtItsEdgesAndInnerLinesBetweenCells() throws Exception {
        Path pdf = table("whole.xlsx", "wholeTable", "", 4);
        BufferedImage img = render(pdf);
        assertEquals(LEFT, walk(img, pdf, "a1", -1, 0), "left of the first cell");
        assertEquals(TOP, walk(img, pdf, "a1", 0, -1), "top of the first cell");
        assertEquals(VERTICAL, walk(img, pdf, "a1", 1, 0), "right of the first cell");
        assertEquals(HORIZONTAL, walk(img, pdf, "a1", 0, 1), "bottom of the first cell");
        assertEquals(VERTICAL, walk(img, pdf, "b3", -1, 0), "left of an inner cell");
        assertEquals(HORIZONTAL, walk(img, pdf, "b3", 0, -1), "top of an inner cell");
        assertEquals(VERTICAL, walk(img, pdf, "b3", 1, 0), "right of an inner cell");
        assertEquals(HORIZONTAL, walk(img, pdf, "b3", 0, 1), "bottom of an inner cell");
        assertEquals(VERTICAL, walk(img, pdf, "c4", -1, 0), "left of the last cell");
        assertEquals(HORIZONTAL, walk(img, pdf, "c4", 0, -1), "top of the last cell");
        assertEquals(RIGHT, walk(img, pdf, "c4", 1, 0), "right of the last cell");
        assertEquals(BOTTOM, walk(img, pdf, "c4", 0, 1), "bottom of the last cell");
    }

    @Test
    void aOneRowPartHasBothItsOuterHorizontalLines() throws Exception {
        Path pdf = table("header.xlsx", "headerRow", "", 3);
        BufferedImage img = render(pdf);
        assertEquals(TOP, walk(img, pdf, "b1", 0, -1), "top of the header");
        assertEquals(BOTTOM, walk(img, pdf, "b1", 0, 1), "bottom of the header");
        assertEquals(VERTICAL, walk(img, pdf, "b1", -1, 0), "left of a middle header cell");
        assertEquals(VERTICAL, walk(img, pdf, "b1", 1, 0), "right of a middle header cell");
        assertEquals(LEFT, walk(img, pdf, "a1", -1, 0), "left of the header");
        assertEquals(RIGHT, walk(img, pdf, "c1", 1, 0), "right of the header");
    }

    @Test
    void aOneColumnPartHasBothItsOuterVerticalLines() throws Exception {
        Path pdf = table("column.xlsx", "firstColumn", " showFirstColumn=\"1\"", 3);
        BufferedImage img = render(pdf);
        assertEquals(LEFT, walk(img, pdf, "a2", -1, 0), "left of the column");
        assertEquals(RIGHT, walk(img, pdf, "a2", 1, 0), "right of the column");
        assertEquals(HORIZONTAL, walk(img, pdf, "a2", 0, -1), "top of a middle column cell");
        assertEquals(HORIZONTAL, walk(img, pdf, "a2", 0, 1), "bottom of a middle column cell");
        assertEquals(TOP, walk(img, pdf, "a1", 0, -1), "top of the column");
        assertEquals(BOTTOM, walk(img, pdf, "a3", 0, 1), "bottom of the column");
    }
}
