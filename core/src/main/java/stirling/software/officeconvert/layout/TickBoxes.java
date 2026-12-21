package stirling.software.officeconvert.layout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import stirling.software.officeconvert.extract.PageGraphics.Fill;
import stirling.software.officeconvert.extract.PageGraphics.Rule;

final class TickBoxes {

    private static final float MIN_SIDE = 4f;

    private static final float MAX_SIDE = 20f;

    private static final float MAX_ASPECT = 2f;

    private static final float CORNER = 0.75f;

    private static final float TOUCH = 0.5f;

    private static final int MAX_RULES = 4000;

    private static final float FILLED = 0.25f;

    private static final int PAPER = 240;

    private TickBoxes() {}

    record Tick(Box box, List<Rule> sides) {}

    static List<Tick> find(List<Rule> rules, List<Fill> fills, List<Line> segments) {
        List<Tick> found = new ArrayList<>();
        if (rules.size() > MAX_RULES) {
            return found;
        }
        List<Rule> hs = new ArrayList<>();
        List<Rule> vs = new ArrayList<>();
        for (Rule r : rules) {
            if (r.length() >= MIN_SIDE - 2 * CORNER && r.length() <= MAX_SIDE + 2 * CORNER) {
                (r.horizontal() ? hs : vs).add(r);
            }
        }
        Set<Rule> used = new HashSet<>();
        for (int i = 0; i < hs.size(); i++) {
            Rule top = hs.get(i);
            for (int j = 0; j < hs.size(); j++) {
                Rule bottom = hs.get(j);
                float h = bottom.pos() - top.pos();
                if (j == i || h < MIN_SIDE || h > MAX_SIDE || !near(top.start(), bottom.start()) || !near(top.end(), bottom.end())) {
                    continue;
                }
                float w = top.length();
                if (w < MIN_SIDE || w > MAX_SIDE || Math.max(w, h) > MAX_ASPECT * Math.min(w, h)) {
                    continue;
                }
                Rule left = side(vs, top.start(), top.pos(), bottom.pos());
                Rule right = side(vs, top.end(), top.pos(), bottom.pos());
                if (left == null || right == null || left == right) {
                    continue;
                }
                List<Rule> box = List.of(top, bottom, left, right);
                Box area = new Box(left.pos(), top.pos(), right.pos(), bottom.pos());
                if (!used.contains(top) && !holdsText(area, segments) && !filled(area, fills) && alone(box, area, rules)) {
                    used.addAll(box);
                    found.add(new Tick(area, box));
                }
            }
        }
        return found;
    }

    static List<Rule> without(List<Rule> rules, List<Tick> ticks) {
        if (ticks.isEmpty()) {
            return rules;
        }
        Set<Rule> drop = new HashSet<>();
        for (Tick t : ticks) {
            drop.addAll(t.sides());
        }
        List<Rule> kept = new ArrayList<>(rules.size() - drop.size());
        for (Rule r : rules) {
            if (!drop.contains(r)) {
                kept.add(r);
            }
        }
        return kept;
    }

    private static boolean near(float a, float b) {
        return Math.abs(a - b) <= CORNER;
    }

    private static Rule side(List<Rule> vs, float pos, float top, float bottom) {
        for (Rule v : vs) {
            if (near(v.pos(), pos) && near(v.start(), top) && near(v.end(), bottom)) {
                return v;
            }
        }
        return null;
    }

    private static boolean filled(Box area, List<Fill> fills) {
        for (Fill f : fills) {
            if (!paper(f.rgb()) && Regions.of(f).overlapArea(area) >= FILLED * area.area()) {
                return true;
            }
        }
        return false;
    }

    private static boolean paper(int rgb) {
        return rgb >= 0 && ((rgb >> 16) & 0xFF) >= PAPER && ((rgb >> 8) & 0xFF) >= PAPER && (rgb & 0xFF) >= PAPER;
    }

    private static boolean holdsText(Box area, List<Line> segments) {
        for (Line seg : segments) {
            for (Word w : seg.words) {
                if (area.contains(Regions.wordX(w), Regions.wordY(seg))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean alone(List<Rule> box, Box area, List<Rule> rules) {
        for (Rule r : rules) {
            if (box.contains(r)) {
                continue;
            }
            float lo = r.horizontal() ? area.top() : area.x();
            float hi = r.horizontal() ? area.bottom() : area.right();
            float from = r.horizontal() ? area.x() : area.top();
            float to = r.horizontal() ? area.right() : area.bottom();
            if (r.pos() < lo - TOUCH || r.pos() > hi + TOUCH || r.end() < from - TOUCH || r.start() > to + TOUCH) {
                continue;
            }
            boolean onSide = r.pos() <= lo + TOUCH || r.pos() >= hi - TOUCH;
            if (!onSide || r.start() > from + TOUCH || r.end() < to - TOUCH) {
                return false;
            }
        }
        return true;
    }
}
