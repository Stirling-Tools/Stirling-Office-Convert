package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.apache.poi.ddf.EscherArrayProperty;
import org.apache.poi.ddf.EscherComplexProperty;
import org.apache.poi.ddf.EscherOptRecord;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.util.LittleEndian;
import org.junit.jupiter.api.Test;

class GuideShapesTest {

    @Test
    void anUnflaggedGuideConstantIsUnsigned() {
        EscherOptRecord opt = shape(new int[][] {{0x0000, 40000, 0, 0}});
        set(opt, EscherPropertyTypes.GEOMETRY__RIGHT, 50000);
        GuideShapes.fix(opt);
        assertEquals(40000, x(opt));
    }

    @Test
    void geometrySelectorsGiveTheCentreAndSize() {
        EscherOptRecord opt = shape(new int[][] {{0x2000, 0x140, 0, 0}, {0x2000, 0x142, 0, 0}});
        set(opt, EscherPropertyTypes.GEOMETRY__LEFT, -10800);
        set(opt, EscherPropertyTypes.GEOMETRY__RIGHT, 10800);
        GuideShapes.fix(opt);
        assertEquals(10800, x(opt));
        assertEquals(21600, y(opt));
    }

    @Test
    void aMissingAdjustValueDefaultsToZero() {
        EscherOptRecord opt = shape(new int[][] {{0x2000, 0x147, 5000, 0}, {0x0000, 0, 0, 0}});
        GuideShapes.fix(opt);
        assertEquals(5000, x(opt));
    }

    @Test
    void sumAngleAddsBothScaledAngles() {
        EscherOptRecord opt = shape(new int[][] {{0x000E, 0, 45, 45}, {0x4009, 1000, 0x400, 0}});
        GuideShapes.fix(opt);
        assertEquals(1000, y(opt));
    }

    @Test
    void aGeometrySpanBeyondIntRangeIsLeftAlone() {
        EscherOptRecord opt = shape(new int[][] {{0x0000, 100, 0, 0}, {0x0000, 100, 0, 0}});
        set(opt, EscherPropertyTypes.GEOMETRY__LEFT, -2_000_000_000);
        set(opt, EscherPropertyTypes.GEOMETRY__RIGHT, 2_000_000_000);
        GuideShapes.fix(opt);
        assertNotNull(opt.lookup(EscherPropertyTypes.GEOMETRY__PGUIDES));
    }

    @Test
    void aVertexThatWouldWrapWhenRebasedIsLeftAlone() {
        EscherOptRecord opt = shape(new int[][] {{0x2000, 0x142, 0, 0}});
        set(opt, EscherPropertyTypes.GEOMETRY__LEFT, -1_500_000_000);
        set(opt, EscherPropertyTypes.GEOMETRY__RIGHT, 0);
        set(opt, EscherPropertyTypes.GEOMETRY__BOTTOM, 2_000_000_000);
        GuideShapes.fix(opt);
        assertNotNull(opt.lookup(EscherPropertyTypes.GEOMETRY__PGUIDES));
    }

    @Test
    void aGuideCoordinateBeyondIntRangeIsLeftAlone() {
        EscherOptRecord opt = shape(new int[][] {{0x0001, 60000, 60000, 1}});
        GuideShapes.fix(opt);
        assertNotNull(opt.lookup(EscherPropertyTypes.GEOMETRY__PGUIDES));
    }

    @Test
    void aTraceWithMoreSegmentsThanAnArrayHoldsIsLeftAlone() {
        int pairs = 3900;
        int[] path = new int[1 + 2 * pairs + 1];
        path[0] = 0x4000;
        for (int i = 0; i < pairs; i++) {
            path[1 + 2 * i] = 0x2001;
            path[2 + 2 * i] = 0x6001;
        }
        path[path.length - 1] = 0x8000;
        EscherOptRecord opt = shape(new int[][] {{0x0000, 0, 0, 0}}, path, 1 + 3 * pairs);
        GuideShapes.fix(opt);
        assertNotNull(opt.lookup(EscherPropertyTypes.GEOMETRY__PGUIDES));
    }

    private static EscherOptRecord shape(int[][] guides) {
        return shape(guides, new int[] {0x4000, 0x0001, 0x8000}, 2);
    }

    private static EscherOptRecord shape(int[][] guides, int[] path, int count) {
        EscherOptRecord opt = new EscherOptRecord();
        byte[] table = new byte[6 + 8 * guides.length];
        LittleEndian.putUShort(table, 0, guides.length);
        LittleEndian.putUShort(table, 2, guides.length);
        LittleEndian.putUShort(table, 4, 8);
        for (int i = 0; i < guides.length; i++) {
            for (int k = 0; k < 4; k++) {
                LittleEndian.putUShort(table, 6 + 8 * i + 2 * k, guides[i][k]);
            }
        }
        EscherComplexProperty p = new EscherComplexProperty(EscherPropertyTypes.GEOMETRY__PGUIDES, false, table.length);
        p.setComplexData(table);
        opt.addEscherProperty(p);
        int last = guides.length - 1;
        EscherArrayProperty v = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__VERTICES, false, 0);
        v.setNumberOfElementsInArray(count);
        v.setNumberOfElementsInMemory(count);
        v.setSizeOfElements(8);
        byte[] a = new byte[8];
        LittleEndian.putInt(a, 0, 0x80000000);
        LittleEndian.putInt(a, 4, 0x80000000 | last);
        v.setElement(0, a);
        for (int i = 1; i < count; i++) {
            byte[] e = new byte[8];
            LittleEndian.putInt(e, 0, i % 1000);
            LittleEndian.putInt(e, 4, i % 777);
            v.setElement(i, e);
        }
        opt.addEscherProperty(v);
        EscherArrayProperty s = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__SEGMENTINFO, false, 0);
        s.setNumberOfElementsInArray(path.length);
        s.setNumberOfElementsInMemory(path.length);
        s.setSizeOfElements(2);
        for (int i = 0; i < path.length; i++) {
            byte[] e = new byte[2];
            LittleEndian.putUShort(e, 0, path[i]);
            s.setElement(i, e);
        }
        opt.addEscherProperty(s);
        return opt;
    }

    private static void set(EscherOptRecord opt, EscherPropertyTypes type, int value) {
        opt.removeEscherProperty(type);
        opt.addEscherProperty(new EscherSimpleProperty(type, value));
    }

    private static int x(EscherOptRecord opt) {
        return LittleEndian.getInt(first(opt), 0);
    }

    private static int y(EscherOptRecord opt) {
        return LittleEndian.getInt(first(opt), 4);
    }

    private static byte[] first(EscherOptRecord opt) {
        EscherArrayProperty v = opt.lookup(EscherPropertyTypes.GEOMETRY__VERTICES);
        return v.getElement(0);
    }
}
