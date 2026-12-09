package stirling.software.officeconvert.topdf.ppt;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherArrayProperty;
import org.apache.poi.ddf.EscherComplexProperty;
import org.apache.poi.ddf.EscherProperty;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSheet;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.util.LittleEndian;

final class GuideShapes {

    private static final int MAX_DEPTH = 64;

    private static final int MAX_GUIDES = 4096;

    private static final int MAX_POINTS = 65_535;

    private static final double FIXED = 65536.0;

    private static final int ARC_STEPS_PER_TURN = 180;

    private static final EscherPropertyTypes[] ADJUST = {EscherPropertyTypes.GEOMETRY__ADJUSTVALUE,
        EscherPropertyTypes.GEOMETRY__ADJUST2VALUE, EscherPropertyTypes.GEOMETRY__ADJUST3VALUE,
        EscherPropertyTypes.GEOMETRY__ADJUST4VALUE, EscherPropertyTypes.GEOMETRY__ADJUST5VALUE,
        EscherPropertyTypes.GEOMETRY__ADJUST6VALUE, EscherPropertyTypes.GEOMETRY__ADJUST7VALUE,
        EscherPropertyTypes.GEOMETRY__ADJUST8VALUE, EscherPropertyTypes.GEOMETRY__ADJUST9VALUE,
        EscherPropertyTypes.GEOMETRY__ADJUST10VALUE};

    private GuideShapes() {}

    static void apply(HSLFSlideShow ppt) {
        for (HSLFSheet sheet : ppt.getSlides()) {
            shapes(sheet.getShapes(), 0);
        }
        for (HSLFSheet sheet : ppt.getSlideMasters()) {
            shapes(sheet.getShapes(), 0);
        }
        for (HSLFSheet sheet : ppt.getTitleMasters()) {
            shapes(sheet.getShapes(), 0);
        }
    }

    private static void shapes(List<HSLFShape> list, int depth) {
        if (list == null || depth > MAX_DEPTH) {
            return;
        }
        for (HSLFShape s : list) {
            if (s instanceof HSLFGroupShape g) {
                shapes(g.getShapes(), depth + 1);
            }
            try {
                fix(s.getEscherOptRecord());
            } catch (RuntimeException e) {
                continue;
            }
        }
    }

    static void fix(AbstractEscherOptRecord opt) {
        if (opt == null || !(opt.lookup(EscherPropertyTypes.GEOMETRY__PGUIDES) instanceof EscherComplexProperty table)
                || !(opt.lookup(EscherPropertyTypes.GEOMETRY__VERTICES) instanceof EscherArrayProperty vertices)
                || !(opt.lookup(EscherPropertyTypes.GEOMETRY__SEGMENTINFO) instanceof EscherArrayProperty segments)
                || !referencesGuides(vertices)) {
            return;
        }
        List<byte[]> guides = elements(table.getComplexData());
        double[] values = guides == null ? null : evaluate(opt, guides);
        if (values == null) {
            return;
        }
        List<double[]> points = new ArrayList<>();
        for (byte[] e : vertices) {
            if (e.length < 8) {
                return;
            }
            points.add(new double[] {coordinate(LittleEndian.getInt(e, 0), values),
                coordinate(LittleEndian.getInt(e, 4), values)});
        }
        List<int[]> outPoints = new ArrayList<>();
        List<Integer> outSegments = new ArrayList<>();
        try {
            if (!trace(segments, points, outPoints, outSegments)) {
                return;
            }
        } catch (ArithmeticException e) {
            return;
        }
        int left = (int) value(opt, EscherPropertyTypes.GEOMETRY__LEFT, 0);
        int top = (int) value(opt, EscherPropertyTypes.GEOMETRY__TOP, 0);
        int right = (int) value(opt, EscherPropertyTypes.GEOMETRY__RIGHT, 21600);
        int bottom = (int) value(opt, EscherPropertyTypes.GEOMETRY__BOTTOM, 21600);
        if (right <= left || bottom <= top || (long) right - left > Integer.MAX_VALUE
                || (long) bottom - top > Integer.MAX_VALUE) {
            return;
        }
        for (int[] p : outPoints) {
            if ((long) p[0] - left > Integer.MAX_VALUE || (long) p[1] - top > Integer.MAX_VALUE
                    || (long) p[0] - left < Integer.MIN_VALUE || (long) p[1] - top < Integer.MIN_VALUE) {
                return;
            }
        }
        for (int[] p : outPoints) {
            p[0] -= left;
            p[1] -= top;
        }
        write(opt, outPoints, outSegments);
        set(opt, EscherPropertyTypes.GEOMETRY__LEFT, 0);
        set(opt, EscherPropertyTypes.GEOMETRY__TOP, 0);
        set(opt, EscherPropertyTypes.GEOMETRY__RIGHT, right - left);
        set(opt, EscherPropertyTypes.GEOMETRY__BOTTOM, bottom - top);
        opt.sortProperties();
    }

