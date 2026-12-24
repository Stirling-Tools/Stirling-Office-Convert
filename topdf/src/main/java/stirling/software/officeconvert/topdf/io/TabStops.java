package stirling.software.officeconvert.topdf.io;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.io.InterruptedIOException;
import java.io.UncheckedIOException;
import java.text.BreakIterator;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

import org.apache.poi.common.usermodel.fonts.FontGroup;
import org.apache.poi.common.usermodel.fonts.FontInfo;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.sl.draw.DrawFontManager;
import org.apache.poi.sl.draw.DrawTextParagraph;
import org.apache.poi.sl.usermodel.TabStop;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.sl.usermodel.TextRun;
import org.apache.poi.util.Units;

final class TabStops {

    static final double DEFAULT_TAB = 72;

    private static final int MAX_SPACES = 1 << 14;

    private static final ThreadLocal<int[]> SHAPE_BUDGET = new ThreadLocal<>();

    private TabStops() {}

    /**
     * Runs one layout pass of a shape's paragraphs with a fresh space budget shared by all of them. The budget must
     * reset per pass, not per shape: POI measures the text height with one pass and draws with another, and both
     * have to expand the same tabs or the drawn text no longer fits the height it was anchored by.
     */
    static double layoutPass(DoubleSupplier pass) {
        int[] outer = SHAPE_BUDGET.get();
        SHAPE_BUDGET.set(new int[] {MAX_SPACES});
        try {
            return pass.getAsDouble();
        } finally {
            if (outer == null) {
                SHAPE_BUDGET.remove();
            } else {
                SHAPE_BUDGET.set(outer);
            }
        }
    }

    private static double[] positions(List<? extends TabStop> stops) {
        if (stops == null) {
            return new double[0];
        }
        double[] out = new double[stops.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = stops.get(i).getPositionInPoints();
        }
        Arrays.sort(out);
        return out;
    }

