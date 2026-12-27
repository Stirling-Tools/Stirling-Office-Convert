package stirling.software.officeconvert.topdf.io;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.io.InterruptedIOException;
import java.io.UncheckedIOException;
import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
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

    /** The next stop after {@code x}; {@code sorted} ascending. */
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

            private TabStop.TabStopType[] types;

            // Where the word still open at the end of the text so far began on its line, and its last characters
            private double openAt = Double.NaN;

            private String openTail = "";

            private Double defaultSize;

            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            protected List getAttributedString(Graphics2D graphics, StringBuilder text) {
                Double left = paragraph.getLeftMargin();
                start = Math.max(0, left != null ? left : Units.toPoints(347663L * paragraph.getIndentLevel()));
                x = start;
                lag = 0;
                openAt = Double.NaN;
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
                        openAt = Double.NaN;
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
                    boolean joined = begin == 0 && !word.isEmpty() && !Double.isNaN(openAt) && !breaks(openTail, word);
                    if (!joined) {
                        openAt = at;
                    }
                    if (at + width > limit && openAt > start + 0.01) {
                        at = newLine() + at - openAt;
                        openAt = start;
                    }
                    if (at + width > limit) {
                        at = split(at, word, fonts);
                        openAt = start;
                    } else {
                        at += width;
                    }
                    if (end < to) {
                        at += fonts.width(line.substring(end, to));
                        openAt = Double.NaN;
                    }
                    openTail = word.substring(Math.max(0, word.length() - 8));
                    begin = to;
                }
                return at;
            }

            /** The end of a word wider than the line, which POI breaks between characters. */
            private double split(double from, String word, RunFonts fonts) {
                double at = from;
                int i = 0;
                while (true) {
                    int fits = i;
                    int over = word.length() + 1;
                    // Measured as whole pieces, since joined letters are narrower or wider alone
                    for (int step = 1; fits < word.length() && over - fits > 1;) {
                        int end = Math.min(word.length(), Math.min(over - 1, fits + step));
                        if (at + fonts.width(word.substring(i, end)) <= limit) {
                            fits = end;
                            step *= 2;
                        } else {
                            over = end;
                            step = Math.max(1, (over - fits) / 2);
                        }
                    }
                    if (fits < word.length() && fits > i && Character.isLowSurrogate(word.charAt(fits))) {
                        fits--;
                    }
                    if (fits == i && at <= start + 0.01) {
                        fits = word.offsetByCodePoints(i, 1);
                    }
                    if (fits == word.length()) {
                        return at + fonts.width(word.substring(i));
                    }
                    at = newLine();
                    i = fits;
                }
            }

            private double stopAfter(double from) {
                if (stops == null) {
                    List<TabStop> sorted = new ArrayList<>();
                    if (paragraph.getTabStops() != null) {
                        sorted.addAll(paragraph.getTabStops());
                    }
                    sorted.sort(Comparator.comparingDouble(TabStop::getPositionInPoints));
                    stops = sorted.stream().mapToDouble(TabStop::getPositionInPoints).toArray();
                    types = sorted.stream().map(TabStop::getType).toArray(TabStop.TabStopType[]::new);
                    defaultSize = defaultTab(paragraph);
                }
                return next(from, stops, defaultSize);
            }

            /** Where the text after a tab starts so that it ends, centres or has its decimal point at the stop. */
            private double aligned(double stop, List<String> texts, List<RunFonts> fonts) {
                int at = Arrays.binarySearch(stops, stop);
                TabStop.TabStopType type = at < 0 ? TabStop.TabStopType.LEFT : types[at];
                double width = 0;
                for (int i = 0; i < texts.size(); i++) {
                    String t = texts.get(i);
                    int point = type == TabStop.TabStopType.DECIMAL ? t.indexOf('.') : -1;
                    width += fonts.get(i).width(point < 0 ? t : t.substring(0, point));
                    if (point >= 0) {
                        break;
                    }
                }
                return type == TabStop.TabStopType.CENTER ? stop - width / 2 : stop - width;
            }

            private boolean leftStop(double stop) {
                int at = Arrays.binarySearch(stops, stop);
                return at < 0 || types[at] == null || types[at] == TabStop.TabStopType.LEFT;
            }

            /** The start of the text that a tab moves: what follows it up to the next tab or line break. */
            private double alignedStart(Graphics2D graphics, TextRun run, RunFonts current, String rest,
                    double stop) {
                List<String> texts = new ArrayList<>();
                List<RunFonts> fonts = new ArrayList<>();
                boolean after = false;
                for (TextRun r : paragraph) {
                    if (r != run && !after) {
                        continue;
                    }
                    String t = after ? r.getRawText() : rest;
                    // Spaces right after the tab keep the font group of the text before it
                    RunFonts f = after ? RunFonts.of(graphics, r, paragraph) : current.copy();
                    after = true;
                    if (t == null || f == null || r.getFieldType() != null) {
                        break;
                    }
                    int end = 0;
                    while (end < t.length() && t.charAt(end) != '\t' && !lineBreak(t.charAt(end))) {
                        end++;
                    }
                    String part = t.substring(0, end);
                    texts.add(r != run && r.getTextCap() == TextRun.TextCap.ALL ? part.toUpperCase(Locale.ROOT) : part);
                    fonts.add(f);
                    if (end < t.length()) {
                        break;
                    }
                }
                return aligned(stop, texts, fonts);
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
                        if (budget[0] > 0 && !leftStop(stop)) {
                            stop = Math.max(x, alignedStart(graphics, run, font, rest(raw, text, i, at + per), stop));
                        }
                        openAt = Double.NaN;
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
                        lag = stop > x ? stop - x - n * space : 0;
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
                            openAt = Double.NaN;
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

    /** The rendered text of a run after the tab at {@code tab}, up to its next tab or line break. */
    private static String rest(String raw, String text, int tab, int from) {
        int end = tab + 1;
        while (end < raw.length() && raw.charAt(end) != '\t' && !lineBreak(raw.charAt(end))) {
            end++;
        }
        int begin = Math.min(from, text.length());
        String part = text.substring(begin, Math.min(text.length(), begin + end - tab - 1));
        return end < raw.length() ? part + raw.charAt(end) : part;
    }

    /** True when a line may break between two pieces of text that meet at a run boundary. */
    private static boolean breaks(String before, String after) {
        BreakIterator lines = BreakIterator.getLineInstance();
        lines.setText(before + after);
        return lines.isBoundary(before.length());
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

        RunFonts copy() {
            RunFonts out = new RunFonts(graphics, manager, run, defaultFamily, size);
            out.fonts.putAll(fonts);
            out.group = group;
            return out;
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
