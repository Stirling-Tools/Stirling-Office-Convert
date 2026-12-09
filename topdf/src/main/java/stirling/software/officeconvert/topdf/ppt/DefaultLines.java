package stirling.software.officeconvert.topdf.ppt;

import java.util.ArrayList;
import java.util.List;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherContainerRecord;
import org.apache.poi.ddf.EscherProperty;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherRecord;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSheet;
import org.apache.poi.hslf.usermodel.HSLFSimpleShape;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextShape;

final class DefaultLines {

    private static final int LINE = 0x8;

    private static final int USE_LINE = 0x80000;

    private DefaultLines() {}

    static void apply(HSLFSlideShow ppt) {
        EscherContainerRecord dgg = ppt.getDocumentRecord().getPPDrawingGroup().getDggContainer();
        EscherSimpleProperty flags = null;
        EscherSimpleProperty color = null;
        for (EscherRecord r : dgg) {
            if (r instanceof AbstractEscherOptRecord o) {
                for (EscherProperty p : o.getEscherProperties()) {
                    if (p instanceof EscherSimpleProperty s && p.getPropertyNumber() == 0x1FF) {
                        flags = s;
                    } else if (p instanceof EscherSimpleProperty s && p.getPropertyNumber() == 0x1C0) {
                        color = s;
                    }
                }
            }
        }
        if (flags == null || (flags.getPropertyValue() & (LINE | USE_LINE)) != (LINE | USE_LINE)) {
            return;
        }
        List<HSLFSheet> sheets = new ArrayList<>(ppt.getSlides());
        sheets.addAll(ppt.getSlideMasters());
        sheets.addAll(ppt.getTitleMasters());
        for (HSLFSheet sheet : sheets) {
            shapes(sheet.getShapes(), color);
        }
    }

    private static void shapes(List<HSLFShape> shapes, EscherSimpleProperty color) {
        for (HSLFShape shape : shapes) {
            if (shape instanceof HSLFGroupShape g) {
                shapes(g.getShapes(), color);
            } else if (shape instanceof HSLFTextShape s && s.getPlaceholder() == null) {
                inherit(s, color);
            }
        }
    }

    private static void inherit(HSLFSimpleShape s, EscherSimpleProperty color) {
        AbstractEscherOptRecord opt = s.getEscherOptRecord();
        if (opt == null || opt.lookup(EscherPropertyTypes.SHAPE__MASTER) != null) {
            return;
        }
        EscherSimpleProperty own = opt.lookup(EscherPropertyTypes.LINESTYLE__NOLINEDRAWDASH);
        int value = own == null ? 0 : own.getPropertyValue();
        if ((value & USE_LINE) != 0) {
            return;
        }
        s.setEscherProperty(EscherPropertyTypes.LINESTYLE__NOLINEDRAWDASH, value | LINE | USE_LINE);
        if (color != null && opt.lookup(EscherPropertyTypes.LINESTYLE__COLOR) == null) {
            s.setEscherProperty(EscherPropertyTypes.LINESTYLE__COLOR, color.getPropertyValue());
        }
    }
}
