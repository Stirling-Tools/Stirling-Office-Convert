package stirling.software.officeconvert.topdf.xlsx;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.xssf.model.ThemesTable;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import stirling.software.officeconvert.topdf.RenderJob;
import stirling.software.officeconvert.topdf.io.ActiveContent;
import stirling.software.officeconvert.topdf.io.Dom;
import stirling.software.officeconvert.topdf.io.OfficeZip;
import stirling.software.officeconvert.topdf.io.Relationship;
import stirling.software.officeconvert.topdf.io.Relationships;
import stirling.software.officeconvert.topdf.io.XmlElements;

final class WorkbookModel {

    record SheetRef(int index, String name, String part, boolean visible, boolean worksheet, boolean chartsheet) {}

    final List<SheetRef> sheets = new ArrayList<>();

    final boolean date1904;

    final boolean savedByExcel;

    final boolean savedByCalc;

    final boolean savedOnMac;

    final boolean openDocument;

    final StylesTable styles;

    final ThemesTable theme;

    final String themePart;

    final SharedStrings strings;

    private final Map<Integer, String> printAreas = new HashMap<>();

    private final Map<Integer, String> printTitles = new HashMap<>();

    WorkbookModel(RenderJob job) throws IOException {
        OfficeZip zip = job.zip();
        String main = zip.mainPart();
        Document doc = zip.xml(main);
        Element root = doc.getDocumentElement();
        Relationships rels = zip.relationships(main);
        Element pr = Dom.kid(root, "workbookPr");
        date1904 = pr != null && Dml.flag(pr, "date1904");
        Element version = Dom.kid(root, "fileVersion");
        savedByExcel = version != null && "xl".equals(Dml.attr(version, "appName"));
        savedByCalc = version != null && "Calc".equals(Dml.attr(version, "appName"));
        openDocument = version != null && "OpenDocument".equals(Dml.attr(version, "appName"));
        savedOnMac = savedByExcel && MacExcel.saved(zip);
        int index = 0;
        for (Element s : Dom.kids(Dom.kid(root, "sheets"), "sheet")) {
            String name = Dml.attr(s, "name");
            String state = Dml.attr(s, "state");
            Relationship r = rels.get(Dml.attrNs(s, "id"));
            boolean follow = r != null && ActiveContent.mayFollow(r) && zip.exists(r.part());
            boolean worksheet = follow && r.typeName().toLowerCase(Locale.ROOT).equals("worksheet");
            boolean chartsheet = follow && r.typeName().toLowerCase(Locale.ROOT).equals("chartsheet");
            boolean visible = state == null || !(state.equals("hidden") || state.equals("veryHidden"));
            sheets.add(new SheetRef(index++, name == null ? "Sheet" + index : name, follow ? r.part() : null, visible,
                    worksheet, chartsheet));
            if (sheets.size() >= 4096) {
                break;
            }
        }
        for (Element d : Dom.kids(Dom.kid(root, "definedNames"), "definedName")) {
            String name = Dml.attr(d, "name");
            String local = Dml.attr(d, "localSheetId");
            if (name == null || local == null) {
                continue;
            }
            int sheet;
            try {
                sheet = Integer.parseInt(local.trim());
            } catch (NumberFormatException e) {
                continue;
            }
            String value = d.getTextContent();
            if (name.equalsIgnoreCase("_xlnm.Print_Area")) {
                printAreas.put(sheet, value);
            } else if (name.equalsIgnoreCase("_xlnm.Print_Titles")) {
                printTitles.put(sheet, value);
            }
        }
        styles = styles(zip, rels.first("styles"), job);
        Relationship themeRel = rels.first("theme");
        themePart = themeRel != null && ActiveContent.mayFollow(themeRel) ? themeRel.part() : null;
        theme = theme(zip, themeRel, job);
        if (styles != null && theme != null) {
            styles.setTheme(theme);
        }
        Relationship sst = rels.first("sharedStrings");
        SharedStrings strings = SharedStrings.NONE;
        if (sst != null && ActiveContent.mayFollow(sst) && zip.exists(sst.part())) {
            try (InputStream in = zip.open(sst)) {
                strings = SharedStrings.read(in, job);
            }
        }
        this.strings = strings;
    }

    String printArea(int sheet) {
        return printAreas.get(sheet);
    }

