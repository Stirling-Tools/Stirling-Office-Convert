package stirling.software.officeconvert.topdf.ppt;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherArrayProperty;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.hslf.usermodel.HSLFBackground;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSheet;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.util.LittleEndian;

final class ShadeTables {

    private static final int MAX_DEPTH = 64;

    private static final int SHADE = 4;

    private static final int LINEAR_SHADE = 7;

    private static final int FULL_FOCUS = 100;

    private static final int ENTRY = 8;

    private ShadeTables() {}

    static void apply(HSLFSlideShow ppt) {
        Set<AbstractEscherOptRecord> done = Collections.newSetFromMap(new IdentityHashMap<>());
        for (HSLFSheet sheet : ppt.getSlides()) {
            sheet(sheet, done);
        }
        for (HSLFSheet sheet : ppt.getSlideMasters()) {
            sheet(sheet, done);
        }
        for (HSLFSheet sheet : ppt.getTitleMasters()) {
            sheet(sheet, done);
        }
    }

    private static void sheet(HSLFSheet sheet, Set<AbstractEscherOptRecord> done) {
        try {
            HSLFBackground bg = sheet.getBackground();
            if (bg != null) {
                fix(bg.getEscherOptRecord(), done);
            }
        } catch (RuntimeException e) {
            return;
        } finally {
            shapes(sheet.getShapes(), done, 0);
        }
    }

    private static void shapes(List<HSLFShape> list, Set<AbstractEscherOptRecord> done, int depth) {
        if (list == null || depth > MAX_DEPTH) {
            return;
        }
        for (HSLFShape s : list) {
            if (s instanceof HSLFGroupShape g) {
                shapes(g.getShapes(), done, depth + 1);
            }
            try {
                fix(s.getEscherOptRecord(), done);
            } catch (RuntimeException e) {
                continue;
            }
        }
    }

    // POI reverses only the colours of a full-focus shade table and keeps its positions, so the
    // colours are pre-reversed here to cancel that.
    private static void fix(AbstractEscherOptRecord opt, Set<AbstractEscherOptRecord> done) {
        if (opt == null || !done.add(opt)
                || !(opt.lookup(EscherPropertyTypes.FILL__FILLTYPE) instanceof EscherSimpleProperty type)
                || (type.getPropertyValue() != SHADE && type.getPropertyValue() != LINEAR_SHADE)
                || !(opt.lookup(EscherPropertyTypes.FILL__FOCUS) instanceof EscherSimpleProperty focus)
                || focus.getPropertyValue() != FULL_FOCUS
                || !(opt.lookup(EscherPropertyTypes.FILL__SHADECOLORS) instanceof EscherArrayProperty table)) {
            return;
        }
        int n = table.getNumberOfElementsInArray();
        if (n < 2 || table.getSizeOfElements() != ENTRY) {
            return;
        }
        EscherArrayProperty reversed = new EscherArrayProperty(EscherPropertyTypes.FILL__SHADECOLORS, false, 0);
        reversed.setNumberOfElementsInArray(n);
        reversed.setNumberOfElementsInMemory(n);
        reversed.setSizeOfElements(ENTRY);
        for (int i = 0; i < n; i++) {
            byte[] to = new byte[ENTRY];
            LittleEndian.putInt(to, 0, LittleEndian.getInt(table.getElement(n - 1 - i), 0));
            LittleEndian.putInt(to, 4, LittleEndian.getInt(table.getElement(i), 4));
            reversed.setElement(i, to);
        }
        opt.removeEscherProperty(EscherPropertyTypes.FILL__SHADECOLORS);
        opt.addEscherProperty(reversed);
        opt.sortProperties();
    }
}
