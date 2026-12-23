package stirling.software.officeconvert.topdf.xls;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.poi.ddf.EscherArrayProperty;
import org.apache.poi.ddf.EscherClientDataRecord;
import org.apache.poi.ddf.EscherContainerRecord;
import org.apache.poi.ddf.EscherOptRecord;
import org.apache.poi.ddf.EscherProperty;
import org.apache.poi.ddf.EscherRecord;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.ddf.EscherTextboxRecord;
import org.apache.poi.hssf.record.CommonObjectDataSubRecord;
import org.apache.poi.hssf.record.EscherAggregate;
import org.apache.poi.hssf.record.FtCblsSubRecord;
import org.apache.poi.hssf.record.ObjRecord;
import org.apache.poi.hssf.record.SubRecord;
import org.apache.poi.hssf.record.TextObjectRecord;
import org.apache.poi.hssf.usermodel.HSSFAnchor;
import org.apache.poi.hssf.usermodel.HSSFChildAnchor;
import org.apache.poi.hssf.usermodel.HSSFClientAnchor;
import org.apache.poi.hssf.usermodel.HSSFCombobox;
import org.apache.poi.hssf.usermodel.HSSFComment;
import org.apache.poi.hssf.usermodel.HSSFFont;
import org.apache.poi.hssf.usermodel.HSSFPalette;
import org.apache.poi.hssf.usermodel.HSSFPatriarch;
import org.apache.poi.hssf.usermodel.HSSFPicture;
import org.apache.poi.hssf.usermodel.HSSFPictureData;
import org.apache.poi.hssf.usermodel.HSSFPolygon;
import org.apache.poi.hssf.usermodel.HSSFRichTextString;
import org.apache.poi.hssf.usermodel.HSSFShape;
import org.apache.poi.hssf.usermodel.HSSFShapeGroup;
import org.apache.poi.hssf.usermodel.HSSFSheet;
import org.apache.poi.hssf.usermodel.HSSFSimpleShape;
import org.apache.poi.hssf.usermodel.HSSFTextbox;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.util.LittleEndian;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.util.LittleEndianByteArrayOutputStream;

import stirling.software.officeconvert.topdf.dml.Emu;

// Pictures, text boxes, plain shapes and chart frames of a sheet's drawing as a DrawingML part; controls are left out
final class DrawingPart {

    static final int MAX_SHAPES = 2000;

    private static final String XDR = "http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing";

    private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";

    private static final String CHART = "http://schemas.openxmlformats.org/drawingml/2006/chart";

    private static final int HOST_CONTROL = 201;

    private static final int BUTTON = 7, CHECKBOX = 11, OPTION = 12, LABEL = 14, GROUP = 19;

    private static final long EMU_PX = 9525;

    private final HSSFWorkbook wb;

    private final SheetPart geometry;

    private final Map<Integer, String> media;

    private final List<String> rels = new ArrayList<>();

    private final StringBuilder xml = new StringBuilder();

    private final HSSFPalette palette;

    private final Map<EscherOptRecord, TextObjectRecord> texts = new IdentityHashMap<>();

    private final Set<EscherOptRecord> unprinted = Collections.newSetFromMap(new IdentityHashMap<>());

    private final Map<EscherOptRecord, ObjRecord> objects = new IdentityHashMap<>();

    private int id = 1;

    int skipped;

    private int shapes;

    DrawingPart(HSSFWorkbook wb, SheetPart geometry, Map<Integer, String> media) {
        this.wb = wb;
        this.geometry = geometry;
        this.media = media;
        this.palette = wb.getCustomPalette();
    }

    interface Media {
        String add(int index, HSSFPictureData data);
    }

    boolean read(HSSFSheet sheet, Media store) {
        try {
            EscherAggregate drawing = sheet.getDrawingEscherAggregate();
            if (drawing != null) {
                index(drawing.getEscherRecords(), drawing.getShapeToObjMapping(), 0);
            }
        } catch (RuntimeException e) {
            texts.clear();
        }
        HSSFPatriarch patriarch = sheet.getDrawingPatriarch();
        if (patriarch == null) {
            return false;
        }
        for (HSSFShape s : patriarch.getChildren()) {
            if (shapes >= MAX_SHAPES) {
                break;
            }
            if (!(s.getAnchor() instanceof HSSFClientAnchor anchor)) {
                continue;
            }
            if (s instanceof HSSFSimpleShape control && !(s instanceof HSSFPicture)
                    && control.getShapeType() == HOST_CONTROL) {
                if (++shapes <= MAX_SHAPES && printed(s.getOptRecord())) {
                    xml.append(controlGuarded(control, anchor));
                }
                continue;
            }
            String body = guarded(s, null, store);
            if (body == null) {
                continue;
            }
            long w = width(anchor);
            long h = height(anchor);
            if (!(s instanceof HSSFShapeGroup) && s.getOptRecord() != null && sideways(s.getRotationDegree())
                    && w > 0 && h > 0) {
                xml.append(fixed(anchor, (w - h) / 2, (h - w) / 2, h, w, body));
            } else {
                xml.append("<xdr:twoCellAnchor editAs=\"oneCell\">").append(anchor(anchor)).append(body)
                        .append("<xdr:clientData/></xdr:twoCellAnchor>");
            }
        }
        return xml.length() > 0;
    }

    private void index(List<EscherRecord> records, Map<EscherRecord, ?> objects, int depth) {
        if (depth > 64) {
            return;
        }
        EscherOptRecord opt = null;
        EscherTextboxRecord box = null;
        EscherClientDataRecord data = null;
        for (EscherRecord r : records) {
            if (r instanceof EscherContainerRecord c) {
                index(c.getChildRecords(), objects, depth + 1);
            } else if (r instanceof EscherOptRecord o) {
                opt = o;
            } else if (r instanceof EscherTextboxRecord t) {
                box = t;
            } else if (r instanceof EscherClientDataRecord d) {
                data = d;
            }
        }
        if (opt == null) {
            return;
        }
        if (box != null && objects.get(box) instanceof TextObjectRecord t) {
            texts.put(opt, t);
        }
        if (data != null && objects.get(data) instanceof ObjRecord o) {
            this.objects.put(opt, o);
            for (SubRecord sub : o.getSubRecords()) {
                if (sub instanceof CommonObjectDataSubRecord c && !c.isPrintable()) {
                    unprinted.add(opt);
                }
            }
        }
    }

