package stirling.software.officeconvert.slides;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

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
    @Timeout(10)
    void aPageOfUnderlinesIsMatchedWithoutComparingEveryPair() {
        int rows = 300;
        List<Glyph> glyphs = new ArrayList<>();
        List<Mark> marks = new ArrayList<>();
        Set<Integer> orders = new HashSet<>();
        for (int r = 0; r < rows; r++) {
            float baseline = 20f + r * 12f;
            for (int i = 0; i < 1000; i++) {
                Glyph g = new Glyph("a", i * 6f, 6f, baseline, 10f, 7.2f, 2.1f, null, 0, i, 2.8f, false, false);
                g.underline = true;
                glyphs.add(g);
            }
            for (int i = 0; i < 100; i++) {
                Box b = new Box(i * 60f, baseline + 1.1f, i * 60f + 60f, baseline + 1.9f);
                orders.add(marks.size());
                marks.add(new Mark(Kind.FILL, b, marks.size(), 1f, true, Outline.RECT, 0f, 0, false, 0, null, null, null, b));
            }
        }
        assertEquals(orders, HairlineRules.underText(marks, glyphs));
    }

    @Test
    void aFillWellAboveTheBaselineIsNotTheUnderline() {
        assertEquals(Set.of(), HairlineRules.underText(List.of(fill(1, BASE - 7f)), underlined()));
    }
}
