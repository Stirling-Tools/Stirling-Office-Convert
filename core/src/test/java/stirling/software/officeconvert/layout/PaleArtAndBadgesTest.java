package stirling.software.officeconvert.layout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import stirling.software.officeconvert.extract.FontInfo;
import stirling.software.officeconvert.extract.Glyph;
import stirling.software.officeconvert.extract.PageGraphics.Fill;
import stirling.software.officeconvert.extract.PageGraphics.Rule;

class PaleArtAndBadgesTest {

    private static final FontInfo FONT = new FontInfo("Arial", false, false, false, false, false, "ArialMT", false);
    private static final Box ART = new Box(100, 100, 300, 300);
    private static final List<Fill> PALE_FILL = List.of(new Fill(120, 120, 280, 280, 0xE6E8EA));

    @Test
    void paleFillsAloneArePaleArt() {
        assertTrue(PageAnalyzer.paleArt(ART, List.of(), PALE_FILL, List.of()));
    }

    @Test
    void aDarkRuleInsideTheArtIsNotPale() {
        List<Rule> rules = List.of(new Rule(true, 200, 130, 270, 1f, 0x202020));
        assertFalse(PageAnalyzer.paleArt(ART, List.of(), PALE_FILL, rules));
    }

    @Test
    void aLightRuleInsideTheArtStaysPale() {
        List<Rule> rules = List.of(new Rule(true, 200, 130, 270, 1f, 0xE0E0E0));
        assertTrue(PageAnalyzer.paleArt(ART, List.of(), PALE_FILL, rules));
    }

    @Test
    void aWordReachingPastABadgeKeepsAllItsLetters() {
        Line line = LineGroups.fromWords(List.of(word("Overflowing", 645, 100)));
        Box badge = new Box(660, 88, 680, 104);
        List<Line> kept = PageAnalyzer.offBadges(List.of(line), List.of(badge));
        assertEquals(1, kept.size());
        assertEquals("Overflowing", kept.getFirst().text());
    }

    @Test
    void aNumberWhollyInsideABadgeIsLeftToThePicture() {
        Line line = LineGroups.fromWords(List.of(word("7", 666, 100)));
        Box badge = new Box(660, 88, 680, 104);
        assertTrue(PageAnalyzer.offBadges(List.of(line), List.of(badge)).isEmpty());
    }

    private static Word word(String text, float x, float baseline) {
        List<Glyph> glyphs = new ArrayList<>();
        for (int i = 0; i < text.length(); i++) {
            glyphs.add(new Glyph(String.valueOf(text.charAt(i)), x + i * 5, 5, baseline, 10, 7.5f, 2.5f, FONT, 0, i, 3,
                    false, false));
        }
        return new Word(glyphs);
    }
}
