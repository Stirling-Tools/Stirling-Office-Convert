package stirling.software.officeconvert.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import stirling.software.officeconvert.table.TableDetection;

final class FrameEdgeRows {

    private static final float MIN_EDGE_GAP = 0.8f;

    private FrameEdgeRows() {}

    record Columns(float[] edges, float[] inkLeft, float[] inkRight) {

        static Columns of(TableDetection.Found t, List<Line> segments) {
            float[] e = t.colEdges();
            float[] inkLeft = new float[t.cols()];
            float[] inkRight = new float[t.cols()];
            Arrays.fill(inkLeft, Float.NaN);
            Arrays.fill(inkRight, Float.NaN);
            for (Line l : segments) {
                float cy = (l.top + l.bottom) / 2f;
                if (cy < t.top() || cy > t.bottom()) {
                    continue;
                }
                for (Word w : l.words) {
                    float cx = (w.x + w.right) / 2f;
                    if (cx < t.left() || cx > t.right()) {
                        continue;
                    }
                    int c = column(cx, e);
                    inkLeft[c] = Float.isNaN(inkLeft[c]) ? w.x : Math.min(inkLeft[c], w.x);
                    inkRight[c] = Float.isNaN(inkRight[c]) ? w.right : Math.max(inkRight[c], w.right);
                }
            }
            return new Columns(e, inkLeft, inkRight);
        }

        int count() {
            return edges.length;
        }

        boolean crosses(Word w, int e) {
            return crosses(w.x, w.right, e);
        }

        boolean crosses(float x, float right, int e) {
            float from = Float.isNaN(inkRight[e - 1]) ? edges[e] : Math.min(edges[e], inkRight[e - 1]);
            float to = Float.isNaN(inkLeft[e]) ? edges[e] : Math.max(edges[e], inkLeft[e]);
            return x < from - 1 && right > to + 1;
        }

        float[] widenedFor(List<Line> lines) {
            float[] out = edges.clone();
            for (int e = 1; e < edges.length - 1; e++) {
                float spillRight = -Float.MAX_VALUE;
                float spillLeft = Float.MAX_VALUE;
                for (Line l : lines) {
                    int col = lineColumn(l);
                    if (col == e - 1 && l.right > edges[e]) {
                        spillRight = Math.max(spillRight, l.right);
                    } else if (col == e && l.x < edges[e]) {
                        spillLeft = Math.min(spillLeft, l.x);
                    }
                }
                boolean right = spillRight > -Float.MAX_VALUE && !Float.isNaN(inkLeft[e]);
                boolean left = spillLeft < Float.MAX_VALUE && !Float.isNaN(inkRight[e - 1]);
                if (right && !left && spillRight < inkLeft[e]) {
                    out[e] = (spillRight + inkLeft[e]) / 2f;
                } else if (left && !right && spillLeft > inkRight[e - 1]) {
                    out[e] = (spillLeft + inkRight[e - 1]) / 2f;
                }
            }
            return out;
        }

        Columns settledFor(List<Line> lines) {
            float[] out = edges.clone();
            List<Word> words = new ArrayList<>();
            for (Line l : lines) {
                words.addAll(l.words);
            }
            for (int e = 1; e < edges.length - 1; e++) {
                float lo = inkRight[e - 1];
                float hi = inkLeft[e];
                float at = edges[e];
                if (Float.isNaN(lo) || Float.isNaN(hi) || hi <= lo
                        || words.stream().noneMatch(w -> w.x < at && w.right > at && w.right > lo && w.x < hi)) {
                    continue;
                }
                List<float[]> spans = new ArrayList<>();
                for (Word w : words) {
                    if (w.right > lo && w.x < hi) {
                        spans.add(new float[] {Math.max(w.x, lo), Math.min(w.right, hi)});
                    }
                }
                spans.sort(Comparator.comparingDouble(a -> a[0]));
                List<float[]> gaps = new ArrayList<>();
                float from = lo;
                for (float[] span : spans) {
                    if (span[0] > from) {
                        gaps.add(new float[] {from, span[0]});
                    }
                    from = Math.max(from, span[1]);
                }
                if (hi > from) {
                    gaps.add(new float[] {from, hi});
                }
                float best = Float.NaN;
                int bestSides = -1;
                float bestWidth = 0;
                for (float[] g : gaps) {
                    float p = (g[0] + g[1]) / 2f;
                    int sides = (headed(words, out[e - 1], p) ? 1 : 0) + (headed(words, p, edges[e + 1]) ? 1 : 0);
                    float width = g[1] - g[0];
                    if (sides > bestSides || sides == bestSides && width > bestWidth) {
                        best = p;
                        bestSides = sides;
                        bestWidth = width;
                    }
                }
                if (!Float.isNaN(best)) {
                    out[e] = best;
                }
            }
            return new Columns(out, inkLeft, inkRight);
        }

        private static boolean headed(List<Word> words, float from, float to) {
            for (Word w : words) {
                float cx = (w.x + w.right) / 2f;
                if (cx >= from && cx < to) {
                    return true;
                }
            }
            return false;
        }

        int lineColumn(Line l) {
            for (int e = 1; e < edges.length - 1; e++) {
                if (crosses(l.x, l.right, e)) {
                    return -1;
                }
            }
            return column((l.x + l.right) / 2f, edges);
        }
    }

    private static final int MAX_ROWS_ABOVE = 3;

