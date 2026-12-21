package stirling.software.officeconvert.slides;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import stirling.software.officeconvert.extract.Glyph;
import stirling.software.officeconvert.layout.Box;
import stirling.software.officeconvert.slides.PaintOrder.Kind;
import stirling.software.officeconvert.slides.PaintOrder.Mark;
import stirling.software.officeconvert.slides.PaintOrder.Outline;

class HairlineUnderTextTest {

    private static final float BASE = 100f;

    private static List<Glyph> underlined() {
        List<Glyph> glyphs = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Glyph g = new Glyph("a", 50f + i * 6f, 6f, BASE, 10f, 7.2f, 2.1f, null, 0, i, 2.8f, false, false);
            g.underline = true;
            glyphs.add(g);
        }
        return glyphs;
    }

    private static Mark fill(int order, float centreY) {
        Box b = new Box(52f, centreY - 0.4f, 72f, centreY + 0.4f);
        return new Mark(Kind.FILL, b, order, 1f, true, Outline.RECT, 0f, 0, false, 0xFF0000, null, null, null, b);
    }

    @Test
    void theFillUnderTheTextIsTheUnderline() {
        assertEquals(Set.of(1), HairlineRules.underText(List.of(fill(1, BASE + 1.5f)), underlined()));
    }

    @Test
    void aFillWellAboveTheBaselineIsNotTheUnderline() {
        assertEquals(Set.of(), HairlineRules.underText(List.of(fill(1, BASE - 7f)), underlined()));
    }
}
