package stirling.software.officeconvert.topdf.ppt;

import java.util.ArrayList;
import java.util.List;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherArrayProperty;
import org.apache.poi.ddf.EscherProperty;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSheet;
import org.apache.poi.hslf.usermodel.HSLFSimpleShape;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.util.LittleEndian;

import stirling.software.officeconvert.topdf.io.SafeImageRenderer;

final class LegacyArcs {

    private static final int ARC = 19;

    private static final int POINTS = 9;

    private static final int STEPS_PER_TURN = 180;

    private static final int MAX_DEPTH = 64;

    private LegacyArcs() {}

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
            } else if (s instanceof HSLFSimpleShape simple && s.getShapeType() != null
                    && s.getShapeType().nativeId == ARC) {
                try {
                    fix(simple);
                } catch (RuntimeException e) {
                    continue;
                }
            }
        }
    }

    private static void fix(HSLFSimpleShape shape) {
        AbstractEscherOptRecord opt = shape.getEscherOptRecord();
        if (opt == null || opt.lookup(EscherPropertyTypes.GEOMETRY__SEGMENTINFO) != null
                || !(opt.lookup(EscherPropertyTypes.GEOMETRY__VERTICES) instanceof EscherArrayProperty vertices)
                || vertices.getNumberOfElementsInArray() != POINTS) {
            return;
        }
        double[][] p = new double[POINTS][];
        for (int i = 0; i < POINTS; i++) {
            byte[] e = vertices.getElement(i);
            if (e.length < 8) {
                return;
            }
            int x = LittleEndian.getInt(e, 0);
            int y = LittleEndian.getInt(e, 4);
            if ((x & 0xFFFF0000) == 0x80000000 || (y & 0xFFFF0000) == 0x80000000) {
                return;
            }
            p[i] = new double[] {x, y};
        }
        int left = value(opt, EscherPropertyTypes.GEOMETRY__LEFT, 0);
        int top = value(opt, EscherPropertyTypes.GEOMETRY__TOP, 0);
        int right = value(opt, EscherPropertyTypes.GEOMETRY__RIGHT, 21600);
        int bottom = value(opt, EscherPropertyTypes.GEOMETRY__BOTTOM, 21600);
        if (right <= left || bottom <= top) {
            return;
        }
        boolean filled = filled(shape, 0);
        List<long[]> points = new ArrayList<>();
        List<Integer> segments = new ArrayList<>();
        // SafeImageRenderer splits this back into an unstroked wedge and an unfilled curve, so the
        // wedge must come first and be closed.
        if (filled) {
            arc(p[0], p[1], p[2], p[3], points, segments);
            add(p[8], points);
            segments.add(0x0001);
            segments.add(0x6001);
        }
        arc(p[4], p[5], p[6], p[7], points, segments);
        segments.add(0x8000);
        long width = (long) right - left;
        long height = (long) bottom - top;
        if (width > Integer.MAX_VALUE || height > Integer.MAX_VALUE) {
            return;
        }
        for (long[] q : points) {
            q[0] -= left;
            q[1] -= top;
            if (q[0] != (int) q[0] || q[1] != (int) q[1]) {
                return;
            }
        }
        write(opt, points, segments, (int) width, (int) height);
    }

    private static boolean filled(HSLFShape shape, int depth) {
        AbstractEscherOptRecord opt = shape.getEscherOptRecord();
        int bits = opt == null ? 0 : value(opt, EscherPropertyTypes.FILL__NOFILLHITTEST, 0);
        if ((bits & 0x00100000) != 0) {
            return (bits & 0x10) != 0;
        }
        if (opt == null || !(opt.lookup(EscherPropertyTypes.SHAPE__MASTER) instanceof EscherSimpleProperty m)) {
            return true;
        }
        HSLFSheet master = shape.getSheet() == null ? null : shape.getSheet().getMasterSheet();
        if (master == null || depth > 4) {
            return false;
        }
        for (HSLFShape s : master.getShapes()) {
            if (s.getShapeId() == m.getPropertyValue()) {
                return filled(s, depth + 1);
            }
        }
        return false;
    }

    private static void arc(double[] a, double[] b, double[] from, double[] to, List<long[]> points,
            List<Integer> segments) {
        double cx = (a[0] + b[0]) / 2;
        double cy = (a[1] + b[1]) / 2;
        double rx = Math.abs(b[0] - a[0]) / 2;
        double ry = Math.abs(b[1] - a[1]) / 2;
        if (rx <= 0 || ry <= 0) {
            throw new IllegalArgumentException("empty arc");
        }
        double start = Math.atan2((from[1] - cy) / ry, (from[0] - cx) / rx);
        double end = Math.atan2((to[1] - cy) / ry, (to[0] - cx) / rx);
        double sweep = end - start;
        while (sweep <= 0) {
            sweep += 2 * Math.PI;
        }
        int steps = Math.max(2, (int) Math.ceil(sweep / (2 * Math.PI) * STEPS_PER_TURN));
        for (int i = 0; i <= steps; i++) {
            double t = start + sweep * i / steps;
            add(new double[] {cx + rx * Math.cos(t), cy + ry * Math.sin(t)}, points);
            segments.add(i == 0 ? 0x4000 : 0x0001);
        }
    }

    private static void add(double[] p, List<long[]> points) {
        points.add(new long[] {Math.round(p[0]), Math.round(p[1])});
    }

    private static void write(AbstractEscherOptRecord opt, List<long[]> points, List<Integer> segments, int width,
            int height) {
        EscherArrayProperty v = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__VERTICES, false, 0);
        v.setNumberOfElementsInArray(points.size());
        v.setNumberOfElementsInMemory(points.size());
        v.setSizeOfElements(8);
        for (int i = 0; i < points.size(); i++) {
            byte[] e = new byte[8];
            LittleEndian.putInt(e, 0, (int) points.get(i)[0]);
            LittleEndian.putInt(e, 4, (int) points.get(i)[1]);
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
        opt.addEscherProperty(v);
        opt.addEscherProperty(s);
        set(opt, EscherPropertyTypes.GEOMETRY__LEFT, 0);
        set(opt, EscherPropertyTypes.GEOMETRY__TOP, 0);
        set(opt, EscherPropertyTypes.GEOMETRY__RIGHT, width);
        set(opt, EscherPropertyTypes.GEOMETRY__BOTTOM, height);
        opt.removeEscherProperty(EscherPropertyTypes.GEOMETRY__SHAPEPATH);
        opt.addEscherProperty(SafeImageRenderer.wedgeAndCurvePath());
        opt.sortProperties();
    }

    private static void set(AbstractEscherOptRecord opt, EscherPropertyTypes type, int value) {
        opt.removeEscherProperty(type);
        opt.addEscherProperty(new EscherSimpleProperty(type, value));
    }

    private static int value(AbstractEscherOptRecord opt, EscherPropertyTypes type, int otherwise) {
        EscherProperty p = opt.lookup(type);
        return p instanceof EscherSimpleProperty s ? s.getPropertyValue() : otherwise;
    }
}