    // Header rows stacked over a ruled table; above the first, a row may be a group header whose labels each span two columns.
    static List<Line> above(Box frame, Columns edges, List<Line> segments) {
        List<Line> out = new ArrayList<>(nearest(frame, edges, segments, true, true));
        float top = out.stream().map(l -> l.top).min(Float::compare).orElse(Float.NaN);
        for (int k = 1; k < MAX_ROWS_ABOVE && !Float.isNaN(top); k++) {
            List<Line> row = nearest(new Box(frame.x(), top, frame.right(), frame.bottom()), edges, segments, true, false);
            if (row.isEmpty() || !fits(row, edges) && !groupHeader(row, edges)) {
                break;
            }
            out.addAll(row);
            top = row.stream().map(l -> l.top).min(Float::compare).orElseThrow();
        }
        return out;
    }

    private static boolean groupHeader(List<Line> row, Columns edges) {
        boolean spans = false;
        for (Line l : row) {
            for (Word w : l.words) {
                int crossed = 0;
                for (int e = 1; e < edges.count() - 1; e++) {
                    crossed += edges.crosses(w, e) ? 1 : 0;
                }
                if (crossed > 1) {
                    return false;
                }
                spans |= crossed == 1;
            }
        }
        return spans;
    }

    static List<Line> below(Box frame, Columns edges, List<Line> segments) {
        List<Line> row = nearest(frame, edges, segments, false, true);
        if (row.isEmpty()) {
            return row;
        }
        float bottom = row.stream().map(l -> l.bottom).max(Float::compare).orElseThrow();
        Box past = new Box(frame.x(), frame.top(), frame.right(), bottom);
        return nearest(past, edges, segments, false, true).isEmpty() ? row : List.of();
    }

    private static final int MAX_HEADER_ROWS = 4;

    static List<Line> headerAbove(List<Line> inside, float tableTop, Columns edges) {
        List<List<Line>> rows = new ArrayList<>();
        List<Line> sorted = new ArrayList<>(inside);
        sorted.sort(Comparator.comparingDouble((Line l) -> -l.baseline));
        for (Line l : sorted) {
            if (!rows.isEmpty() && Math.abs(rows.getLast().getFirst().baseline - l.baseline) < 1.5f) {
                rows.getLast().add(l);
            } else {
                rows.add(new ArrayList<>(List.of(l)));
            }
        }
        List<Line> out = new ArrayList<>();
        float below = tableTop;
        int taken = 0;
        for (List<Line> row : rows) {
            float top = row.stream().map(l -> l.top).min(Float::compare).orElseThrow();
            float bottom = row.stream().map(l -> l.bottom).max(Float::compare).orElseThrow();
            float size = row.getFirst().size;
            boolean close = below - bottom < (out.isEmpty() ? 2.5f : 1.8f) * size;
            boolean wraps = !out.isEmpty() && below - bottom < 0.6f * size && !straddles(row, edges);
            if (!close || taken >= MAX_HEADER_ROWS || !(fits(row, edges) || wraps)) {
                break;
            }
            taken++;
            out.addAll(row);
            below = top;
        }
        return out;
    }

    private static boolean straddles(List<Line> row, Columns edges) {
        for (Line l : row) {
            for (Word w : l.words) {
                for (int e = 1; e < edges.count() - 1; e++) {
                    if (edges.crosses(w, e)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static List<Line> nearest(Box frame, Columns edges, List<Line> segments, boolean above, boolean mustFit) {
        Line closest = null;
        for (Line l : segments) {
            boolean outside = above ? l.bottom <= frame.top() + 1 && l.bottom > frame.top() - 2 * l.size
                    : l.top >= frame.bottom() - 1 && l.top < frame.bottom() + 2 * l.size;
            if (outside && l.x >= frame.x() - 1 && l.right <= frame.right() + 1
                    && (closest == null || (above ? l.bottom > closest.bottom : l.top < closest.top))) {
                closest = l;
            }
        }
        if (closest == null) {
            return List.of();
        }
        List<Line> row = new ArrayList<>();
        for (Line l : segments) {
            if (Math.abs(l.baseline - closest.baseline) < 1.5f) {
                if (l.x < frame.x() - 1 || l.right > frame.right() + 1) {
                    return List.of();
                }
                row.add(l);
            }
        }
        return !mustFit || fits(row, edges) ? row : List.of();
    }

    private static boolean fits(List<Line> row, Columns edges) {
        record Placed(Word word, int col) {}
        List<Placed> words = new ArrayList<>();
        for (Line l : row) {
            int lineCol = edges.lineColumn(l);
            for (Word w : l.words) {
                words.add(new Placed(w, lineCol >= 0 ? lineCol : column((w.x + w.right) / 2f, edges.edges())));
            }
        }
        words.sort(Comparator.comparingDouble(p -> p.word().x));
        int firstColumn = -1;
        boolean several = false;
        for (int i = 0; i < words.size(); i++) {
            Word w = words.get(i).word();
            for (int e = 1; e < edges.count() - 1; e++) {
                if (edges.crosses(w.x, w.right, e)) {
                    return false;
                }
            }
            int col = words.get(i).col();
            several |= firstColumn >= 0 && col != firstColumn;
            firstColumn = firstColumn < 0 ? col : firstColumn;
            if (i > 0) {
                Word prev = words.get(i - 1).word();
                boolean acrossEdge = words.get(i - 1).col() != col;
                if (acrossEdge && w.x - prev.right < MIN_EDGE_GAP * w.size()) {
                    return false;
                }
            }
        }
        return several;
    }

    static int columnOf(float x, float[] edges) {
        return column(x, edges);
    }

    private static int column(float x, float[] edges) {
        int col = 0;
        for (int i = 1; i < edges.length - 1; i++) {
            if (x >= edges[i]) {
                col = i;
            }
        }
        return col;
    }
}
