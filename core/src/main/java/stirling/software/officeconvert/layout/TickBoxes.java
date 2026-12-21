package stirling.software.officeconvert.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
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

    private static final float SLACK = 0.01f;

    private static final int MAX_RULES = 4000;

    private static final long MAX_WORK = 20_000_000L;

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
        Integer[] hByPos = byPos(hs);
        Integer[] vByPos = byPos(vs);
        int words = 0;
        for (Line seg : segments) {
            words += seg.words.size();
        }
        long checkCost = (long) rules.size() + words + fills.size() + 1;
        long work = 0;
        Set<Rule> used = new HashSet<>();
        for (int i = 0; i < hs.size(); i++) {
            Polls.check(i);
            Rule top = hs.get(i);
            for (int j : within(hs, hByPos, top.pos() + MIN_SIDE - SLACK, top.pos() + MAX_SIDE + SLACK)) {
                if (++work > MAX_WORK) {
                    return new ArrayList<>();
                }
                Rule bottom = hs.get(j);
                float h = bottom.pos() - top.pos();
                if (j == i || h < MIN_SIDE || h > MAX_SIDE || !near(top.start(), bottom.start()) || !near(top.end(), bottom.end())) {
                    continue;
                }
                float w = top.length();
                if (w < MIN_SIDE || w > MAX_SIDE || Math.max(w, h) > MAX_ASPECT * Math.min(w, h)) {
                    continue;
                }
                Rule left = side(vs, vByPos, top.start(), top.pos(), bottom.pos());
                Rule right = side(vs, vByPos, top.end(), top.pos(), bottom.pos());
                if (left == null || right == null || left == right || used.contains(top)) {
                    continue;
                }
                work += checkCost;
                if (work > MAX_WORK) {
                    return new ArrayList<>();
                }
                List<Rule> box = List.of(top, bottom, left, right);
                Box area = new Box(left.pos(), top.pos(), right.pos(), bottom.pos());
                if (!holdsText(area, segments) && !filled(area, fills) && alone(box, area, rules)) {
                    used.addAll(box);
                    found.add(new Tick(area, box));
                }
            }
        }
        return found;
    }

    private static Integer[] byPos(List<Rule> rs) {
        Integer[] order = new Integer[rs.size()];
        for (int k = 0; k < order.length; k++) {
            order[k] = k;
        }
        Arrays.sort(order, Comparator.comparingDouble(k -> rs.get(k).pos()));
        return order;
    }

    private static int[] within(List<Rule> rs, Integer[] byPos, float lo, float hi) {
        int a = 0;
        int b = byPos.length;
        while (a < b) {
            int m = (a + b) >>> 1;
            if (rs.get(byPos[m]).pos() < lo) {
                a = m + 1;
            } else {
                b = m;
            }
        }
        int end = a;
        while (end < byPos.length && rs.get(byPos[end]).pos() <= hi) {
            end++;
        }
        int[] picked = new int[end - a];
        for (int k = a; k < end; k++) {
            picked[k - a] = byPos[k];
        }
        Arrays.sort(picked);
        return picked;
    }

    static boolean uniform(Tick t) {
        Rule first = t.sides().getFirst();
        for (Rule r : t.sides()) {
            if (r.rgb() != first.rgb() || Math.abs(r.thickness() - first.thickness()) > 0.01f) {
                return false;
            }
        }
        return true;
    }

    static List<Rule> without(List<Rule> rules, List<Tick> ticks) {
        if (ticks.isEmpty()) {
            return rules;
        }
        Set<Rule> drop = new HashSet<>();
        for (Tick t : ticks) {
            drop.addAll(t.sides());
        }
        List<Rule> kept = new ArrayList<>(rules.size());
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

    private static Rule side(List<Rule> vs, Integer[] byPos, float pos, float top, float bottom) {
        for (int k : within(vs, byPos, pos - CORNER - SLACK, pos + CORNER + SLACK)) {
            Rule v = vs.get(k);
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
        boolean[] sides = new boolean[4];
        int touched = 0;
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
            int side = (r.horizontal() ? 0 : 2) + (r.pos() <= lo + TOUCH ? 0 : 1);
            if (!sides[side]) {
                sides[side] = true;
                if (++touched > 1) {
                    return false;
                }
            }
        }
        return true;
    }
}
