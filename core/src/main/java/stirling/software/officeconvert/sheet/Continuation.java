package stirling.software.officeconvert.sheet;

import java.util.regex.Pattern;

import stirling.software.officeconvert.table.NumericValue;

final class Continuation {

    private static final float PAGE_EDGE_SHARE = 0.45f;

    private static final Pattern YEAR = Pattern.compile("(19|20)\\d{2}");

    /** A date, time, range or code: a row that starts with one is an entry, while headings hold them further along. */
    private static final Pattern ENTRY = Pattern.compile("\\d[\\d\\s:./\u2013\u2212-]*\\d");

    private Continuation() {}

    static boolean carriesOn(TableGrid prev, float prevPageHeight, TableGrid next, float pageHeight) {
        if (prev.cols != next.cols || prev.bottom < prevPageHeight * (1 - PAGE_EDGE_SHARE)
                || next.top > pageHeight * PAGE_EDGE_SHARE || Math.abs(prev.left - next.left) > 12f) {
            return false;
        }
        for (int c = 0; c < next.cols; c++) {
            float wa = prev.widths[c];
            float wb = next.widths[c];
            if (Math.abs(wa - wb) > Math.max(6f, 0.1f * Math.max(wa, wb))) {
                return false;
            }
        }
        return true;
    }

    static int repeatedHeader(TableGrid prev, TableGrid next) {
        int n = Math.max(1, next.headerRows);
        if (n > next.rows || n > prev.rows) {
            return 0;
        }
        for (int r = 0; r < n; r++) {
            if (!rowText(prev, r).equals(rowText(next, r))) {
                return 0;
            }
        }
        if (rowText(next, 0).isBlank()) {
            return 0;
        }
        int headings = 0;
        while (headings < n && !holdsData(next, headings)) {
            headings++;
        }
        return headings < n && spansInto(next, headings) ? 0 : headings;
    }

    /** True when a cell from an earlier row reaches into row {@code r}, so the rows cannot be parted there. */
    private static boolean spansInto(TableGrid g, int r) {
        return g.anchors.stream().anyMatch(a -> a.row() < r && a.row() + a.rowSpan() > r);
    }

    /** A figure other than a year: rows of data can start two pages alike, and must not be dropped as headings. */
    private static boolean holdsData(TableGrid g, int r) {
        return g.anchors.stream().filter(a -> a.row() == r).anyMatch(a -> {
            String text = a.value().text().strip();
            return !YEAR.matcher(text).matches() && (NumericValue.parse(text).isPresent()
                    || a.col() == 0 && ENTRY.matcher(text).matches());
        });
    }

    private static String rowText(TableGrid g, int r) {
        StringBuilder sb = new StringBuilder();
        for (TableGrid.Anchor a : g.anchors) {
            if (a.row() == r) {
                sb.append(a.col()).append(':').append(a.value().text().replaceAll("\\s+", " ").strip()).append('|');
            }
        }
        return sb.toString();
    }
}
