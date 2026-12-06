package stirling.software.officeconvert.topdf.ppt;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Paint;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.text.AttributedCharacterIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.pdfbox.cos.COSStream;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.util.Matrix;
import org.apache.poi.sl.draw.DrawTextParagraph;

import de.rototor.pdfbox.graphics2d.IPdfBoxGraphics2DFontTextDrawer;

import stirling.software.officeconvert.topdf.RenderJob;
import stirling.software.officeconvert.topdf.font.BidiRuns;
import stirling.software.officeconvert.topdf.font.FontFace;
import stirling.software.officeconvert.topdf.font.FontRun;
import stirling.software.officeconvert.topdf.font.GlyphRun;
import stirling.software.officeconvert.topdf.io.TextShadows;
import stirling.software.officeconvert.topdf.pdf.Fill;
import stirling.software.officeconvert.topdf.pdf.PdfCanvas;
import stirling.software.officeconvert.topdf.pdf.TextStyle;

// POI lays text out with AWT fonts; each run is written with our fonts, fitted to the width AWT gave it
final class SlideText implements IPdfBoxGraphics2DFontTextDrawer {

    private static final int MAX_LINKS = 2000;

    private Color shadow = new Color(0, 0, 0, 128);

    private record Piece(String text, FontFace face, float size, float rise, float advance, Color color,
            boolean underline, boolean strike, SlideLinks.Target link, boolean shadow) {}

    private final RenderJob job;

    private final Map<String, String> families;

    private final Map<String, FontFace> faces = new HashMap<>();

    private Map<String, SlideLinks.Target> targets = Map.of();

    private final Map<COSStream, List<LinkLocator.Pending>> pending = new IdentityHashMap<>();

    SlideText(RenderJob job, Map<String, String> families) {
        this.job = job;
        this.families = families;
    }

    void shadowColor(Color c) {
        shadow = new Color(c.getRed(), c.getGreen(), c.getBlue(), 128);
    }

    void startSlide(Map<String, SlideLinks.Target> links) {
        targets = links;
        pending.clear();
    }

    Map<COSStream, List<LinkLocator.Pending>> pendingLinks() {
        return pending;
    }

    // Gradient and pattern text stays with POI's outlines
    @Override
    public boolean canDrawText(AttributedCharacterIterator it, IFontTextDrawerEnv env) {
        for (int i = it.getBeginIndex(); i < it.getEndIndex(); ) {
            it.setIndex(i);
            Object fg = it.getAttribute(TextAttribute.FOREGROUND);
            Paint paint = fg instanceof Paint p ? p : env.getPaint();
            if (it.getAttribute(TextAttribute.BACKGROUND) != null || !(paint instanceof Color)) {
                return false;
            }
            i = it.getRunLimit();
        }
        return true;
    }

    @Override
    public void drawText(AttributedCharacterIterator it, IFontTextDrawerEnv env) throws IOException {
        FontRenderContext frc = env.getFontRenderContext();
        List<Piece> pieces = new ArrayList<>();
        float total = 0;
        float largest = 1;
        for (int i = it.getBeginIndex(); i < it.getEndIndex(); ) {
            it.setIndex(i);
            int limit = it.getRunLimit();
            Font font = it.getAttribute(TextAttribute.FONT) instanceof Font f ? f : env.getFont();
            Object fg = it.getAttribute(TextAttribute.FOREGROUND);
            Color color = fg instanceof Color c ? c : env.getPaint() instanceof Color c ? c : Color.BLACK;
            boolean underline = TextAttribute.UNDERLINE_ON.equals(it.getAttribute(TextAttribute.UNDERLINE));
            boolean shadow = Boolean.TRUE.equals(it.getAttribute(TextShadows.SHADOW));
            boolean strike = TextAttribute.STRIKETHROUGH_ON.equals(it.getAttribute(TextAttribute.STRIKETHROUGH));
            SlideLinks.Target link = it.getAttribute(DrawTextParagraph.HYPERLINK_HREF) instanceof String href
                    ? targets.get(href) : null;
            StringBuilder b = new StringBuilder(limit - i);
            for (char c = it.current(); it.getIndex() < limit; c = it.next()) {
                b.append(c);
            }
            i = limit;
            String text = b.toString();
            if (text.isEmpty() || font == null) {
                continue;
            }
            AffineTransform t = font.getTransform();
            float scale = (float) Math.sqrt(Math.abs(t.getDeterminant()));
            float size = font.getSize2D() * (scale > 0 ? scale : 1);
            float advance = (float) font.getStringBounds(text, frc).getWidth();
            if (!(size > 0 && size <= 10_000) || !Float.isFinite(advance)) {
                continue;
            }
            pieces.add(new Piece(text, face(font), size, (float) t.getTranslateY(), advance, color, underline, strike,
                    link, shadow));
            total += Math.max(0, advance);
            largest = Math.max(largest, size);
        }
        if (pieces.stream().allMatch(p -> p.text().isBlank() && !p.underline() && !p.strike())) {
            return;
        }
        float pad = 2 * largest;
        float height = 2 * pad;
        PdfCanvas canvas = job.output().newForm(Math.max(1, total), height, pad);
        try (canvas) {
            shadows(canvas, pieces, pad);
            float x = 0;
            for (Piece p : pieces) {
                TextStyle style = TextStyle.of(p.face(), p.size()).color(p.color());
                boolean complex = FontFace.needsShaping(p.text()) || BidiRuns.needed(p.text());
                List<Object> parts = complex ? shaped(p.text(), p.face()) : List.of(p.text());
                float natural = 0;
                for (Object part : parts) {
                    natural += part instanceof GlyphRun g ? g.width(p.size()) : style.width((String) part);
                }
                if (natural > 0 && p.advance() > 0 && Math.abs(p.advance() / natural - 1) > 0.001f) {
                    style = style.horizontalScale(Math.max(1, Math.min(10_000, 100 * p.advance() / natural)));
                }
                float baseline = pad + p.rise();
                float at = x;
                for (Object part : p.text().isBlank() ? List.of() : parts) {
                    at += part instanceof GlyphRun g ? canvas.drawGlyphs(g, at, baseline, style.face(g.face()))
                            : canvas.text((String) part, at, baseline, style);
                }
                if (p.underline()) {
                    canvas.underline(x, baseline, p.advance(), style);
                }
                if (p.strike()) {
                    canvas.strikeout(x, baseline, p.advance(), style);
                }
                x += p.advance();
            }
        }
        links(canvas, pieces, pad, height);
        PDPageContentStream cs = env.getContentStream();
        cs.saveGraphicsState();
        cs.transform(new Matrix(1, 0, 0, -1, 0, height - pad));
        cs.drawForm(canvas.form());
        cs.restoreGraphicsState();
    }

