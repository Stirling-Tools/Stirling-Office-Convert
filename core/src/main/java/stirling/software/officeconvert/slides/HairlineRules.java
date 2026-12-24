package stirling.software.officeconvert.slides;

import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import stirling.software.officeconvert.extract.Glyph;
import stirling.software.officeconvert.layout.Box;
import stirling.software.officeconvert.slides.PaintOrder.Kind;
import stirling.software.officeconvert.slides.PaintOrder.Mark;

final class HairlineRules {

    private static final float MAX_WEIGHT = 1f;

    private static final float MIN_LENGTH = 4f;

    private static final float TOUCH = 0.1f;

    private static final float SAME_EDGE = 0.05f;

    private static final float BELOW_TEXT = 0.35f;

    private static final float PAST_TEXT = 1.2f;

    private static final float UNDER_ABOVE = 0.06f;

    private static final float STRIKE_LOW = 0.12f;

    private static final float STRIKE_HIGH = 0.5f;

    private static final float BEFORE_TEXT = 0.8f;

    private static final int MAX_BETWEEN = 2000;

    private HairlineRules() {}

    record Found(List<Art.Piece> pieces, Set<Integer> orders) {}

    private record Thin(Mark mark, Box box) {}

    static Set<Integer> underText(List<Mark> marks, Collection<Glyph> glyphs) {
        // Rows by baseline, each sorted by x, so a page of rules does not compare every rule with every glyph.
        TreeMap<Float, List<Glyph>> decorated = new TreeMap<>();
        float up = 0;
        float down = 0;
        float widest = 0;
        for (Glyph g : glyphs) {
            if (g.underline || g.strike) {
                decorated.computeIfAbsent(g.baseline, k -> new ArrayList<>()).add(g);
                up = Math.max(up, STRIKE_HIGH * g.size);
                down = Math.max(down, g.bottom() - g.baseline + BELOW_TEXT * g.size);
                widest = Math.max(widest, g.right() - g.x);
            }
        }
        decorated.values().forEach(row -> row.sort(Comparator.comparingDouble(g -> g.x)));
        Set<Integer> out = new HashSet<>();
        if (decorated.isEmpty()) {
            return out;
        }
        for (Mark m : marks) {
            Box b = m.box();
            if (!plainFill(m) || Math.min(b.width(), b.height()) > MAX_WEIGHT || b.height() > b.width()) {
                continue;
            }
            float left = Float.MAX_VALUE;
            float right = -Float.MAX_VALUE;
            float size = 0;
            for (Glyph g : near(decorated, b, up, down, widest)) {
                float overlap = Math.min(g.right(), b.right()) - Math.max(g.x, b.x());
                float below = b.centreY() - g.baseline;
                boolean under = g.underline && below >= -UNDER_ABOVE * g.size
                        && b.centreY() <= g.bottom() + BELOW_TEXT * g.size;
                boolean strike = g.strike && -below >= STRIKE_LOW * g.size && -below <= STRIKE_HIGH * g.size;
                if (overlap >= g.width * 0.5f && (under || strike)) {
                    left = Math.min(left, g.x);
                    right = Math.max(right, g.right());
                    size = Math.max(size, g.size);
                }
            }
            if (size > 0 && b.width() <= right - left + PAST_TEXT * size && b.x() >= left - BEFORE_TEXT * size) {
                out.add(m.order());
            }
        }
        return out;
    }

