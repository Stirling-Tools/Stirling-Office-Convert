package stirling.software.officeconvert.table;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import stirling.software.officeconvert.table.PageContent.PdfWord;

final class TextColumns {

    private static final float MIN_GUTTER_EM = 0.4f;

    private static final float WORD_GAP_GUTTER = 1.4f;

    private static final int MIN_WORD_GAPS = 8;

    private static final float EDGE_ALIGNMENT = 0.6f;

    private static final float HEADED_GUTTER = 0.75f;

    record Span(float left, float right) {

        float width() {
            return right - left;
        }
    }

    private final List<Span> spans;

    private TextColumns(List<Span> spans) {
        this.spans = spans;
    }

    static TextColumns find(List<ChunkedLine> lines) {
        int tabular = 0;
        List<Span> words = new ArrayList<>();
        List<Float> sizes = new ArrayList<>();
        List<Float> wordGaps = new ArrayList<>();
        for (ChunkedLine line : lines) {
            if (!line.tabular()) {
                continue;
            }
            tabular++;
            for (List<PdfWord> chunk : line.chunks()) {
                PdfWord prev = null;
                for (PdfWord w : chunk) {
                    words.add(new Span(w.x(), w.right()));
                    sizes.add(w.fontSize());
                    if (prev != null && w.x() > prev.right() && (wordy(prev) || wordy(w))) {
                        wordGaps.add(w.x() - prev.right());
                    }
                    prev = w;
                }
            }
        }
        if (words.isEmpty()) {
            return new TextColumns(List.of());
        }
        sizes.sort(Float::compare);
        wordGaps.sort(Float::compare);
        float wordGap = wordGaps.size() < MIN_WORD_GAPS ? 0f : wordGaps.get(wordGaps.size() / 2);
        float minGutter = Math.max(Math.max(1f, MIN_GUTTER_EM * sizes.get(sizes.size() / 2)), WORD_GAP_GUTTER * wordGap);
        int allowance = tabular >= 4 ? Math.max(1, tabular / 10) : 0;
        return new TextColumns(sweep(words, allowance, minGutter, lines));
    }

    private static boolean wordy(PdfWord w) {
        return !w.text().isEmpty() && Character.isLetter(w.text().codePointAt(0));
    }

    private static List<Span> sweep(
            List<Span> words, int allowance, float minGutter, List<ChunkedLine> lines) {
        float[][] events = new float[words.size() * 2][];
        float left = Float.MAX_VALUE;
        float right = -Float.MAX_VALUE;
        int e = 0;
        for (Span w : words) {
            events[e++] = new float[] {w.left(), 1};
            events[e++] = new float[] {w.right(), -1};
            left = Math.min(left, w.left());
            right = Math.max(right, w.right());
        }
        Arrays.sort(
                events,
                (a, b) -> a[0] != b[0] ? Float.compare(a[0], b[0]) : Float.compare(b[1], a[1]));

        List<Span> columns = new ArrayList<>();
        int depth = 0;
        float columnStart = left;
        float gutterStart = Float.NaN;
        float emptyStart = Float.NaN;
        Span widestEmpty = null;
        Span firstEmpty = null;
        List<Span> empties = new ArrayList<>();
        for (float[] event : events) {
            float x = event[0];
            int before = depth;
            depth += (int) event[1];
            if (before > allowance && depth <= allowance && x < right) {
                gutterStart = x;
                widestEmpty = null;
                firstEmpty = null;
                empties.clear();
            }
            if (!Float.isNaN(gutterStart)) {
                if (before > 0 && depth == 0) {
                    emptyStart = x;
                } else if (before == 0 && depth > 0 && !Float.isNaN(emptyStart)) {
                    if (widestEmpty == null || x - emptyStart > widestEmpty.width()) {
                        widestEmpty = new Span(emptyStart, x);
                    }
                    if (firstEmpty == null) {
                        firstEmpty = new Span(emptyStart, x);
                    }
                    if (x - emptyStart >= minGutter) {
                        empties.add(new Span(emptyStart, x));
                    }
                    emptyStart = Float.NaN;
                }
            }
            if (before <= allowance && depth > allowance && !Float.isNaN(gutterStart) && empties.size() >= 2
                    && standsAsColumns(lines, empties)) {
                // Words alone between two clear gaps, such as the header of an empty column, are a column of their own.
                columns.add(new Span(columnStart, empties.getFirst().left()));
                for (int k = 1; k < empties.size(); k++) {
                    columns.add(new Span(empties.get(k - 1).right(), empties.get(k).left()));
                }
                columnStart = empties.getLast().right();
                gutterStart = Float.NaN;
                widestEmpty = null;
                firstEmpty = null;
                empties.clear();
            } else if (before <= allowance && depth > allowance && !Float.isNaN(gutterStart)) {
                if (firstEmpty != null && firstEmpty != widestEmpty && firstEmpty.width() >= minGutter
                        && endingAt(words, firstEmpty.left()) >= 3) {
                    widestEmpty = firstEmpty;
                }
                boolean coreQualifies =
                        widestEmpty != null
                                && (widestEmpty.width() >= minGutter
                                        || alignedBoundary(lines, widestEmpty, minGutter));
                Span gutter = coreQualifies ? widestEmpty : new Span(gutterStart, x);
                if (coreQualifies || gutter.width() >= minGutter) {
                    columns.add(new Span(columnStart, gutter.left()));
                    columnStart = gutter.right();
                }
                gutterStart = Float.NaN;
                widestEmpty = null;
                firstEmpty = null;
                empties.clear();
            }
        }
        columns.add(new Span(columnStart, right));
        return columns;
    }

