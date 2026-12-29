package stirling.software.officeconvert.topdf.pptx;

import java.io.IOException;
import java.util.Locale;

import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.openxmlformats.schemas.drawingml.x2006.main.CTHyperlink;

import stirling.software.officeconvert.topdf.io.OfficeZip;
import stirling.software.officeconvert.topdf.io.Relationship;
import stirling.software.officeconvert.topdf.pdf.PdfCanvas;

// Links from one slide to another: each is a named place until every slide has its page
final class SlideJumps {

    private static final String PREFIX = "slide:";

    private static final String FIRST = PREFIX + "first";

    private static final String LAST = PREFIX + "last";

    private static final String NEXT = PREFIX + "next";

    private static final String PREVIOUS = PREFIX + "previous";

    private static final String SLIDE_JUMP = "ppaction://hlinksldjump";

    private static final String SHOW_JUMP = "ppaction://hlinkshowjump?jump=";

    private SlideJumps() {}

    static void mark(PdfCanvas canvas, XSLFSlide slide, boolean last) {
        canvas.destination(key(slide.getPackagePart().getPartName().getName()), 0, 0);
        // A name keeps its first place, so this stays on the first slide drawn
        canvas.destination(FIRST, 0, 0);
        if (last) {
            canvas.destination(LAST, 0, 0);
        }
    }

    // The slide a hyperlink jumps to, or null when it leads anywhere else
    static String target(CTHyperlink h, Relationship rel) {
        String action = h.getAction() == null ? "" : h.getAction().strip().toLowerCase(Locale.ROOT);
        if (action.startsWith(SHOW_JUMP)) {
            return switch (action.substring(SHOW_JUMP.length())) {
                case "firstslide" -> FIRST;
                case "lastslide" -> LAST;
                case "nextslide" -> NEXT;
                case "previousslide" -> PREVIOUS;
                default -> null;
            };
        }
        boolean slide = rel != null && !rel.external() && rel.part() != null
                && "slide".equalsIgnoreCase(rel.typeName());
        return slide && (action.isEmpty() || action.equals(SLIDE_JUMP)) ? key(rel.part()) : null;
    }

    static void place(PdfCanvas canvas, float x, float y, float w, float h, String link) throws IOException {
        if (link.equals(NEXT) || link.equals(PREVIOUS)) {
            // Hidden slides make no page, so the neighbouring page is the neighbouring shown slide
            canvas.linkToPage(x, y, w, h, canvas.pageIndex() + (link.equals(NEXT) ? 1 : -1), 0);
        } else if (link.startsWith(PREFIX)) {
            canvas.linkTo(x, y, w, h, link);
        } else {
            canvas.link(x, y, w, h, link);
        }
    }

    private static String key(String part) {
        return PREFIX + OfficeZip.canonical(part);
    }
}
