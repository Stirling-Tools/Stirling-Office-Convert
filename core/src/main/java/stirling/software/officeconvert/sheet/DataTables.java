package stirling.software.officeconvert.sheet;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import stirling.software.officeconvert.extract.PageGraphics;
import stirling.software.officeconvert.sheet.Conventions.DecimalMark;

/**
 * Whether a grid holds table data or only text that happens to line up: a running header, a
 * letterhead or title block, the labels of a chart or map, prose set in columns. Output that keeps
 * the tables alone asks this, because there a grid of page furniture is the whole result; where the
 * page's text is written anyway, a grid costs nothing.
 */
public final class DataTables {

    /**
     * How sure a grid must look. Each level keeps every grid the level above it keeps: no threshold
     * of a stricter level is looser. The thresholds were chosen against a reviewed sample of government
     * reports, where STRICT kept about 91% of the real tables with 3.5% of its output false, BALANCED
     * 96% with 5%, and LENIENT 98% with 8%. LENIENT's figures leave bar charts out; it keeps them, which
     * raises both.
     *
     * <ul>
     *   <li>{@code minRows}: rows with two or more filled cells. A one or two line "table" is a header,
     *       a footer or a title.
     *   <li>{@code headingsOverValues}: also keep a shorter grid that is a row of headings over a row
     *       of three or more numbers, a price line.
     *   <li>{@code minFill}: filled share of an unruled grid's cells. Labels scattered over a chart or
     *       map leave most cells empty; a ruled register can be sparse and still be a table.
     *   <li>{@code shortRows}, {@code shortNumeric}: below that many rows a grid must carry that share
     *       of numbers. Letterheads and title blocks are short and wordy.
     *   <li>{@code proseCell}, {@code proseRows}: average characters per cell above which a grid of
     *       fewer rows and almost no numbers is prose split at its gutters.
     *   <li>{@code twoColumnWordRows}: below that many rows a two-column grid with almost no numbers
     *       is an address block or a list of codes.
     *   <li>{@code barLengthsVary}: share of distinct sizes among the filled shapes under a grid above
     *       which they are a bar chart's bars. Bars vary in length; the shading behind a table's cells
     *       repeats a few column widths and row heights (shaded tables measured stay under 0.3). Shading
     *       that fills a ruled cell, or shades the header row cell by cell, is never counted as bars.
     *       LENIENT skips this test: a shaded table without rulings can look like bars, and it keeps a
     *       chart's labels rather than lose one.
     * </ul>
     */
    public enum Filter {
        STRICT(3, false, 0.55f, 6, 0.4f, 25f, 20, 10, 0.5f),
        BALANCED(3, true, 0.55f, 6, 0.15f, 25f, 20, 10, 0.5f),
        LENIENT(2, true, 0.55f, 6, 0.15f, 25f, 15, 10, Float.POSITIVE_INFINITY);

        final int minRows;
        final boolean headingsOverValues;
        final float minFill;
        final int shortRows;
        final float shortNumeric;
        final float proseCell;
        final int proseRows;
        final int twoColumnWordRows;
        final float barLengthsVary;

        Filter(int minRows, boolean headingsOverValues, float minFill, int shortRows, float shortNumeric,
                float proseCell, int proseRows, int twoColumnWordRows, float barLengthsVary) {
            this.minRows = minRows;
            this.headingsOverValues = headingsOverValues;
            this.minFill = minFill;
            this.shortRows = shortRows;
            this.shortNumeric = shortNumeric;
            this.proseCell = proseCell;
            this.proseRows = proseRows;
            this.twoColumnWordRows = twoColumnWordRows;
            this.barLengthsVary = barLengthsVary;
        }
    }

    /** Numeric share below which a grid counts as words only. */
    private static final float WORDS_ONLY = 0.1f;

    private static final int MIN_VALUES_UNDER_HEADINGS = 3;

    private static final int MIN_BARS = 3;

    private static final float SAME_EDGE = 2f;

    private static final float MIN_BAR_SIDE = 1.5f;

    /** How far shading may sit inside a ruling (half a line width plus a gap) and still fill the cell. */
    private static final float CELL_EDGE = 2f;

