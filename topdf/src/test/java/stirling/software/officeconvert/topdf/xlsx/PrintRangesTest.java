package stirling.software.officeconvert.topdf.xlsx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.apache.poi.ss.util.CellRangeAddress;
import org.junit.jupiter.api.Test;

class PrintRangesTest {

    @Test
    void printAreasReachingTheSheetEdgeStopAtTheUsedRange() {
        assertEquals(new CellRangeAddress(0, 6, 0, 2), PrintRanges.range("Sheet1!$A:$IV", 6, 2));
        assertEquals(new CellRangeAddress(0, 6, 0, 2), PrintRanges.range("$1:$65536", 6, 2));
        assertEquals(new CellRangeAddress(0, 6, 0, 2), PrintRanges.range("$A$1:$XFD$1048576", 6, 2));
        assertEquals(new CellRangeAddress(0, 20, 0, 9), PrintRanges.range("A1:J21", 6, 2));
        assertEquals(new CellRangeAddress(0, 1, 0, 256), PrintRanges.range("A1:IW2", 6, 2));
        assertEquals(new CellRangeAddress(0, 99_999, 0, 0), PrintRanges.range("A1:A100000", 6, 2));
    }
}
