package stirling.software.officeconvert.slides;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import stirling.software.officeconvert.layout.Box;
import stirling.software.officeconvert.slides.PaintOrder.Kind;
import stirling.software.officeconvert.slides.PaintOrder.Mark;

final class HairlineRules {

    private static final float MAX_WEIGHT = 1f;

    private static final float MIN_LENGTH = 4f;

    private static final float TOUCH = 0.1f;

    private static final float SAME_EDGE = 0.05f;

    private HairlineRules() {}

    record Found(List<Art.Piece> pieces, Set<Integer> orders) {}

    static Found find(List<Mark> marks, Set<Integer> represented) {
        List<Mark> thin = new ArrayList<>();
        for (Mark m : marks) {
            if (candidate(m) && !represented.contains(m.order())) {
                thin.add(m);
            }
        }
        List<Art.Piece> pieces = new ArrayList<>();
        Set<Integer> orders = new HashSet<>();
        if (thin.isEmpty()) {
            return new Found(pieces, orders);
        }
        join(thin, true, pieces, orders);
        join(thin, false, pieces, orders);
        return new Found(pieces, orders);
    }

    private static boolean candidate(Mark m) {
        if (m.kind() != Kind.FILL || m.outline() != PaintOrder.Outline.RECT || m.rgb() < 0 || !m.opaque() || m.blended()
                || m.gradient() != null) {
            return false;
        }
        Box b = m.box();
        return Math.min(b.width(), b.height()) <= MAX_WEIGHT && Math.max(b.width(), b.height()) > 0;
    }

    private static void join(List<Mark> thin, boolean horizontal, List<Art.Piece> pieces, Set<Integer> orders) {
        Map<String, List<Mark>> rows = new LinkedHashMap<>();
        for (Mark m : thin) {
            Box b = m.box();
            if (horizontal ? b.width() < b.height() : b.height() < b.width()) {
                continue;
            }
            float a = horizontal ? b.top() : b.x();
            float z = horizontal ? b.bottom() : b.right();
            rows.computeIfAbsent(m.rgb() + ":" + Math.round(a / SAME_EDGE) + ":" + Math.round(z / SAME_EDGE),
                    k -> new ArrayList<>()).add(m);
        }
        for (List<Mark> row : rows.values()) {
            row.sort(Comparator.comparingDouble(m -> horizontal ? m.box().x() : m.box().top()));
            List<Mark> chain = new ArrayList<>();
            float end = Float.NEGATIVE_INFINITY;
            for (Mark m : row) {
                Box b = m.box();
                float start = horizontal ? b.x() : b.top();
                if (!chain.isEmpty() && start > end + TOUCH) {
                    emit(chain, horizontal, pieces, orders);
                    chain = new ArrayList<>();
                    end = Float.NEGATIVE_INFINITY;
                }
                chain.add(m);
                end = Math.max(end, horizontal ? b.right() : b.bottom());
            }
            emit(chain, horizontal, pieces, orders);
        }
    }

    private static void emit(List<Mark> chain, boolean horizontal, List<Art.Piece> pieces, Set<Integer> orders) {
        Box span = null;
        boolean ruled = false;
        int order = -1;
        for (Mark m : chain) {
            Box b = m.box();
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
        if (length < MIN_LENGTH * weight) {
            return;
        }
        float w = Math.max(0.25f, weight);
        LineShape line = horizontal
                ? new LineShape(span.x(), span.centreY(), span.right(), span.centreY(), chain.getFirst().rgb(), w, 0)
                : new LineShape(span.centreX(), span.top(), span.centreX(), span.bottom(), chain.getFirst().rgb(), w, 0);
        pieces.add(new Art.Piece(line, order));
        for (Mark m : chain) {
            orders.add(m.order());
        }
    }
}
