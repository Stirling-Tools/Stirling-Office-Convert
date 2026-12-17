package stirling.software.officeconvert.topdf.io;

import java.awt.Graphics2D;
import java.lang.reflect.Constructor;
import java.text.AttributedCharacterIterator;
import java.util.List;

import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.apache.poi.sl.draw.DrawTextParagraph;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.sl.usermodel.TextRun;

public final class TextShadows {

    public static final AttributedCharacterIterator.Attribute SHADOW = new Attribute("officeconvert.textShadow");

    private static volatile Constructor<?> data;

    private TextShadows() {}

    private static final class Attribute extends AttributedCharacterIterator.Attribute {
        private static final long serialVersionUID = 1L;

        Attribute(String name) {
            super(name);
        }
    }

    private static Constructor<?> data(List<?> sample) {
        if (data == null && !sample.isEmpty()) {
            try {
                Constructor<?> c = sample.get(0).getClass().getDeclaredConstructor(
                        AttributedCharacterIterator.Attribute.class, Object.class, int.class, int.class);
                c.setAccessible(true);
                data = c;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
        return data;
    }

    static DrawTextParagraph paragraph(TextParagraph<?, ?, ?> p) {
        return new DrawTextParagraph(p) {
            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            protected List getAttributedString(Graphics2D graphics, StringBuilder text) {
                int start = text == null ? 0 : text.length();
                List list = super.getAttributedString(graphics, text);
                Constructor<?> make = data(list);
                if (make == null) {
                    return list;
                }
                int at = start;
                for (TextRun run : paragraph) {
                    String t = getRenderableText(graphics, run);
                    if (t.isEmpty()) {
                        continue;
                    }
                    if (run instanceof HSLFTextRun r && r.isShadowed()) {
                        try {
                            list.add(make.newInstance(SHADOW, Boolean.TRUE, at, at + t.length()));
                        } catch (ReflectiveOperationException | RuntimeException e) {
                            return list;
                        }
                    }
                    at += t.length();
                }
                return list;
            }
        };
    }
}
