package stirling.software.officeconvert.sheet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import stirling.software.officeconvert.extract.FontInfo;
import stirling.software.officeconvert.extract.Glyph;
import stirling.software.officeconvert.layout.Line;
import stirling.software.officeconvert.layout.ParaDraft;
import stirling.software.officeconvert.layout.PageLayout;
import stirling.software.officeconvert.layout.Word;

class ValueLinesGridTest {

    private static final FontInfo FONT = new FontInfo("Arial", false, false, false, false, false, "Arial", false);

    @Test
    void aRunThatLinesUpIsOneTable() {
        List<Line> lines = new ArrayList<>();
        for (int r = 0; r < 50; r++) {
            lines.add(line(r * 12f, 100f, 300f, 500f));
        }
        List<PageLayout.TableItem> tables = ValueLines.tables(lines);
        assertEquals(1, tables.size());
        assertEquals(50, tables.getFirst().table().rows());
        assertEquals(3, tables.getFirst().table().cols());
    }

    @Test
    void valuesThatNeverLineUpAreSplitAndCappedForThePage() {
        List<Line> lines = staircase(1_000);
        List<PageLayout.TableItem> tables =
                assertTimeoutPreemptively(Duration.ofSeconds(20), () -> ValueLines.tables(lines));
        assertTrue(tables.size() > 1);
        assertTrue(cells(tables) <= ValueLines.MAX_CELLS, String.valueOf(cells(tables)));
        int keptRows = 0;
        int values = 0;
        for (PageLayout.TableItem t : tables) {
            keptRows += t.table().rows();
            for (List<ParaDraft> cell : t.cellParas()) {
                values += cell.size();
            }
        }
        assertTrue(keptRows > 0 && keptRows < 1_000, String.valueOf(keptRows));
        assertEquals(2 * keptRows, values, "every kept line keeps both its values");
        assertEquals(lines.getFirst().top, tables.getFirst().rowEdges()[0], "the run is kept from its first line");
    }

    @Test
    void aLongRunStaysWithinThePageAllowance() {
        List<Line> lines = staircase(20_000);
        List<PageLayout.TableItem> tables =
                assertTimeoutPreemptively(Duration.ofSeconds(20), () -> ValueLines.tables(lines));
        assertTrue(cells(tables) <= ValueLines.MAX_CELLS, String.valueOf(cells(tables)));
    }

    private static List<Line> staircase(int rows) {
        List<Line> lines = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            lines.add(line(r * 12f, r * 3f, 100_000f + r * 3f));
        }
        return lines;
    }

    private static long cells(List<PageLayout.TableItem> tables) {
        long n = 0;
        for (PageLayout.TableItem t : tables) {
            n += (long) t.table().rows() * t.table().cols();
        }
        return n;
    }

    private static Line line(float top, float... xs) {
        List<Word> words = new ArrayList<>();
        byte[] gaps = new byte[xs.length];
        for (int i = 0; i < xs.length; i++) {
            words.add(new Word(List.of(new Glyph("7", xs[i], 2f, top + 8f, 8f, 6.4f, 1.6f, FONT, 0, 0, 2f, false,
                    false))));
            gaps[i] = i == 0 ? Line.SPACE : Line.TAB;
        }
        return new Line(words, gaps);
    }
}