    void chart(int[] a, String rel) {
        HSSFClientAnchor anchor = new HSSFClientAnchor(fit(a[1], 1023), fit(a[3], 255), fit(a[5], 1023),
                fit(a[7], 255), (short) fit(a[0], 255), fit(a[2], 65535), (short) fit(a[4], 255), fit(a[6], 65535));
        xml.append("<xdr:twoCellAnchor editAs=\"oneCell\">").append(anchor(anchor)).append(frame(id++, rel))
                .append("<xdr:clientData/></xdr:twoCellAnchor>");
    }

    private static int fit(int v, int max) {
        return Math.max(0, Math.min(max, v));
    }

    static String absoluteChart(String rel) {
        return Xml.HEAD + "<xdr:wsDr xmlns:xdr=\"" + XDR + "\" xmlns:a=\"" + A + "\" xmlns:r=\"" + Xml.REL
                + "\"><xdr:absoluteAnchor><xdr:pos x=\"0\" y=\"0\"/><xdr:ext cx=\"9293679\" cy=\"6068786\"/>"
                + frame(1, rel) + "<xdr:clientData/></xdr:absoluteAnchor></xdr:wsDr>";
    }

    private static String frame(int id, String rel) {
        return "<xdr:graphicFrame macro=\"\"><xdr:nvGraphicFramePr><xdr:cNvPr id=\"" + id + "\" name=\"Chart\"/>"
                + "<xdr:cNvGraphicFramePr/></xdr:nvGraphicFramePr><xdr:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\""
                + " cy=\"0\"/></xdr:xfrm><a:graphic><a:graphicData uri=\"" + CHART + "\"><c:chart xmlns:c=\"" + CHART
                + "\" r:id=\"" + rel + "\"/></a:graphicData></a:graphic></xdr:graphicFrame>";
    }

    List<String> relationships() {
        return rels;
    }

    String xml() {
        return Xml.HEAD + "<xdr:wsDr xmlns:xdr=\"" + XDR + "\" xmlns:a=\"" + A + "\" xmlns:r=\"" + Xml.REL + "\">" + xml
                + "</xdr:wsDr>";
    }

    private String anchor(HSSFClientAnchor a) {
        int c1 = Math.min(a.getCol1(), a.getCol2());
        int c2 = Math.max(a.getCol1(), a.getCol2());
        int r1 = Math.min(a.getRow1(), a.getRow2());
        int r2 = Math.max(a.getRow1(), a.getRow2());
        int dx1 = a.getCol1() <= a.getCol2() ? a.getDx1() : a.getDx2();
        int dx2 = a.getCol1() <= a.getCol2() ? a.getDx2() : a.getDx1();
        int dy1 = a.getRow1() <= a.getRow2() ? a.getDy1() : a.getDy2();
        int dy2 = a.getRow1() <= a.getRow2() ? a.getDy2() : a.getDy1();
        return marker("from", c1, dx1, r1, dy1) + marker("to", c2, dx2, r2, dy2);
    }

    // BIFF anchors give offsets in 1/1024 of the column and 1/256 of the row
    private String marker(String tag, int col, int dx, int row, int dy) {
        col = Math.max(0, Math.min(255, col));
        row = Math.max(0, Math.min(65535, row));
        long colOff = Math.round(Math.max(0, Math.min(1024, dx)) / 1024.0 * geometry.columnPx(col) * EMU_PX);
        long rowOff = Math.round(Math.max(0, Math.min(256, dy)) / 256.0 * geometry.rowPt(row) * Emu.PER_POINT);
        return "<xdr:" + tag + "><xdr:col>" + col + "</xdr:col><xdr:colOff>" + colOff + "</xdr:colOff><xdr:row>"
                + row + "</xdr:row><xdr:rowOff>" + rowOff + "</xdr:rowOff></xdr:" + tag + ">";
    }

    private String shape(HSSFShape s, HSSFShapeGroup parent, Media store) {
        if (++shapes > MAX_SHAPES || !printed(s.getOptRecord())) {
            return null;
        }
        String xfrm = xfrm(s, parent);
        if (s instanceof HSSFShapeGroup g) {
            StringBuilder b = new StringBuilder();
            for (HSSFShape c : g.getChildren()) {
                String child = guarded(c, g, store);
                if (child != null) {
                    b.append(child);
                }
            }
            if (b.isEmpty()) {
                return null;
            }
            long w = Math.max(1, (long) g.getX2() - g.getX1());
            long h = Math.max(1, (long) g.getY2() - g.getY1());
            String box = "<a:off x=\"" + g.getX1() + "\" y=\"" + g.getY1() + "\"/><a:ext cx=\"" + w + "\" cy=\"" + h
                    + "\"/>";
            String place = parent == null ? box : xfrm.substring(xfrm.indexOf("<a:off"), xfrm.indexOf("</a:xfrm>"));
            return "<xdr:grpSp><xdr:nvGrpSpPr><xdr:cNvPr id=\"" + id++ + "\" name=\"Group\"/><xdr:cNvGrpSpPr/>"
                    + "</xdr:nvGrpSpPr><xdr:grpSpPr><a:xfrm>" + place + box.replace("a:off", "a:chOff")
                            .replace("a:ext", "a:chExt") + "</a:xfrm></xdr:grpSpPr>" + b + "</xdr:grpSp>";
        }
        if (s instanceof HSSFPicture pic) {
            return picture(pic, xfrm, store);
        }
        if (s instanceof HSSFComment || s instanceof HSSFCombobox) {
            return null;
        }
        if (s instanceof HSSFSimpleShape simple && simple.getShapeType() == HOST_CONTROL) {
            return null;
        }
        if (s instanceof HSSFSimpleShape simple) {
            return simple(simple, xfrm);
        }
        skipped++;
        return null;
    }

