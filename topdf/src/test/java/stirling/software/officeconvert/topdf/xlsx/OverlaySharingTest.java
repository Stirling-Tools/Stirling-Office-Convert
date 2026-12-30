package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.RenderJob;
import stirling.software.officeconvert.topdf.font.FontLibrary;
import stirling.software.officeconvert.topdf.io.OfficeZip;
import stirling.software.officeconvert.topdf.pdf.PdfOutput;
import stirling.software.officeconvert.topdf.testing.Fixtures;

class OverlaySharingTest {

    @TempDir
    Path dir;

    private static final String STYLES = "<fonts count=\"1\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
            + "</fonts><fills count=\"2\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill"
            + " patternType=\"gray125\"/></fill></fills><borders count=\"1\"><border/></borders><cellStyleXfs"
            + " count=\"1\"><xf/></cellStyleXfs><cellXfs count=\"1\"><xf/></cellXfs>";

    private interface Check {
        void accept(Grid grid) throws IOException;
    }

    // Reads the first sheet as the renderer does, overlays included
    private void grid(String name, byte[] xlsx, Check check) throws IOException {
        Path in = Fixtures.write(dir, name, xlsx);
        FontLibrary fonts = FontLibrary.system();
        try (OfficeZip zip = OfficeZip.open(in); PdfOutput output = new PdfOutput(fonts)) {
            RenderJob job = new RenderJob(zip, OfficeToPdf.Format.XLSX, OfficeToPdf.Options.defaults(), fonts, output);
            WorkbookModel workbook = new WorkbookModel(job);
            Book book = new Book(job, workbook);
            WorkbookModel.SheetRef ref = workbook.sheets.get(0);
            WorksheetReader reader = new WorksheetReader(() -> job.zip().open(ref.part()));
            check.accept(new Grid(book, reader, ref.name(), ref.part(), job));
        }
    }

    private static String rows(int n) {
        StringBuilder b = new StringBuilder("<sheetData><row r=\"1\">" + RawXlsx.inline("A1", "Name")
                + RawXlsx.inline("B1", "Amount") + "</row>");
        for (int i = 2; i <= n; i++) {
            b.append("<row r=\"").append(i).append("\">").append(RawXlsx.inline("A" + i, "Item" + i))
                    .append(RawXlsx.number("B" + i, 0, Integer.toString(i * 10))).append("</row>");
        }
        return b.append("</sheetData>").toString();
    }

    private static FontSpec font(CellEntry e) {
        return e.text().runs().get(0).font();
    }

    @Test
    void tableCellsOfOneLookShareTheirFormatAndFont() throws IOException {
        String styles = STYLES + "<dxfs count=\"2\"><dxf><font><b/><color rgb=\"FF1F4E79\"/></font><fill><patternFill>"
                + "<bgColor rgb=\"FFDDEBF7\"/></patternFill></fill></dxf><dxf><font><i/></font></dxf></dxfs>"
                + "<tableStyles count=\"1\"><tableStyle name=\"Plan\" pivot=\"0\" count=\"2\"><tableStyleElement"
                + " type=\"wholeTable\" dxfId=\"0\"/><tableStyleElement type=\"headerRow\" dxfId=\"1\"/></tableStyle>"
                + "</tableStyles>";
        RawXlsx x = new RawXlsx().styles(styles)
                .sheet("S", rows(7) + "<tableParts count=\"1\"><tablePart r:id=\"rIdT\"/></tableParts>")
                .part("xl/tables/table1.xml", "application/vnd.openxmlformats-officedocument.spreadsheetml.table+xml",
                        "<table xmlns=\"" + RawXlsx.MAIN + "\" id=\"1\" name=\"T1\" displayName=\"T1\" ref=\"A1:B7\">"
                                + "<tableColumns count=\"2\"><tableColumn id=\"1\" name=\"Name\"/><tableColumn id=\"2\""
                                + " name=\"Amount\"/></tableColumns><tableStyleInfo name=\"Plan\"/></table>")
                .rel("xl/worksheets/sheet1.xml", "rIdT", "table", "../tables/table1.xml");
        grid("table.xlsx", x.bytes(), grid -> {
            CellEntry head = grid.cell(0, 0);
            CellEntry first = grid.cell(2, 0);
            CellEntry second = grid.cell(5, 1);
            assertTrue(first.format().font().bold() && font(first).bold(), "the table style reached the cell");
            assertEquals(new Color(0xDDEBF7), first.format().fill());
            assertEquals(first.format(), second.format());
            assertSame(first.format(), second.format(), "cells that look the same keep one format");
            assertSame(first.format().font(), font(first), "the cell's text uses the cell's font");
            assertSame(font(first), font(second), "cells that look the same keep one font");
            assertTrue(head.format().font().italic() && font(head).italic());
            assertFalse(first.format().font().italic());
            assertNotEquals(head.format(), first.format(), "a different look stays its own");
        });
    }

    @Test
    void conditionallyFormattedCellsOfOneLookShareTheirFormatAndFont() throws IOException {
        String styles = STYLES + "<dxfs count=\"1\"><dxf><font><color rgb=\"FF9C0006\"/></font><numFmt numFmtId=\"164\""
                + " formatCode=\"0.00\"/><fill><patternFill><bgColor rgb=\"FFFFC7CE\"/></patternFill></fill></dxf>"
                + "</dxfs>";
        String cf = "<conditionalFormatting sqref=\"B2:B7\"><cfRule type=\"cellIs\" dxfId=\"0\" priority=\"1\""
                + " operator=\"greaterThan\"><formula>45</formula></cfRule></conditionalFormatting>";
        grid("cf.xlsx", new RawXlsx().styles(styles).sheet("S", rows(7) + cf).bytes(), grid -> {
            CellEntry plain = grid.cell(1, 1);
            CellEntry first = grid.cell(4, 1);
            CellEntry second = grid.cell(6, 1);
            assertEquals("20", plain.text().runs().get(0).text());
            assertEquals("50.00", first.text().runs().get(0).text(), "the rule's number format reached the cell");
            assertEquals(new Color(0xFFC7CE), first.format().fill());
            assertEquals(new Color(0x9C0006), font(first).color());
            assertEquals(first.format(), second.format());
            assertSame(first.format(), second.format(), "cells that look the same keep one format");
            assertSame(font(first), font(second), "cells that look the same keep one font");
            assertNotEquals(plain.format(), first.format(), "an unmatched cell keeps its own look");
            assertNotEquals(font(plain), font(first));
        });
    }

    private static FontSpec sized(int i) {
        return new FontSpec("Calibri", 1 + i / 1000.0, false, false, null, false, null, null);
    }

    @Test
    void sharingStopsGrowingAtItsLimit() {
        Grid.Shared shared = new Grid.Shared();
        FontSpec early = sized(0);
        assertSame(early, shared.font(early));
        for (int i = 1; i < Grid.Shared.MAX; i++) {
            shared.font(sized(i));
        }
        FontSpec late = sized(Grid.Shared.MAX);
        assertSame(late, shared.font(late), "a new look past the limit is used as it is");
        assertNotSame(late, shared.font(sized(Grid.Shared.MAX)), "and is not remembered");
        assertSame(early, shared.font(sized(0)), "looks seen before the limit are still shared");
    }
}
