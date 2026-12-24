package stirling.software.officeconvert.topdf.ppt;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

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

    private static final List<EscherPropertyTypes> LOOK = List.of(EscherPropertyTypes.LINESTYLE__COLOR,
            EscherPropertyTypes.LINESTYLE__LINEWIDTH, EscherPropertyTypes.LINESTYLE__LINEDASHING);

    private DefaultLines() {}

    static void apply(HSLFSlideShow ppt) {
        EscherContainerRecord dgg = ppt.getDocumentRecord().getPPDrawingGroup().getDggContainer();
        EscherSimpleProperty flags = null;
        Map<EscherPropertyTypes, Integer> look = new EnumMap<>(EscherPropertyTypes.class);
        for (EscherRecord r : dgg) {
            if (r instanceof AbstractEscherOptRecord o) {
                for (EscherProperty p : o.getEscherProperties()) {
                    if (p instanceof EscherSimpleProperty s && p.getPropertyNumber() == 0x1FF) {
                        flags = s;
                    }
                }
                for (EscherPropertyTypes type : LOOK) {
                    if (o.lookup(type) instanceof EscherSimpleProperty s) {
                        look.put(type, s.getPropertyValue());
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
            shapes(sheet.getShapes(), look);
        }
    }

    private static void shapes(List<HSLFShape> shapes, Map<EscherPropertyTypes, Integer> look) {
        for (HSLFShape shape : shapes) {
            if (shape instanceof HSLFGroupShape g) {
                shapes(g.getShapes(), look);
            } else if (shape instanceof HSLFTextShape s && s.getPlaceholder() == null) {
                inherit(s, look);
            }
        }
    }

    private static void inherit(HSLFSimpleShape s, Map<EscherPropertyTypes, Integer> look) {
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
        look.forEach((type, set) -> {
            if (opt.lookup(type) == null) {
                s.setEscherProperty(type, set);
            }
        });
    }
}