    // One shape POI cannot read is left out, not the whole drawing
    private String guarded(HSSFShape s, HSSFShapeGroup parent, Media store) {
        try {
            return shape(s, parent, store);
        } catch (DrawingPart.Stop e) {
            throw e;
        } catch (RuntimeException e) {
            skipped++;
            return null;
        }
    }

    static final class Stop extends RuntimeException {
        Stop(Throwable cause) {
            super(cause);
        }
    }

    private String xfrm(HSSFShape s, HSSFShapeGroup parent) {
        StringBuilder b = new StringBuilder("<a:xfrm");
        if (s.getOptRecord() != null) {
            int rot = s.getRotationDegree();
            if (rot != 0) {
                b.append(" rot=\"").append((long) rot * 60000).append('"');
            }
            if (s.isFlipHorizontal()) {
                b.append(" flipH=\"1\"");
            }
            if (s.isFlipVertical()) {
                b.append(" flipV=\"1\"");
            }
        }
        b.append('>');
        HSSFAnchor a = s.getAnchor();
        if (parent != null && a instanceof HSSFChildAnchor c) {
            long w = Math.abs((long) c.getDx2() - c.getDx1());
            long h = Math.abs((long) c.getDy2() - c.getDy1());
            long x = Math.min(c.getDx1(), c.getDx2());
            long y = Math.min(c.getDy1(), c.getDy2());
            if (s.getOptRecord() != null && sideways(s.getRotationDegree())) {
                x += (w - h) / 2;
                y += (h - w) / 2;
                long t = w;
                w = h;
                h = t;
            }
            b.append("<a:off x=\"").append(x).append("\" y=\"").append(y).append("\"/><a:ext cx=\"").append(w)
                    .append("\" cy=\"").append(h).append("\"/>");
        } else {
            b.append("<a:off x=\"0\" y=\"0\"/><a:ext cx=\"0\" cy=\"0\"/>");
        }
        return b.append("</a:xfrm>").toString();
    }

    private static boolean sideways(int degrees) {
        int d = Math.floorMod(degrees, 180);
        return d >= 45 && d < 135;
    }

    // An OLE object is drawn from its stored preview picture only; the object itself is never opened
    private String picture(HSSFPicture pic, String xfrm, Media store) {
        String target;
        try {
            int index = pic.getPictureIndex();
            HSSFPictureData data = index <= 0 ? null : pic.getPictureData();
            if (data == null) {
                return null;
            }
            target = media.containsKey(index) ? media.get(index) : store.add(index, data);
        } catch (RuntimeException e) {
            skipped++;
            return null;
        }
        if (target == null) {
            return null;
        }
        rels.add(target);
        String rel = "rId" + rels.size();
        return "<xdr:pic><xdr:nvPicPr><xdr:cNvPr id=\"" + id++ + "\" name=\"Picture\"/><xdr:cNvPicPr/></xdr:nvPicPr>"
                + "<xdr:blipFill><a:blip r:embed=\"" + rel + "\"/><a:stretch><a:fillRect/></a:stretch></xdr:blipFill>"
                + "<xdr:spPr>" + xfrm + "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom>" + outline(pic)
                + "</xdr:spPr></xdr:pic>";
    }

    private String simple(HSSFSimpleShape s, String xfrm) {
        int type = s.getShapeType();
        if (type == HOST_CONTROL) {
            return null;
        }
        String prst = preset(type);
        HSSFRichTextString text = text(s);
        boolean hasText = text != null && !text.getString().isEmpty();
        boolean skip = (prst == null || s instanceof HSSFPolygon) && unsupported(s.getOptRecord());
        String path = !skip && (prst == null || s instanceof HSSFPolygon) ? freeform(s.getOptRecord()) : null;
        if (path == null && !skip && s instanceof HSSFPolygon polygon) {
            path = polygon(polygon);
        }
        if (prst == null && path == null) {
            if (!hasText) {
                skipped++;
                return null;
            }
            prst = "rect";
        }
        EscherOptRecord opt = s.getOptRecord();
        boolean line = path == null && prst.equals("line");
        StringBuilder sp = new StringBuilder("<xdr:spPr>").append(xfrm).append(path != null ? path
                : "<a:prstGeom prst=\"" + prst + "\"><a:avLst/></a:prstGeom>");
        if (line || !flag(opt, 0x1BF, 0x10, 0x100000, true)) {
            sp.append("<a:noFill/>");
        } else {
            String fill = fill(s, opt);
            sp.append(fill == null ? "<a:noFill/>" : "<a:solidFill>" + colour(fill, opt, 0x182) + "</a:solidFill>");
        }
        if (!flag(opt, 0x1FF, 0x8, 0x80000, true)) {
            sp.append("<a:ln><a:noFill/></a:ln>");
        } else {
            sp.append("<a:ln w=\"").append(Math.max(0, s.getLineWidth())).append("\"><a:solidFill>")
                    .append(colour(rgb(s.getLineStyleColor(), "000000"), opt, 0x1C1)).append("</a:solidFill>")
                    .append(arrow(opt, 0x1D0, "headEnd")).append(arrow(opt, 0x1D1, "tailEnd")).append("</a:ln>");
        }
        sp.append("</xdr:spPr>");
        if (line) {
            return "<xdr:cxnSp><xdr:nvCxnSpPr><xdr:cNvPr id=\"" + id++ + "\" name=\"Line\"/><xdr:cNvCxnSpPr/>"
                    + "</xdr:nvCxnSpPr>" + sp + "</xdr:cxnSp>";
        }
        return "<xdr:sp><xdr:nvSpPr><xdr:cNvPr id=\"" + id++ + "\" name=\"Shape\"/><xdr:cNvSpPr/></xdr:nvSpPr>" + sp
                + (hasText ? body(s, text) : "") + "</xdr:sp>";
    }