    private static void set(AbstractEscherOptRecord opt, EscherPropertyTypes type, int value) {
        opt.removeEscherProperty(type);
        opt.addEscherProperty(new EscherSimpleProperty(type, value));
    }

    private static boolean referencesGuides(EscherArrayProperty vertices) {
        for (byte[] e : vertices) {
            if (e.length >= 8 && (guide(LittleEndian.getInt(e, 0)) || guide(LittleEndian.getInt(e, 4)))) {
                return true;
            }
        }
        return false;
    }

    private static boolean guide(int raw) {
        return (raw & 0xFFFF0000) == 0x80000000;
    }

    private static double coordinate(int raw, double[] guides) {
        if (!guide(raw)) {
            return raw;
        }
        int index = raw & 0xFFFF;
        if (index >= guides.length) {
            throw new IllegalArgumentException("guide " + index);
        }
        return guides[index];
    }

    private static List<byte[]> elements(byte[] data) {
        if (data == null || data.length < 6) {
            return null;
        }
        int n = LittleEndian.getUShort(data, 0);
        int size = LittleEndian.getUShort(data, 4);
        if (size == 0xFFF0) {
            size = 4;
        }
        if (size != 8 || n > MAX_GUIDES || 6 + (long) n * size > data.length) {
            return null;
        }
        List<byte[]> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            out.add(Arrays.copyOfRange(data, 6 + i * size, 6 + (i + 1) * size));
        }
        return out;
    }

    private static double[] evaluate(AbstractEscherOptRecord opt, List<byte[]> guides) {
        int n = guides.size();
        if (n <= 0 || n > MAX_GUIDES) {
            return null;
        }
        double[] adjust = new double[ADJUST.length];
        for (int i = 0; i < ADJUST.length; i++) {
            if (opt.lookup(ADJUST[i]) instanceof EscherSimpleProperty p) {
                adjust[i] = p.getPropertyValue();
            }
        }
        double[] geo = {value(opt, EscherPropertyTypes.GEOMETRY__LEFT, 0), value(opt, EscherPropertyTypes.GEOMETRY__TOP, 0),
            value(opt, EscherPropertyTypes.GEOMETRY__RIGHT, 21600), value(opt, EscherPropertyTypes.GEOMETRY__BOTTOM, 21600)};
        double[] out = new double[n];
        for (int i = 0; i < n; i++) {
            byte[] e = guides.get(i);
            int sgf = LittleEndian.getUShort(e, 0);
            double[] p = new double[3];
            for (int k = 0; k < 3; k++) {
                int raw = LittleEndian.getUShort(e, 2 + 2 * k);
                if ((sgf & (0x2000 << k)) == 0) {
                    p[k] = raw;
                    continue;
                }
                Double v = special(raw, out, i, adjust, geo);
                if (v == null) {
                    return null;
                }
                p[k] = v;
            }
            Double r = formula(sgf & 0x1FFF, p[0], p[1], p[2]);
            if (r == null || !Double.isFinite(r)) {
                return null;
            }
            out[i] = r;
        }
        return out;
    }

    private static Double special(int raw, double[] done, int upTo, double[] adjust, double[] geo) {
        if ((raw & 0x400) != 0) {
            int g = raw & 0x3FF;
            return g < upTo ? done[g] : null;
        }
        if (raw >= 0x147 && raw <= 0x150) {
            return adjust[raw - 0x147];
        }
        return switch (raw) {
            case 0x140 -> (geo[0] + geo[2]) / 2;
            case 0x141 -> (geo[1] + geo[3]) / 2;
            case 0x142 -> geo[2] - geo[0];
            case 0x143 -> geo[3] - geo[1];
            default -> null;
        };
    }

    private static Double formula(int op, double a, double b, double c) {
        return switch (op) {
            case 0 -> a + b - c;
            case 1 -> c == 0 ? 0.0 : a * b / c;
            case 2 -> (a + b) / 2;
            case 3 -> Math.abs(a);
            case 4 -> Math.min(a, b);
            case 5 -> Math.max(a, b);
            case 6 -> a > 0 ? b : c;
            case 7 -> Math.sqrt(a * a + b * b + c * c);
            case 8 -> Math.toDegrees(Math.atan2(b, a)) * FIXED;
            case 9 -> a * Math.sin(Math.toRadians(b / FIXED));
            case 10 -> a * Math.cos(Math.toRadians(b / FIXED));
            case 11 -> a * Math.cos(Math.atan2(c, b));
            case 12 -> a * Math.sin(Math.atan2(c, b));
            case 13 -> Math.sqrt(Math.max(0, a));
            case 14 -> a + b * FIXED + c * FIXED;
            case 15 -> b == 0 ? 0.0 : c * Math.sqrt(Math.max(0, 1 - (a / b) * (a / b)));
            case 16 -> a * Math.tan(Math.toRadians(b / FIXED));
            default -> null;
        };
    }

    private static boolean trace(EscherArrayProperty segments, List<double[]> points, List<int[]> outPoints,
            List<Integer> outSegments) {
        int at = 0;
        boolean open = false;
        for (byte[] e : segments) {
            if (e.length < 2) {
                return false;
            }
            int v = LittleEndian.getUShort(e, 0);
            int type = v >>> 13;
            switch (type) {
                case 0 -> {
                    int count = Math.max(1, v & 0x1FFF);
                    for (int k = 0; k < count; k++) {
                        if (at >= points.size()) {
                            return false;
                        }
                        line(points.get(at++), open, outPoints, outSegments);
                        open = true;
                    }
                }
                case 1 -> {
                    int count = Math.max(1, v & 0x1FFF);
                    for (int k = 0; k < count; k++) {
                        if (at + 3 > points.size() || outPoints.isEmpty()) {
                            return false;
                        }
                        int[] last = outPoints.get(outPoints.size() - 1);
                        cubic(new double[] {last[0], last[1]}, points.get(at), points.get(at + 1), points.get(at + 2),
                                outPoints, outSegments);
                        at += 3;
                        open = true;
                    }
                }
                case 2 -> {
                    if (at >= points.size()) {
                        return false;
                    }
                    move(points.get(at++), outPoints, outSegments);
                    open = true;
                }
                case 3 -> outSegments.add(0x6001);
                case 4 -> {
                    outSegments.add(0x8000);
                    open = false;
                }
                case 5 -> {
                    int code = (v >>> 8) & 0x1F;
                    int count = v & 0xFF;
                    if (code >= 3 && code <= 6) {
                        if (count % 4 != 0 || at + count > points.size()) {
                            return false;
                        }
                        for (int k = 0; k < count; k += 4) {
                            arc(points.subList(at + k, at + k + 4), code == 5 || code == 6, code == 3 || code == 5 ? open
                                    : false, outPoints, outSegments);
                            open = true;
                        }
                        at += count;
                    } else if (code >= 0xA && code <= 0x10) {
                        at += count;
                    } else {
                        return false;
                    }
                }
                default -> {
                    return false;
                }
            }
            if (outPoints.size() > MAX_POINTS || outSegments.size() > MAX_POINTS) {
                return false;
            }
        }
        if (outSegments.isEmpty() || outSegments.get(outSegments.size() - 1) != 0x8000) {
            outSegments.add(0x8000);
        }
        return !outPoints.isEmpty() && outSegments.size() <= MAX_POINTS;
    }

    private static void move(double[] p, List<int[]> points, List<Integer> segments) {
        points.add(new int[] {Math.toIntExact(Math.round(p[0])), Math.toIntExact(Math.round(p[1]))});
        segments.add(0x4000);
    }

    private static void line(double[] p, boolean open, List<int[]> points, List<Integer> segments) {
        if (!open) {
            move(p, points, segments);
            return;
        }
        points.add(new int[] {Math.toIntExact(Math.round(p[0])), Math.toIntExact(Math.round(p[1]))});
        segments.add(0x0001);
    }

    private static void cubic(double[] p0, double[] p1, double[] p2, double[] p3, List<int[]> points,
            List<Integer> segments) {
        int steps = 16;
        for (int i = 1; i <= steps; i++) {
            double t = (double) i / steps;
            double u = 1 - t;
            double[] p = {u * u * u * p0[0] + 3 * u * u * t * p1[0] + 3 * u * t * t * p2[0] + t * t * t * p3[0],
                u * u * u * p0[1] + 3 * u * u * t * p1[1] + 3 * u * t * t * p2[1] + t * t * t * p3[1]};
            line(p, true, points, segments);
        }
    }

    private static void arc(List<double[]> q, boolean clockwise, boolean connect, List<int[]> points,
            List<Integer> segments) {
        double left = Math.min(q.get(0)[0], q.get(1)[0]);
        double right = Math.max(q.get(0)[0], q.get(1)[0]);
        double top = Math.min(q.get(0)[1], q.get(1)[1]);
        double bottom = Math.max(q.get(0)[1], q.get(1)[1]);
        double cx = (left + right) / 2;
        double cy = (top + bottom) / 2;
        double rx = (right - left) / 2;
        double ry = (bottom - top) / 2;
        double start = Math.atan2((q.get(2)[1] - cy) / Math.max(ry, 1e-9), (q.get(2)[0] - cx) / Math.max(rx, 1e-9));
        double end = Math.atan2((q.get(3)[1] - cy) / Math.max(ry, 1e-9), (q.get(3)[0] - cx) / Math.max(rx, 1e-9));
        double sweep = end - start;
        if (clockwise) {
            while (sweep <= 0) {
                sweep += 2 * Math.PI;
            }
        } else {
            while (sweep >= 0) {
                sweep -= 2 * Math.PI;
            }
        }
        int steps = Math.max(2, (int) Math.ceil(Math.abs(sweep) / (2 * Math.PI) * ARC_STEPS_PER_TURN));
        for (int i = 0; i <= steps; i++) {
            double t = start + sweep * i / steps;
            double[] p = {cx + rx * Math.cos(t), cy + ry * Math.sin(t)};
            line(p, i > 0 || connect, points, segments);
        }
    }

    private static void write(AbstractEscherOptRecord opt, List<int[]> points, List<Integer> segments) {
        EscherArrayProperty v = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__VERTICES, false, 0);
        v.setNumberOfElementsInArray(points.size());
        v.setNumberOfElementsInMemory(points.size());
        v.setSizeOfElements(8);
        for (int i = 0; i < points.size(); i++) {
            byte[] e = new byte[8];
            LittleEndian.putInt(e, 0, points.get(i)[0]);
            LittleEndian.putInt(e, 4, points.get(i)[1]);
            v.setElement(i, e);
        }
        EscherArrayProperty s = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__SEGMENTINFO, false, 0);
        s.setNumberOfElementsInArray(segments.size());
        s.setNumberOfElementsInMemory(segments.size());
        s.setSizeOfElements(2);
        for (int i = 0; i < segments.size(); i++) {
            byte[] e = new byte[2];
            LittleEndian.putUShort(e, 0, segments.get(i));
            s.setElement(i, e);
        }
        opt.removeEscherProperty(EscherPropertyTypes.GEOMETRY__VERTICES);
        opt.removeEscherProperty(EscherPropertyTypes.GEOMETRY__SEGMENTINFO);
        opt.removeEscherProperty(EscherPropertyTypes.GEOMETRY__PGUIDES);
        opt.addEscherProperty(v);
        opt.addEscherProperty(s);
        opt.sortProperties();
    }

    private static double value(AbstractEscherOptRecord opt, EscherPropertyTypes type, int otherwise) {
        EscherProperty p = opt.lookup(type);
        return p instanceof EscherSimpleProperty s ? s.getPropertyValue() : otherwise;
    }
}
