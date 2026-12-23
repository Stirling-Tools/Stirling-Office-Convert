package stirling.software.officeconvert.layout;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import stirling.software.officeconvert.extract.PageGraphics.Rule;

class TickBoxesWorkTest {

    @Test
    void manyStackedSidesWithNoUprightsFinishQuickly() {
        List<Rule> rules = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            rules.add(new Rule(true, 100f, 50f, 60f, 0.5f, 0));
            rules.add(new Rule(true, 110f, 50f, 60f, 0.5f, 0));
        }
        for (int i = 0; i < 1999; i++) {
            rules.add(new Rule(false, 200f, 100f, 110f, 0.5f, 0));
        }
        assertTimeoutPreemptively(Duration.ofSeconds(3),
                () -> assertTrue(TickBoxes.find(rules, List.of(), List.of()).isEmpty()));
    }

    @Test
    void manyStackedBoxesThatAreNotAloneFinishQuickly() {
        List<Rule> rules = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            rules.add(new Rule(true, 100f, 50f, 60f, 0.5f, 0));
            rules.add(new Rule(true, 110f, 50f, 60f, 0.5f, 0));
        }
        rules.add(new Rule(false, 50f, 100f, 110f, 0.5f, 0));
        rules.add(new Rule(false, 60f, 100f, 110f, 0.5f, 0));
        rules.add(new Rule(false, 55f, 102f, 108f, 0.5f, 0));
        assertTimeoutPreemptively(Duration.ofSeconds(3),
                () -> assertTrue(TickBoxes.find(rules, List.of(), List.of()).isEmpty()));
    }

    @Test
    void anOrdinaryTickBoxIsStillFound() {
        List<Rule> rules = List.of(
                new Rule(true, 100f, 50f, 60f, 0.5f, 0),
                new Rule(true, 110f, 50f, 60f, 0.5f, 0),
                new Rule(false, 50f, 100f, 110f, 0.5f, 0),
                new Rule(false, 60f, 100f, 110f, 0.5f, 0));
        assertTrue(TickBoxes.find(rules, List.of(), List.of()).size() == 1);
    }

    @Test
    void aBoxWithARuleRunningAlongOneSideIsStillFound() {
        List<Rule> rules = List.of(
                new Rule(true, 100f, 50f, 60f, 0.5f, 0),
                new Rule(true, 110f, 50f, 60f, 0.5f, 0),
                new Rule(false, 50f, 100f, 110f, 0.5f, 0),
                new Rule(false, 60f, 100f, 110f, 0.5f, 0),
                new Rule(true, 110f, 20f, 300f, 0.5f, 0));
        assertTrue(TickBoxes.find(rules, List.of(), List.of()).size() == 1);
    }

    @Test
    void aBoxWithRulesRunningAlongTwoSidesIsNotATickBox() {
        List<Rule> rules = List.of(
                new Rule(true, 100f, 50f, 60f, 0.5f, 0),
                new Rule(true, 110f, 50f, 60f, 0.5f, 0),
                new Rule(false, 50f, 100f, 110f, 0.5f, 0),
                new Rule(false, 60f, 100f, 110f, 0.5f, 0),
                new Rule(true, 100f, 20f, 300f, 0.5f, 0),
                new Rule(true, 110f, 20f, 300f, 0.5f, 0));
        assertTrue(TickBoxes.find(rules, List.of(), List.of()).isEmpty());
    }
}
