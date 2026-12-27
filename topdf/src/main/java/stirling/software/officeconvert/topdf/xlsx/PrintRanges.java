package stirling.software.officeconvert.topdf.xlsx;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;

final class PrintRanges {

    private static final int XLS_LAST_COL = 255;

    private static final int XLS_LAST_ROW = 65535;

    private PrintRanges() {}

    static List<CellRangeAddress> parse(String area, int lastRow, int lastCol) {
        return parse(area, lastRow, lastCol, -1);
    }

    static List<CellRangeAddress> parse(String area, int lastRow, int lastCol, int styledCol) {
        List<CellRangeAddress> out = new ArrayList<>();
        if (area == null || area.isBlank()) {
            return out;
        }
        for (String part : split(area)) {
            CellRangeAddress r = range(part, lastRow, lastCol, styledCol);
            if (r != null) {
                out.add(r);
            }
            if (out.size() >= 256) {
                break;
            }
        }
        return out;
    }

    static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\'') {
                quoted = !quoted;
            }
            if (c == ',' && !quoted) {
                out.add(cur.toString());
                cur.setLength(0);
            } else {
                cur.append(c);
            }
        }
        out.add(cur.toString());
        return out;
    }

    static CellRangeAddress range(String part, int lastRow, int lastCol) {
        return range(part, lastRow, lastCol, -1);
    }

    static CellRangeAddress range(String part, int lastRow, int lastCol, int styledCol) {
        int edgeCol = Math.max(lastCol, styledCol);
        String ref = part.trim();
        int bang = ref.lastIndexOf('!');
        if (bang >= 0) {
            ref = ref.substring(bang + 1);
        }
        ref = ref.replace("$", "").trim().toUpperCase(Locale.ROOT);
        if (ref.isEmpty() || ref.contains("#REF")) {
            return null;
        }
        try {
            String[] ends = ref.split(":");
            if (ends.length == 1) {
                CellReference a = new CellReference(ends[0]);
                return valid(new CellRangeAddress(a.getRow(), a.getRow(), a.getCol(), a.getCol()));
            }
            if (ends.length != 2) {
                return null;
            }
            String a = ends[0];
            String b = ends[1];
            if (a.chars().allMatch(Character::isLetter) && b.chars().allMatch(Character::isLetter)) {
                int c0 = CellReference.convertColStringToIndex(a);
                int c1 = CellReference.convertColStringToIndex(b);
                return valid(edges(new CellRangeAddress(0, Math.max(0, lastRow), Math.min(c0, c1), Math.max(c0, c1)),
                        lastRow, edgeCol));
            }
            if (a.chars().allMatch(Character::isDigit) && b.chars().allMatch(Character::isDigit)) {
                int r0 = Integer.parseInt(a) - 1;
                int r1 = Integer.parseInt(b) - 1;
                return valid(edges(new CellRangeAddress(Math.min(r0, r1), Math.max(r0, r1), 0, Math.max(0, lastCol)),
                        lastRow, lastCol));
            }
            CellReference ca = new CellReference(a);
            CellReference cb = new CellReference(b);
            return valid(edges(new CellRangeAddress(Math.min(ca.getRow(), cb.getRow()), Math.max(ca.getRow(), cb.getRow()),
                    Math.min(ca.getCol(), cb.getCol()), Math.max(ca.getCol(), cb.getCol())), lastRow, edgeCol));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static CellRangeAddress valid(CellRangeAddress r) {
        if (r.getFirstRow() < 0 || r.getFirstColumn() < 0 || r.getLastRow() >= Grid.MAX_ROWS
                || r.getLastColumn() >= Columns.MAX) {
            return null;
        }
        return r;
    }

    private static CellRangeAddress edges(CellRangeAddress r, int lastRow, int lastCol) {
        int row = r.getLastRow() == XLS_LAST_ROW || r.getLastRow() == Grid.MAX_ROWS - 1
                ? Math.max(r.getFirstRow(), Math.min(r.getLastRow(), lastRow)) : r.getLastRow();
        int col = r.getLastColumn() == XLS_LAST_COL || r.getLastColumn() == Columns.MAX - 1
                ? Math.max(r.getFirstColumn(), Math.min(r.getLastColumn(), lastCol)) : r.getLastColumn();
        return new CellRangeAddress(r.getFirstRow(), row, r.getFirstColumn(), col);
    }
}
