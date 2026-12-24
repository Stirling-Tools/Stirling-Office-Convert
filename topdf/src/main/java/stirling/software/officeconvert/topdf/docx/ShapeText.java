package stirling.software.officeconvert.topdf.docx;

import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.util.List;

import stirling.software.officeconvert.topdf.font.FontFace;
import stirling.software.officeconvert.topdf.font.FontMetrics;
import stirling.software.officeconvert.topdf.font.GlyphRun;
import stirling.software.officeconvert.topdf.pdf.TextStyle;

final class ShapeText {

    private static final float SIZE = 100;

    private ShapeText() {}

    // Classic WordArt (a VML text path, as in Word's watermarks) is set at the shape's height as its em size and its
    // advance is stretched to the shape's width, the baseline where the font's Windows ascent puts it
    static void wordArt(Drawing.WordArt a, float x, float y, float w, float h, List<Op> ops, Ctx ctx) {
        if (w <= 0 || h <= 0 || a.text().isEmpty()) {
            return;
        }
        FontFace face = ctx.fonts.face(a.family(), a.bold(), a.italic());
        float advance = face.width(a.text(), SIZE);
        if (advance <= 0) {
            return;
        }
        FontMetrics m = face.metrics();
        float em = Math.max(1, m.unitsPerEm());
        int cell = m.winAscent() + m.winDescent();
        float ascent = cell > 0 ? (float) m.winAscent() / cell : 0.8f;
        float[] first = face.inkBounds(a.text().codePointAt(0));
        float lead = first == null ? 0 : first[0] * SIZE / em;
        AffineTransform t = new AffineTransform();
        t.translate(x, y + h * ascent);
        t.scale(w / advance, h / SIZE);
        t.translate(-lead, 0);
        if (a.fill() != null) {
            TextStyle style = TextStyle.of(face, SIZE).color(a.fill());
            ops.add(new Op.Group(0, 0, t, null, List.of(new Op.Text(0, 0, a.text(), style))));
        }
        if (a.outline() != null) {
            ops.add(new Op.Path(t.createTransformedShape(outline(face, a.text(), ctx)), null, a.outline()));
        }
    }

    // Split and shaped the way Painter.text draws the fill, so right-to-left and joined scripts line up with it
    private static Path2D outline(FontFace face, String text, Ctx ctx) {
        Path2D out = new Path2D.Float();
        float pen = 0;
        for (Painter.Piece p : Painter.pieces(text, face, ctx.fonts::fallback)) {
            FontFace f = p.face();
            float scale = SIZE / Math.max(1, f.metrics().unitsPerEm());
            float skew = f.syntheticItalic() ? 0.2126f * scale : 0;
            if (p.shaped()) {
                GlyphRun run = f.shape(p.text(), p.rightToLeft());
                for (int g = 0; g < run.size(); g++) {
                    Shape glyph = run.glyph(g) > 0 ? f.glyphOutline(run.glyph(g)) : null;
                    if (glyph != null) {
                        out.append(new AffineTransform(scale * run.stretch(), 0, -skew, scale, pen + run.x(g) * scale,
                                run.y(g) * scale).createTransformedShape(glyph), false);
                    }
                }
                pen += run.width(SIZE);
                continue;
            }
            String piece = p.text();
            for (int i = 0; i < piece.length(); ) {
                int cp = piece.codePointAt(i);
                i += Character.charCount(cp);
                int glyph = f.covers(cp) ? f.glyph(cp) : 0;
                Shape g = glyph > 0 ? f.glyphOutline(glyph) : null;
                if (g != null) {
                    out.append(new AffineTransform(scale * f.glyphScale(cp), 0, -skew, scale, pen, 0)
                            .createTransformedShape(g), false);
                }
                pen += f.advance(cp, SIZE);
            }
        }
        return out;
    }
}
