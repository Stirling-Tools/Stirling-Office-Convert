package stirling.software.officeconvert.sheet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import stirling.software.officeconvert.layout.Line;
import stirling.software.officeconvert.layout.PageLayout;
import stirling.software.officeconvert.layout.ParaDraft;
import stirling.software.officeconvert.layout.Polls;
import stirling.software.officeconvert.layout.Word;
import stirling.software.officeconvert.table.TableDetection;

/**
 * Lines outside every table that hold two or more separate values, kept for tables-only output.
 * Prices printed beside a table, totals under it, a row of figures in a box: layout analysis
 * reads them as text, and output that keeps only tables would drop them. Each run of such lines
 * between two tables becomes a table of its own, one row per line, its values in columns by
 * position. A line with a single run of words (a title, a sentence, a lone value) is not kept.
 */
final class ValueLines {

    /**
     * Most cells in all the grids made here for one page. A run that needs more than is left is
     * split into consecutive tables while they fit, and the lines after the last one are not kept.
     */
    static final int MAX_CELLS = 200_000;

    private static final class Allowance {
        long cells = MAX_CELLS;
    }

    private record Segment(List<Word> words, float x, float right) {}

    private record Columns(List<List<Segment>> rows, int[][] columnOf, float[] edges) {

        int count() {
            return edges.length - 1;
        }
    }

    private ValueLines() {}

    /**
     * {@code items} with a grid made by {@code toGrid} inserted before each table, and at the
     * end, for the value lines since the previous one. Every original item stays, in order. Lines
     * in {@code taken} are already in a restored table and are not kept again.
     */
    static List<Object> keep(List<Object> items, Set<Line> taken,
            Function<PageLayout.TableItem, TableGrid> toGrid) {
        List<Object> out = new ArrayList<>(items.size());
        List<Line> run = new ArrayList<>();
        Allowance allowance = new Allowance();
        for (Object item : items) {
            if (item instanceof TableGrid) {
                flush(run, out, toGrid, allowance);
            } else if (item instanceof PageItems.Para p) {
                for (Line l : p.block().para().lines) {
                    if (!taken.contains(l) && valueLine(l)) {
                        run.add(l);
                    }
                }
            }
            out.add(item);
        }
        flush(run, out, toGrid, allowance);
        return out;
    }

    private static void flush(List<Line> run, List<Object> out, Function<PageLayout.TableItem, TableGrid> toGrid,
            Allowance allowance) {
        if (run.isEmpty()) {
            return;
        }
        for (PageLayout.TableItem table : tables(run, allowance)) {
            TableGrid grid = toGrid.apply(table);
            if (grid != null) {
                out.add(grid);
            }
        }
        run.clear();
    }

    private static boolean valueLine(Line l) {
        // A dot leader ties a contents entry to its page number, and a contents page is a list,
        // not table data, even when a tab also sets its title apart from its number.
        for (int i = 1; i < l.words.size(); i++) {
            if (l.gaps[i] == Line.LEADER) {
                return false;
            }
        }
        return segments(l).size() >= 2;
    }

    private static List<Segment> segments(Line l) {
        List<Segment> out = new ArrayList<>();
        List<Word> words = new ArrayList<>();
        for (int i = 0; i < l.words.size(); i++) {
            if (i > 0 && l.gaps[i] == Line.TAB) {
                out.add(new Segment(List.copyOf(words), words.getFirst().x, words.getLast().right));
                words.clear();
            }
            words.add(l.words.get(i));
        }
        if (!words.isEmpty()) {
            out.add(new Segment(List.copyOf(words), words.getFirst().x, words.getLast().right));
        }
        return out;
    }

    /** The run as one page would keep it, with all of {@link #MAX_CELLS} to spend. */
    static List<PageLayout.TableItem> tables(List<Line> lines) {
        return tables(lines, new Allowance());
    }

    private static List<PageLayout.TableItem> tables(List<Line> lines, Allowance allowance) {
        List<PageLayout.TableItem> out = new ArrayList<>();
        split(lines, out, allowance);
        return out;
    }

