package stirling.software.officeconvert.sheet;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import stirling.software.officeconvert.extract.PageGraphics.Rule;
import stirling.software.officeconvert.layout.Box;
import stirling.software.officeconvert.layout.Line;
import stirling.software.officeconvert.layout.PageLayout;
import stirling.software.officeconvert.layout.ParaDraft;
import stirling.software.officeconvert.layout.Word;
import stirling.software.officeconvert.sheet.PageBlocks.Block;
import stirling.software.officeconvert.table.TableDetection;

/**
 * Columns of values printed beside a ruled table rather than inside it: option or price columns
 * boxed separately a few points to the right of a stack of section tables, often as one tall
 * merged box per group of sections. Layout analysis reads those values as tab-separated text
 * lines, which tables-only output would drop. This joins the stack, the lines between its tables
 * and the side values into one table, a side value enclosed by a ruled box spanning the rows the
 * box covers.
 *
 * <p>It acts only on clear evidence of either shape: at least two lines beside the stack, each
 * holding two or more separate values that line up in columns; or at least two side values each
 * in a closed ruled box two or more rows tall whose top and bottom meet the stack's row lines,
 * which is how a merged price box is drawn. A heading, a sidebar of single words or prose beside
 * a table leaves the page as it was. Layout analysis sometimes reads the boxed columns as a
 * figure instead of text; a figure beside the stack counts only when at least two of its values
 * sit in closed ruled boxes, so a chart's labels never become columns.
 */
final class SideColumns {

    private static final float EDGE_TOLERANCE = 2f;
    private static final float STACK_GAP_ROWS = 4f;
    private static final float REACH_ROWS = 2f;
    private static final float SIDE_GAP = 40f;
    private static final float SIDE_GAP_WIDTHS = 1.5f;
    private static final int SHORT_WORDS = 8;
    private static final float WORD_SPACE_EM = 0.6f;
    private static final int SHORT_LINES = 3;

    private record Segment(List<Word> words, float x, float right, float top, float bottom) {

        float centreY() {
            return (top + bottom) / 2f;
        }
    }

    private record Stack(List<PageLayout.TableItem> grids, float left, float right, float top, float bottom) {}

    private record RowBand(float top, float bottom, PageLayout.TableItem grid, int gridRow) {}

    private record Cell(int row, int col, int rowSpan, int colSpan, List<ParaDraft> paras) {}

    /** Rows {@code first} to {@code first + rows - 1} of the merged table. */
    private record Span(int first, int rows) {}

    /** A paragraph that may join the merged table, and the block it would be taken from. */
    private record Candidate(ParaDraft para, Block source, boolean figure) {}

    private SideColumns() {}

    /**
     * Replaces each stack that has side columns with one merged grid; every other block is
     * returned unchanged and in order. {@code figureParas} gives the text inside a figure's box,
     * without claiming it for the figure.
     */
    static List<Block> merge(List<Block> blocks, List<Rule> rules, Function<Box, List<ParaDraft>> figureParas) {
        List<Block> out = new ArrayList<>(blocks);
        for (Stack stack : stacks(blocks)) {
            List<Candidate> absorbed = new ArrayList<>();
            PageLayout.TableItem merged = merged(stack, out, rules, figureParas, absorbed);
            if (merged == null) {
                continue;
            }
            int at = indexOf(out, stack.grids().getFirst());
            out.set(at, new PageBlocks.Grid(merged));
            List<Block> taken = absorbed.stream().map(Candidate::source).toList();
            out.removeIf(b -> b instanceof PageBlocks.Grid g && stack.grids().contains(g.item()) && g.item() != merged
                    || !(b instanceof PageBlocks.Grid) && taken.stream().anyMatch(x -> x == b));
        }
        return out;
    }

