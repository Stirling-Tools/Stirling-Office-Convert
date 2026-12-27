package stirling.software.officeconvert.topdf.ppt;

import java.util.List;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.hslf.usermodel.HSLFBackground;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSheet;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;

final class ShadeAngles {

    private static final int MAX_DEPTH = 64;

    private static final int LINEAR_SHADE = 7;

    private static final long HALF_TURN = 180L << 16;

    private static final long FULL_TURN = 360L << 16;

    private ShadeAngles() {}

    static void apply(HSLFSlideShow ppt) {
        for (HSLFSheet sheet : ppt.getSlides()) {
            sheet(sheet);
        }
        for (HSLFSheet sheet : ppt.getSlideMasters()) {
            sheet(sheet);
        }
        for (HSLFSheet sheet : ppt.getTitleMasters()) {
            sheet(sheet);
        }
    }

    private static void sheet(HSLFSheet sheet) {
        try {
            HSLFBackground bg = sheet.getBackground();
            if (bg != null) {
                fix(bg.getEscherOptRecord());
            }
        } catch (RuntimeException e) {
            return;
        } finally {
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
        if (opt == null || !(opt.lookup(EscherPropertyTypes.FILL__FILLTYPE) instanceof EscherSimpleProperty type)
                || type.getPropertyValue() != LINEAR_SHADE
                || !(opt.lookup(EscherPropertyTypes.FILL__ANGLE) instanceof EscherSimpleProperty angle)) {
            return;
        }
        long turned = Math.floorMod((long) angle.getPropertyValue(), FULL_TURN);
        if (turned >= HALF_TURN) {
            int forward = (int) (turned - HALF_TURN);
            opt.setEscherProperty(new EscherSimpleProperty(EscherPropertyTypes.FILL__ANGLE, forward));
        }
    }
}