    private static void split(List<Line> lines, List<PageLayout.TableItem> out, Allowance allowance) {
        if (allowance.cells <= 0) {
            return;
        }
        Polls.check();
        Columns columns = columns(lines);
        long cells = (long) lines.size() * columns.count();
        if (cells <= allowance.cells) {
            allowance.cells -= cells;
            out.add(table(lines, columns));
        } else if (lines.size() > 1) {
            int mid = lines.size() / 2;
            split(lines.subList(0, mid), out, allowance);
            split(lines.subList(mid, lines.size()), out, allowance);
        } else {
            allowance.cells = 0;
        }
    }

    /**
     * One row per line; segments that overlap horizontally across the run share a column, except
     * that two segments of one line never do.
     */
    private static Columns columns(List<Line> lines) {
        List<List<Segment>> rows = new ArrayList<>();
        List<int[]> order = new ArrayList<>();
        for (Line l : lines) {
            List<Segment> segs = segments(l);
            for (int i = 0; i < segs.size(); i++) {
                order.add(new int[] {rows.size(), i});
            }
            rows.add(segs);
        }
        order.sort(Comparator.comparingDouble(o -> rows.get(o[0]).get(o[1]).x()));
        int[][] columnOf = new int[rows.size()][];
        for (int r = 0; r < rows.size(); r++) {
            columnOf[r] = new int[rows.get(r).size()];
        }
        List<float[]> columns = new ArrayList<>();
        int[] lastColumn = new int[rows.size()];
        Arrays.fill(lastColumn, -1);
        for (int[] o : order) {
            Segment s = rows.get(o[0]).get(o[1]);
            int c = columns.size() - 1;
            if (c >= 0 && s.x() <= columns.get(c)[1] && lastColumn[o[0]] != c) {
                columns.get(c)[1] = Math.max(columns.get(c)[1], s.right());
            } else {
                columns.add(new float[] {s.x(), s.right()});
                c++;
            }
            lastColumn[o[0]] = c;
            columnOf[o[0]][o[1]] = c;
        }
        float[] edges = new float[columns.size() + 1];
        edges[0] = columns.getFirst()[0];
        float right = columns.getFirst()[1];
        for (int c = 1; c < columns.size(); c++) {
            float[] prev = columns.get(c - 1);
            float[] col = columns.get(c);
            float edge = col[0] < prev[1] ? col[0] : (prev[1] + col[0]) / 2f;
            edges[c] = Math.max(edges[c - 1] + 0.1f, edge);
            right = Math.max(right, col[1]);
        }
        edges[columns.size()] = Math.max(edges[columns.size() - 1] + 0.1f, right);
        return new Columns(rows, columnOf, edges);
    }

    private static PageLayout.TableItem table(List<Line> lines, Columns columns) {
        List<List<Segment>> rows = columns.rows();
        float[] edges = columns.edges();
        int width = columns.count();
        float[] rowEdges = new float[lines.size() + 1];
        rowEdges[0] = lines.getFirst().top;
        for (int r = 1; r < lines.size(); r++) {
            rowEdges[r] = Math.max(rowEdges[r - 1] + 0.1f, lines.get(r).top);
        }
        rowEdges[lines.size()] = Math.max(rowEdges[lines.size() - 1] + 0.1f, lines.getLast().bottom);

        List<TableDetection.FoundCell> cells = new ArrayList<>();
        List<List<ParaDraft>> paras = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            Polls.check(r);
            List<List<ParaDraft>> rowCells = new ArrayList<>(width);
            for (int c = 0; c < width; c++) {
                rowCells.add(new ArrayList<>());
            }
            for (int i = 0; i < rows.get(r).size(); i++) {
                int c = columns.columnOf()[r][i];
                Segment s = rows.get(r).get(i);
                ParaDraft p = new ParaDraft(edges[c], edges[c + 1]);
                p.lines.add(new Line(s.words(), new byte[s.words().size()]));
                rowCells.get(c).add(p);
            }
            for (int c = 0; c < width; c++) {
                cells.add(new TableDetection.FoundCell(r, c, 1, 1, edges[c], rowEdges[r], edges[c + 1],
                        rowEdges[r + 1], false, false, false, false, null, TableDetection.HAlign.GENERAL,
                        TableDetection.VAlign.TOP, ""));
                paras.add(rowCells.get(c));
            }
        }
        TableDetection.Found found = new TableDetection.Found(rows.size(), width, edges, false, 0, 0f, cells,
                edges[0], rowEdges[0], edges[width], rowEdges[rows.size()]);
        return new PageLayout.TableItem(found, paras, rowEdges, 0f);
    }
}
