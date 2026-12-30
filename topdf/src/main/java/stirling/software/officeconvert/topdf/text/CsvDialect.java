package stirling.software.officeconvert.topdf.text;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

record CsvDialect(char separator, boolean named) {

    static final int SAMPLE_CHARS = 1 << 16;

    static final int SAMPLE_ROWS = 64;

    static final CsvDialect COMMA = new CsvDialect(',', false);

    private static final char[] OTHERS = {';', '\t'};

    // CUT: the sample ends inside a quoted field before two rows were whole, so it shows nothing
    private enum Rows { STEADY, UNEVEN, CUT }

    static CsvDialect detect(Path source, TextEncoding encoding) throws IOException {
        char[] head = new char[SAMPLE_CHARS];
        int n = 0;
        try (Reader in = encoding.open(source)) {
            for (int r; n < head.length && (r = in.read(head, n, head.length - n)) > 0; ) {
                n += r;
            }
        }
        return of(new String(head, 0, n), n < head.length);
    }

    static CsvDialect of(String sample, boolean whole) throws IOException {
        char name = name(sample);
        if (name != 0) {
            return new CsvDialect(name, true);
        }
        // Steady commas always win, so a table that reads well on commas is never read another way
        if (rows(sample, whole, ',', false) == Rows.UNEVEN) {
            for (char c : OTHERS) {
                if (rows(sample, whole, c, true) == Rows.STEADY) {
                    return new CsvDialect(c, false);
                }
            }
        }
        return COMMA;
    }

    CsvReader open(Reader in) throws IOException {
        CsvReader csv = new CsvReader(in, separator);
        if (named) {
            csv.next(new ArrayList<>());
        }
        return csv;
    }

    // Excel reads a first line sep=X, bare or quoted, as the separator and never shows it
    private static char name(String sample) {
        int end = 0;
        while (end < sample.length() && sample.charAt(end) != '\n' && sample.charAt(end) != '\r') {
            end++;
        }
        int from = end == 7 && sample.charAt(0) == '"' && sample.charAt(6) == '"' ? 1 : 0;
        if (end - 2 * from != 5 || !sample.regionMatches(true, from, "sep=", 0, 4)) {
            return 0;
        }
        char c = sample.charAt(from + 4);
        boolean usable = c == '\t' || (c > ' ' && c != '"' && !Character.isISOControl(c) && !Character.isSurrogate(c));
        return usable ? c : 0;
    }

    private static Rows rows(String sample, boolean whole, char sep, boolean twoValues) throws IOException {
        CsvReader csv = new CsvReader(new StringReader(sample), sep);
        List<String> row = new ArrayList<>();
        int[] cells = new int[SAMPLE_ROWS + 1];
        int[] values = new int[SAMPLE_ROWS + 1];
        int rows = 0;
        boolean more = true;
        boolean cut = false;
        while (rows <= SAMPLE_ROWS && (more = csv.next(row))) {
            cut = !whole && csv.openQuote();
            if (cut) {
                break;
            }
            int filled = 0;
            for (String field : row) {
                filled += field.isBlank() ? 0 : 1;
            }
            if (filled > 0) {
                cells[rows] = row.size();
                values[rows++] = filled;
            }
        }
        // The last row read may be cut short unless the whole file was read to its end
        if (!cut && (more || !whole)) {
            rows--;
        }
        if (rows < 2 || cells[0] < 2) {
            // A whole first row without the separator already says no
            return cut && rows < 2 && (rows == 0 || cells[0] > 1) ? Rows.CUT : Rows.UNEVEN;
        }
        // A separator that only ever leads or ends a line splits nothing, so it needs two values in a row
        boolean table = !twoValues;
        for (int i = 0; i < rows; i++) {
            if (cells[i] != cells[0]) {
                return Rows.UNEVEN;
            }
            table |= values[i] > 1;
        }
        return table ? Rows.STEADY : Rows.UNEVEN;
    }
}