    /** How far apart the fills of one shaded header row may sit and still be one band. */
    private static final float BAND_SLACK = 1f;

    /**
     * A figure as a table prints it, in any digit grouping {@link NumberReader} reads, with a footnote
     * mark or a unit of up to three letters after it ({@code 12 kg}, {@code 30 MW}). Currency codes and
     * {@code 12 %} are left to {@link NumberReader}, which {@link #isNumber} asks when this misses.
     */
    private static final Pattern NUMBER = Pattern.compile("[\\s$€£¥(+\\-−]*(?:" + NumberReader.SPACE_GROUPED.pattern()
            + "|" + NumberReader.APOSTROPHE_GROUPED.pattern() + "|(?=[\\d.,]*\\d)[\\d.,]+)%?\\)?"
            + "(?:\\s?[A-Za-z]{1,3}|[\\s*†‡a-z]{0,2})");

    private DataTables() {}

    private static boolean isNumber(String text) {
        return NUMBER.matcher(text).matches() || NumberReader.read(text, DecimalMark.UNKNOWN) != null;
    }

    static boolean holdsData(TableGrid g, PageGraphics graphics, Filter filter) {
        Map<Integer, Integer> filledInRow = new HashMap<>();
        Map<Integer, Integer> numericInRow = new HashMap<>();
        int filled = 0;
        int numeric = 0;
        long chars = 0;
        for (TableGrid.Anchor a : g.anchors) {
            String text = a.text() == null ? "" : a.text().text().strip();
            if (text.isEmpty()) {
                continue;
            }
            filled++;
            chars += text.length();
            if (isNumber(text)) {
                numeric++;
                numericInRow.merge(a.row(), 1, Integer::sum);
            }
            filledInRow.merge(a.row(), 1, Integer::sum);
        }
        if (filled == 0) {
            return false;
        }
        long rows = filledInRow.values().stream().filter(n -> n >= 2).count();
        float numericShare = numeric / (float) filled;
        float averageChars = chars / (float) filled;
        if (filter.headingsOverValues && headingsOverValues(filledInRow, numericInRow)) {
            return true;
        }
        if (rows < filter.minRows) {
            return false;
        }
        if (!g.ruled && filled < filter.minFill * g.rows * g.cols) {
            return false;
        }
        if (rows < filter.shortRows && numericShare < filter.shortNumeric) {
            return false;
        }
        if (rows < filter.proseRows && averageChars > filter.proseCell && numericShare < WORDS_ONLY) {
            return false;
        }
        if (g.cols <= 2 && rows < filter.twoColumnWordRows && numericShare < WORDS_ONLY) {
            return false;
        }
        return !labelsBars(g, graphics, filter.barLengthsVary);
    }

