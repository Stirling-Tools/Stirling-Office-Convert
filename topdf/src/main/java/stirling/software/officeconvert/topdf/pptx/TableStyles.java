package stirling.software.officeconvert.topdf.pptx;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


import org.apache.poi.ooxml.util.POIXMLUnits;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFColor;
import org.apache.poi.xslf.usermodel.XSLFSheet;
import org.apache.poi.xslf.usermodel.XSLFTable;
import org.apache.poi.xslf.usermodel.XSLFTableStyle;
import org.apache.poi.xslf.usermodel.XSLFTableStyles;
import org.apache.xmlbeans.XmlException;
import org.apache.xmlbeans.XmlObject;
import org.apache.xmlbeans.XmlOptions;
import org.openxmlformats.schemas.drawingml.x2006.main.CTFillProperties;
import org.openxmlformats.schemas.drawingml.x2006.main.CTGradientFillProperties;
import org.openxmlformats.schemas.drawingml.x2006.main.CTGradientStop;
import org.openxmlformats.schemas.drawingml.x2006.main.CTLineProperties;
import org.openxmlformats.schemas.drawingml.x2006.main.CTSolidColorFillProperties;
import org.openxmlformats.schemas.drawingml.x2006.main.CTStyleMatrixReference;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTable;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTablePartStyle;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTableProperties;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTableStyle;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTableStyleCellStyle;
import org.openxmlformats.schemas.drawingml.x2006.main.CTTableStyleTextStyle;
import org.openxmlformats.schemas.drawingml.x2006.main.STOnOffStyleType;

import org.w3c.dom.Element;
import org.w3c.dom.Node;

import stirling.software.officeconvert.topdf.RenderJob;
import stirling.software.officeconvert.topdf.dml.DmlColors;
import stirling.software.officeconvert.topdf.io.Dom;
import stirling.software.officeconvert.topdf.pdf.Fill;
import stirling.software.officeconvert.topdf.pdf.Gradient;
import stirling.software.officeconvert.topdf.pdf.Stroke;
import stirling.software.officeconvert.topdf.pdf.Units;

final class TableStyles {

    enum Edge {
        TOP,
        RIGHT,
        BOTTOM,
        LEFT
    }

    static final class CellStyle {

        Color fill;

        final Stroke[] borders = new Stroke[4];

        Color textColor;

        Boolean bold;

        Boolean italic;

        String font;

        TextStyles.Defaults defaults() {
            return new TextStyles.Defaults(textColor, bold, italic, font);
        }
    }

    private static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";

    // PowerPoint draws a table that names no style with No Style, Table Grid
    private static final String TABLE_GRID = "{5940675A-B579-460E-94D1-54222C63F5DA}";

    private final RenderJob job;

    private Map<String, CTTableStyle> styles;

    TableStyles(RenderJob job) {
        this.job = job;
    }

    private CTTableStyle style(XMLSlideShow ppt, String id) {
        if (styles == null) {
            styles = new HashMap<>();
            try {
                XSLFTableStyles all = ppt.getTableStyles();
                if (all != null) {
                    for (XSLFTableStyle s : all.getStyles()) {
                        if (s.getStyleId() != null) {
                            styles.put(s.getStyleId().strip().toUpperCase(java.util.Locale.ROOT), s.getXmlObject());
                        }
                    }
                }
            } catch (RuntimeException e) {
                job.warn("The table styles could not be read: " + e.getMessage());
            }
        }
        if (id == null) {
            return null;
        }
        CTTableStyle own = styles.get(id.strip().toUpperCase(java.util.Locale.ROOT));
        return own != null ? own : BuiltinTableStyles.get(id);
    }

