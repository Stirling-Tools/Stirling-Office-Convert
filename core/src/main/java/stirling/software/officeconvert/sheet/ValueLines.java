package stirling.software.officeconvert.sheet;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import stirling.software.officeconvert.layout.Line;
import stirling.software.officeconvert.layout.PageLayout;
import stirling.software.officeconvert.layout.ParaDraft;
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

    private record Segment(List<Word> words, float x, float right) {}

    private ValueLines() {}

    /**
     * {@code items} with a grid made by {@code toGrid} inserted before each table, and at the
     * end, for the value lines since the previous one. Every original item stays, in order.
     */
    static List<Object> keep(List<Object> items, Function<PageLayout.TableItem, TableGrid> toGrid) {
        List<Object> out = new ArrayList<>(items.size());
        List<Line> run = new ArrayList<>();
        for (Object item : items) {
            if (item instanceof TableGrid) {
                flush(run, out, toGrid);
            } else if (item instanceof PageItems.Para p) {
                for (Line l : p.block().para().lines) {
                    if (segments(l).size() >= 2) {
                        run.add(l);
                    }
                }
            }
            out.add(item);
        }
        flush(run, out, toGrid);
        return out;
    }

    private static void flush(List<Line> run, List<Object> out, Function<PageLayout.TableItem, TableGrid> toGrid) {
        if (run.isEmpty()) {
            return;
        }
        TableGrid grid = toGrid.apply(table(run));
        if (grid != null) {
            out.add(grid);
        }
        run.clear();
    }

    private static List<Segment> segments(Line l) {
        List<Segment> out = new ArrayList<>();
        List<Word> words = new ArrayList<>();
        for (int i = 0; i < l.words.size(); i++) {
            // Tab gaps only: a dot leader ties a contents entry to its page number, and a
            // contents page is a list, not table data.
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

    /** One row per line; segments that overlap horizontally across the run share a column. */
    private static PageLayout.TableItem table(List<Line> lines) {
        List<List<Segment>> rows = new ArrayList<>();
        List<float[]> spans = new ArrayList<>();
        for (Line l : lines) {
            List<Segment> segs = segments(l);
            rows.add(segs);
            for (Segment s : segs) {
                spans.add(new float[] {s.x(), s.right()});
            }
        }
        spans.sort(Comparator.comparingDouble(a -> a[0]));
        List<float[]> columns = new ArrayList<>();
        for (float[] s : spans) {
            if (!columns.isEmpty() && s[0] <= columns.getLast()[1]) {
                columns.getLast()[1] = Math.max(columns.getLast()[1], s[1]);
            } else {
                columns.add(new float[] {s[0], s[1]});
            }
        }
        float[] edges = new float[columns.size() + 1];
        edges[0] = columns.getFirst()[0];
        for (int c = 1; c < columns.size(); c++) {
            edges[c] = (columns.get(c - 1)[1] + columns.get(c)[0]) / 2f;
        }
        edges[columns.size()] = columns.getLast()[1];

        float[] rowEdges = new float[lines.size() + 1];
        rowEdges[0] = lines.getFirst().top;
        for (int r = 1; r < lines.size(); r++) {
            rowEdges[r] = Math.max(rowEdges[r - 1] + 0.1f, lines.get(r).top);
        }
        rowEdges[lines.size()] = Math.max(rowEdges[lines.size() - 1] + 0.1f, lines.getLast().bottom);

        List<TableDetection.FoundCell> cells = new ArrayList<>();
        List<List<ParaDraft>> paras = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            for (int c = 0; c < columns.size(); c++) {
                List<ParaDraft> cell = new ArrayList<>();
                for (Segment s : rows.get(r)) {
                    if (column(columns, s) == c) {
                        ParaDraft p = new ParaDraft(edges[c], edges[c + 1]);
                        p.lines.add(new Line(s.words(), new byte[s.words().size()]));
                        cell.add(p);
                    }
                }
                cells.add(new TableDetection.FoundCell(r, c, 1, 1, edges[c], rowEdges[r], edges[c + 1],
                        rowEdges[r + 1], false, false, false, false, null, TableDetection.HAlign.GENERAL,
                        TableDetection.VAlign.TOP, ""));
                paras.add(cell);
            }
        }
        TableDetection.Found found = new TableDetection.Found(rows.size(), columns.size(), edges, false, 0, 0f, cells,
                edges[0], rowEdges[0], edges[columns.size()], rowEdges[rows.size()]);
        return new PageLayout.TableItem(found, paras, rowEdges, 0f);
    }

    private static int column(List<float[]> columns, Segment s) {
        float centre = (s.x() + s.right()) / 2f;
        for (int c = 0; c < columns.size(); c++) {
            if (centre <= columns.get(c)[1]) {
                return c;
            }
        }
        return columns.size() - 1;
    }
}