    private static int indexOf(List<Block> blocks, PageLayout.TableItem item) {
        for (int i = 0; i < blocks.size(); i++) {
            if (blocks.get(i) instanceof PageBlocks.Grid g && g.item() == item) {
                return i;
            }
        }
        throw new IllegalStateException("stack grid missing from its page");
    }

    private static List<Stack> stacks(List<Block> blocks) {
        List<PageLayout.TableItem> grids = new ArrayList<>();
        for (Block b : blocks) {
            if (b instanceof PageBlocks.Grid g && g.item().table().cols() >= 2
                    && g.item().rowEdges().length == g.item().table().rows() + 1) {
                grids.add(g.item());
            }
        }
        grids.sort(Comparator.comparingDouble(PageLayout.TableItem::top));
        List<Stack> out = new ArrayList<>();
        List<PageLayout.TableItem> run = new ArrayList<>();
        for (PageLayout.TableItem g : grids) {
            if (!run.isEmpty() && !continues(run.getLast(), g)) {
                out.add(stack(run));
                run = new ArrayList<>();
            }
            run.add(g);
        }
        if (!run.isEmpty()) {
            out.add(stack(run));
        }
        return out;
    }

    private static boolean continues(PageLayout.TableItem above, PageLayout.TableItem below) {
        float[] a = above.table().colEdges();
        float[] b = below.table().colEdges();
        if (a.length != b.length || below.top() - above.bottom() > STACK_GAP_ROWS * rowHeight(above)
                || below.top() < above.bottom() - EDGE_TOLERANCE) {
            return false;
        }
        for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > EDGE_TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    private static Stack stack(List<PageLayout.TableItem> grids) {
        float left = Float.MAX_VALUE;
        float right = -Float.MAX_VALUE;
        for (PageLayout.TableItem g : grids) {
            left = Math.min(left, g.x());
            right = Math.max(right, g.right());
        }
        return new Stack(List.copyOf(grids), left, right, grids.getFirst().top(), grids.getLast().bottom());
    }

    private static PageLayout.TableItem merged(Stack stack, List<Block> blocks, List<Rule> rules,
            Function<Box, List<ParaDraft>> figureParas, List<Candidate> absorbed) {
        float reach = REACH_ROWS * rowHeight(stack.grids().getFirst());
        List<Segment> side = new ArrayList<>();
        Map<Line, List<Segment>> lineSegments = new IdentityHashMap<>();
        List<Candidate> candidates = candidates(blocks, stack, reach, figureParas);
        for (Candidate c : candidates) {
            float cy = (c.para().top() + c.para().bottom()) / 2f;
            if (cy < stack.top() - reach || cy > stack.bottom() + reach
                    || c.para().x() < stack.left() - EDGE_TOLERANCE) {
                continue;
            }
            if (takes(c.para(), stack, cy, lineSegments)) {
                absorbed.add(c);
                for (Line l : c.para().lines) {
                    for (Segment s : lineSegments.get(l)) {
                        if (s.x() >= stack.right() - EDGE_TOLERANCE) {
                            side.add(s);
                        }
                    }
                }
            }
        }
        List<float[]> columns = sideColumns(side, stack.right());
        if (columns == null || !evidence(absorbed, lineSegments, stack, columns, rules)) {
            absorbed.clear();
            return null;
        }
        labels(candidates, absorbed, stack, reach, lineSegments);
        return build(stack, absorbed, lineSegments, columns, rules);
    }

    /**
     * One-line text over the stack's columns that shares a row with a side value outside the
     * tables, such as a section title whose option names were read apart from it; or, when the
     * stack already holds titles between its tables, the title just above its first table.
     */
    private static void labels(List<Candidate> candidates, List<Candidate> absorbed, Stack stack, float reach,
            Map<Line, List<Segment>> lineSegments) {
        List<Line> sideRows = new ArrayList<>();
        boolean titlesBetween = false;
        for (Candidate c : absorbed) {
            for (Line l : c.para().lines) {
                float cy = (l.top + l.bottom) / 2f;
                boolean reachesSide = lineSegments.get(l).stream()
                        .anyMatch(x -> x.x() >= stack.right() - EDGE_TOLERANCE);
                if (!inGrid(stack, cy) && reachesSide) {
                    sideRows.add(l);
                }
                boolean overColumns = lineSegments.get(l).stream()
                        .anyMatch(x -> x.x() < stack.right() - EDGE_TOLERANCE);
                titlesBetween |= overColumns && !inGrid(stack, cy) && cy > stack.top() && cy < stack.bottom();
            }
        }
        for (Candidate c : candidates) {
            if (c.figure() || absorbed.contains(c) || c.para().lines.size() != 1) {
                continue;
            }
            Line l = c.para().lines.getFirst();
            if (l.x < stack.left() - EDGE_TOLERANCE || l.right > stack.right() + EDGE_TOLERANCE
                    || l.words.size() > SHORT_WORDS || inGrid(stack, (l.top + l.bottom) / 2f)) {
                continue;
            }
            boolean firstTitle = titlesBetween && l.bottom <= stack.top() + EDGE_TOLERANCE
                    && stack.top() - l.bottom <= reach;
            if (firstTitle || sideRows.stream().anyMatch(r -> l.top < r.bottom && l.bottom > r.top)) {
                lineSegments.put(l, segments(l));
                absorbed.add(c);
            }
        }
    }

    private static List<Candidate> candidates(List<Block> blocks, Stack stack, float reach,
            Function<Box, List<ParaDraft>> figureParas) {
        List<Candidate> out = new ArrayList<>();
        for (Block b : blocks) {
            switch (b) {
                case PageBlocks.Text t when t.prefix().isEmpty() && !t.para().lines.isEmpty() ->
                        out.add(new Candidate(t.para(), t, false));
                case PageBlocks.Figure f when f.box().x() >= stack.right() - EDGE_TOLERANCE
                        && f.box().top() < stack.bottom() + reach && f.box().bottom() > stack.top() - reach -> {
                    for (ParaDraft p : figureParas.apply(f.box())) {
                        out.add(new Candidate(p, f, true));
                    }
                }
                default -> { }
            }
        }
        return out;
    }

    /**
     * Whether a paragraph belongs to the merged table: short text beside the stack, or a short
     * line between two of its tables or reaching beside it, such as a section band.
     */
    private static boolean takes(ParaDraft p, Stack stack, float cy, Map<Line, List<Segment>> lineSegments) {
        if (p.lines.size() > SHORT_LINES) {
            return false;
        }
        boolean reachesSide = false;
        for (Line l : p.lines) {
            if (l.words.size() > SHORT_WORDS * Math.max(1, segments(l).size())) {
                return false;
            }
            List<Segment> segs = segments(l);
            lineSegments.put(l, segs);
            for (Segment s : segs) {
                if (s.words().size() > SHORT_WORDS) {
                    return false;
                }
                reachesSide |= s.x() >= stack.right() - EDGE_TOLERANCE;
            }
        }
        boolean between = cy > stack.top() && cy < stack.bottom();
        return reachesSide || between && p.rightEdge() <= stack.right() + EDGE_TOLERANCE;
    }

    private static List<Segment> segments(Line l) {
        List<Segment> out = new ArrayList<>();
        List<Word> run = new ArrayList<>();
        for (int i = 0; i < l.words.size(); i++) {
            if (i > 0 && l.gaps[i] != Line.SPACE) {
                out.add(segment(run, l));
                run = new ArrayList<>();
            }
            run.add(l.words.get(i));
        }
        if (!run.isEmpty()) {
            out.add(segment(run, l));
        }
        return out;
    }

    private static Segment segment(List<Word> words, Line l) {
        return new Segment(List.copyOf(words), words.getFirst().x, words.getLast().right, l.top, l.bottom);
    }

    /**
     * Side columns as [left, right] spans: overlapping side segments share a column. Null when
     * the side holds no column, or a column sits further from the one before it than 40pt or one
     * and a half times the widest column so far.
     */
    private static List<float[]> sideColumns(List<Segment> side, float stackRight) {
        List<float[]> spans = new ArrayList<>();
        for (Segment s : side) {
            spans.add(new float[] {s.x(), s.right()});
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
        if (columns.isEmpty()) {
            return null;
        }
        float previous = stackRight;
        float widest = 0f;
        for (float[] c : columns) {
            if (c[0] - previous > Math.max(SIDE_GAP, SIDE_GAP_WIDTHS * widest)) {
                return null;
            }
            widest = Math.max(widest, c[1] - c[0]);
            previous = c[1];
        }
        return columns;
    }

    /**
     * At least two lines with values in two or more side columns, or at least two merged price
     * boxes; and when any value came from a figure, at least two side values in closed ruled boxes.
     */
    private static boolean evidence(List<Candidate> absorbed, Map<Line, List<Segment>> lineSegments,
            Stack stack, List<float[]> columns, List<Rule> rules) {
        float stackRight = stack.right();
        int lines = 0;
        int boxed = 0;
        boolean figure = false;
        for (Candidate c : absorbed) {
            figure |= c.figure();
            for (Line l : c.para().lines) {
                for (Segment s : lineSegments.get(l)) {
                    if (s.x() >= stackRight - EDGE_TOLERANCE && box(rules, s) != null) {
                        boxed++;
                    }
                }
            }
        }
        if (figure && boxed < 2) {
            return false;
        }
        if (mergedBoxes(absorbed, lineSegments, stack, rules) >= 2) {
            return true;
        }
        for (Candidate t : absorbed) {
            for (Line l : t.para().lines) {
                boolean[] hit = new boolean[columns.size()];
                for (Segment s : lineSegments.get(l)) {
                    if (s.x() >= stackRight - EDGE_TOLERANCE) {
                        hit[sideColumn(columns, s)] = true;
                    }
                }
                int n = 0;
                for (boolean h : hit) {
                    n += h ? 1 : 0;
                }
                lines += n >= 2 ? 1 : 0;
            }
        }
        return lines >= 2;
    }

    /**
     * Side values each in its own closed ruled box at least two stack rows tall whose top and
     * bottom lie on the stack's row lines.
     */
    private static int mergedBoxes(List<Candidate> absorbed, Map<Line, List<Segment>> lineSegments, Stack stack,
            List<Rule> rules) {
        float tall = 2f * rowHeight(stack.grids().getFirst()) - EDGE_TOLERANCE;
        List<float[]> seen = new ArrayList<>();
        for (Candidate c : absorbed) {
            for (Line l : c.para().lines) {
                for (Segment s : lineSegments.get(l)) {
                    float[] box = s.x() >= stack.right() - EDGE_TOLERANCE ? box(rules, s) : null;
                    if (box == null || box[1] - box[0] < tall || !onRowLine(stack, box[0])
                            || !onRowLine(stack, box[1])) {
                        continue;
                    }
                    float[] key = {box[0], box[1], s.x()};
                    if (seen.stream().noneMatch(k -> Math.abs(k[0] - key[0]) < EDGE_TOLERANCE
                            && Math.abs(k[1] - key[1]) < EDGE_TOLERANCE && Math.abs(k[2] - key[2]) < EDGE_TOLERANCE)) {
                        seen.add(key);
                    }
                }
            }
        }
        return seen.size();
    }

    private static boolean onRowLine(Stack stack, float y) {
        for (PageLayout.TableItem g : stack.grids()) {
            for (float e : g.rowEdges()) {
                if (Math.abs(e - y) <= EDGE_TOLERANCE + 1f) {
                    return true;
                }
            }
        }
        return false;
    }

    private static int sideColumn(List<float[]> columns, Segment s) {
        float cx = (s.x() + s.right()) / 2f;
        for (int i = 0; i < columns.size(); i++) {
            if (cx <= columns.get(i)[1]) {
                return i;
            }
        }
        return columns.size() - 1;
    }

    private static PageLayout.TableItem build(Stack stack, List<Candidate> absorbed,
            Map<Line, List<Segment>> lineSegments, List<float[]> columns, List<Rule> rules) {
        float[] gridEdges = stack.grids().getFirst().table().colEdges();
        int gridCols = gridEdges.length - 1;
        float[] edges = Arrays.copyOf(gridEdges, gridEdges.length + columns.size());
        for (int i = 0; i < columns.size(); i++) {
            float next = i + 1 < columns.size() ? columns.get(i + 1)[0] : columns.get(i)[1] + EDGE_TOLERANCE;
            edges[gridEdges.length + i] = (columns.get(i)[1] + next) / 2f;
        }
        edges[gridEdges.length + columns.size() - 1] = columns.getLast()[1] + EDGE_TOLERANCE;
        int cols = edges.length - 1;

        List<RowBand> rows = rowBands(stack, absorbed);
        List<Cell> cells = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            RowBand band = rows.get(r);
            if (band.grid() == null) {
                continue;
            }
            TableDetection.Found t = band.grid().table();
            for (int i = 0; i < t.cells().size(); i++) {
                TableDetection.FoundCell c = t.cells().get(i);
                if (c.row() == band.gridRow()) {
                    cells.add(new Cell(r, c.col(), Math.min(c.rowSpan(), rows.size() - r), c.colSpan(),
                            new ArrayList<>(band.grid().cellParas().get(i))));
                }
            }
        }
        for (Candidate t : absorbed) {
            for (Line l : t.para().lines) {
                for (Segment s : lineSegments.get(l)) {
                    int r = rowAt(rows, s.centreY());
                    boolean onSide = s.x() >= stack.right() - EDGE_TOLERANCE;
                    int col = onSide ? gridCols + sideColumn(columns, s) : columnAt(gridEdges, s.x());
                    Span span = onSide ? boxedRows(rows, s, rules, r) : new Span(r, 1);
                    place(cells, r, col, span, para(s, edges, col));
                }
            }
        }
        return item(stack, rows, edges, cols, joinBands(cells, rows, gridEdges, rules));
    }

    /**
     * Joins neighbouring single-row cells holding one phrase that a column line cut in two: a
     * column line the stack draws in some rows but not in this one, with no more than a word
     * space between the two pieces, as a section title crossing the columns. A column line drawn
     * in no row is never crossed this way, so borderless tables are left as they are.
     */
    private static List<Cell> joinBands(List<Cell> cells, List<RowBand> rows, float[] gridEdges, List<Rule> rules) {
        List<Cell> out = new ArrayList<>(cells);
        for (int c = 1; c + 1 < gridEdges.length; c++) {
            float x = gridEdges[c];
            if (!columnRuled(rules, x, rows)) {
                continue;
            }
            for (int r = 0; r < rows.size(); r++) {
                RowBand band = rows.get(r);
                if (crossed(rules, x, band)) {
                    continue;
                }
                Cell left = anchored(out, r, c - 1);
                Cell right = anchoredAt(out, r, c);
                if (left == null || right == null || left.rowSpan() != 1 || right.rowSpan() != 1
                        || !onePhrase(left.paras(), right.paras())) {
                    continue;
                }
                out.remove(right);
                List<ParaDraft> paras = joined(left.paras(), right.paras());
                int across = left.colSpan() + right.colSpan();
                out.set(out.indexOf(left), new Cell(left.row(), left.col(), 1, across, paras));
            }
        }
        return out;
    }

    /** The two cells' text with the cut phrase rejoined on one line. */
    private static List<ParaDraft> joined(List<ParaDraft> left, List<ParaDraft> right) {
        ParaDraft end = left.getLast();
        ParaDraft start = right.getFirst();
        List<Word> words = new ArrayList<>(end.lines.getLast().words);
        words.addAll(start.lines.getFirst().words);
        ParaDraft phrase = new ParaDraft(end.colLeft, start.colRight);
        phrase.lines.addAll(end.lines.subList(0, end.lines.size() - 1));
        phrase.lines.add(new Line(words, new byte[words.size()]));
        phrase.lines.addAll(start.lines.subList(1, start.lines.size()));
        List<ParaDraft> out = new ArrayList<>(left.subList(0, left.size() - 1));
        out.add(phrase);
        out.addAll(right.subList(1, right.size()));
        return out;
    }

    private static boolean onePhrase(List<ParaDraft> left, List<ParaDraft> right) {
        if (left.isEmpty() || right.isEmpty() || left.getLast().lines.isEmpty() || right.getFirst().lines.isEmpty()) {
            return false;
        }
        Line end = left.getLast().lines.getLast();
        Line start = right.getFirst().lines.getFirst();
        if (end.words.isEmpty() || start.words.isEmpty() || Math.abs(end.baseline - start.baseline) > 1f) {
            return false;
        }
        float gap = start.words.getFirst().x - end.words.getLast().right;
        return gap >= -EDGE_TOLERANCE && gap <= WORD_SPACE_EM * Math.max(end.size, start.size);
    }

    private static boolean columnRuled(List<Rule> rules, float x, List<RowBand> rows) {
        for (RowBand b : rows) {
            if (b.grid() != null && crossed(rules, x, b)) {
                return true;
            }
        }
        return false;
    }

    private static boolean crossed(List<Rule> rules, float x, RowBand b) {
        float mid = (b.top() + b.bottom()) / 2f;
        for (Rule rule : rules) {
            if (!rule.horizontal() && Math.abs(rule.pos() - x) <= EDGE_TOLERANCE && rule.start() <= mid
                    && rule.end() >= mid) {
                return true;
            }
        }
        return false;
    }

    /** The cell in row {@code r} whose columns end at {@code col}. */
    private static Cell anchored(List<Cell> cells, int r, int col) {
        for (Cell c : cells) {
            if (c.row() == r && c.col() <= col && c.col() + c.colSpan() - 1 == col) {
                return c;
            }
        }
        return null;
    }

    private static Cell anchoredAt(List<Cell> cells, int r, int col) {
        for (Cell c : cells) {
            if (c.row() == r && c.col() == col) {
                return c;
            }
        }
        return null;
    }

    /** Grid rows and the absorbed lines outside every grid, top to bottom. */
    private static List<RowBand> rowBands(Stack stack, List<Candidate> absorbed) {
        List<RowBand> rows = new ArrayList<>();
        for (PageLayout.TableItem g : stack.grids()) {
            float[] e = g.rowEdges();
            for (int r = 0; r + 1 < e.length; r++) {
                rows.add(new RowBand(e[r], e[r + 1], g, r));
            }
        }
        List<RowBand> loose = new ArrayList<>();
        for (Candidate t : absorbed) {
            for (Line l : t.para().lines) {
                float cy = (l.top + l.bottom) / 2f;
                if (inGrid(stack, cy)) {
                    continue;
                }
                RowBand joined = null;
                for (int i = 0; i < loose.size(); i++) {
                    RowBand b = loose.get(i);
                    if (l.top < b.bottom() && l.bottom > b.top()) {
                        joined = new RowBand(Math.min(b.top(), l.top), Math.max(b.bottom(), l.bottom), null, -1);
                        loose.set(i, joined);
                        break;
                    }
                }
                if (joined == null) {
                    loose.add(new RowBand(l.top, l.bottom, null, -1));
                }
            }
        }
        rows.addAll(coalesce(loose));
        rows.sort(Comparator.comparingDouble(RowBand::top));
        return rows;
    }

    /** Joins loose rows that overlap, so a two-line label beside a band stays on the band's row. */
    private static List<RowBand> coalesce(List<RowBand> loose) {
        List<RowBand> sorted = new ArrayList<>(loose);
        sorted.sort(Comparator.comparingDouble(RowBand::top));
        List<RowBand> out = new ArrayList<>();
        for (RowBand b : sorted) {
            RowBand last = out.isEmpty() ? null : out.getLast();
            if (last != null && b.top() < last.bottom()) {
                out.set(out.size() - 1, new RowBand(last.top(), Math.max(last.bottom(), b.bottom()), null, -1));
            } else {
                out.add(b);
            }
        }
        return out;
    }

    private static boolean inGrid(Stack stack, float y) {
        for (PageLayout.TableItem g : stack.grids()) {
            if (y >= g.top() && y <= g.bottom()) {
                return true;
            }
        }
        return false;
    }

    private static int rowAt(List<RowBand> rows, float y) {
        int best = 0;
        float bestDistance = Float.MAX_VALUE;
        for (int r = 0; r < rows.size(); r++) {
            RowBand b = rows.get(r);
            float d = y < b.top() ? b.top() - y : y > b.bottom() ? y - b.bottom() : 0f;
            if (d < bestDistance) {
                best = r;
                bestDistance = d;
            }
        }
        return best;
    }

    private static int columnAt(float[] e, float x) {
        for (int c = 0; c + 2 < e.length; c++) {
            if (x < e[c + 1]) {
                return c;
            }
        }
        return e.length - 2;
    }

    /**
     * The rows a side value's ruled box covers: just its own row unless it sits in a closed box
     * taller than a line that covers that row.
     */
    private static Span boxedRows(List<RowBand> rows, Segment s, List<Rule> rules, int row) {
        Span own = new Span(row, 1);
        float[] box = box(rules, s);
        if (box == null || box[1] - box[0] < 2.5f * (s.bottom() - s.top())) {
            return own;
        }
        int first = -1;
        int last = -1;
        for (int r = 0; r < rows.size(); r++) {
            float cy = (rows.get(r).top() + rows.get(r).bottom()) / 2f;
            if (cy > box[0] && cy < box[1]) {
                first = first < 0 ? r : first;
                last = r;
            }
        }
        return first < 0 || row < first || row > last ? own : new Span(first, last - first + 1);
    }

    /**
     * The [top, bottom] of the ruled box closed on all four sides around a segment, or null.
     * Without the vertical sides, the gap between two stacked boxes would read as a box.
     */
    private static float[] box(List<Rule> rules, Segment s) {
        float top = -Float.MAX_VALUE;
        float bottom = Float.MAX_VALUE;
        for (Rule rule : rules) {
            if (!rule.horizontal() || rule.start() > s.x() + EDGE_TOLERANCE
                    || rule.end() < s.right() - EDGE_TOLERANCE) {
                continue;
            }
            if (rule.pos() <= s.top()) {
                top = Math.max(top, rule.pos());
            } else if (rule.pos() >= s.bottom()) {
                bottom = Math.min(bottom, rule.pos());
            }
        }
        return top == -Float.MAX_VALUE || bottom == Float.MAX_VALUE || !sided(rules, s, top, bottom) ? null
                : new float[] {top, bottom};
    }

    private static boolean sided(List<Rule> rules, Segment s, float top, float bottom) {
        boolean left = false;
        boolean right = false;
        for (Rule rule : rules) {
            if (rule.horizontal() || rule.start() > top + EDGE_TOLERANCE || rule.end() < bottom - EDGE_TOLERANCE) {
                continue;
            }
            left |= rule.pos() <= s.x() + EDGE_TOLERANCE;
            right |= rule.pos() >= s.right() - EDGE_TOLERANCE;
        }
        return left && right;
    }

    /**
     * Adds a paragraph to the cell at {@code span.first()}. A box whose rows already hold another
     * value in this column is not merged: the value stays on its own row.
     */
    private static void place(List<Cell> cells, int row, int col, Span span, ParaDraft para) {
        Span at = span;
        for (Cell c : cells) {
            if (span.rows() > 1 && c.col() == col && c.row() >= span.first() && c.row() < span.first() + span.rows()) {
                at = new Span(row, 1);
                break;
            }
        }
        for (Cell c : cells) {
            if (c.row() == at.first() && c.col() == col) {
                c.paras().add(para);
                return;
            }
        }
        List<ParaDraft> paras = new ArrayList<>();
        paras.add(para);
        cells.add(new Cell(at.first(), col, at.rows(), 1, paras));
    }

    private static ParaDraft para(Segment s, float[] edges, int col) {
        ParaDraft p = new ParaDraft(edges[col], edges[Math.min(col + 1, edges.length - 1)]);
        p.lines.add(new Line(s.words(), new byte[s.words().size()]));
        return p;
    }

    private static PageLayout.TableItem item(Stack stack, List<RowBand> rows, float[] edges, int cols,
            List<Cell> cells) {
        float[] rowEdges = new float[rows.size() + 1];
        rowEdges[0] = rows.getFirst().top();
        for (int r = 1; r < rows.size(); r++) {
            rowEdges[r] = Math.max(rowEdges[r - 1] + 0.1f, rows.get(r).top());
        }
        rowEdges[rows.size()] = Math.max(rowEdges[rows.size() - 1] + 0.1f, rows.getLast().bottom());

        boolean[][] covered = new boolean[rows.size()][cols];
        cells.sort(Comparator.comparingInt(Cell::row).thenComparingInt(Cell::col));
        List<TableDetection.FoundCell> found = new ArrayList<>();
        List<List<ParaDraft>> paras = new ArrayList<>();
        for (Cell c : cells) {
            if (covered[c.row()][c.col()]) {
                continue;
            }
            int span = Math.max(1, Math.min(c.rowSpan(), rows.size() - c.row()));
            int across = Math.max(1, Math.min(c.colSpan(), cols - c.col()));
            for (int r = c.row(); r < c.row() + span; r++) {
                for (int k = c.col(); k < c.col() + across; k++) {
                    covered[r][k] = true;
                }
            }
            found.add(cell(c.row(), c.col(), span, across, rowEdges, edges));
            paras.add(c.paras());
        }
        for (int r = 0; r < rows.size(); r++) {
            for (int c = 0; c < cols; c++) {
                if (!covered[r][c]) {
                    found.add(cell(r, c, 1, 1, rowEdges, edges));
                    paras.add(new ArrayList<>());
                }
            }
        }
        PageLayout.TableItem first = stack.grids().getFirst();
        TableDetection.Found t = first.table();
        TableDetection.Found grown = new TableDetection.Found(rows.size(), cols, edges, t.ruled(), 0, t.padding(),
                found, edges[0], rowEdges[0], edges[edges.length - 1], rowEdges[rows.size()]);
        return new PageLayout.TableItem(grown, paras, rowEdges, first.pad());
    }

    private static TableDetection.FoundCell cell(int row, int col, int span, int across, float[] rowEdges,
            float[] edges) {
        return new TableDetection.FoundCell(row, col, span, across, edges[col], rowEdges[row], edges[col + across],
                rowEdges[row + span], false, false, false, false, null, TableDetection.HAlign.GENERAL,
                TableDetection.VAlign.TOP, "");
    }

    private static float rowHeight(PageLayout.TableItem g) {
        float[] e = g.rowEdges();
        float[] h = new float[e.length - 1];
        for (int i = 0; i + 1 < e.length; i++) {
            h[i] = e[i + 1] - e[i];
        }
        Arrays.sort(h);
        return h.length == 0 ? 14f : Math.max(8f, h[h.length / 2]);
    }
}
