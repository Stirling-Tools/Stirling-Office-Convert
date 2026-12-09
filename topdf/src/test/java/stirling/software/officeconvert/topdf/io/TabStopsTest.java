package stirling.software.officeconvert.topdf.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.UncheckedIOException;
import java.util.Collections;

import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.apache.poi.sl.draw.DrawFactory;
import org.apache.poi.sl.draw.DrawTextShape;
import org.apache.poi.sl.usermodel.TabStop;
import org.junit.jupiter.api.Test;

class TabStopsTest {

    @Test
    void nextFindsTheFirstStopPastXAndFallsBackToTheDefaultGrid() {
        double[] sorted = {36, 100, 250};
        assertEquals(36, TabStops.next(0, sorted, null));
        assertEquals(100, TabStops.next(36, sorted, null));
        assertEquals(250, TabStops.next(120, sorted, null));
        assertEquals(288, TabStops.next(250, sorted, null));
        assertEquals(300, TabStops.next(250, sorted, 100.0));
        assertEquals(72, TabStops.next(0, new double[0], null));
    }

    @Test
    void farTabsAcrossManyParagraphsShareOneBudgetPerLayoutPass() throws IOException {
        double plain = textHeight("X", false);
        Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB).createGraphics();
        try (HSLFSlideShow show = new HSLFSlideShow()) {
            DrawTextShape tabs = layout(show, g, "\tX", true);
            double measured = tabs.getTextHeight(g);
            assertTrue(measured < plain * 1.25, "plain=" + plain + " tabs=" + measured);
            assertEquals(measured, tabs.getTextHeight(g));
        } finally {
            g.dispose();
        }
    }

    @Test
    void anInterruptStopsTheTabLayout() throws IOException {
        try (HSLFSlideShow show = new HSLFSlideShow()) {
            HSLFTextBox box = show.createSlide().createTextBox();
            box.setAnchor(new Rectangle2D.Double(10, 10, 200, 50));
            box.setText("\tX");
            BufferedImage page = new BufferedImage(300, 100, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = page.createGraphics();
            try {
                Thread.currentThread().interrupt();
                UncheckedIOException e = assertThrows(UncheckedIOException.class, () -> SafeImageRenderer.draw(g, box));
                assertInstanceOf(InterruptedIOException.class, e.getCause());
            } finally {
                Thread.interrupted();
                g.dispose();
            }
        }
    }

    private static double textHeight(String paragraph, boolean farStop) throws IOException {
        Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB).createGraphics();
        try (HSLFSlideShow show = new HSLFSlideShow()) {
            return layout(show, g, paragraph, farStop).getTextHeight(g);
        } finally {
            g.dispose();
        }
    }

    private static DrawTextShape layout(HSLFSlideShow show, Graphics2D g, String paragraph, boolean farStop) {
        HSLFTextBox box = show.createSlide().createTextBox();
        box.setAnchor(new Rectangle2D.Double(10, 10, 600, 100));
        box.setText(String.join("\r", Collections.nCopies(200, paragraph)));
        for (HSLFTextParagraph p : box.getTextParagraphs()) {
            if (farStop) {
                p.addTabStops(4000, TabStop.TabStopType.LEFT);
            }
            for (HSLFTextRun r : p.getTextRuns()) {
                r.setFontSize(10.0);
                r.setFontFamily("Liberation Sans");
            }
        }
        SafeImageRenderer.install(g);
        return (DrawTextShape) DrawFactory.getInstance(g).getDrawable(box);
    }
}
