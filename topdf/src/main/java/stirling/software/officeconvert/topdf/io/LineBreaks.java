package stirling.software.officeconvert.topdf.io;

import java.awt.Graphics2D;
import java.util.List;

import org.apache.poi.sl.draw.DrawTextParagraph;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.sl.usermodel.TextRun;

public final class LineBreaks {

    /**
     * Fills the empty line between two consecutive breaks, which LineBreakMeasurer would otherwise collapse. A
     * no-break space rather than a space, so a text drawer can tell it from a line of one typed space.
     */
    public static final String PADDING = "\u00A0";

    private LineBreaks() {}

    static String spaced(String text, char before) {
        if (text.indexOf('\n') < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length() + 4);
        char last = before;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' && last == '\n') {
                out.append(PADDING);
            }
            out.append(c);
            last = c;
        }
        return out.toString();
    }

    static DrawTextParagraph paragraph(TextParagraph<?, ?, ?> p) {
        return new Paragraph(p);
    }

    static class Paragraph extends DrawTextParagraph {
        private char last;

        Paragraph(TextParagraph<?, ?, ?> p) {
            super(p);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        protected List getAttributedString(Graphics2D graphics, StringBuilder text) {
            last = 0;
            return super.getAttributedString(graphics, text);
        }

        @Override
        protected String getRenderableText(Graphics2D graphics, TextRun run) {
            String text = spaced(super.getRenderableText(graphics, run), last);
            if (!text.isEmpty()) {
                last = text.charAt(text.length() - 1);
            }
            return text;
        }
    }
}