    static boolean repeatsKeptLayout(TableGrid g, List<TableGrid> page, boolean[] kept) {
        if (!g.ruled || !hasRow(g)) {
            return false;
        }
        for (int i = 0; i < page.size(); i++) {
            TableGrid other = page.get(i);
            if (kept[i] && other != g && other.ruled && sameColumns(g.colEdges, other.colEdges)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasRow(TableGrid g) {
        Map<Integer, Integer> filledInRow = new HashMap<>();
        for (TableGrid.Anchor a : g.anchors) {
            if (a.text() != null && !a.text().text().isBlank()) {
                filledInRow.merge(a.row(), 1, Integer::sum);
            }
        }
        return filledInRow.values().stream().anyMatch(n -> n >= 2);
    }

    private static boolean sameColumns(float[] a, float[] b) {
        if (a.length < 3 || a.length != b.length) {
            return false;
        }
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > SAME_EDGE) {
                return false;
            }
        }
        return true;
    }

    private static boolean headingsOverValues(Map<Integer, Integer> filledInRow, Map<Integer, Integer> numericInRow) {
        if (filledInRow.size() != 2) {
            return false;
        }
        int headings = filledInRow.keySet().stream().min(Integer::compare).orElseThrow();
        int values = filledInRow.keySet().stream().max(Integer::compare).orElseThrow();
        int count = filledInRow.get(values);
        return count >= MIN_VALUES_UNDER_HEADINGS
                && numericInRow.getOrDefault(values, 0) == count
                && numericInRow.getOrDefault(headings, 0) == 0
                && filledInRow.get(headings) >= count - 1;
    }

    private static boolean labelsBars(TableGrid g, PageGraphics graphics, float lengthsVary) {
        float width = g.right - g.left;
        List<PageGraphics.Fill> shapes = new ArrayList<>();
        for (PageGraphics.Fill f : graphics.fills()) {
            float cx = (f.x() + f.right()) / 2f;
            float cy = (f.top() + f.bottom()) / 2f;
            if (cx >= g.left && cx <= g.right && cy >= g.top && cy <= g.bottom && f.width() > MIN_BAR_SIDE
                    && f.height() > MIN_BAR_SIDE) {
                shapes.add(f);
            }
        }
        // Both must vary: repeated cell shading is itself evidence of a table, and without it a few
        // leftover fills, such as shading behind the text inside cells, can pass for bars.
        if (!sizesVary(shapes, width / 2f, lengthsVary)) {
            return false;
        }
        shapes.removeIf(f -> fillsRuledCells(g, f));
        shapes.removeAll(headerBand(g, shapes));
        return sizesVary(shapes, width / 2f, lengthsVary);
    }

    /** Whether the fills narrower than {@code widest} differ in size as much as a chart's bars do. */
    private static boolean sizesVary(List<PageGraphics.Fill> shapes, float widest, float lengthsVary) {
        Set<Integer> widths = new HashSet<>();
        Set<Integer> heights = new HashSet<>();
        int n = 0;
        for (PageGraphics.Fill f : shapes) {
            if (f.width() < widest) {
                n++;
                widths.add(Math.round(f.width()));
                heights.add(Math.round(f.height()));
            }
        }
        return n >= MIN_BARS && Math.max(widths.size(), heights.size()) >= lengthsVary * n;
    }

    /**
     * The fills shading the grid's first row cell by cell: crossing its top edge, sharing one top and
     * one height within {@link #BAND_SLACK}, and one per column, left to right, each centred in its own
     * column. A fill over more than one column's centre, such as a background behind the whole table,
     * takes no part. Empty when they don't form such a band.
     */
    private static List<PageGraphics.Fill> headerBand(TableGrid g, List<PageGraphics.Fill> shapes) {
        List<PageGraphics.Fill> band = new ArrayList<>();
        for (PageGraphics.Fill f : shapes) {
            if (f.top() <= g.top + BAND_SLACK && f.bottom() >= g.top && columnCentres(g, f) <= 1) {
                band.add(f);
            }
        }
        int columns = g.colEdges.length - 1;
        if (band.size() < 2 || band.size() != columns) {
            return List.of();
        }
        band.sort(Comparator.comparingDouble(PageGraphics.Fill::x));
        PageGraphics.Fill first = band.getFirst();
        for (int c = 0; c < columns; c++) {
            PageGraphics.Fill f = band.get(c);
            float cx = (f.x() + f.right()) / 2f;
            if (Math.abs(f.top() - first.top()) > BAND_SLACK || Math.abs(f.height() - first.height()) > BAND_SLACK
                    || cx < g.colEdges[c] || cx > g.colEdges[c + 1]) {
                return List.of();
            }
        }
        return band;
    }

    private static int columnCentres(TableGrid g, PageGraphics.Fill f) {
        int n = 0;
        for (int c = 0; c + 1 < g.colEdges.length; c++) {
            float centre = (g.colEdges[c] + g.colEdges[c + 1]) / 2f;
            n += centre >= f.x() && centre <= f.right() ? 1 : 0;
        }
        return n;
    }

    // Cell shading meets the rulings on all four sides; a bar's free end and thickness don't.
    private static boolean fillsRuledCells(TableGrid g, PageGraphics.Fill f) {
        return onEdge(f.x(), g.cellXs) && onEdge(f.right(), g.cellXs) && onEdge(f.top(), g.cellYs)
                && onEdge(f.bottom(), g.cellYs);
    }

    private static boolean onEdge(float v, float[] edges) {
        for (float e : edges) {
            if (Math.abs(v - e) <= CELL_EDGE) {
                return true;
            }
        }
        return false;
    }
}