    CellRangeAddress titleRows(int sheet) {
        return titles(sheet, true);
    }

    CellRangeAddress titleCols(int sheet) {
        return titles(sheet, false);
    }

    private CellRangeAddress titles(int sheet, boolean rows) {
        String value = printTitles.get(sheet);
        if (value == null) {
            return null;
        }
        for (String part : PrintRanges.split(value)) {
            String ref = part.trim();
            int bang = ref.lastIndexOf('!');
            if (bang >= 0) {
                ref = ref.substring(bang + 1);
            }
            ref = ref.replace("$", "").trim();
            String[] ends = ref.split(":");
            if (ends.length != 2) {
                continue;
            }
            boolean digits = ends[0].chars().allMatch(Character::isDigit) && ends[1].chars().allMatch(Character::isDigit);
            boolean letters = ends[0].chars().allMatch(Character::isLetter)
                    && ends[1].chars().allMatch(Character::isLetter);
            if (rows && digits && !ends[0].isEmpty()) {
                try {
                    int a = Integer.parseInt(ends[0]) - 1;
                    int b = Integer.parseInt(ends[1]) - 1;
                    if (a >= 0 && b >= 0 && a < Grid.MAX_ROWS && b < Grid.MAX_ROWS) {
                        return new CellRangeAddress(Math.min(a, b), Math.max(a, b), -1, -1);
                    }
                } catch (NumberFormatException ignored) {
                    return null;
                }
            } else if (!rows && letters && !ends[0].isEmpty()) {
                int a = WorksheetReader.column(ends[0], -1);
                int b = WorksheetReader.column(ends[1], -1);
                if (a >= 0 && b >= 0 && a < Columns.MAX && b < Columns.MAX) {
                    return new CellRangeAddress(-1, -1, Math.min(a, b), Math.max(a, b));
                }
            }
        }
        return null;
    }

    private static StylesTable styles(OfficeZip zip, Relationship r, RenderJob job) throws InterruptedIOException {
        if (r == null || !ActiveContent.mayFollow(r) || !zip.exists(r.part())) {
            return new StylesTable();
        }
        try (InputStream in = XmlElements.limit(zip.open(r), r.part(), XmlElements.MAX_STYLES)) {
            byte[] raw = in.readNBytes(MAX_STRICT_PART + 1);
            if (raw.length > MAX_STRICT_PART) {
                throw new IOException("The cell styles are over " + (MAX_STRICT_PART >> 20) + " MB");
            }
            byte[] plain = withoutAlternateContent(raw);
            if (plain != raw) {
                try {
                    return new StylesTable(transitional(new ByteArrayInputStream(plain)));
                } catch (IOException | RuntimeException e) {
                    job.checkpoint();
                }
            }
            return new StylesTable(transitional(new ByteArrayInputStream(raw)));
        } catch (InterruptedIOException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            job.warn(oversized(e) ? "The cell styles have more than " + XmlElements.MAX_STYLES
                    + " XML elements and were not read; default styles are used"
                    : "The cell styles could not be read; default styles are used");
            return new StylesTable();
        }
    }

    private static final Pattern ALTERNATE = Pattern.compile("<([A-Za-z_][\\w.-]*:)?AlternateContent\\b");

    private static final Pattern ALTERNATE_END = Pattern.compile("</([A-Za-z_][\\w.-]*:)?AlternateContent\\s*>");

    private static final Pattern FALLBACK = Pattern.compile("<([A-Za-z_][\\w.-]*:)?Fallback\\b");

    private static final Pattern FALLBACK_END = Pattern.compile("</([A-Za-z_][\\w.-]*:)?Fallback\\s*>");

    private static final Pattern XMLNS = Pattern.compile("\\s(xmlns(?::[\\w.-]+)?)\\s*=\\s*(\"[^\"]*\"|'[^']*')");

