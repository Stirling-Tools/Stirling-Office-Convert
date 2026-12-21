package stirling.software.officeconvert.layout;

import java.util.List;

final class Backdrops {

    private static final float CUT_SHARE = 0.15f;

    private Backdrops() {}

    static boolean isBackdrop(Box figure, List<Line> segments) {
        return crossings(figure, segments, false).lines() >= 2;
    }

    static boolean isDrawnBackdrop(Box figure, List<Line> segments) {
        Crossings c = crossings(figure, segments, true);
        return c.lines() >= 2 || c.cut() && c.inside() == 0;
    }

    private record Crossings(int lines, int inside, boolean cut) {}

    private static Crossings crossings(Box figure, List<Line> segments, boolean countCutWords) {
        int crossing = 0;
        int insideAll = 0;
        boolean anyCut = false;
        for (Line seg : segments) {
            int inside = 0;
            boolean cut = false;
            for (Word w : seg.words) {
                if (figure.contains(Regions.wordX(w), Regions.wordY(seg))) {
                    inside++;
                } else if (countCutWords && cutByEdge(figure, w, seg)) {
                    cut = true;
                }
            }
            insideAll += inside;
            anyCut |= cut;
            if (inside > 0 && inside < seg.words.size() || cut) {
                crossing++;
            }
        }
        return new Crossings(crossing, insideAll, anyCut);
    }

    private static boolean cutByEdge(Box figure, Word w, Line seg) {
        float y = Regions.wordY(seg);
        if (y < figure.top() || y > figure.bottom() || w.width() <= 0) {
            return false;
        }
        float overlap = Math.min(w.right, figure.right()) - Math.max(w.x, figure.x());
        return overlap > CUT_SHARE * w.width();
    }
}