    private void shadows(PdfCanvas canvas, List<Piece> pieces, float pad) throws IOException {
        float x = 0;
        for (Piece p : pieces) {
            if (p.shadow() && !p.text().isBlank() && !FontFace.needsShaping(p.text()) && !BidiRuns.needed(p.text())) {
                Path2D outline = outline(p, x, pad + p.rise());
                if (!outline.getBounds2D().isEmpty()) {
                    float d = 0.75f + 0.02f * p.size();
                    canvas.draw(AffineTransform.getTranslateInstance(d, d).createTransformedShape(outline),
                            Fill.solid(shadow), null);
                }
            }
            x += p.advance();
        }
    }

    private static Path2D outline(Piece p, float x, float baseline) {
        FontFace face = p.face();
        float scale = p.size() / face.unitsPerEm();
        float natural = 0;
        for (int i = 0; i < p.text().length(); ) {
            int cp = p.text().codePointAt(i);
            natural += face.advance(cp, p.size());
            i += Character.charCount(cp);
        }
        float h = natural > 0 && p.advance() > 0 ? p.advance() / natural : 1;
        Path2D out = new Path2D.Float();
        float pen = x;
        for (int i = 0; i < p.text().length(); ) {
            int cp = p.text().codePointAt(i);
            int glyph = face.covers(cp) ? face.glyph(cp) : 0;
            Shape g = glyph > 0 ? face.glyphOutline(glyph) : null;
            if (g != null) {
                out.append(new AffineTransform(scale * h, 0, 0, scale, pen, baseline).createTransformedShape(g), false);
            }
            pen += face.advance(cp, p.size()) * h;
            i += Character.charCount(cp);
        }
        return out;
    }

    private void links(PdfCanvas canvas, List<Piece> pieces, float pad, float height) {
        float x = 0;
        List<LinkLocator.Pending> out = null;
        for (Piece p : pieces) {
            if (p.link() != null && p.advance() > 0 && pending.size() < MAX_LINKS) {
                if (out == null) {
                    out = new ArrayList<>();
                }
                float baseline = pad + p.rise();
                out.add(new LinkLocator.Pending(new Rectangle2D.Float(x, height - baseline - 0.25f * p.size(),
                        p.advance(), 1.15f * p.size()), p.link()));
            }
            x += p.advance();
        }
        if (out != null) {
            pending.put(canvas.form().getCOSObject(), out);
        }
    }

    // Right-to-left runs in visual order, each shaped with the face that covers it
    private List<Object> shaped(String text, FontFace primary) {
        List<Object> out = new ArrayList<>();
        for (BidiRuns.Run run : BidiRuns.visual(BidiRuns.logical(text, null))) {
            List<FontRun> runs = new ArrayList<>(job.fonts().runs(run.of(text), primary));
            if (run.rightToLeft()) {
                Collections.reverse(runs);
            }
            for (FontRun r : runs) {
                boolean shape = run.rightToLeft() || FontFace.needsShaping(r.text());
                if (shape && r.face().shapeable()) {
                    out.add(r.face().shape(r.text(), run.rightToLeft()));
                } else {
                    out.add(run.rightToLeft() ? new StringBuilder(r.text()).reverse().toString() : r.text());
                }
            }
        }
        return out;
    }

    @Override
    public FontMetrics getFontMetrics(Font f, IFontTextDrawerEnv env) {
        return env.getCalculationGraphics().getFontMetrics(f);
    }

    private FontFace face(Font font) {
        String name = font.getName();
        String family = families.getOrDefault(name.toLowerCase(Locale.ROOT), name);
        String key = family + '\u0000' + font.isBold() + font.isItalic();
        return faces.computeIfAbsent(key, k -> job.fonts().find(family, font.isBold(), font.isItalic()));
    }
}