    private String outline(HSSFPicture pic) {
        EscherOptRecord opt = pic.getOptRecord();
        if (!flag(opt, 0x1FF, 0x8, 0x80000, false)) {
            return "";
        }
        return "<a:ln w=\"" + Math.max(0, pic.getLineWidth()) + "\"><a:solidFill>"
                + colour(rgb(pic.getLineStyleColor(), "000000"), opt, 0x1C1) + "</a:solidFill></a:ln>";
    }

    private static String polygon(HSSFPolygon p) {
        int[] xs = p.getXPoints();
        int[] ys = p.getYPoints();
        if (xs == null || ys == null || xs.length < 2 || xs.length != ys.length || xs.length > MAX_POINTS) {
            return null;
        }
        int last = xs.length - 1;
        StringBuilder b = new StringBuilder("<a:custGeom><a:avLst/><a:gdLst/><a:ahLst/><a:cxnLst/>"
                + "<a:rect l=\"0\" t=\"0\" r=\"r\" b=\"b\"/><a:pathLst><a:path w=\"")
                .append(Math.max(1, p.getDrawAreaWidth())).append("\" h=\"").append(Math.max(1, p.getDrawAreaHeight()))
                .append("\">");
        for (int i = 0; i <= last; i++) {
            String tag = i == 0 ? "moveTo" : "lnTo";
            b.append("<a:").append(tag).append("><a:pt x=\"").append(xs[i]).append("\" y=\"").append(ys[i])
                    .append("\"/></a:").append(tag).append('>');
        }
        if (xs[0] == xs[last] && ys[0] == ys[last]) {
            b.append("<a:close/>");
        }
        return b.append("</a:path></a:pathLst></a:custGeom>").toString();
    }

    private static boolean unsupported(EscherOptRecord opt) {
        if (opt == null) {
            return false;
        }
        if (opt.lookup(0x145) instanceof EscherArrayProperty vertices) {
            int n = Math.min(MAX_POINTS, vertices.getNumberOfElementsInArray());
            for (int i = 0; i < n; i++) {
                byte[] e = vertices.getElement(i);
                if (e != null && e.length == 8
                        && (guide(LittleEndian.getInt(e, 0)) || guide(LittleEndian.getInt(e, 4)))) {
                    return true;
                }
            }
        }
        if (!(opt.lookup(0x146) instanceof EscherArrayProperty segments)) {
            return false;
        }
        int count = Math.min(MAX_POINTS, segments.getNumberOfElementsInArray());
        for (int i = 0; i < count; i++) {
            byte[] e = segments.getElement(i);
            int v = e == null || e.length < 2 ? 0 : LittleEndian.getUShort(e, 0);
            int escape = v >>> 8 & 0x1F;
            if (v >>> 13 == 5 && escape >= 1 && escape <= 9) {
                return true;
            }
        }
        return false;
    }

    private static boolean guide(int v) {
        return v <= Integer.MIN_VALUE + 0x7F;
    }

    private static String freeform(EscherOptRecord opt) {
        if (opt == null || !(opt.lookup(0x145) instanceof EscherArrayProperty vertices)) {
            return null;
        }
        int n = Math.min(MAX_POINTS, vertices.getNumberOfElementsInArray());
        int[][] pts = new int[n][];
        for (int i = 0; i < n; i++) {
            byte[] e = vertices.getElement(i);
            if (e == null || e.length != 4 && e.length != 8) {
                return null;
            }
            pts[i] = e.length == 4 ? new int[] {LittleEndian.getShort(e, 0), LittleEndian.getShort(e, 2)}
                    : new int[] {LittleEndian.getInt(e, 0), LittleEndian.getInt(e, 4)};
        }
        if (n < 2) {
            return null;
        }
        long left = property(opt, 0x140, 0);
        long top = property(opt, 0x141, 0);
        long w = Math.max(1, property(opt, 0x142, 21600) - left);
        long h = Math.max(1, property(opt, 0x143, 21600) - top);
        StringBuilder paths = new StringBuilder();
        StringBuilder path = new StringBuilder();
        EscherArrayProperty segments = opt.lookup(0x146) instanceof EscherArrayProperty a ? a : null;
        if (segments == null || segments.getNumberOfElementsInArray() == 0) {
            long kind = property(opt, 0x144, 1);
            point(path, "moveTo", pts[0], left, top);
            int at = 1;
            while ((kind == 2 || kind == 3) && at + 2 < n) {
                cubic(path, pts, at, left, top);
                at += 3;
            }
            for (; at < n; at++) {
                point(path, "lnTo", pts[at], left, top);
            }
            boolean ends = pts[0][0] == pts[n - 1][0] && pts[0][1] == pts[n - 1][1];
            if (kind == 1 || kind == 3 || kind > 3 && ends) {
                path.append("<a:close/>");
            }
            flush(paths, path, w, h, false, false);
            return "<a:custGeom><a:avLst/><a:gdLst/><a:ahLst/><a:cxnLst/><a:rect l=\"0\" t=\"0\" r=\"r\" b=\"b\"/>"
                    + "<a:pathLst>" + paths + "</a:pathLst></a:custGeom>";
        }
        boolean noFill = false;
        boolean noLine = false;
        int at = 0;
        int count = segments.getNumberOfElementsInArray();
        for (int i = 0; i < count && at <= n; i++) {
            byte[] e = segments.getElement(i);
            int v = e == null || e.length < 2 ? 0x8000 : LittleEndian.getUShort(e, 0);
            int type = v >>> 13;
            int times = Math.max(1, type == 5 ? v & 0xFF : v & 0x1FFF);
            if (type == 0) {
                for (int k = 0; k < times && at < n; k++) {
                    point(path, "lnTo", pts[at++], left, top);
                }
            } else if (type == 1) {
                for (int k = 0; k < times && at + 2 < n; k++) {
                    cubic(path, pts, at, left, top);
                    at += 3;
                }
            } else if (type == 2 && at < n) {
                point(path, "moveTo", pts[at++], left, top);
            } else if (type == 3) {
                path.append("<a:close/>");
            } else if (type == 4) {
                flush(paths, path, w, h, noFill, noLine);
                noFill = false;
                noLine = false;
            } else if (type == 5) {
                int escape = v >>> 8 & 0x1F;
                noFill |= escape == 0xA;
                noLine |= escape == 0xB;
                at += v & 0xFF;
            }
        }
        flush(paths, path, w, h, noFill, noLine);
        if (paths.isEmpty()) {
            return null;
        }
        return "<a:custGeom><a:avLst/><a:gdLst/><a:ahLst/><a:cxnLst/><a:rect l=\"0\" t=\"0\" r=\"r\" b=\"b\"/>"
                + "<a:pathLst>" + paths + "</a:pathLst></a:custGeom>";
    }

