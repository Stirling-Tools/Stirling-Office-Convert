package stirling.software.officeconvert.topdf.pptx;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Color;
import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.poi.sl.usermodel.ShapeType;
import org.apache.poi.xslf.usermodel.XSLFAutoShape;
import org.apache.poi.xslf.usermodel.XSLFHyperlink;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.xmlbeans.XmlCursor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openxmlformats.schemas.presentationml.x2006.main.CTShape;

class PptxSlideLinksTest {

    private static final int TOP = 20;

    private static final int ROW = 50;

    private static final int HEIGHT = 40;

    @TempDir
    Path dir;

    @Test
    void linksToOtherSlidesJumpToTheirPages() throws IOException {
        byte[] pptx = Decks.deck(ppt -> {
            XSLFSlide one = ppt.createSlide();
            XSLFSlide hidden = ppt.createSlide();
            hidden.setHidden(true);
            XSLFSlide three = ppt.createSlide();
            XSLFSlide four = ppt.createSlide();
            ppt.createSlide().setHidden(true);
            row(one, 0, "To slide three").linkToSlide(three);
            row(one, 1, "Next").linkToNextSlide();
            row(one, 2, "Last").linkToLastSlide();
            row(one, 3, "Previous").linkToPreviousSlide();
            row(one, 4, "To the hidden slide").linkToSlide(hidden);
            row(one, 5, "Web").setAddress("https://example.com/");
            XSLFAutoShape button = one.createAutoShape();
            button.setShapeType(ShapeType.RECT);
            button.setAnchor(box(6));
            button.setFillColor(Color.GRAY);
            button.createHyperlink().linkToSlide(four);
            row(four, 0, "First").linkToFirstSlide();
            row(four, 1, "Previous").linkToPreviousSlide();
            row(four, 2, "Next").linkToNextSlide();
            row(four, 3, "Back to slide one").linkToSlide(one);
        });
        try (PDDocument d = Decks.convert(dir, "jumps.pptx", pptx).open()) {
            assertEquals(3, d.getNumberOfPages());
            assertEquals("page 2", link(d, 0, 0), "a hidden slide before the target makes no page");
            assertEquals("page 2", link(d, 0, 1));
            assertEquals("page 3", link(d, 0, 2));
            assertEquals("", link(d, 0, 3), "the first slide has no previous slide");
            assertEquals("", link(d, 0, 4), "a hidden slide has no page to jump to");
            assertEquals("https://example.com/", link(d, 0, 5));
            assertEquals("page 3", link(d, 0, 6));
            assertEquals("page 1", link(d, 2, 0));
            assertEquals("page 2", link(d, 2, 1));
            assertEquals("", link(d, 2, 2), "the last slide has no next slide");
            assertEquals("page 1", link(d, 2, 3));
        }
    }

    @Test
    void otherActionsStayWithoutALink() throws IOException {
        byte[] pptx = Decks.deck(ppt -> {
            XSLFSlide one = ppt.createSlide();
            XSLFSlide two = ppt.createSlide();
            action(row(one, 0, "End show"), "ppaction://hlinkshowjump?jump=endshow");
            action(row(one, 1, "Last viewed"), "ppaction://hlinkshowjump?jump=lastslideviewed");
            action(row(one, 2, "Program"), "ppaction://program");
            action(row(one, 3, "Custom show"), "ppaction://customshow?id=0");
            XSLFHyperlink macro = row(one, 4, "Macro");
            macro.linkToSlide(two);
            macro.getXmlObject().setAction("ppaction://macro?name=Run");
            row(one, 5, "Next").linkToNextSlide();
        });
        try (PDDocument d = Decks.convert(dir, "actions.pptx", pptx).open()) {
            for (int row = 0; row < 5; row++) {
                assertEquals("", link(d, 0, row), "row " + row);
            }
            assertEquals("page 2", link(d, 0, 5));
        }
    }

    @Test
    void rightToLeftAndBentTextKeepsItsLinks() throws IOException {
        byte[] pptx = Decks.deck(ppt -> {
            XSLFSlide one = ppt.createSlide();
            XSLFSlide two = ppt.createSlide();
            row(one, 0, "\u05E9\u05DC\u05D5\u05DD").linkToSlide(two);
            row(one, 1, "\u0645\u0631\u062D\u0628\u0627").setAddress("https://example.com/");
            XSLFTextBox wave = one.createTextBox();
            wave.setAnchor(box(2));
            wave.setText("Wave").createHyperlink().linkToSlide(two);
            try (XmlCursor c = ((CTShape) wave.getXmlObject()).getTxBody().getBodyPr().newCursor()) {
                c.toFirstContentToken();
                c.beginElement("prstTxWarp", "http://schemas.openxmlformats.org/drawingml/2006/main");
                c.insertAttributeWithValue("prst", "textWave1");
            }
        });
        try (PDDocument d = Decks.convert(dir, "scripts.pptx", pptx).open()) {
            assertEquals("page 2", link(d, 0, 0));
            assertEquals("https://example.com/", link(d, 0, 1));
            assertEquals("page 2", link(d, 0, 2));
        }
    }

    private static void action(XSLFHyperlink h, String action) {
        h.linkToNextSlide();
        h.getXmlObject().setAction(action);
    }

    private static Rectangle2D box(int row) {
        return new Rectangle2D.Double(40, TOP + row * ROW, 400, HEIGHT);
    }

    private static XSLFHyperlink row(XSLFSlide slide, int row, String text) {
        XSLFTextBox box = slide.createTextBox();
        box.setAnchor(box(row));
        return box.setText(text).createHyperlink();
    }

    // What the link annotations inside one row point at: a page, a web address, or nothing
    private static String link(PDDocument d, int page, int row) throws IOException {
        PDPage p = d.getPage(page);
        float top = p.getMediaBox().getHeight() - TOP - row * ROW;
        Set<String> found = new LinkedHashSet<>();
        for (PDAnnotation a : p.getAnnotations()) {
            PDRectangle r = a.getRectangle();
            float middle = (r.getLowerLeftY() + r.getUpperRightY()) / 2;
            if (!(a instanceof PDAnnotationLink l) || middle > top || middle < top - HEIGHT) {
                continue;
            }
            if (l.getAction() instanceof PDActionURI u) {
                found.add(u.getURI());
            } else if (l.getDestination() instanceof PDPageDestination dest) {
                found.add("page " + (d.getPages().indexOf(dest.getPage()) + 1));
            }
        }
        return String.join(",", found);
    }
}
