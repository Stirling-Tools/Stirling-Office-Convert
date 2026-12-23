package stirling.software.officeconvert.topdf.ppt;

import java.util.List;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSheet;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;

final class FillBlips {

    private static final int MAX_DEPTH = 64;

    private FillBlips() {}

    static void apply(HSLFSlideShow ppt) {
        int pictures = ppt.getPictureData().size();
        for (HSLFSheet sheet : ppt.getSlides()) {
            sheet(sheet, pictures);
        }
        for (HSLFSheet sheet : ppt.getSlideMasters()) {
            sheet(sheet, pictures);
        }
        for (HSLFSheet sheet : ppt.getTitleMasters()) {
            sheet(sheet, pictures);
        }
    }

    private static void sheet(HSLFSheet sheet, int pictures) {
        try {
            if (sheet.getBackground() != null) {
                fix(sheet.getBackground().getEscherOptRecord(), pictures);
            }
        } catch (RuntimeException e) {
            return;
        } finally {
            shapes(sheet.getShapes(), pictures, 0);
        }
    }

    private static void shapes(List<HSLFShape> list, int pictures, int depth) {
        if (list == null || depth > MAX_DEPTH) {
            return;
        }
        for (HSLFShape s : list) {
            if (s instanceof HSLFGroupShape g) {
                shapes(g.getShapes(), pictures, depth + 1);
            }
            try {
                fix(s.getEscherOptRecord(), pictures);
            } catch (RuntimeException e) {
                continue;
            }
        }
    }

    static void fix(AbstractEscherOptRecord opt, int pictures) {
        if (opt == null || !(opt.lookup(EscherPropertyTypes.FILL__PATTERNTEXTURE) instanceof EscherSimpleProperty p)) {
            return;
        }
        int value = p.getPropertyValue();
        int low = value & 0xFFFF;
        if (value >= 1 && value <= pictures || value == low || low < 1 || low > pictures) {
            return;
        }
        opt.removeEscherProperty(EscherPropertyTypes.FILL__PATTERNTEXTURE);
        opt.addEscherProperty(new EscherSimpleProperty(EscherPropertyTypes.FILL__PATTERNTEXTURE, low));
        opt.sortProperties();
    }
}