    private static void cubic(StringBuilder path, int[][] pts, int at, long left, long top) {
        path.append("<a:cubicBezTo>");
        for (int j = 0; j < 3; j++) {
            pt(path, pts[at + j], left, top);
        }
        path.append("</a:cubicBezTo>");
    }

    private static void flush(StringBuilder paths, StringBuilder path, long w, long h, boolean noFill,
            boolean noLine) {
        if (path.isEmpty()) {
            return;
        }
        paths.append("<a:path w=\"").append(w).append("\" h=\"").append(h).append('"')
                .append(noFill ? " fill=\"none\"" : "").append(noLine ? " stroke=\"0\"" : "").append('>')
                .append(path).append("</a:path>");
        path.setLength(0);
    }

    private static void point(StringBuilder b, String tag, int[] p, long left, long top) {
        b.append("<a:").append(tag).append('>');
        pt(b, p, left, top);
        b.append("</a:").append(tag).append('>');
    }

    private static void pt(StringBuilder b, int[] p, long left, long top) {
        b.append("<a:pt x=\"").append(p[0] - left).append("\" y=\"").append(p[1] - top).append("\"/>");
    }

    private String fill(HSSFSimpleShape s, EscherOptRecord opt) {
        String fore = rgb(s.getFillColor(), "FFFFFF");
        int kind = opt != null && opt.lookup(0x180) instanceof EscherSimpleProperty p ? p.getPropertyValue() : 0;
        if (kind == 2 || kind == 3) {
            return null;
        }
        if (kind != 1) {
            return fore;
        }
        String back = opt.lookup(0x183) instanceof EscherSimpleProperty p ? rgb(p.getPropertyValue(), "FFFFFF")
                : "FFFFFF";
        int a = Integer.parseInt(fore, 16);
        int b = Integer.parseInt(back, 16);
        int mixed = 0;
        for (int shift = 0; shift < 24; shift += 8) {
            mixed |= ((a >> shift & 0xFF) + (b >> shift & 0xFF)) / 2 << shift;
        }
        return String.format("%06X", mixed);
    }

    private static String colour(String rgb, EscherOptRecord opt, int opacity) {
        if (opt == null || !(opt.lookup(opacity) instanceof EscherSimpleProperty property)) {
            return "<a:srgbClr val=\"" + rgb + "\"/>";
        }
        int alpha = (int) ((Math.max(0, Math.min(65536, property.getPropertyValue())) * 100000L + 32768) / 65536);
        return "<a:srgbClr val=\"" + rgb + "\"><a:alpha val=\"" + alpha + "\"/></a:srgbClr>";
    }