    static byte[] withoutAlternateContent(byte[] xml) {
        String text = new String(xml, StandardCharsets.ISO_8859_1);
        if (!text.contains("AlternateContent")) {
            return xml;
        }
        StringBuilder out = new StringBuilder(text.length());
        Matcher open = ALTERNATE.matcher(text);
        int done = 0;
        int at;
        while ((at = nextTag(text, open, done)) >= 0) {
            int gt = tagEnd(text, open.end());
            if (gt < 0) {
                break;
            }
            if (text.charAt(gt - 1) == '/') {
                out.append(text, done, at);
                done = gt + 1;
                continue;
            }
            int close = matchingClose(text, gt + 1);
            if (close < 0 || !ALTERNATE_END.matcher(text).region(close, text.length()).lookingAt()) {
                break;
            }
            String kept = fallback(text.substring(gt + 1, close), text.substring(open.end(), gt),
                    text.length() + MAX_ADDED - out.length());
            if (kept == null) {
                return xml;
            }
            out.append(text, done, at).append(kept);
            done = tagEnd(text, close) + 1;
        }
        out.append(text, done, text.length());
        return out.toString().getBytes(StandardCharsets.ISO_8859_1);
    }

    /** Room for repeated namespace declarations; past it the part is read as stored. */
    private static final int MAX_ADDED = 8 << 20;

    /** The Fallback's content with its namespaces declared, or null when that takes more than {@code room} characters. */
    private static String fallback(String body, String outer, int room) {
        Matcher open = FALLBACK.matcher(body);
        int depth = 0;
        int from = 0;
        int at;
        while ((at = nextTag(body, null, from)) >= 0) {
            int gt = tagEnd(body, at + 1);
            if (gt < 0) {
                return "";
            }
            boolean close = body.charAt(at + 1) == '/';
            boolean empty = !close && body.charAt(gt - 1) == '/';
            if (depth == 0 && !close && open.region(at, body.length()).lookingAt()) {
                if (empty) {
                    return "";
                }
                int end = matchingClose(body, gt + 1);
                if (end < 0 || !FALLBACK_END.matcher(body).region(end, body.length()).lookingAt()) {
                    return "";
                }
                return bound(body.substring(gt + 1, end), " " + body.substring(open.end(), gt) + " " + outer,
                        room);
            }
            depth += close ? -1 : empty ? 0 : 1;
            from = gt + 1;
        }
        return "";
    }

    /**
     * Start of the next element tag at or after {@code from} that {@code p} matches at its {@code <} (any element
     * tag when {@code p} is null), or -1. Comments, CDATA sections and processing instructions are stepped over, so
     * markup quoted inside them is never taken for a tag. On a match {@code p} is left holding it.
     */
    private static int nextTag(String s, Matcher p, int from) {
        int i = from;
        int lt;
        while ((lt = s.indexOf('<', i)) >= 0) {
            int past = pastNonElement(s, lt);
            if (past < 0) {
                return -1;
            }
            if (past > lt) {
                i = past;
            } else if (p == null || p.region(lt, s.length()).lookingAt()) {
                return lt;
            } else {
                i = lt + 1;
            }
        }
        return -1;
    }

    /**
     * Index just past the comment, CDATA section, PI or declaration at {@code lt}; {@code lt} for an element tag; -1
     * if unterminated.
     */
    private static int pastNonElement(String s, int lt) {
        if (s.startsWith("<!--", lt)) {
            int end = s.indexOf("-->", lt + 4);
            return end < 0 ? -1 : end + 3;
        }
        if (s.startsWith("<![CDATA[", lt)) {
            int end = s.indexOf("]]>", lt + 9);
            return end < 0 ? -1 : end + 3;
        }
        if (s.startsWith("<?", lt)) {
            int end = s.indexOf("?>", lt + 2);
            return end < 0 ? -1 : end + 2;
        }
        if (s.startsWith("<!", lt)) {
            int end = tagEnd(s, lt + 2);
            return end < 0 ? -1 : end + 1;
        }
        return lt;
    }

    /** Start of the end tag that closes the element whose content begins at {@code from}, or -1. */
    private static int matchingClose(String s, int from) {
        int depth = 0;
        int i = from;
        int at;
        while ((at = nextTag(s, null, i)) >= 0) {
            int gt = tagEnd(s, at + 1);
            if (gt < 0) {
                return -1;
            }
            if (s.charAt(at + 1) == '/') {
                if (depth == 0) {
                    return at;
                }
                depth--;
            } else if (s.charAt(gt - 1) != '/') {
                depth++;
            }
            i = gt + 1;
        }
        return -1;
    }

