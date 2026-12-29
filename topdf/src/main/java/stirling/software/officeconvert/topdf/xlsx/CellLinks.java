package stirling.software.officeconvert.topdf.xlsx;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.apache.poi.ss.util.CellRangeAddress;
import org.openxmlformats.schemas.spreadsheetml.x2006.main.CTHyperlink;
import org.openxmlformats.schemas.spreadsheetml.x2006.main.CTWorksheet;

import stirling.software.officeconvert.topdf.io.ActiveContent;
import stirling.software.officeconvert.topdf.io.Relationships;
import stirling.software.officeconvert.topdf.pdf.PdfCanvas;

// Cell hyperlinks of one sheet: web and mail addresses, and jumps to another sheet of the workbook
final class CellLinks {

    static final int MAX_IN_SHEET = 50_000;

    static final int MAX_ON_PAGE = 2_000;

    static final int MAX_IN_BOOK = 100_000;

    // Links over several rows are checked on every page, so only a few are kept
    private static final int MAX_TALL = 1_000;

    private static final int MAX_TEXT = 4 << 20;

    static final CellLinks NONE = new CellLinks();

    // How many more links the page being painted and the whole workbook may get
    static final class Budget {

        private int page;

        private int book = MAX_IN_BOOK;

        void newPage() {
            page = MAX_ON_PAGE;
        }

        private boolean spent() {
            return page <= 0 || book <= 0;
        }

        private void take() {
            page--;
            book--;
        }
    }

    private record Link(int firstRow, int lastRow, int firstCol, int lastCol, String url, String sheet) {}

    private final TreeMap<Integer, List<Link>> byRow = new TreeMap<>();

    private final List<Link> tall = new ArrayList<>();

    private CellLinks() {}

    static String destination(String sheet) {
        return "sheet:" + sheet;
    }

    static CellLinks read(Book book, String sheetPart, CTWorksheet ws, Grid grid) throws InterruptedIOException {
        CellLinks out = new CellLinks();
        try {
            if (!ws.isSetHyperlinks()) {
                return NONE;
            }
            Relationships rels = null;
            Map<String, String> urls = new HashMap<>();
            Map<String, String> sheets = new HashMap<>();
            int kept = 0;
            int text = 0;
            for (CTHyperlink h : ws.getHyperlinks().getHyperlinkArray()) {
                if (kept >= MAX_IN_SHEET || text > MAX_TEXT) {
                    break;
                }
                String id = h.getId();
                String location = h.getLocation();
                String url = null;
                String sheet = null;
                if (id != null && !id.isEmpty()) {
                    if (rels == null) {
                        rels = book.job().zip().relationships(sheetPart);
                    }
                    if (!urls.containsKey(id)) {
                        urls.put(id, ActiveContent.hyperlink(rels.get(id)));
                        text += urls.get(id) == null ? 0 : urls.get(id).length();
                    }
                    url = urls.get(id);
                    if (url != null && location != null && !location.isEmpty() && url.indexOf('#') < 0) {
                        url = url + "#" + location;
                        text += url.length();
                    }
                } else if (location != null) {
                    if (!sheets.containsKey(location)) {
                        sheets.put(location, sheet(book, location));
                    }
                    sheet = sheets.get(location);
                }
                CellRangeAddress at = url == null && sheet == null ? null : range(h.getRef(), grid);
                if (at == null) {
                    continue;
                }
                Link link = new Link(at.getFirstRow(), at.getLastRow(), at.getFirstColumn(), at.getLastColumn(), url,
                        sheet);
                if (link.firstRow() == link.lastRow()) {
                    out.byRow.computeIfAbsent(link.firstRow(), k -> new ArrayList<>(1)).add(link);
                } else if (out.tall.size() < MAX_TALL) {
                    out.tall.add(link);
                }
                kept++;
            }
        } catch (InterruptedIOException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            return out;
        }
        return out;
    }

    // The printed sheet a location such as 'My sheet'!A1 names; a defined name has no sheet and is not followed
    private static String sheet(Book book, String location) {
        int bang = location.lastIndexOf('!');
        if (bang <= 0) {
            return null;
        }
        String name = location.substring(0, bang).strip();
        if (name.length() > 1 && name.startsWith("'") && name.endsWith("'")) {
            name = name.substring(1, name.length() - 1).replace("''", "'");
        }
        for (WorkbookModel.SheetRef ref : book.workbook().sheets) {
            if (ref.visible() && name.equalsIgnoreCase(ref.name())) {
                return ref.name();
            }
        }
        return null;
    }

    // The cells a link covers: its own range, grown to the merged cell it starts in
    private static CellRangeAddress range(String ref, Grid grid) {
        try {
            CellRangeAddress r = CellRangeAddress.valueOf(ref);
            if (r.getFirstRow() < 0 || r.getFirstColumn() < 0 || r.getLastRow() >= Grid.MAX_ROWS
                    || r.getLastColumn() >= Columns.MAX) {
                return null;
            }
            CellRangeAddress m = grid.merges().isEmpty() ? null
                    : grid.mergeCovering(r.getFirstRow(), r.getFirstColumn());
            return m == null ? r
                    : new CellRangeAddress(Math.min(r.getFirstRow(), m.getFirstRow()),
                            Math.max(r.getLastRow(), m.getLastRow()), Math.min(r.getFirstColumn(), m.getFirstColumn()),
                            Math.max(r.getLastColumn(), m.getLastColumn()));
        } catch (RuntimeException e) {
            return null;
        }
    }

    // Called inside the block's own translation, so the canvas places, scales and mirrors the rectangles
    void paint(PdfCanvas canvas, Band rows, Band cols, Budget budget) throws IOException {
        if (byRow.isEmpty() && tall.isEmpty()) {
            return;
        }
        for (List<Link> row : byRow.subMap(rows.first, true, rows.last, true).values()) {
            for (Link l : row) {
                paint(canvas, rows, cols, l, budget);
            }
        }
        for (Link l : tall) {
            paint(canvas, rows, cols, l, budget);
        }
    }

    private static void paint(PdfCanvas canvas, Band rows, Band cols, Link l, Budget budget) throws IOException {
        int r0 = Math.max(l.firstRow(), rows.first);
        int r1 = Math.min(l.lastRow(), rows.last);
        int c0 = Math.max(l.firstCol(), cols.first);
        int c1 = Math.min(l.lastCol(), cols.last);
        if (r0 > r1 || c0 > c1 || budget.spent()) {
            return;
        }
        float x = (float) cols.start(c0);
        float y = (float) rows.start(r0);
        float w = (float) cols.end(c1) - x;
        float h = (float) rows.end(r1) - y;
        if (!(w > 0 && h > 0)) {
            return;
        }
        if (l.url() == null) {
            canvas.linkTo(x, y, w, h, destination(l.sheet()));
            budget.take();
        } else if (canvas.link(x, y, w, h, l.url())) {
            budget.take();
        }
    }
}
