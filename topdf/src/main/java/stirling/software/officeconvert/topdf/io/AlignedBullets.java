package stirling.software.officeconvert.topdf.io;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.text.AttributedCharacterIterator;

import org.apache.poi.sl.draw.DrawShape;
import org.apache.poi.sl.draw.DrawTextFragment;
import org.apache.poi.sl.draw.DrawTextParagraph;
import org.apache.poi.sl.usermodel.Insets2D;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.sl.usermodel.TextShape;
import org.apache.poi.util.Units;

final class AlignedBullets {

    private static final long LEVEL_MARGIN = 347663;

    private AlignedBullets() {}

    static double shift(TextParagraph.TextAlign align, double box, double line, double left) {
        if (align == TextParagraph.TextAlign.CENTER) {
            return Math.max(0, (box - line - left) / 2);
        }
        if (align == TextParagraph.TextAlign.RIGHT) {
            return Math.max(0, box - line - left);
        }
        return 0;
    }

    static DrawTextParagraph paragraph(TextParagraph<?, ?, ?> p) {
        return new LineBreaks.Paragraph(p) {
            @Override
            protected DrawTextFragment getBullet(Graphics2D graphics, AttributedCharacterIterator text) {
                DrawTextFragment bullet = super.getBullet(graphics, text);
                if (bullet == null || lines.isEmpty()) {
                    return bullet;
                }
                double offset = offset(graphics, lines.get(0).getWidth());
                if (!(offset > 0)) {
                    return bullet;
                }
                return new DrawTextFragment(bullet.getLayout(), bullet.getAttributedString()) {
                    @Override
                    public void setPosition(double x, double y) {
                        super.setPosition(x + offset, y);
                    }
                };
            }

            private double offset(Graphics2D graphics, double line) {
                TextShape<?, ?> shape = paragraph.getParentShape();
                Rectangle2D anchor = shape == null ? null : DrawShape.getAnchor(graphics, shape);
                if (anchor == null) {
                    return 0;
                }
                Insets2D insets = shape.getInsets();
                double box = anchor.getWidth() - (insets == null ? 0 : insets.left + insets.right);
                Double left = paragraph.getLeftMargin();
                double margin = left != null ? left : Units.toPoints(LEVEL_MARGIN * paragraph.getIndentLevel());
                return shift(paragraph.getTextAlign(), box, line, margin);
            }
        };
    }
}