    private static boolean standsAsColumns(List<ChunkedLine> lines, List<Span> empties) {
        for (int k = 1; k < empties.size(); k++) {
            float from = empties.get(k - 1).right();
            float to = empties.get(k).left();
            int holding = 0;
            boolean header = false;
            boolean first = true;
            for (ChunkedLine line : lines) {
                if (!line.tabular()) {
                    continue;
                }
                if (holdsWordWithin(line, from, to)) {
                    holding++;
                    header |= first;
                }
                first = false;
            }
            if (holding < 2 && !header) {
                return false;
            }
        }
        return true;
    }

    private static boolean holdsWordWithin(ChunkedLine line, float from, float to) {
        for (List<PdfWord> chunk : line.chunks()) {
            for (PdfWord w : chunk) {
                float centre = (w.x() + w.right()) / 2f;
                if (centre > from && centre < to) {
                    return true;
                }
            }
        }
        return false;
    }

    // Right-aligned numbers end at the same x; their cells end there too, so text after the gap starts the next column.
    private static int endingAt(List<Span> words, float x) {
        int n = 0;
        for (Span w : words) {
            if (Math.abs(w.right() - x) <= EDGE_ALIGNMENT) {
                n++;
            }
        }
        return n;
    }

    private static boolean alignedBoundary(List<ChunkedLine> lines, Span gap, float minGutter) {
        if (gap.width() < 1f) {
            return false;
        }
        int ending = 0;
        int starting = 0;
        float minStart = Float.MAX_VALUE;
        float maxStart = -Float.MAX_VALUE;
        for (ChunkedLine line : lines) {
            for (List<PdfWord> chunk : line.chunks()) {
                for (PdfWord w : chunk) {
                    if (Math.abs(w.right() - gap.left()) <= EDGE_ALIGNMENT) {
                        ending++;
                        minStart = Math.min(minStart, w.x());
                        maxStart = Math.max(maxStart, w.x());
                    }
                    if (Math.abs(w.x() - gap.right()) <= EDGE_ALIGNMENT) {
                        starting++;
                    }
                }
            }
        }
        boolean rightAligned = ending >= 3 && maxStart - minStart >= 2f;
        return rightAligned && (starting >= 3 || starting >= 1 && gap.width() >= HEADED_GUTTER * minGutter);
    }

    int count() {
        return spans.size();
    }

    float[] edges() {
        int cols = spans.size();
        float[] edges = new float[cols + 1];
        edges[0] = spans.getFirst().left();
        for (int c = 1; c < cols; c++) {
            edges[c] = (spans.get(c - 1).right() + spans.get(c).left()) / 2f;
        }
        edges[cols] = spans.getLast().right();
        return edges;
    }

    int indexOf(float x) {
        for (int c = 0; c < spans.size(); c++) {
            Span span = spans.get(c);
            if (x < span.right() + 0.5f) {
                if (c > 0 && x < span.left()) {
                    return span.left() - x < x - spans.get(c - 1).right() ? c : c - 1;
                }
                return c;
            }
        }
        return spans.size() - 1;
    }

    CellLine assign(ChunkedLine line) {
        List<List<PdfWord>> cells = new ArrayList<>();
        for (int c = 0; c < spans.size(); c++) {
            cells.add(new ArrayList<>());
        }
        for (List<PdfWord> chunk : line.chunks()) {
            int current = indexOf(chunk.getFirst().x());
            cells.get(current).add(chunk.getFirst());
            for (int k = 1; k < chunk.size(); k++) {
                PdfWord prev = chunk.get(k - 1);
                PdfWord w = chunk.get(k);
                int next = indexOf(w.x());
                if (next > current && gapInGutter(prev.right(), w.x(), current)) {
                    current = next;
                }
                cells.get(current).add(w);
            }
        }
        return new CellLine(line.line(), cells);
    }

    private boolean gapInGutter(float gapStart, float gapEnd, int col) {
        if (col + 1 >= spans.size()) {
            return false;
        }
        float gutterStart = spans.get(col).right();
        float gutterEnd = spans.get(col + 1).left();
        return gapStart <= gutterEnd + 0.5f && gapEnd >= gutterStart - 0.5f;
    }
}
