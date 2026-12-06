package stirling.software.officeconvert.topdf.ppt;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextShape;
import org.apache.poi.sl.usermodel.VerticalAlignment;

final class TextAnchors {

    private static final int MAX_DEPTH = 16;

    private TextAnchors() {}

    static void apply(HSLFSlideShow ppt) {
        for (HSLFSlide slide : ppt.getSlides()) {
            for (HSLFShape shape : slide.getShapes()) {
                top(shape, 0);
            }
        }
    }

    private static void top(HSLFShape shape, int depth) {
        if (shape instanceof HSLFGroupShape group) {
            if (depth < MAX_DEPTH) {
                for (HSLFShape kid : group.getShapes()) {
                    top(kid, depth + 1);
                }
            }
            return;
        }
        if (!(shape instanceof HSLFTextShape text) || text.isPlaceholder() || text.getTextParagraphs().isEmpty()) {
            return;
        }
        AbstractEscherOptRecord opt = text.getEscherOptRecord();
        if (opt == null || opt.lookup(EscherPropertyTypes.TEXT__ANCHORTEXT) != null) {
            return;
        }
        if (text.getVerticalAlignment() != VerticalAlignment.TOP) {
            text.setVerticalAlignment(VerticalAlignment.TOP);
        }
    }
}