    /** The next stop after {@code x}; {@code sorted} ascending, as {@link #positions} returns it. */
    static double next(double x, double[] sorted, Double defaultTab) {
        int lo = 0;
        int hi = sorted.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sorted[mid] > x + 0.01) {
                hi = mid;
            } else {
                lo = mid + 1;
            }
        }
        if (lo < sorted.length) {
            return sorted[lo];
        }
        double d = defaultTab != null && defaultTab > 1 ? defaultTab : DEFAULT_TAB;
        return (Math.floor((x + 0.01) / d) + 1) * d;
    }

    static DrawTextParagraph paragraph(TextParagraph<?, ?, ?> p) {
        return new DrawTextParagraph(p) {
            private double x;

            private double start;

            private double limit;

            private double laterLimit;

            private double lag;

            private int[] budget;

            private double[] stops;

            private Double defaultSize;

            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            protected List getAttributedString(Graphics2D graphics, StringBuilder text) {
                Double left = paragraph.getLeftMargin();
                start = Math.max(0, left != null ? left : Units.toPoints(347663L * paragraph.getIndentLevel()));
                x = start;
                lag = 0;
                int[] shared = SHAPE_BUDGET.get();
                budget = shared != null ? shared : new int[] {MAX_SPACES};
                stops = null;
                limit = lineLimit(true, graphics);
                laterLimit = lineLimit(false, graphics);
                return super.getAttributedString(graphics, text);
            }

            /** The right end of a line; POI gives the first line its own width and every line a point of slack. */
            private double lineLimit(boolean first, Graphics2D graphics) {
                double wrap = getWrappingWidth(first, graphics);
                return wrap > 0 ? start + wrap + 1 : Double.MAX_VALUE;
            }

            private double newLine() {
                lag = 0;
                limit = laterLimit;
                return start;
            }

            private double advance(double from, String s, RunFonts fonts) {
                double at = from;
                int i = 0;
                for (int b = s.length() - 1; b >= 0; b--) {
                    if (lineBreak(s.charAt(b))) {
                        at = newLine();
                        i = b + 1;
                        break;
                    }
                }
                String line = s.substring(i);
                BreakIterator breaks = BreakIterator.getLineInstance();
                breaks.setText(line);
                int begin = 0;
                for (int to = breaks.next(); to != BreakIterator.DONE; to = breaks.next()) {
                    int end = to;
                    while (end > begin && Character.isWhitespace(line.charAt(end - 1))) {
                        end--;
                    }
                    String word = line.substring(begin, end);
                    double width = fonts.width(word);
                    if (at + width > limit && at > start + 0.01) {
                        at = newLine();
                    }
                    at = start + width > limit ? split(at, word, fonts) : at + width;
                    at += fonts.width(line.substring(end, to));
                    begin = to;
                }
                return at;
            }

            /** The end of a word wider than the line, which POI breaks between characters. */
            private double split(double from, String word, RunFonts fonts) {
                double at = from;
                for (int i = 0; i < word.length();) {
                    int next = word.offsetByCodePoints(i, 1);
                    double w = fonts.width(word.substring(i, next));
                    if (at + w > limit && at > start + 0.01) {
                        at = newLine();
                    }
                    at += w;
                    i = next;
                }
                return at;
            }

            private double stopAfter(double from) {
                if (stops == null) {
                    stops = positions(paragraph.getTabStops());
                    defaultSize = defaultTab(paragraph);
                }
                return next(from, stops, defaultSize);
            }

            @Override
            protected String getRenderableText(Graphics2D graphics, TextRun run) {
                String text = super.getRenderableText(graphics, run);
                String raw = run.getRawText();
                RunFonts font = RunFonts.of(graphics, run, paragraph);
                if (raw == null || run.getFieldType() != null || font == null) {
                    return text;
                }
                int tabs = (int) raw.chars().filter(c -> c == '\t').count();
                if (tabs == 0) {
                    x = advance(x, text, font);
                    return text;
                }
                int extra = text.length() - (raw.length() - tabs);
                double latinSpace = font.width(" ");
                if (extra < 0 || extra % tabs != 0 || latinSpace <= 0) {
                    return text;
                }
                int per = extra / tabs;
                StringBuilder out = new StringBuilder();
                StringBuilder segment = new StringBuilder();
                int at = 0;
                for (int i = 0; i < raw.length() && at <= text.length(); i++) {
                    char c = raw.charAt(i);
                    if (c == '\t') {
                        if (Thread.currentThread().isInterrupted()) {
                            throw new UncheckedIOException(new InterruptedIOException("Conversion interrupted"));
                        }
                        x = advance(x, segment.toString(), font);
                        out.append(segment);
                        segment.setLength(0);
                        double space = Math.max(0.01, font.width(" "));
                        double stop = budget[0] > 0 ? stopAfter(x + lag) : x;
                        double n = Math.max(1, Math.round((stop - x) / space));
                        if (n > budget[0]) {
                            String own = text.substring(Math.min(at, text.length()), Math.min(at + per, text.length()));
                            out.append(own);
                            x = advance(x, own, font);
                            lag = 0;
                            budget[0] = 0;
                            at += per;
                            continue;
                        }
                        budget[0] -= (int) n;
                        out.append(" ".repeat((int) n));
                        lag = stop - x - n * space;
                        if (x + n * space > limit) {
                            x = newLine();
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
                            x = newLine();
                        }
                    }
                }
                x = advance(x, segment.toString(), font);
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

    private record Family(String name) implements FontInfo {

        @Override
        public String getTypeface() {
            return name;
        }
    }

    /** Measures a run with the fonts POI's processGlyphs draws it in: one per font group, plus a fallback. */
    private static final class RunFonts {

        private final Graphics2D graphics;

        private final DrawFontManager manager;

        private final TextRun run;

        private final String defaultFamily;

        private final double size;

        private final Map<FontGroup, Font[]> fonts = new EnumMap<>(FontGroup.class);

        private FontGroup group;

        private RunFonts(Graphics2D graphics, DrawFontManager manager, TextRun run, String defaultFamily, double size) {
            this.graphics = graphics;
            this.manager = manager;
            this.run = run;
            this.defaultFamily = defaultFamily;
            this.size = size;
        }

        static RunFonts of(Graphics2D graphics, TextRun run, TextParagraph<?, ?, ?> paragraph) {
            try {
                DrawFontManager manager = SafeImageRenderer.fontManager(graphics);
                Double size = run.getFontSize() != null ? run.getFontSize() : paragraph.getDefaultFontSize();
                if (manager == null || size == null || !(size > 0)) {
                    return null;
                }
                RunFonts out = new RunFonts(graphics, manager, run, paragraph.getDefaultFontFamily(), size);
                out.fonts(FontGroup.LATIN);
                return out;
            } catch (RuntimeException e) {
                return null;
            }
        }

        private Font[] fonts(FontGroup g) {
            return fonts.computeIfAbsent(g, key -> {
                FontInfo info = run.getFontInfo(key);
                if (info == null) {
                    info = run.getFontInfo(FontGroup.LATIN);
                }
                FontInfo fallback = manager.getFallbackFont(graphics, info);
                FontInfo mapped = manager.getMappedFont(graphics, info);
                if (mapped == null) {
                    mapped = manager.getMappedFont(graphics, new Family(defaultFamily));
                }
                return new Font[] {font(mapped == null ? fallback : mapped), font(fallback)};
            });
        }

        private Font font(FontInfo info) {
            Font f = manager.createAWTFont(graphics, info, size, run.isBold(), run.isItalic());
            return run.isSubscript() || run.isSuperscript()
                    ? f.deriveFont(AffineTransform.getScaleInstance(2 / 3d, 2 / 3d)) : f;
        }

        /** The width of the run's next piece; a space keeps the font group of the text before it, as in POI. */
        double width(String s) {
            FontRenderContext frc = graphics.getFontRenderContext();
            double sum = 0;
            Font font = null;
            int begin = 0;
            for (int i = 0; i < s.length();) {
                int cp = s.codePointAt(i);
                if (group == null || cp != ' ' && cp != '\n' && cp != '\r') {
                    group = FontGroup.getFontGroupFirst(Character.toString(cp));
                }
                Font[] choice = fonts(group);
                Font f = choice[0].canDisplay(cp) ? choice[0] : choice[1];
                if (font != null && f != font) {
                    sum += font.getStringBounds(s, begin, i, frc).getWidth();
                    begin = i;
                }
                font = f;
                i += Character.charCount(cp);
            }
            return font == null ? sum : sum + font.getStringBounds(s, begin, s.length(), frc).getWidth();
        }
    }
}
