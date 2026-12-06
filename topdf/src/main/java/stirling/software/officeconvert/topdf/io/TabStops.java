package stirling.software.officeconvert.topdf.io;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.util.List;

import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.sl.draw.DrawTextParagraph;
import org.apache.poi.sl.usermodel.TabStop;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.sl.usermodel.TextRun;
import org.apache.poi.util.Units;

final class TabStops {

    static final double DEFAULT_TAB = 72;

    private static final int MAX_SPACES = 1 << 14;

    private TabStops() {}

    static double next(double x, List<? extends TabStop> stops, Double defaultTab) {
        double best = Double.MAX_VALUE;
        if (stops != null) {
            for (TabStop s : stops) {
                double p = s.getPositionInPoints();
                if (p > x + 0.01 && p < best) {
                    best = p;
                }
            }
        }
        if (best < Double.MAX_VALUE) {
            return best;
        }
        double d = defaultTab != null && defaultTab > 1 ? defaultTab : DEFAULT_TAB;
        return (Math.floor((x + 0.01) / d) + 1) * d;
    }

    static DrawTextParagraph paragraph(TextParagraph<?, ?, ?> p) {
        return new DrawTextParagraph(p) {
            private double x;

            private double start;

            private double limit;

            private double lag;

            private int budget;

            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            protected List getAttributedString(Graphics2D graphics, StringBuilder text) {
                Double left = paragraph.getLeftMargin();
                start = Math.max(0, left != null ? left : Units.toPoints(347663L * paragraph.getIndentLevel()));
                x = start;
                lag = 0;
                budget = MAX_SPACES;
                double wrap = getWrappingWidth(false, graphics);
                limit = wrap > 0 ? start + wrap : Double.MAX_VALUE;
                return super.getAttributedString(graphics, text);
            }

            private double advance(double from, String s, Font font, FontRenderContext frc) {
                double at = from;
                int i = 0;
                for (int b = s.length() - 1; b >= 0; b--) {
                    if (lineBreak(s.charAt(b))) {
                        at = start;
                        lag = 0;
                        i = b + 1;
                        break;
                    }
                }
                while (i < s.length()) {
                    int j = i;
                    while (j < s.length() && s.charAt(j) != ' ') {
                        j++;
                    }
                    int k = j;
                    while (k < s.length() && s.charAt(k) == ' ') {
                        k++;
                    }
                    double word = width(font, frc, s.substring(i, j));
                    if (at + word > limit && at > start + 0.01) {
                        at = start;
                        lag = 0;
                    }
                    at += word + width(font, frc, s.substring(j, k));
                    i = k;
                }
                return at;
            }

            @Override
            protected String getRenderableText(Graphics2D graphics, TextRun run) {
                String text = super.getRenderableText(graphics, run);
                String raw = run.getRawText();
                Font font = SafeImageRenderer.layoutFont(graphics, run);
                if (raw == null || run.getFieldType() != null || font == null) {
                    return text;
                }
                FontRenderContext frc = graphics.getFontRenderContext();
                int tabs = (int) raw.chars().filter(c -> c == '\t').count();
                if (tabs == 0) {
                    x = advance(x, text, font, frc);
                    return text;
                }
                int extra = text.length() - (raw.length() - tabs);
                double space = width(font, frc, " ");
                if (extra < 0 || extra % tabs != 0 || space <= 0) {
                    return text;
                }
                int per = extra / tabs;
                StringBuilder out = new StringBuilder();
                StringBuilder segment = new StringBuilder();
                int at = 0;
                for (int i = 0; i < raw.length() && at <= text.length(); i++) {
                    char c = raw.charAt(i);
                    if (c == '\t') {
                        x = advance(x, segment.toString(), font, frc);
                        out.append(segment);
                        segment.setLength(0);
                        double stop = next(x + lag, paragraph.getTabStops(), defaultTab(paragraph));
                        double n = Math.max(1, Math.round((stop - x) / space));
                        if (n > budget || Thread.currentThread().isInterrupted()) {
                            String own = text.substring(Math.min(at, text.length()), Math.min(at + per, text.length()));
                            out.append(own);
                            x = advance(x, own, font, frc);
                            lag = 0;
                            budget = 0;
                            at += per;
                            continue;
                        }
                        budget -= (int) n;
                        out.append(" ".repeat((int) n));
                        lag = stop - x - n * space;
                        if (x + n * space > limit) {
                            x = start;
                            lag = 0;
                        } else {
                            x += n * space;
                        }
                        at += per;
                    } else if (at < text.length()) {
                        char t = text.charAt(at++);
                        segment.append(t);
                        if (lineBreak(t)) {
                            out.append(segment);
                            segment.setLength(0);
                            x = start;
                            lag = 0;
                        }
                    }
                }
                x = advance(x, segment.toString(), font, frc);
                out.append(segment);
                if (at < text.length()) {
                    out.append(text, at, text.length());
                }
                return out.toString();
            }
        };
    }

    static Double defaultTab(TextParagraph<?, ?, ?> p) {
        Double d = p.getDefaultTabSize();
        if ((d == null || d <= 1) && p instanceof HSLFTextParagraph h && h.getTextRuler() != null
                && h.getTextRuler().getDefaultTabSize() > 0) {
            return h.getTextRuler().getDefaultTabSize() * 72.0 / 576;
        }
        return d;
    }

    private static boolean lineBreak(char c) {
        return c == '\n' || c == '\r' || c == '\u000B' || c == ' ';
    }

    private static double width(Font font, FontRenderContext frc, String s) {
        return s.isEmpty() ? 0 : font.getStringBounds(s, frc).getWidth();
    }
}
