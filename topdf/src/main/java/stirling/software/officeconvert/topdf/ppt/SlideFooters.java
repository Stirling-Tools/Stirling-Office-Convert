package stirling.software.officeconvert.topdf.ppt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.poi.hslf.model.HeadersFooters;
import org.apache.poi.hslf.record.EscherTextboxWrapper;
import org.apache.poi.hslf.record.Record;
import org.apache.poi.hslf.record.SlideAtomLayout;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFMasterSheet;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.apache.poi.hslf.usermodel.HSLFTextShape;
import org.apache.poi.sl.usermodel.Placeholder;
import org.apache.poi.util.LittleEndian;

final class SlideFooters {

    private static final Set<SlideAtomLayout.SlideLayoutType> TITLES = Set.of(
            SlideAtomLayout.SlideLayoutType.TITLE_SLIDE, SlideAtomLayout.SlideLayoutType.TITLE_ONLY,
            SlideAtomLayout.SlideLayoutType.MASTER_TITLE);

    private static final long SLIDE_NUMBER_FIELD = 0x0FD8;

    private static final int MAX_DEPTH = 64;

    private final Map<HSLFTextRun, String> footerRuns = new IdentityHashMap<>();

    private final Map<HSLFTextRun, String> numberRuns = new IdentityHashMap<>();

    private final Map<HSLFTextShape, int[]> numberFields = new IdentityHashMap<>();

    void writeSlideNumbers(HSLFSlide slide) {
        String number = Integer.toString(slide.getSlideNumber());
        numbers(slide.getShapes(), number, 0);
        if (slide.getFollowMasterObjects() && slide.getMasterSheet() != null) {
            numbers(slide.getMasterSheet().getShapes(), number, 0);
        }
    }

    private void numbers(List<HSLFShape> shapes, String number, int depth) {
        if (shapes == null || depth > MAX_DEPTH) {
            return;
        }
        for (HSLFShape shape : shapes) {
            if (shape instanceof HSLFGroupShape g) {
                numbers(g.getShapes(), number, depth + 1);
            } else if (shape instanceof HSLFTextShape t && t.getPlaceholder() == null) {
                int[] fields = numberFields.computeIfAbsent(t, SlideFooters::numberFields);
                if (fields.length > 0) {
                    number(t, fields, number);
                }
            }
        }
    }

    private void number(HSLFTextShape shape, int[] fields, String number) {
        int at = 0;
        for (HSLFTextParagraph p : shape.getTextParagraphs()) {
            for (HSLFTextRun run : p.getTextRuns()) {
                String original = numberRuns.computeIfAbsent(run, HSLFTextRun::getRawText);
                StringBuilder text = new StringBuilder();
                for (int i = 0; i < original.length(); i++) {
                    char c = original.charAt(i);
                    text.append(c == '*' && contains(fields, at + i) ? number : String.valueOf(c));
                }
                if (!text.toString().equals(run.getRawText())) {
                    run.setText(text.toString());
                }
                at += original.length();
            }
            at++;
        }
    }

    private static boolean contains(int[] values, int value) {
        for (int v : values) {
            if (v == value) {
                return true;
            }
        }
        return false;
    }

    private static int[] numberFields(HSLFTextShape shape) {
        List<HSLFTextParagraph> paragraphs = shape.getTextParagraphs();
        EscherTextboxWrapper box = paragraphs.isEmpty() ? null : paragraphs.get(0).getTextboxWrapper();
        if (box == null) {
            return new int[0];
        }
        List<Integer> out = new ArrayList<>();
        for (Record r : box.getChildRecords()) {
            if (r.getRecordType() != SLIDE_NUMBER_FIELD) {
                continue;
            }
            try (ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                r.writeOut(bytes);
                byte[] b = bytes.toByteArray();
                if (b.length >= 12) {
                    out.add(LittleEndian.getInt(b, 8));
                }
            } catch (IOException e) {
                continue;
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    void writeFooter(HSLFSlide slide) {
        HeadersFooters hf = slide.getHeadersFooters();
        if (hf.isFooterVisible() && hf.getFooterText() == null) {
            hf.setFootersText("");
        }
        String footer = hf.getFooterText();
        for (HSLFTextShape shape : placeholders(slide.getMasterSheet(), Placeholder.FOOTER)) {
            for (HSLFTextParagraph p : shape.getTextParagraphs()) {
                for (HSLFTextRun run : p.getTextRuns()) {
                    String original = footerRuns.computeIfAbsent(run, HSLFTextRun::getRawText);
                    if ("*".equals(original)) {
                        run.setText(footer == null ? "" : footer);
                    }
                }
            }
        }
    }

    List<HSLFTextShape> slideNumbers(HSLFSlide slide) {
        if (title(slide)) {
            return List.of();
        }
        if (!slide.getHeadersFooters().isSlideNumberVisible() || ownsSlideNumber(slide)) {
            return List.of();
        }
        return placeholders(slide.getMasterSheet(), Placeholder.SLIDE_NUMBER);
    }

    private static boolean ownsSlideNumber(HSLFSlide slide) {
        for (HSLFShape shape : slide.getShapes()) {
            if (shape instanceof HSLFTextShape t && t.getPlaceholder() == Placeholder.SLIDE_NUMBER) {
                return true;
            }
        }
        return false;
    }

    private static boolean title(HSLFSlide slide) {
        try {
            return TITLES.contains(slide.getSlideRecord().getSlideAtom().getSSlideLayoutAtom().getGeometryType());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static List<HSLFTextShape> placeholders(HSLFMasterSheet master, Placeholder kind) {
        List<HSLFTextShape> out = new ArrayList<>();
        if (master == null) {
            return out;
        }
        for (HSLFShape shape : master.getShapes()) {
            if (shape instanceof HSLFTextShape t && t.getPlaceholder() == kind) {
                out.add(t);
            }
        }
        return out;
    }
}
