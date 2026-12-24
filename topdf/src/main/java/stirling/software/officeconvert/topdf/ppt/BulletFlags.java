package stirling.software.officeconvert.topdf.ppt;

import java.util.List;

import org.apache.poi.hslf.model.textproperties.BitMaskTextProp;
import org.apache.poi.hslf.model.textproperties.TextPropCollection;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSheet;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextShape;

final class BulletFlags {

    private static final String FLAGS = "paragraph_flags";

    private static final int MAX_DEPTH = 64;

    private BulletFlags() {}

    static void apply(HSLFSlideShow ppt) {
        for (HSLFSheet sheet : ppt.getSlides()) {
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
            } else if (s instanceof HSLFTextShape t) {
                for (HSLFTextParagraph p : t.getTextParagraphs()) {
                    try {
                        inherit(p);
                    } catch (RuntimeException e) {
                        continue;
                    }
                }
            }
        }
    }

    private static void inherit(HSLFTextParagraph p) {
        TextPropCollection style = p.getParagraphStyle();
        if (style == null || !(style.findByName(FLAGS) instanceof BitMaskTextProp flags)
                || flags.getSubPropMatches()[0]) {
            return;
        }
        style.removeByName(FLAGS);
        boolean bullet;
        try {
            bullet = p.isBullet();
        } finally {
            style.addProp(flags);
        }
        flags.setSubValue(bullet, 0);
    }
}