    private static int tagEnd(String s, int from) {
        for (int j = from; j < s.length(); j++) {
            char c = s.charAt(j);
            if (c == '"' || c == '\'') {
                j = s.indexOf(c, j + 1);
                if (j < 0) {
                    return -1;
                }
            } else if (c == '>') {
                return j;
            }
        }
        return -1;
    }

    private static boolean nameChar(char c, boolean first) {
        return c == '_' || c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z'
                || !first && (c >= '0' && c <= '9' || c == '.' || c == ':' || c == '-');
    }

    private static String bound(String kept, String declaring, int room) {
        if (!declaring.contains("xmlns")) {
            return kept;
        }
        StringBuilder out = new StringBuilder(kept.length());
        int n = kept.length();
        int i = 0;
        int depth = 0;
        while (i < n) {
            if (out.length() > room) {
                return null;
            }
            int lt = kept.indexOf('<', i);
            if (lt < 0) {
                break;
            }
            int past = pastNonElement(kept, lt);
            if (past < 0) {
                break;
            }
            if (past > lt) {
                out.append(kept, i, past);
                i = past;
                continue;
            }
            boolean close = lt + 1 < n && kept.charAt(lt + 1) == '/';
            int nameStart = lt + (close ? 2 : 1);
            int nameEnd = nameStart;
            while (nameEnd < n && nameChar(kept.charAt(nameEnd), nameEnd == nameStart)) {
                nameEnd++;
            }
            if (nameEnd == nameStart) {
                out.append(kept, i, lt + 1);
                i = lt + 1;
                continue;
            }
            int gt = tagEnd(kept, nameEnd);
            if (gt < 0) {
                break;
            }
            boolean empty = !close && kept.charAt(gt - 1) == '/';
            out.append(kept, i, lt);
            if (!close && depth == 0) {
                String attrs = kept.substring(nameEnd, empty ? gt - 1 : gt);
                out.append(kept, lt, nameEnd).append(attrs).append(declared(attrs, declaring))
                        .append(empty ? "/>" : ">");
            } else {
                out.append(kept, lt, gt + 1);
            }
            depth += close ? -1 : empty ? 0 : 1;
            i = gt + 1;
        }
        out.append(kept, i, n);
        return out.toString();
    }

    private static String declared(String attrs, String declaring) {
        StringBuilder added = new StringBuilder();
        java.util.Set<String> names = new java.util.HashSet<>();
        Matcher own = XMLNS.matcher(attrs);
        while (own.find()) {
            names.add(own.group(1));
        }
        Matcher ns = XMLNS.matcher(declaring);
        while (ns.find()) {
            if (names.add(ns.group(1))) {
                added.append(' ').append(ns.group(1)).append('=').append(ns.group(2));
            }
        }
        return added.toString();
    }

    private static final int STRICT_SNIFF = 4096;

    private static final int MAX_STRICT_PART = 32 << 20;

    static InputStream transitional(InputStream in) throws IOException {
        BufferedInputStream buffered = new BufferedInputStream(in, STRICT_SNIFF);
        buffered.mark(STRICT_SNIFF);
        byte[] head = buffered.readNBytes(STRICT_SNIFF);
        buffered.reset();
        if (!new String(head, StandardCharsets.ISO_8859_1).contains("http://purl.oclc.org/ooxml/")) {
            return buffered;
        }
        byte[] all = buffered.readNBytes(MAX_STRICT_PART + 1);
        if (all.length > MAX_STRICT_PART) {
            throw new IOException("A strict OOXML part is over " + (MAX_STRICT_PART >> 20) + " MB");
        }
        return new ByteArrayInputStream(WorksheetReader.transitional(all));
    }

    private static boolean oversized(Throwable e) {
        int depth = 0;
        for (Throwable t = e; t != null && depth++ < 16; t = t.getCause()) {
            if (t instanceof OfficeZip.Oversized) {
                return true;
            }
        }
        return false;
    }

    private static ThemesTable theme(OfficeZip zip, Relationship r, RenderJob job) throws InterruptedIOException {
        if (r == null || !ActiveContent.mayFollow(r) || !zip.exists(r.part())) {
            return null;
        }
        try (InputStream in = zip.open(r)) {
            return new ThemesTable(transitional(in));
        } catch (InterruptedIOException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            job.warn("The theme could not be read; default theme colours are used");
            return null;
        }
    }
}
