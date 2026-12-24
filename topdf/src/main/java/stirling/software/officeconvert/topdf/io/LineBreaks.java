package stirling.software.officeconvert.topdf.io;

import java.awt.Graphics2D;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;

import org.apache.poi.sl.draw.DrawTextFragment;
import org.apache.poi.sl.draw.DrawTextParagraph;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.sl.usermodel.TextRun;

public final class LineBreaks {

    /** Fills the empty line between two consecutive breaks, which LineBreakMeasurer would otherwise collapse. */
    private static final char PADDING = '\u00A0';

    private LineBreaks() {}

    /** The text with its empty lines filled; {@code at} takes the offset of each filler in the result. */
    static String spaced(String text, char before, IntConsumer at) {
        if (text.indexOf('\n') < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length() + 4);
        char last = before;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\n' && last == '\n') {
                at.accept(out.length());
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

        private final Set<Integer> fillers = new HashSet<>();

        private StringBuilder paragraphText;

        Paragraph(TextParagraph<?, ?, ?> p) {
            super(p);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        protected List getAttributedString(Graphics2D graphics, StringBuilder text) {
            last = 0;
            fillers.clear();
            paragraphText = text;
            return super.getAttributedString(graphics, text);
        }

        @Override
        protected String getRenderableText(Graphics2D graphics, TextRun run) {
            String text = super.getRenderableText(graphics, run);
            int from = paragraphText == null ? 0 : paragraphText.length();
            text = spaced(text, last, i -> fillers.add(from + i));
            if (!text.isEmpty()) {
                last = text.charAt(text.length() - 1);
            }
            return text;
        }

        // A filler takes its run's underline, so its line keeps its height but draws nothing
        @Override
        protected void breakText(Graphics2D graphics) {
            super.breakText(graphics);
            int from = 0;
            for (int i = 0; i < lines.size() && !fillers.isEmpty(); i++) {
                DrawTextFragment line = lines.get(i);
                int length = line.getLayout().getCharacterCount();
                if (length == 1 && fillers.contains(from)) {
                    lines.set(i, new DrawTextFragment(line.getLayout(), line.getAttributedString()) {
                        @Override
                        public void draw(Graphics2D g) {
                            return;
                        }
                    });
                }
                from += length;
                // POI steps over the break after a line, except when the text itself starts with one
                boolean stepped = i > 0 || !rawText.startsWith("\n");
                if (stepped && from < rawText.length() && rawText.charAt(from) == '\n') {
                    from++;
                }
            }
        }
    }
}