    CellStyle[][] resolve(XMLSlideShow ppt, XSLFTable table, int rows, int cols) {
        CellStyle[][] out = new CellStyle[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                out[r][c] = new CellStyle();
            }
        }
        CTTable ct = table.getCTTable();
        CTTableProperties pr = ct.getTblPr();
        if (pr == null) {
            return out;
        }
        String id = pr.getTableStyleId() == null ? TABLE_GRID : pr.getTableStyleId();
        CTTableStyle style = pr.isSetTableStyle() ? pr.getTableStyle() : style(ppt, id);
        if (style == null) {
            return out;
        }
        boolean firstRow = pr.isSetFirstRow() && pr.getFirstRow();
        boolean lastRow = pr.isSetLastRow() && pr.getLastRow();
        boolean firstCol = pr.isSetFirstCol() && pr.getFirstCol();
        boolean lastCol = pr.isSetLastCol() && pr.getLastCol();
        boolean bandRow = pr.isSetBandRow() && pr.getBandRow();
        boolean bandCol = pr.isSetBandCol() && pr.getBandCol();
        XSLFSheet sheet = table.getSheet();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                List<Region> parts = new ArrayList<>();
                parts.add(new Region(style.getWholeTbl(), 0, 0, rows - 1, cols - 1));
                if (bandCol) {
                    int bc = c - (firstCol ? 1 : 0);
                    boolean inBody = bc >= 0 && !(lastCol && c == cols - 1);
                    if (inBody) {
                        parts.add(new Region(bc % 2 == 0 ? style.getBand1V() : style.getBand2V(), 0, c, rows - 1, c));
                    }
                }
                if (bandRow) {
                    int br = r - (firstRow ? 1 : 0);
                    boolean inBody = br >= 0 && !(lastRow && r == rows - 1);
                    if (inBody) {
                        parts.add(new Region(br % 2 == 0 ? style.getBand1H() : style.getBand2H(), r, 0, r, cols - 1));
                    }
                }
                if (lastCol && c == cols - 1) {
                    parts.add(new Region(style.getLastCol(), 0, c, rows - 1, c));
                }
                if (firstCol && c == 0) {
                    parts.add(new Region(style.getFirstCol(), 0, 0, rows - 1, 0));
                }
                if (lastRow && r == rows - 1) {
                    parts.add(new Region(style.getLastRow(), r, 0, r, cols - 1));
                }
                if (firstRow && r == 0) {
                    parts.add(new Region(style.getFirstRow(), 0, 0, 0, cols - 1));
                }
                if (lastRow && r == rows - 1 && lastCol && c == cols - 1) {
                    parts.add(new Region(style.getSeCell(), r, c, r, c));
                }
                if (lastRow && r == rows - 1 && firstCol && c == 0) {
                    parts.add(new Region(style.getSwCell(), r, c, r, c));
                }
                if (firstRow && r == 0 && lastCol && c == cols - 1) {
                    parts.add(new Region(style.getNeCell(), r, c, r, c));
                }
                if (firstRow && r == 0 && firstCol && c == 0) {
                    parts.add(new Region(style.getNwCell(), r, c, r, c));
                }
                CellStyle cs = out[r][c];
                for (Region p : parts) {
                    apply(cs, p, r, c, sheet);
                }
            }
        }
        return out;
    }

    private record Region(CTTablePartStyle style, int top, int left, int bottom, int right) {}

    private void apply(CellStyle cs, Region region, int r, int c, XSLFSheet sheet) {
        CTTablePartStyle ps = region.style();
        if (ps == null) {
            return;
        }
        if (ps.isSetTcTxStyle()) {
            CTTableStyleTextStyle tx = ps.getTcTxStyle();
            if (tx.isSetB()) {
                cs.bold = tx.getB() == STOnOffStyleType.ON;
            }
            if (tx.isSetI()) {
                cs.italic = tx.getI() == STOnOffStyleType.ON;
            }
            Color color = color(tx, sheet);
            if (color != null) {
                cs.textColor = color;
            }
            if (tx.isSetFontRef()) {
                String idx = tx.getFontRef().getIdx() == null ? "minor" : tx.getFontRef().getIdx().toString();
                try {
                    String f = "major".equals(idx) ? sheet.getTheme().getMajorFont() : sheet.getTheme().getMinorFont();
                    if (f != null && !f.isBlank()) {
                        cs.font = f;
                    }
                } catch (RuntimeException e) {
                    cs.font = null;
                }
            } else if (tx.isSetFont() && tx.getFont().getLatin() != null) {
                cs.font = tx.getFont().getLatin().getTypeface();
            }
        }
        if (!ps.isSetTcStyle()) {
            return;
        }
        CTTableStyleCellStyle tc = ps.getTcStyle();
        if (tc.isSetFill()) {
            CTFillProperties f = tc.getFill();
            if (f.isSetNoFill()) {
                cs.fill = null;
            } else if (f.isSetSolidFill()) {
                cs.fill = color(f.getSolidFill(), sheet);
            } else if (f.isSetGradFill() && f.getGradFill().getGsLst() != null
                    && f.getGradFill().getGsLst().sizeOfGsArray() > 0) {
                cs.fill = color(f.getGradFill().getGsLst().getGsArray(0), sheet);
            }
        } else if (tc.isSetFillRef()) {
            CTStyleMatrixReference ref = tc.getFillRef();
            cs.fill = ref.getIdx() == 0 ? null : color(ref, sheet);
        }
        edge(cs, Edge.TOP, tc, r == region.top() ? "top" : "insideH", sheet);
        edge(cs, Edge.BOTTOM, tc, r == region.bottom() ? "bottom" : "insideH", sheet);
        edge(cs, Edge.LEFT, tc, c == region.left() ? "left" : "insideV", sheet);
        edge(cs, Edge.RIGHT, tc, c == region.right() ? "right" : "insideV", sheet);
    }

    private void edge(CellStyle cs, Edge e, CTTableStyleCellStyle tc, String name, XSLFSheet sheet) {
        try {
            Element side = Dom.kid(Dom.kid(tc.getDomNode(), A, "tcBdr"), A, name);
            if (side == null) {
                return;
            }
            Element ln = Dom.kid(side, A, "ln");
            if (ln != null) {
                cs.borders[e.ordinal()] = line(CTLineProperties.Factory.parse(ln, fragment()), sheet);
                return;
            }
            Element lnRef = Dom.kid(side, A, "lnRef");
            if (lnRef != null) {
                CTStyleMatrixReference ref = CTStyleMatrixReference.Factory.parse(lnRef, fragment());
                Color color = color(ref, sheet);
                cs.borders[e.ordinal()] = color == null || ref.getIdx() == 0 ? null : Stroke.solid(1, color);
            }
        } catch (XmlException | RuntimeException ex) {
            job.warn("A table border style could not be read: " + ex.getMessage());
        }
    }

    private static XmlOptions fragment() {
        return new XmlOptions().setLoadReplaceDocumentElement(null);
    }

    static Stroke line(CTLineProperties ln, XSLFSheet sheet) {
        if (ln == null || ln.isSetNoFill()) {
            return null;
        }
        Color c = ln.isSetSolidFill() ? color(ln.getSolidFill(), sheet) : null;
        if (c == null) {
            return null;
        }
        float w = ln.isSetW() ? Units.emu(ln.getW()) : 1;
        if (!(w > 0)) {
            return null;
        }
        Stroke s = Stroke.solid(Math.min(w, 1000), c);
        if (ln.isSetPrstDash() && ln.getPrstDash().getVal() != null) {
            String d = ln.getPrstDash().getVal().toString();
            float u = Math.max(w, 0.25f);
            s = switch (d) {
                case "dash" -> s.dash(0, 4 * u, 3 * u);
                case "sysDash" -> s.dash(0, 3 * u, u);
                case "dot", "sysDot" -> s.dash(0, u, u);
                case "lgDash" -> s.dash(0, 8 * u, 3 * u);
                case "dashDot", "sysDashDot" -> s.dash(0, 4 * u, 3 * u, u, 3 * u);
                default -> s;
            };
        }
        return s;
    }

    // The table style's background under every cell: its own fill, or the theme fill style it names in its colour
    Fill background(XMLSlideShow ppt, XSLFTable table, Rectangle2D box) {
        try {
            CTTableProperties pr = table.getCTTable().getTblPr();
            XSLFSheet own = table.getSheet();
            if (pr != null && pr.isSetNoFill()) {
                return null;
            }
            if (pr != null && pr.isSetSolidFill()) {
                Color c = color(pr.getSolidFill(), own);
                return c == null ? null : Fill.solid(c);
            }
            if (pr != null && pr.isSetGradFill() && pr.getGradFill().getGsLst() != null
                    && pr.getGradFill().getGsLst().sizeOfGsArray() > 0) {
                return ownGradient(pr.getGradFill(), own, box);
            }
            CTTableStyle style = pr == null ? null
                    : pr.isSetTableStyle() ? pr.getTableStyle() : style(ppt, pr.getTableStyleId());
            Element bg = style == null ? null : Dom.kid(style.getDomNode(), A, "tblBg");
            if (bg == null) {
                return null;
            }
            XSLFSheet sheet = table.getSheet();
            Element fill = Dom.kid(bg, A, "fill");
            if (fill != null) {
                CTFillProperties f = CTFillProperties.Factory.parse(fill, fragment());
                Color c = f.isSetSolidFill() ? color(f.getSolidFill(), sheet)
                        : f.isSetGradFill() && f.getGradFill().getGsLst() != null
                                && f.getGradFill().getGsLst().sizeOfGsArray() > 0
                                ? color(f.getGradFill().getGsLst().getGsArray(0), sheet) : null;
                return c == null ? null : Fill.solid(c);
            }
            Element ref = Dom.kid(bg, A, "fillRef");
            CTStyleMatrixReference fillRef = ref == null ? null : CTStyleMatrixReference.Factory.parse(ref, fragment());
            if (fillRef == null || fillRef.getIdx() < 1 || fillRef.getIdx() > 999) {
                return null;
            }
            Color base = color(fillRef, sheet);
            return base == null ? null : themeFill(sheet, (int) fillRef.getIdx(), base, box);
        } catch (XmlException | RuntimeException e) {
            return null;
        }
    }

    // A theme fill style with the placeholder colour set, as a solid colour or a linear gradient
    private static Fill themeFill(XSLFSheet sheet, int idx, Color base, Rectangle2D box) throws XmlException {
        Node list = sheet.getTheme().getXmlObject().getThemeElements().getFmtScheme().getFillStyleLst().getDomNode();
        List<Element> fills = Dom.kids(list);
        if (idx > fills.size()) {
            return Fill.solid(base);
        }
        Element style = fills.get(idx - 1);
        if ("solidFill".equals(style.getLocalName())) {
            List<Element> c = Dom.kids(style);
            return Fill.solid(c.isEmpty() ? base : placeholder(c.get(0), base, sheet));
        }
        Element lin = Dom.kid(style, A, "lin");
        if (!"gradFill".equals(style.getLocalName())) {
            return Fill.solid(base);
        }
        List<Gradient.Stop> stops = new ArrayList<>();
        for (Element gs : Dom.kids(Dom.kid(style, A, "gsLst"))) {
            List<Element> c = Dom.kids(gs);
            float pos = Integer.parseInt(gs.getAttribute("pos").strip()) / 100_000f;
            stops.add(new Gradient.Stop(Math.max(0, Math.min(1, pos)), c.isEmpty() ? base : placeholder(c.get(0), base,
                    sheet)));
        }
        if (stops.size() < 2 || lin == null) {
            return Fill.solid(stops.isEmpty() ? base : stops.get(0).color());
        }
        return linear(stops, Long.parseLong(lin.getAttribute("ang").strip()), false, box);
    }

    private static Fill ownGradient(CTGradientFillProperties grad, XSLFSheet sheet, Rectangle2D box) {
        List<Gradient.Stop> stops = new ArrayList<>();
        for (CTGradientStop gs : grad.getGsLst().getGsArray()) {
            Color c = color(gs, sheet);
            if (c != null) {
                float pos = POIXMLUnits.parsePercent(gs.xgetPos()) / 100_000f;
                stops.add(new Gradient.Stop(Math.max(0, Math.min(1, pos)), c));
            }
        }
        if (stops.isEmpty()) {
            return null;
        }
        if (stops.size() < 2 || !grad.isSetLin()) {
            return Fill.solid(stops.get(0).color());
        }
        return linear(stops, grad.getLin().getAng(), grad.getLin().isSetScaled() && grad.getLin().getScaled(), box);
    }

    private static Fill linear(List<Gradient.Stop> stops, long ang, boolean scaled, Rectangle2D box) {
        stops.sort(Comparator.comparingDouble(Gradient.Stop::offset));
        double a = Math.toRadians(ang / 60_000.0);
        double dx = Math.cos(a);
        double dy = Math.sin(a);
        if (scaled && box.getWidth() > 0 && box.getHeight() > 0) {
            dx *= box.getWidth();
            dy *= box.getHeight();
            double length = Math.hypot(dx, dy);
            dx /= length;
            dy /= length;
        }
        double half = (Math.abs(box.getWidth() * dx) + Math.abs(box.getHeight() * dy)) / 2;
        double cx = box.getCenterX();
        double cy = box.getCenterY();
        return Fill.of(Gradient.linear((float) (cx - dx * half), (float) (cy - dy * half), (float) (cx + dx * half),
                (float) (cy + dy * half), stops));
    }

    private static Color placeholder(Element colour, Color base, XSLFSheet sheet) throws XmlException {
        if (!"schemeClr".equals(colour.getLocalName()) || !"phClr".equals(colour.getAttribute("val"))) {
            Element solid = colour.getOwnerDocument().createElementNS(A, "a:solidFill");
            solid.appendChild(colour.cloneNode(true));
            Color c = color(CTSolidColorFillProperties.Factory.parse(solid, fragment()), sheet);
            return c == null ? base : c;
        }
        Color c = base;
        for (Element t : Dom.kids(colour)) {
            try {
                c = DmlColors.modify(c, t.getLocalName(), Long.parseLong(t.getAttribute("val").strip()));
            } catch (NumberFormatException e) {
                continue;
            }
        }
        return c;
    }

    static Color color(XmlObject holder, XSLFSheet sheet) {
        if (holder == null) {
            return null;
        }
        try {
            return Paints.color(new XSLFColor(holder, sheet.getTheme(), null, sheet).getColorStyle());
        } catch (RuntimeException e) {
            return null;
        }
    }
}
