package stirling.software.officeconvert.topdf.font;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.LineMetrics;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class AwtLayout {

    private static final String[] SANS = {"Liberation Sans", "DejaVu Sans", "DejaVu Sans Condensed", "Carlito",
        "FreeSans", "Noto Sans"};

    private static final String[] SERIF = {"Liberation Serif", "DejaVu Serif", "DejaVu Serif Condensed", "Caladea",
        "FreeSerif"};

    private static final float FAR = 0.10f;

    private static final float TALL = 0.10f;

    private static final FontRenderContext FRC = new FontRenderContext(null, true, true);

    private static final Map<String, float[]> METRICS = new ConcurrentHashMap<>();

    private AwtLayout() {}

    public static String family(String requested, FontFace face) {
        String standIn = face.family();
        String own = has(standIn) ? standIn : null;
        OfficeFonts.Style office = OfficeFonts.style(requested, false, false);
        String lower = standIn == null ? "" : standIn.toLowerCase(Locale.ROOT);
        float prose = own == null ? 0 : OfficeFonts.prose(face.program());
        if (own == null || office == null || !(office.average() > 0) || !(prose > 0) || lower.contains("mono")) {
            return own;
        }
        float target = office.average() * metrics(own)[0] / prose;
        float height = office.winAscent() + office.winDescent();
        float gap = Math.abs(prose - office.average()) / office.average();
        if (gap <= FAR) {
            return own;
        }
        boolean serif = lower.contains("serif") && !lower.contains("sans") || lower.contains("caladea");
        String best = own;
        for (String c : serif ? SERIF : SANS) {
            if (!has(c)) {
                continue;
            }
            float[] m = metrics(c);
            float g = Math.abs(m[0] - target) / target;
            if (g < gap / 2 && Math.abs(m[1] - height) / height <= TALL) {
                best = c;
                gap = g;
            }
        }
        return best;
    }

    private static float[] metrics(String family) {
        return METRICS.computeIfAbsent(family, f -> {
            Font font = new Font(f, Font.PLAIN, 1000);
            double w = font.getStringBounds(OfficeFonts.PROSE, FRC).getWidth();
            LineMetrics lm = font.getLineMetrics(OfficeFonts.PROSE, FRC);
            return new float[] {(float) (w / 1000 / OfficeFonts.PROSE.length()), (lm.getAscent() + lm.getDescent()) / 1000};
        });
    }

    private static boolean has(String family) {
        try {
            return family != null && family.equalsIgnoreCase(new Font(family, Font.PLAIN, 10).getFamily(Locale.ROOT));
        } catch (RuntimeException | InternalError e) {
            return false;
        }
    }
}
