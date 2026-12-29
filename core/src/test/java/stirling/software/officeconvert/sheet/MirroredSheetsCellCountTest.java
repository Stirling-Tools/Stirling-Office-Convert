package stirling.software.officeconvert.sheet;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class MirroredSheetsCellCountTest {

    private static final class Kept implements WorkbookSink {

        final List<Row> rows = new ArrayList<>();

        @Override
        public void startSheet(SheetSetup setup) {}

        @Override
        public void row(Row row) {
            rows.add(row);
        }

        @Override
        public void endSheet(SheetEnd end) {}

        @Override
        public void finish(String title, String author) {}

        @Override
        public void close() {}
    }

    @Test
    void cellsWithAValueAreCountedOnceOverEverySheetWhateverTheDirection() throws IOException {
        for (boolean rightToLeft : new boolean[] {false, true}) {
            Kept kept = new Kept();
            MirroredSheets sheets = new MirroredSheets(kept, rightToLeft);
            for (String name : List.of("First", "Second")) {
                sheets.startSheet(new WorkbookSink.SheetSetup(name, false, true, "", ""));
                sheets.row(new Row(0, Float.NaN, List.of(
                        new Row.Cell(0, CellValue.text("\u05E9\u05DC\u05D5\u05DD"), CellStyle.DEFAULT),
                        new Row.Cell(1, CellValue.text(""), CellStyle.DEFAULT),
                        new Row.Cell(2, CellValue.number("", 4.5, NumberFormat.GENERAL), CellStyle.DEFAULT))));
                sheets.row(new Row(1, 12f, List.of()));
                sheets.endSheet(new WorkbookSink.SheetEnd(List.of(48f, 48f, 48f), 0, List.of()));
            }
            sheets.finish(null, null);
            assertEquals(4, sheets.valueCells(), "rightToLeft=" + rightToLeft);
            assertEquals(4, kept.rows.size(), "rightToLeft=" + rightToLeft);
        }
    }
}