    private static List<Glyph> near(TreeMap<Float, List<Glyph>> rows, Box b, float up, float down, float widest) {
        List<Glyph> out = new ArrayList<>();
        for (List<Glyph> row : rows.subMap(b.centreY() - down - SAME_EDGE, true, b.centreY() + up + SAME_EDGE, true)
                .values()) {
            int lo = 0;
            int hi = row.size();
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (row.get(mid).x < b.x() - widest) {
                    lo = mid + 1;
                } else {
                    hi = mid;
                }
            }
            for (int i = lo; i < row.size() && row.get(i).x <= b.right(); i++) {
                out.add(row.get(i));
            }
        }
        return out;
    }

    static Found find(List<Mark> marks, Set<Integer> represented, Set<Integer> underText) {
        List<Thin> thin = new ArrayList<>();
        Map<Integer, Integer> rgbs = new HashMap<>();
        for (Mark m : marks) {
            Box b = painted(m);
            if (b != null) {
                rgbs.put(m.order(), m.rgb());
                if (!represented.contains(m.order()) && !underText.contains(m.order())) {
                    thin.add(new Thin(m, b));
                }
            }
        }
        List<Art.Piece> pieces = new ArrayList<>();
        Set<Integer> orders = new HashSet<>();
        if (thin.isEmpty()) {
            return new Found(pieces, orders);
        }
        join(marks, rgbs, thin, true, pieces, orders);
        join(marks, rgbs, thin, false, pieces, orders);
        return new Found(pieces, orders);
    }

    private static boolean plainFill(Mark m) {
        return m.kind() == Kind.FILL && m.outline() == PaintOrder.Outline.RECT && m.rgb() >= 0 && m.opaque()
                && !m.blended() && m.gradient() == null;
    }

    private static Box painted(Mark m) {
        if (!plainFill(m)) {
            return null;
        }
        Box b;
        if (m.shape() != null) {
            Area area = new Area(m.shape());
            if (!area.isRectangular()) {
                return null;
            }
            Rectangle2D r = area.getBounds2D();
            b = new Box((float) r.getMinX(), (float) r.getMinY(), (float) r.getMaxX(), (float) r.getMaxY());
        } else if (m.exact() != null) {
            b = m.exact();
        } else {
            return null;
        }
        return Math.min(b.width(), b.height()) <= MAX_WEIGHT && Math.max(b.width(), b.height()) > 0 ? b : null;
    }

    private static void join(List<Mark> marks, Map<Integer, Integer> rgbs, List<Thin> thin, boolean horizontal,
            List<Art.Piece> pieces, Set<Integer> orders) {
        Map<String, List<Thin>> rows = new LinkedHashMap<>();
        for (Thin t : thin) {
            Mark m = t.mark();
            Box b = t.box();
            if (horizontal ? b.width() < b.height() : b.height() < b.width()) {
                continue;
            }
            float a = horizontal ? b.top() : b.x();
            float z = horizontal ? b.bottom() : b.right();
            rows.computeIfAbsent(m.rgb() + ":" + Math.round(a / SAME_EDGE) + ":" + Math.round(z / SAME_EDGE),
                    k -> new ArrayList<>()).add(t);
        }
        for (List<Thin> row : rows.values()) {
            row.sort(Comparator.comparingDouble(t -> horizontal ? t.box().x() : t.box().top()));
            List<Thin> chain = new ArrayList<>();
            float end = Float.NEGATIVE_INFINITY;
            Box span = null;
            int low = Integer.MAX_VALUE;
            int high = -1;
            for (Thin t : row) {
                Box b = t.box();
                int o = t.mark().order();
                float start = horizontal ? b.x() : b.top();
                Box grown = span == null ? b : span.union(b);
                if (!chain.isEmpty() && (start > end + TOUCH
                        || covered(marks, rgbs, t.mark().rgb(), grown, Math.min(low, o), Math.max(high, o)))) {
                    emit(chain, horizontal, pieces, orders);
                    chain = new ArrayList<>();
                    end = Float.NEGATIVE_INFINITY;
                    grown = b;
                    low = Integer.MAX_VALUE;
                    high = -1;
                }
                chain.add(t);
                span = grown;
                low = Math.min(low, o);
                high = Math.max(high, o);
                end = Math.max(end, horizontal ? b.right() : b.bottom());
            }
            emit(chain, horizontal, pieces, orders);
        }
    }

    private static boolean covered(List<Mark> marks, Map<Integer, Integer> rgbs, int rgb, Box span, int low, int high) {
        if (high - low <= 1) {
            return false;
        }
        int i = first(marks, low + 1);
        int seen = 0;
        for (; i < marks.size(); i++) {
            Mark m = marks.get(i);
            if (m.order() >= high) {
                return false;
            }
            if (++seen > MAX_BETWEEN) {
                return true;
            }
            Integer same = rgbs.get(m.order());
            if (same != null && same == rgb) {
                continue;
            }
            Box b = m.box();
            if (b.x() < span.right() && span.x() < b.right() && b.top() < span.bottom() && span.top() < b.bottom()) {
                return true;
            }
        }
        return false;
    }

    private static int first(List<Mark> marks, int order) {
        int lo = 0;
        int hi = marks.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (marks.get(mid).order() < order) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    private static void emit(List<Thin> chain, boolean horizontal, List<Art.Piece> pieces, Set<Integer> orders) {
        Box span = null;
        boolean ruled = false;
        int order = -1;
        for (Thin t : chain) {
            Mark m = t.mark();
            Box b = t.box();
            span = span == null ? b : span.union(b);
            float along = horizontal ? b.width() : b.height();
            float across = horizontal ? b.height() : b.width();
            ruled |= along >= MIN_LENGTH * across;
            order = Math.max(order, m.order());
        }
        if (span == null || !ruled) {
            return;
        }
        float weight = horizontal ? span.height() : span.width();
        float length = horizontal ? span.width() : span.height();
        if (weight <= 0 || length < MIN_LENGTH * weight) {
            return;
        }
        float w = weight;
        LineShape line = horizontal
                ? new LineShape(span.x(), span.centreY(), span.right(), span.centreY(), chain.getFirst().mark().rgb(), w, 0)
                : new LineShape(span.centreX(), span.top(), span.centreX(), span.bottom(), chain.getFirst().mark().rgb(), w, 0);
        pieces.add(new Art.Piece(line, order));
        for (Thin t : chain) {
            orders.add(t.mark().order());
        }
    }
}