    private static HSSFRichTextString text(HSSFSimpleShape s) {
        try {
            return s.getString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static final Map<Integer, String> PRESETS = presets();

    private static final int MAX_POINTS = 65_536;

    private static Map<Integer, String> presets() {
        Map<Integer, String> m = new HashMap<>();
        String[] names = {"1 rect", "202 rect", "2 roundRect", "3 ellipse", "4 diamond", "5 triangle", "6 rtTriangle",
            "7 parallelogram", "8 trapezoid", "9 hexagon", "10 octagon", "11 plus", "12 star5", "13 rightArrow",
            "14 rightArrow", "15 homePlate", "16 cube", "19 arc", "20 line", "32 line", "21 plaque", "22 can",
            "23 donut", "53 ribbon2", "54 ribbon", "55 chevron", "56 pentagon", "57 noSmoking", "58 star8",
            "59 star16", "60 star32", "61 wedgeRectCallout", "62 wedgeRoundRectCallout", "63 wedgeEllipseCallout",
            "64 wave", "65 foldedCorner", "66 leftArrow", "67 downArrow", "68 upArrow", "69 leftRightArrow",
            "70 upDownArrow", "71 irregularSeal1", "72 irregularSeal2", "73 lightningBolt", "74 heart",
            "76 quadArrow", "77 leftArrowCallout", "78 rightArrowCallout", "79 upArrowCallout",
            "80 downArrowCallout", "81 leftRightArrowCallout", "82 upDownArrowCallout", "83 quadArrowCallout",
            "84 bevel", "85 leftBracket", "86 rightBracket", "87 leftBrace", "88 rightBrace", "89 leftUpArrow",
            "90 bentUpArrow", "91 bentArrow", "92 star24", "93 stripedRightArrow", "94 notchedRightArrow",
            "95 blockArc", "96 smileyFace", "97 verticalScroll", "98 horizontalScroll", "99 circularArrow",
            "101 uturnArrow", "102 curvedRightArrow", "103 curvedLeftArrow", "104 curvedUpArrow",
            "105 curvedDownArrow", "106 cloudCallout", "107 ellipseRibbon", "108 ellipseRibbon2",
            "109 flowChartProcess", "110 flowChartDecision", "111 flowChartInputOutput",
            "112 flowChartPredefinedProcess", "113 flowChartInternalStorage", "114 flowChartDocument",
            "115 flowChartMultidocument", "116 flowChartTerminator", "117 flowChartPreparation",
            "118 flowChartManualInput", "119 flowChartManualOperation", "120 flowChartConnector",
            "121 flowChartPunchedCard", "122 flowChartPunchedTape", "123 flowChartSummingJunction",
            "124 flowChartOr", "125 flowChartCollate", "126 flowChartSort", "127 flowChartExtract",
            "128 flowChartMerge", "129 flowChartOfflineStorage", "130 flowChartOnlineStorage",
            "131 flowChartMagneticTape", "132 flowChartMagneticDisk", "133 flowChartMagneticDrum",
            "134 flowChartDisplay", "135 flowChartDelay", "176 flowChartAlternateProcess",
            "177 flowChartOffpageConnector", "182 leftRightUpArrow", "183 sun", "184 moon", "185 bracketPair",
            "186 bracePair", "187 star4", "188 doubleWave"};
        for (String n : names) {
            int space = n.indexOf(' ');
            m.put(Integer.parseInt(n.substring(0, space)), n.substring(space + 1));
        }
        return Map.copyOf(m);
    }

    private static String preset(int type) {
        return PRESETS.get(type);
    }

    private String body(HSSFSimpleShape s, HSSFRichTextString text) {
        EscherOptRecord opt = s.getOptRecord();
        int side = s instanceof HSSFTextbox ? 0 : 91440;
        int edge = side / 2;
        StringBuilder b = new StringBuilder("<xdr:txBody><a:bodyPr wrap=\"square\" lIns=\"")
                .append(inset(opt, 0x81, side)).append("\" tIns=\"").append(inset(opt, 0x82, edge))
                .append("\" rIns=\"").append(inset(opt, 0x83, side)).append("\" bIns=\"")
                .append(inset(opt, 0x84, edge)).append('"');
        TextObjectRecord txo = opt == null ? null : texts.get(opt);
        int vertical = txo != null ? txo.getVerticalTextAlignment() : switch (property(opt, 0x87, 0)) {
            case 1, 4 -> 2;
            case 2, 5 -> 3;
            default -> 1;
        };
        b.append(switch (vertical) {
            case 2 -> " anchor=\"ctr\"";
            case 3 -> " anchor=\"b\"";
            default -> " anchor=\"t\"";
        });
        String align = switch (txo == null ? 1 : txo.getHorizontalTextAlignment()) {
            case 2 -> "ctr";
            case 3 -> "r";
            case 4, 7 -> "just";
            default -> null;
        };
        b.append("/><a:lstStyle/>");
        return b.append(paragraphs(text, align)).append("</xdr:txBody>").toString();
    }

    private String paragraphs(HSSFRichTextString text, String align) {
        String all = text.getString();
        int runs = text.numFormattingRuns();
        StringBuilder p = new StringBuilder();
        int start = 0;
        for (int i = 0; i <= all.length(); i++) {
            if (i < all.length() && all.charAt(i) != '\n' && all.charAt(i) != '\r') {
                continue;
            }
            p.append("<a:p>").append(align == null ? "" : "<a:pPr algn=\"" + align + "\"/>");
            int k = start;
            while (k < i) {
                int font = fontAt(text, runs, k);
                int end = i;
                for (int r = 0; r < runs; r++) {
                    int at = text.getIndexOfFormattingRun(r);
                    if (at > k && at < end) {
                        end = at;
                    }
                }
                p.append("<a:r>").append(props(font)).append("<a:t>").append(Xml.attr(all.substring(k, end)))
                        .append("</a:t></a:r>");
                k = end;
            }
            p.append("</a:p>");
            if (i + 1 < all.length() && all.charAt(i) == '\r' && all.charAt(i + 1) == '\n') {
                i++;
            }
            start = i + 1;
        }
        return p.toString();
    }

    private boolean printed(EscherOptRecord opt) {
        if (opt == null) {
            return true;
        }
        int flags = property(opt, 0x3BF, 0);
        boolean hidden = (flags & 0x20000) != 0 && (flags & 0x2) != 0;
        boolean noPrint = (flags & 0x10000) != 0 && (flags & 0x1) == 0;
        return !hidden && !noPrint && !unprinted.contains(opt);
    }

    private String controlGuarded(HSSFSimpleShape s, HSSFClientAnchor anchor) {
        try {
            return control(s, anchor);
        } catch (RuntimeException e) {
            skipped++;
            return "";
        }
    }

    private String control(HSSFSimpleShape s, HSSFClientAnchor anchor) {
        ObjRecord obj = objects.get(s.getOptRecord());
        int type = -1;
        boolean checked = false;
        for (SubRecord sub : obj == null ? List.<SubRecord>of() : obj.getSubRecords()) {
            if (sub instanceof CommonObjectDataSubRecord c) {
                type = c.getObjectType();
            } else if (sub instanceof FtCblsSubRecord c) {
                byte[] raw = new byte[64];
                LittleEndianByteArrayOutputStream out = new LittleEndianByteArrayOutputStream(raw, 0);
                c.serialize(out);
                checked = out.getWriteIndex() >= 6 && (raw[4] != 0 || raw[5] != 0);
            }
        }
        TextObjectRecord txo = texts.get(s.getOptRecord());
        HSSFRichTextString text = txo == null ? null : txo.getStr();
        boolean hasText = text != null && !text.getString().isBlank();
        long h = height(anchor);
        if (h <= 0) {
            return "";
        }
        String align = txo == null ? null : switch (txo.getHorizontalTextAlignment()) {
            case 2 -> "ctr";
            case 3 -> "r";
            default -> null;
        };
        String box = anchor(anchor);
        long glyph = Math.min(h, 12 * EMU_PX);
        StringBuilder b = new StringBuilder();
        switch (type) {
            case CHECKBOX, OPTION -> {
                long left = 2 * EMU_PX;
                long top = (h - glyph) / 2;
                b.append(fixed(anchor, left, top, glyph, glyph, part(glyph, glyph, type == CHECKBOX ? "rect"
                        : "ellipse", "FFFFFF", "000000", null)));
                if (checked && type == CHECKBOX) {
                    b.append(fixed(anchor, left, top, glyph, glyph, tick(glyph)));
                } else if (checked) {
                    long dot = glyph * 2 / 5;
                    b.append(fixed(anchor, left + (glyph - dot) / 2, top + (glyph - dot) / 2, dot, dot,
                            part(dot, dot, "ellipse", "000000", null, null)));
                }
                if (hasText) {
                    b.append(cell(box, part(0, 0, "rect", null, null, label(text, align, "ctr", left + glyph
                            + 4 * EMU_PX))));
                }
            }
            case GROUP -> {
                long half = Math.min(h / 2, 6 * EMU_PX);
                b.append(cell(box, part(0, 0, "rect", null, "808080", null)));
                if (hasText) {
                    b.append(fixed(anchor, 6 * EMU_PX, -half, Math.max(1, width(anchor) - 12 * EMU_PX), 2 * half,
                            part(0, 0, "rect", null, null, label(text, align, "ctr", 0))));
                }
            }
            case BUTTON -> b.append(cell(box, part(0, 0, "rect", "F0F0F0", "808080", hasText
                    ? label(text, align == null ? "ctr" : align, "ctr", 0) : null)));
            case LABEL -> {
                if (hasText) {
                    b.append(cell(box, part(0, 0, "rect", null, null, label(text, align, "t", 0))));
                }
            }
            default -> {
            }
        }
        return b.toString();
    }

    private static String cell(String anchor, String body) {
        return "<xdr:twoCellAnchor editAs=\"oneCell\">" + anchor + body + "<xdr:clientData/></xdr:twoCellAnchor>";
    }

    private String fixed(HSSFClientAnchor a, long dx, long dy, long cx, long cy, String body) {
        int col = Math.max(0, Math.min(255, Math.min(a.getCol1(), a.getCol2())));
        int row = Math.max(0, Math.min(65535, Math.min(a.getRow1(), a.getRow2())));
        int dx1 = a.getCol1() <= a.getCol2() ? a.getDx1() : a.getDx2();
        int dy1 = a.getRow1() <= a.getRow2() ? a.getDy1() : a.getDy2();
        long colOff = Math.round(fraction(dx1, 1024) * geometry.columnPx(col) * EMU_PX) + dx;
        long rowOff = Math.round(fraction(dy1, 256) * geometry.rowPt(row) * Emu.PER_POINT) + dy;
        for (int k = 0; k < 256 && col < 255 && colOff > 0; k++) {
            long w = Math.round(geometry.columnPx(col) * EMU_PX);
            if (colOff < w) {
                break;
            }
            colOff -= w;
            col++;
        }
        for (int k = 0; k < 4096 && row < 65535 && rowOff > 0; k++) {
            long h = Math.round(geometry.rowPt(row) * Emu.PER_POINT);
            if (rowOff < h) {
                break;
            }
            rowOff -= h;
            row++;
        }
        while (colOff < 0 && col > 0) {
            col--;
            colOff += Math.round(geometry.columnPx(col) * EMU_PX);
        }
        while (rowOff < 0 && row > 0) {
            row--;
            rowOff += Math.round(geometry.rowPt(row) * Emu.PER_POINT);
        }
        return "<xdr:oneCellAnchor><xdr:from><xdr:col>" + col + "</xdr:col><xdr:colOff>" + colOff
                + "</xdr:colOff><xdr:row>" + row + "</xdr:row><xdr:rowOff>" + rowOff + "</xdr:rowOff></xdr:from>"
                + "<xdr:ext cx=\"" + cx + "\" cy=\"" + cy + "\"/>" + body + "<xdr:clientData/></xdr:oneCellAnchor>";
    }

    private String label(HSSFRichTextString text, String align, String anchor, long left) {
        return "<xdr:txBody><a:bodyPr wrap=\"square\" lIns=\"" + left + "\" tIns=\"0\" rIns=\"0\" bIns=\"0\""
                + " anchor=\"" + anchor + "\"/><a:lstStyle/>" + paragraphs(text, align) + "</xdr:txBody>";
    }

    private String part(long cx, long cy, String prst, String fill, String line, String body) {
        return "<xdr:sp><xdr:nvSpPr><xdr:cNvPr id=\"" + id++ + "\" name=\"Control part\"/><xdr:cNvSpPr/></xdr:nvSpPr>"
                + "<xdr:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"" + cx + "\" cy=\"" + cy
                + "\"/></a:xfrm><a:prstGeom prst=\"" + prst + "\"><a:avLst/></a:prstGeom>"
                + (fill == null ? "<a:noFill/>" : "<a:solidFill><a:srgbClr val=\"" + fill + "\"/></a:solidFill>")
                + (line == null ? "<a:ln><a:noFill/></a:ln>" : "<a:ln w=\"9525\"><a:solidFill><a:srgbClr val=\""
                        + line + "\"/></a:solidFill></a:ln>")
                + "</xdr:spPr>" + (body == null ? "" : body) + "</xdr:sp>";
    }

    private String tick(long size) {
        return "<xdr:sp><xdr:nvSpPr><xdr:cNvPr id=\"" + id++ + "\" name=\"Tick\"/><xdr:cNvSpPr/></xdr:nvSpPr>"
                + "<xdr:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"" + size + "\" cy=\"" + size
                + "\"/></a:xfrm><a:custGeom><a:avLst/><a:gdLst/><a:ahLst/><a:cxnLst/><a:rect l=\"0\" t=\"0\" r=\"r\""
                + " b=\"b\"/><a:pathLst><a:path w=\"100\" h=\"100\" fill=\"none\"><a:moveTo><a:pt x=\"22\" y=\"50\"/>"
                + "</a:moveTo><a:lnTo><a:pt x=\"42\" y=\"72\"/></a:lnTo><a:lnTo><a:pt x=\"78\" y=\"28\"/></a:lnTo>"
                + "</a:path></a:pathLst></a:custGeom><a:noFill/><a:ln w=\"19050\"><a:solidFill>"
                + "<a:srgbClr val=\"000000\"/></a:solidFill></a:ln></xdr:spPr></xdr:sp>";
    }

    private long width(HSSFClientAnchor a) {
        int c1 = Math.max(0, Math.min(255, Math.min(a.getCol1(), a.getCol2())));
        int c2 = Math.max(0, Math.min(255, Math.max(a.getCol1(), a.getCol2())));
        int dx1 = a.getCol1() <= a.getCol2() ? a.getDx1() : a.getDx2();
        int dx2 = a.getCol1() <= a.getCol2() ? a.getDx2() : a.getDx1();
        double px = -fraction(dx1, 1024) * geometry.columnPx(c1) + fraction(dx2, 1024) * geometry.columnPx(c2);
        for (int c = c1; c < c2; c++) {
            px += geometry.columnPx(c);
        }
        return Math.round(px * EMU_PX);
    }

    private long height(HSSFClientAnchor a) {
        int r1 = Math.max(0, Math.min(65535, Math.min(a.getRow1(), a.getRow2())));
        int r2 = Math.max(0, Math.min(65535, Math.max(a.getRow1(), a.getRow2())));
        if (r2 - r1 > 4096) {
            return 0;
        }
        int dy1 = a.getRow1() <= a.getRow2() ? a.getDy1() : a.getDy2();
        int dy2 = a.getRow1() <= a.getRow2() ? a.getDy2() : a.getDy1();
        double pt = -fraction(dy1, 256) * geometry.rowPt(r1) + fraction(dy2, 256) * geometry.rowPt(r2);
        for (int r = r1; r < r2; r++) {
            pt += geometry.rowPt(r);
        }
        return Math.round(pt * Emu.PER_POINT);
    }

    private static double fraction(int v, int of) {
        return Math.max(0, Math.min(of, v)) / (double) of;
    }

    private static int property(EscherOptRecord opt, int prop, int fallback) {
        return opt != null && opt.lookup(prop) instanceof EscherSimpleProperty p ? p.getPropertyValue() : fallback;
    }

    private static int inset(EscherOptRecord opt, int prop, int fallback) {
        int v = property(opt, prop, fallback);
        return v < 0 || v > 20_000_000 ? fallback : v;
    }

    private static int fontAt(HSSFRichTextString text, int runs, int at) {
        int font = 0;
        for (int r = 0; r < runs; r++) {
            if (text.getIndexOfFormattingRun(r) <= at) {
                font = text.getFontOfFormattingRun(r);
            }
        }
        return font;
    }

    private String props(int index) {
        HSSFFont f = StylesPart.fontAt(wb, index);
        if (f == null) {
            return "";
        }
        StringBuilder b = new StringBuilder("<a:rPr lang=\"en-US\" sz=\"")
                .append(Math.round(Math.max(1, Math.min(4000, f.getFontHeight() / 20.0)) * 100)).append('"');
        if (f.getBold()) {
            b.append(" b=\"1\"");
        }
        if (f.getItalic()) {
            b.append(" i=\"1\"");
        }
        byte u = f.getUnderline();
        if (u == Font.U_DOUBLE || u == Font.U_DOUBLE_ACCOUNTING) {
            b.append(" u=\"dbl\"");
        } else if (u != Font.U_NONE) {
            b.append(" u=\"sng\"");
        }
        if (f.getStrikeout()) {
            b.append(" strike=\"sngStrike\"");
        }
        b.append('>');
        int c = f.getColor() & 0xFFFF;
        if (c < 64) {
            b.append("<a:solidFill><a:srgbClr val=\"").append(String.format("%06X", paletteRgb(c, 0)))
                    .append("\"/></a:solidFill>");
        }
        b.append("<a:latin typeface=\"").append(Xml.attr(f.getFontName())).append("\"/></a:rPr>");
        return b.toString();
    }

    private static boolean flag(EscherOptRecord opt, int prop, int bit, int use, boolean fallback) {
        EscherProperty p = opt == null ? null : opt.lookup(prop);
        if (!(p instanceof EscherSimpleProperty s) || (s.getPropertyValue() & use) == 0) {
            return fallback;
        }
        return (s.getPropertyValue() & bit) != 0;
    }

    private static String arrow(EscherOptRecord opt, int prop, String tag) {
        EscherProperty p = opt == null ? null : opt.lookup(prop);
        if (!(p instanceof EscherSimpleProperty s) || s.getPropertyValue() == 0) {
            return "";
        }
        String type = switch (s.getPropertyValue()) {
            case 2 -> "stealth";
            case 3 -> "diamond";
            case 4 -> "oval";
            case 5 -> "arrow";
            default -> "triangle";
        };
        return "<a:" + tag + " type=\"" + type + "\"/>";
    }

    // Escher colours are BGR, or a palette index when the 0x08 flag byte is set
    private String rgb(int v, String fallback) {
        int flags = v >>> 24;
        if (flags == 0) {
            return String.format("%02X%02X%02X", v & 0xFF, v >> 8 & 0xFF, v >> 16 & 0xFF);
        }
        if ((flags & 0x08) != 0 && (v & 0xFFFF) < 64) {
            return String.format("%06X", paletteRgb(v & 0xFFFF, 0));
        }
        return fallback;
    }

    private int paletteRgb(int index, int fallback) {
        int[] basic = {0x000000, 0xFFFFFF, 0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0xFF00FF, 0x00FFFF};
        if (index < basic.length) {
            return basic[index];
        }
        return StylesPart.rgb(palette.getColor((short) index), fallback);
    }
}
