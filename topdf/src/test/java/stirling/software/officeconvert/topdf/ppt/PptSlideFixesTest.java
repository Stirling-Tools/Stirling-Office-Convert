package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.action.PDActionURI;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationLink;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageDestination;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherArrayProperty;
import org.apache.poi.ddf.EscherComplexProperty;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.hslf.record.SlideAtomLayout;
import org.apache.poi.hslf.usermodel.HSLFAutoShape;
import org.apache.poi.hslf.usermodel.HSLFBackground;
import org.apache.poi.hslf.usermodel.HSLFFill;
import org.apache.poi.hslf.usermodel.HSLFFreeformShape;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.hslf.usermodel.HSLFTextBox;
import org.apache.poi.hslf.usermodel.HSLFTextParagraph;
import org.apache.poi.hslf.usermodel.HSLFTextRun;
import org.apache.poi.hslf.usermodel.HSLFTextShape;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.sl.draw.DrawPaint;
import org.apache.poi.sl.usermodel.ColorStyle;
import org.apache.poi.sl.usermodel.PaintStyle;
import org.apache.poi.sl.usermodel.Placeholder;
import org.apache.poi.sl.usermodel.ShapeType;
import org.apache.poi.util.LittleEndian;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.testing.Fixtures;
import stirling.software.officeconvert.topdf.testing.NoNetwork;

class PptSlideFixesTest {

    @TempDir
    Path dir;

    private static byte[] deck(Consumer<HSLFSlideShow> build) {
        try (HSLFSlideShow ppt = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            build.accept(ppt);
            ppt.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void aPictureBackgroundIsStretchedNotTiled() throws Exception {
        java.awt.image.BufferedImage two = new java.awt.image.BufferedImage(2, 1, java.awt.image.BufferedImage.TYPE_INT_RGB);
        two.setRGB(0, 0, 0xFF0000);
        two.setRGB(1, 0, 0x0000FF);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(two, "png", png);
        byte[] data = deck(ppt -> {
            HSLFSlide slide = ppt.createSlide();
            slide.setFollowMasterBackground(false);
            HSLFFill fill = slide.getBackground().getFill();
            slide.getBackground().getEscherOptRecord().setEscherProperty(
                    new org.apache.poi.ddf.EscherSimpleProperty(EscherPropertyTypes.FILL__FILLTYPE, 3));
            try {
                fill.setPictureData(ppt.addPicture(png.toByteArray(),
                        org.apache.poi.sl.usermodel.PictureData.PictureType.PNG));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        Path out = convert("stretched.ppt", data);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImage(0, 0.5f);
            int y = img.getHeight() / 2;
            int left = img.getRGB(img.getWidth() / 4, y) & 0xFFFFFF;
            int right = img.getRGB(img.getWidth() * 3 / 4, y) & 0xFFFFFF;
            assertTrue((left >> 16 & 0xFF) > 200 && (left & 0xFF) < 60, Integer.toHexString(left));
            assertTrue((right & 0xFF) > 200 && (right >> 16 & 0xFF) < 60, Integer.toHexString(right));
        }
    }

    @Test
    void aHalfTransparentPictureFillShowsWhatIsBehindIt() throws Exception {
        byte[] png = encoded("png");
        byte[] data = deck(ppt -> {
            HSLFSlide slide = ppt.createSlide();
            HSLFAutoShape under = new HSLFAutoShape(ShapeType.RECT);
            under.setAnchor(new Rectangle2D.Double(100, 100, 300, 200));
            under.setFillColor(Color.BLUE);
            under.setLineColor(null);
            slide.addShape(under);
            HSLFAutoShape over = new HSLFAutoShape(ShapeType.RECT);
            over.setAnchor(new Rectangle2D.Double(100, 100, 300, 200));
            over.setLineColor(null);
            slide.addShape(over);
            AbstractEscherOptRecord opt = over.getEscherOptRecord();
            opt.setEscherProperty(new org.apache.poi.ddf.EscherSimpleProperty(EscherPropertyTypes.FILL__FILLTYPE, 3));
            opt.setEscherProperty(new org.apache.poi.ddf.EscherSimpleProperty(EscherPropertyTypes.FILL__FILLOPACITY, 0x8000));
            try {
                over.getFill().setPictureData(ppt.addPicture(png, org.apache.poi.sl.usermodel.PictureData.PictureType.PNG));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        Path out = convert("faded.ppt", data);
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            int px = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72).getRGB(250, 200) & 0xFFFFFF;
            int r = px >> 16 & 0xFF;
            int b = px & 0xFF;
            assertTrue(r > 90 && r < 170 && b > 90 && b < 170, Integer.toHexString(px));
        }
    }

    @Test
    void aTextureFillHeldInlineIsDrawnNotLeftOut() throws Exception {
        assertInlineTextureDrawn(encoded("png"), 0xF01E);
    }

    @Test
    void anInlineDibTextureKeepsItsHeader() throws Exception {
        byte[] bmp = encoded("bmp");
        assertInlineTextureDrawn(java.util.Arrays.copyOfRange(bmp, 14, bmp.length), 0xF01F);
    }

    @Test
    void anInlineTiffTextureIsDrawn() throws Exception {
        assertInlineTextureDrawn(encoded("tiff"), 0xF029);
    }

    @Test
    void anInlineTextureOfAnUnknownKindIsReportedAsLeftOut() throws Exception {
        Path out = dir.resolve("unknown.pdf");
        OfficeToPdf.Result r = OfficeToPdf.convert(inline(encoded("png"), 0xF01A), out,
                OfficeToPdf.Options.defaults().timeout(Duration.ofMinutes(2)));
        assertTrue(r.truncated(), r.warnings().toString());
    }

    private static byte[] encoded(String format) throws IOException {
        java.awt.image.BufferedImage red = new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < 4; x++) {
            for (int y = 0; y < 4; y++) {
                red.setRGB(x, y, 0xFF0000);
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        assertTrue(javax.imageio.ImageIO.write(red, format, bytes), format);
        return bytes.toByteArray();
    }

    private Path inline(byte[] image, int recordType) throws IOException {
        byte[] blip = new byte[8 + 17 + image.length];
        LittleEndian.putUShort(blip, 0, 0x6E00);
        LittleEndian.putUShort(blip, 2, recordType);
        LittleEndian.putInt(blip, 4, 17 + image.length);
        blip[24] = (byte) 0xFF;
        System.arraycopy(image, 0, blip, 25, image.length);
        byte[] data = deck(ppt -> {
            HSLFSlide slide = ppt.createSlide();
            HSLFAutoShape box = new HSLFAutoShape(ShapeType.RECT);
            box.setAnchor(new Rectangle2D.Double(100, 100, 300, 200));
            box.setText("Textured");
            slide.addShape(box);
            AbstractEscherOptRecord opt = box.getEscherOptRecord();
            opt.setEscherProperty(new org.apache.poi.ddf.EscherSimpleProperty(EscherPropertyTypes.FILL__FILLTYPE, 2));
            org.apache.poi.ddf.EscherComplexProperty inline = new org.apache.poi.ddf.EscherComplexProperty(
                    EscherPropertyTypes.FILL__PATTERNTEXTURE, false, blip.length);
            inline.setComplexData(blip);
            opt.addEscherProperty(inline);
        });
        return Fixtures.write(dir, "inline-" + Integer.toHexString(recordType) + ".ppt", data);
    }

    private void assertInlineTextureDrawn(byte[] image, int recordType) throws IOException {
        Path out = dir.resolve("inline.pdf");
        OfficeToPdf.Result r = OfficeToPdf.convert(inline(image, recordType), out,
                OfficeToPdf.Options.defaults().timeout(Duration.ofMinutes(2)));
        assertFalse(String.join(" ", r.warnings()).contains("could not be drawn"), r.warnings().toString());
        try (PDDocument d = Loader.loadPDF(out.toFile())) {
            assertTrue(new PDFTextStripper().getText(d).contains("Textured"));
            int px = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72).getRGB(130, 270) & 0xFFFFFF;
            assertTrue((px >> 16 & 0xFF) > 200 && (px >> 8 & 0xFF) < 60 && (px & 0xFF) < 60, Integer.toHexString(px));
        }
    }

    private static HSLFTextBox text(HSLFSlide slide, String text, double x, double y, double w, double h) {
        HSLFTextBox box = slide.createTextBox();
        box.setText(text);
        box.setAnchor(new Rectangle2D.Double(x, y, w, h));
        return box;
    }

    private Path convert(String name, byte[] data) throws IOException {
        Path in = Fixtures.write(dir, name, data);
        Path out = dir.resolve(name + ".pdf");
        OfficeToPdf.convert(in, out, OfficeToPdf.Options.defaults().timeout(Duration.ofMinutes(2)));
        return out;
    }

    private static List<TextPosition> positions(Path pdf) throws IOException {
        List<TextPosition> out = new ArrayList<>();
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            PDFTextStripper s = new PDFTextStripper() {
                @Override
                protected void processTextPosition(TextPosition text) {
                    out.add(text);
                }
            };
            s.setStartPage(1);
            s.setEndPage(1);
            s.getText(d);
        }
        return out;
    }

    private static String pageText(Path pdf, int page) throws IOException {
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            PDFTextStripper s = new PDFTextStripper();
            s.setStartPage(page);
            s.setEndPage(page);
            return s.getText(d);
        }
    }

    @Test
    void rightToLeftParagraphsAlignToTheRight() throws IOException {
        Path pdf = convert("rtl.ppt", deck(p -> {
            HSLFSlide slide = p.createSlide();
            HSLFTextBox box = text(slide, "Right side", 60, 100, 600, 60);
            box.getTextParagraphs().get(0).setParagraphTextPropVal("textDirection", 1);
            text(slide, "Left side", 60, 300, 600, 60);
        }));
        float rtlEnd = 0;
        float ltrStart = Float.MAX_VALUE;
        for (TextPosition t : positions(pdf)) {
            if (t.getY() < 200) {
                rtlEnd = Math.max(rtlEnd, t.getX() + t.getWidth());
            } else {
                ltrStart = Math.min(ltrStart, t.getX());
            }
        }
        assertTrue(rtlEnd > 620, "the right-to-left line ends at " + rtlEnd);
        assertTrue(ltrStart < 80, "the left-to-right line starts at " + ltrStart);
    }

    @Test
    void hyperlinksBecomeLinkAnnotationsAndUnsafeOnesAreDropped() throws IOException {
        try (NoNetwork net = NoNetwork.start()) {
            Path pdf = convert("links.ppt", deck(p -> {
                HSLFSlide one = p.createSlide();
                HSLFSlide two = p.createSlide();
                text(two, "Second", 60, 60, 300, 60);
                HSLFTextBox box = text(one, "Web", 60, 60, 300, 60);
                HSLFTextParagraph para = box.getTextParagraphs().get(0);
                para.getTextRuns().get(0).createHyperlink().linkToUrl("https://example.invalid/page");
                HSLFTextRun jump = text(one, "Jump", 60, 200, 300, 60).getTextParagraphs().get(0).getTextRuns()
                        .get(0);
                jump.createHyperlink().linkToSlide(two);
                text(one, "File", 60, 300, 300, 60).getTextParagraphs().get(0).getTextRuns().get(0)
                        .createHyperlink().linkToUrl(net.uncPath("share.txt"));
                HSLFAutoShape shape = new HSLFAutoShape(ShapeType.RECT);
                shape.setFillColor(Color.GREEN);
                shape.setAnchor(new Rectangle2D.Double(400, 300, 100, 80));
                one.addShape(shape);
                shape.createHyperlink().linkToNextSlide();
            }));
            List<String> uris = new ArrayList<>();
            List<Integer> pages = new ArrayList<>();
            PDRectangle web = null;
            try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
                for (PDAnnotation a : d.getPage(0).getAnnotations()) {
                    if (a instanceof PDAnnotationLink link) {
                        if (link.getAction() instanceof PDActionURI uri) {
                            uris.add(uri.getURI());
                            web = link.getRectangle();
                        } else if (link.getAction() instanceof PDActionGoTo go
                                && go.getDestination() instanceof PDPageDestination dest) {
                            pages.add(d.getPages().indexOf(dest.getPage()));
                        } else if (link.getDestination() instanceof PDPageDestination dest) {
                            pages.add(d.getPages().indexOf(dest.getPage()));
                        }
                    }
                }
            }
            assertEquals(List.of("https://example.invalid/page"), uris);
            assertTrue(web.getLowerLeftX() > 55 && web.getLowerLeftX() < 90, "x " + web.getLowerLeftX());
            assertTrue(web.getUpperRightY() > 440 && web.getUpperRightY() < 485, "top " + web.getUpperRightY());
            assertTrue(web.getWidth() > 10 && web.getWidth() < 80, "width " + web.getWidth());
            assertEquals(List.of(1, 1), pages);
            net.assertNothingConnected();
        }
    }

    @Test
    void titleSlidesShowFootersUnlessTheDeckOmitsThem() throws IOException {
        byte[] shown = deck(p -> {
            HSLFSlide slide = p.createSlide();
            slide.getSlideRecord().getSlideAtom().getSSlideLayoutAtom()
                    .setGeometryType(SlideAtomLayout.SlideLayoutType.TITLE_SLIDE);
            text(slide, "Title", 60, 60, 400, 60);
            p.getSlideHeadersFooters().setFootersText("Deck footer");
            p.getSlideHeadersFooters().setFooterVisible(true);
            for (HSLFShape shape : slide.getMasterSheet().getShapes()) {
                if (shape instanceof HSLFTextShape t && t.getPlaceholder() == Placeholder.FOOTER) {
                    t.setText("Deck footer");
                }
            }
        });
        assertTrue(pageText(convert("footer.ppt", shown), 1).contains("Deck footer"));
        assertFalse(pageText(convert("omitted.ppt", omitTitlePlaceholders(shown)), 1).contains("Deck footer"));
    }

    @Test
    void footerPlaceholdersShowTheFooterTextAndSlideNumber() throws IOException {
        byte[] ppt = deck(p -> {
            for (int i = 0; i < 2; i++) {
                text(p.createSlide(), "Body " + i, 60, 60, 400, 60);
            }
            p.getSlideHeadersFooters().setFootersText("Deck footer");
            p.getSlideHeadersFooters().setFooterVisible(true);
            p.getSlideHeadersFooters().setSlideNumberVisible(true);
            for (HSLFShape shape : p.getSlides().get(0).getMasterSheet().getShapes()) {
                if (shape instanceof HSLFTextShape t && (t.getPlaceholder() == Placeholder.FOOTER
                        || t.getPlaceholder() == Placeholder.SLIDE_NUMBER)) {
                    t.setText("*");
                }
            }
        });
        Path pdf = convert("footers.ppt", ppt);
        for (int page = 1; page <= 2; page++) {
            String text = pageText(pdf, page);
            assertTrue(text.contains("Deck footer"), text);
            assertTrue(text.contains(String.valueOf(page)), text);
            assertFalse(text.contains("*"), text);
        }
    }

    @Test
    void aShapeShadowIsDrawnWhenItsFlagIsOnAndOnlyThen() throws IOException {
        byte[] ppt = deck(p -> {
            HSLFSlide slide = p.createSlide();
            for (int i = 0; i < 2; i++) {
                HSLFAutoShape r = new HSLFAutoShape(ShapeType.RECT);
                r.setAnchor(new Rectangle2D.Double(100 + 300 * i, 100, 100, 100));
                r.setFillColor(Color.BLUE);
                r.setLineColor(null);
                r.setEscherProperty(org.apache.poi.ddf.EscherPropertyTypes.SHADOWSTYLE__SHADOWOBSURED,
                        i == 0 ? 0x20002 : 0x20000);
                if (i == 1) {
                    r.setEscherProperty(org.apache.poi.ddf.EscherPropertyTypes.SHADOWSTYLE__TYPE, 0);
                    r.setEscherProperty(org.apache.poi.ddf.EscherPropertyTypes.SHADOWSTYLE__OFFSETX, 50_800);
                    r.setEscherProperty(org.apache.poi.ddf.EscherPropertyTypes.SHADOWSTYLE__OFFSETY, 50_800);
                }
                slide.addShape(r);
            }
        });
        Path pdf = convert("shadow.ppt", ppt);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72);
            assertEquals(0x808080, img.getRGB(201, 150) & 0xFFFFFF);
            assertEquals(0xFFFFFF, img.getRGB(502, 150) & 0xFFFFFF);
        }
    }

    @Test
    void aShapeWhoseVerticesComeFromGuideFormulasIsDrawn() throws IOException {
        byte[] ppt = deck(p -> {
            HSLFSlide slide = p.createSlide();
            HSLFAutoShape shape = new HSLFAutoShape(ShapeType.NOTCHED_CIRCULAR_ARROW);
            shape.setAnchor(new Rectangle2D.Double(100, 100, 216, 216));
            shape.setFillColor(Color.RED);
            shape.setLineColor(null);
            slide.addShape(shape);
            AbstractEscherOptRecord opt = shape.getEscherOptRecord();
            shape.setEscherProperty(EscherPropertyTypes.GEOMETRY__LEFT, -10800);
            shape.setEscherProperty(EscherPropertyTypes.GEOMETRY__TOP, -10800);
            shape.setEscherProperty(EscherPropertyTypes.GEOMETRY__RIGHT, 10800);
            shape.setEscherProperty(EscherPropertyTypes.GEOMETRY__BOTTOM, 10800);
            byte[] guides = new byte[6 + 2 * 8];
            LittleEndian.putUShort(guides, 0, 2);
            LittleEndian.putUShort(guides, 2, 2);
            LittleEndian.putUShort(guides, 4, 8);
            LittleEndian.putUShort(guides, 12, 5000);
            LittleEndian.putShort(guides, 16, (short) 5000);
            EscherComplexProperty table = new EscherComplexProperty(EscherPropertyTypes.GEOMETRY__PGUIDES, false,
                    guides.length);
            table.setComplexData(guides);
            int[][] points = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
            EscherArrayProperty vertices = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__VERTICES, false, 0);
            vertices.setNumberOfElementsInArray(points.length);
            vertices.setNumberOfElementsInMemory(points.length);
            vertices.setSizeOfElements(8);
            for (int i = 0; i < points.length; i++) {
                byte[] e = new byte[8];
                LittleEndian.putInt(e, 0, 0x80000000 | points[i][0]);
                LittleEndian.putInt(e, 4, 0x80000000 | points[i][1]);
                vertices.setElement(i, e);
            }
            int[] path = {0x4000, 0x0003, 0x6001, 0x8000};
            EscherArrayProperty segments = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__SEGMENTINFO, false, 0);
            segments.setNumberOfElementsInArray(path.length);
            segments.setNumberOfElementsInMemory(path.length);
            segments.setSizeOfElements(2);
            for (int i = 0; i < path.length; i++) {
                byte[] e = new byte[2];
                LittleEndian.putUShort(e, 0, path[i]);
                segments.setElement(i, e);
            }
            opt.addEscherProperty(table);
            opt.addEscherProperty(vertices);
            opt.addEscherProperty(segments);
            opt.sortProperties();
        });
        Path pdf = convert("guides.ppt", ppt);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72);
            assertEquals(0xFF0000, img.getRGB(208, 208) & 0xFFFFFF);
            assertEquals(0xFFFFFF, img.getRGB(110, 110) & 0xFFFFFF);
        }
    }

    @Test
    void aClockwiseGuideArcTurnsClockwiseOnThePage() throws IOException {
        byte[] ppt = deck(p -> {
            HSLFSlide slide = p.createSlide();
            HSLFAutoShape shape = new HSLFAutoShape(ShapeType.NOTCHED_CIRCULAR_ARROW);
            shape.setAnchor(new Rectangle2D.Double(100, 100, 400, 100));
            shape.setFillColor(Color.RED);
            shape.setLineColor(null);
            slide.addShape(shape);
            AbstractEscherOptRecord opt = shape.getEscherOptRecord();
            shape.setEscherProperty(EscherPropertyTypes.GEOMETRY__RIGHT, 1000);
            shape.setEscherProperty(EscherPropertyTypes.GEOMETRY__BOTTOM, 1000);
            byte[] guides = new byte[6 + 8];
            LittleEndian.putUShort(guides, 0, 1);
            LittleEndian.putUShort(guides, 2, 1);
            LittleEndian.putUShort(guides, 4, 8);
            LittleEndian.putShort(guides, 8, (short) 500);
            EscherComplexProperty table = new EscherComplexProperty(EscherPropertyTypes.GEOMETRY__PGUIDES, false,
                    guides.length);
            table.setComplexData(guides);
            int[][] points = {{0, 0}, {0, 0}, {1000, 1000}, {0x80000000, 0}, {0x80000000, 1000}, {0, 1000}};
            EscherArrayProperty vertices = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__VERTICES, false, 0);
            vertices.setNumberOfElementsInArray(points.length);
            vertices.setNumberOfElementsInMemory(points.length);
            vertices.setSizeOfElements(8);
            for (int i = 0; i < points.length; i++) {
                byte[] e = new byte[8];
                LittleEndian.putInt(e, 0, points[i][0]);
                LittleEndian.putInt(e, 4, points[i][1]);
                vertices.setElement(i, e);
            }
            int[] path = {0x4000, 0xA504, 0x0001, 0x6001, 0x8000};
            EscherArrayProperty segments = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__SEGMENTINFO, false, 0);
            segments.setNumberOfElementsInArray(path.length);
            segments.setNumberOfElementsInMemory(path.length);
            segments.setSizeOfElements(2);
            for (int i = 0; i < path.length; i++) {
                byte[] e = new byte[2];
                LittleEndian.putUShort(e, 0, path[i]);
                segments.setElement(i, e);
            }
            opt.addEscherProperty(table);
            opt.addEscherProperty(vertices);
            opt.addEscherProperty(segments);
            opt.sortProperties();
        });
        Path pdf = convert("guide-arc.ppt", ppt);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72);
            assertEquals(0xFF0000, img.getRGB(460, 150) & 0xFFFFFF);
            assertEquals(0xFF0000, img.getRGB(140, 150) & 0xFFFFFF);
        }
    }

    @Test
    void aFreeformWithNoGeometryBoxAndCountedSegmentsIsDrawn() throws IOException {
        byte[] ppt = deck(p -> {
            HSLFSlide slide = p.createSlide();
            HSLFFreeformShape f = new HSLFFreeformShape(slide);
            Path2D.Double path = new Path2D.Double();
            path.moveTo(100, 100);
            path.lineTo(300, 100);
            path.lineTo(300, 300);
            path.lineTo(100, 300);
            path.closePath();
            f.setPath(path);
            f.setAnchor(new Rectangle2D.Double(100, 100, 200, 200));
            f.setFillColor(Color.BLUE);
            f.setLineColor(null);
            f.setEscherProperty(EscherPropertyTypes.GEOMETRY__LEFT, 0);
            f.setEscherProperty(EscherPropertyTypes.GEOMETRY__TOP, 0);
            f.setEscherProperty(EscherPropertyTypes.GEOMETRY__RIGHT, 0);
            f.setEscherProperty(EscherPropertyTypes.GEOMETRY__BOTTOM, 0);
            int[] counted = {0x4000, 0x0003, 0x6001, 0x8000};
            EscherArrayProperty segments = new EscherArrayProperty(EscherPropertyTypes.GEOMETRY__SEGMENTINFO, false, 0);
            segments.setNumberOfElementsInArray(counted.length);
            segments.setNumberOfElementsInMemory(counted.length);
            segments.setSizeOfElements(2);
            for (int i = 0; i < counted.length; i++) {
                byte[] e = new byte[2];
                LittleEndian.putUShort(e, 0, counted[i]);
                segments.setElement(i, e);
            }
            AbstractEscherOptRecord opt = f.getEscherOptRecord();
            opt.removeEscherProperty(EscherPropertyTypes.GEOMETRY__SEGMENTINFO);
            opt.addEscherProperty(segments);
            opt.sortProperties();
            slide.addShape(f);
        });
        Path pdf = convert("freeform.ppt", ppt);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72);
            assertEquals(0x0000FF, img.getRGB(150, 150) & 0xFFFFFF);
            assertEquals(0x0000FF, img.getRGB(290, 290) & 0xFFFFFF);
            assertEquals(0xFFFFFF, img.getRGB(320, 320) & 0xFFFFFF);
        }
    }

    @Test
    void aFreeformWithNegativeVerticesAndNoGeometryBoxFillsItsAnchor() throws IOException {
        byte[] ppt = deck(p -> {
            HSLFSlide slide = p.createSlide();
            HSLFFreeformShape f = new HSLFFreeformShape(slide);
            Path2D.Double path = new Path2D.Double();
            path.moveTo(100, 100);
            path.lineTo(300, 100);
            path.lineTo(300, 300);
            path.lineTo(100, 300);
            path.closePath();
            f.setPath(path);
            f.setAnchor(new Rectangle2D.Double(100, 100, 200, 200));
            f.setFillColor(Color.BLUE);
            f.setLineColor(null);
            f.setEscherProperty(EscherPropertyTypes.GEOMETRY__LEFT, 0);
            f.setEscherProperty(EscherPropertyTypes.GEOMETRY__TOP, 0);
            f.setEscherProperty(EscherPropertyTypes.GEOMETRY__RIGHT, 0);
            f.setEscherProperty(EscherPropertyTypes.GEOMETRY__BOTTOM, 0);
            AbstractEscherOptRecord opt = f.getEscherOptRecord();
            EscherArrayProperty vertices = opt.lookup(EscherPropertyTypes.GEOMETRY__VERTICES);
            for (int i = 0; i < vertices.getNumberOfElementsInArray(); i++) {
                byte[] e = vertices.getElement(i);
                LittleEndian.putInt(e, 0, LittleEndian.getInt(e, 0) - 2000);
                vertices.setElement(i, e);
            }
            slide.addShape(f);
        });
        Path pdf = convert("negative.ppt", ppt);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72);
            assertEquals(0x0000FF, img.getRGB(110, 150) & 0xFFFFFF);
            assertEquals(0x0000FF, img.getRGB(290, 290) & 0xFFFFFF);
            assertEquals(0xFFFFFF, img.getRGB(90, 150) & 0xFFFFFF);
            assertEquals(0xFFFFFF, img.getRGB(320, 320) & 0xFFFFFF);
        }
    }

    @Test
    void aTodayDateFooterShowsThePresentationsSavedDateNotTheClock() throws IOException {
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        Path pdf = convert("date.ppt", deck(p -> {
            HSLFSlide slide = p.createSlide();
            HSLFTextBox box = text(slide, "*", 60, 480, 300, 40);
            box.setPlaceholder(Placeholder.DATETIME);
            p.getSlideHeadersFooters().setDateTimeVisible(true);
            p.getSlideHeadersFooters().setTodayDateVisible(true);
            p.getSlideHeadersFooters().setUserDateVisible(false);
            p.createInformationProperties();
            p.getSummaryInformation().setLastSaveDateTime(java.util.Date.from(java.time.Instant.parse(
                    "2004-03-05T10:00:00Z")));
        }));
        String text = pageText(pdf, 1);
        assertTrue(text.contains("2004"), text);
        assertFalse(text.contains(String.valueOf(today.getYear())), text);
    }

    @Test
    void aTodayDateFooterWithoutASavedDateIsLeftEmpty() throws IOException {
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        Path pdf = convert("nodate.ppt", deck(p -> {
            HSLFSlide slide = p.createSlide();
            text(slide, "Body", 60, 60, 300, 40);
            HSLFTextBox box = text(slide, "*", 60, 480, 300, 40);
            box.setPlaceholder(Placeholder.DATETIME);
            p.getSlideHeadersFooters().setDateTimeVisible(true);
            p.getSlideHeadersFooters().setTodayDateVisible(true);
        }));
        String text = pageText(pdf, 1);
        assertTrue(text.contains("Body"), text);
        assertFalse(text.contains(String.valueOf(today.getYear())), text);
        assertFalse(text.contains(String.valueOf(today.getYear() % 100)), text);
    }

    @Test
    void shadedBackgroundsAndShapesKeepTheirGradientColours() throws IOException {
        int[] types = {4, 5, 6, 7, 8};
        byte[] ppt = deck(p -> {
            HSLFSlide slide = p.createSlide();
            slide.setFollowMasterBackground(false);
            HSLFFill bg = slide.getBackground().getFill();
            bg.setFillType(6);
            bg.setForegroundColor(new Color(202, 198, 193));
            bg.setBackgroundColor(new Color(236, 234, 231));
            for (int i = 0; i < types.length; i++) {
                HSLFAutoShape r = new HSLFAutoShape(ShapeType.RECT);
                r.setAnchor(new Rectangle2D.Double(40 + 130 * i, 300, 100, 100));
                r.setLineColor(null);
                HSLFFill f = r.getFill();
                f.setFillType(types[i]);
                f.setForegroundColor(new Color(0, 0, 255));
                f.setBackgroundColor(new Color(255, 255, 0));
                slide.addShape(r);
            }
        });
        Path pdf = convert("shaded.ppt", ppt);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72);
            for (int[] at : new int[][] {{10, 10}, {360, 100}, {700, 520}}) {
                Color c = new Color(img.getRGB(at[0], at[1]));
                assertTrue(c.getRed() > 180 && c.getGreen() > 180 && c.getBlue() > 180, at[0] + "," + at[1] + " " + c);
            }
            for (int i = 0; i < types.length; i++) {
                Color c = new Color(img.getRGB(90 + 130 * i, 350));
                assertTrue(c.getRed() + c.getGreen() + c.getBlue() > 150, types[i] + " " + c);
            }
        }
    }

    @Test
    void aMasterBackgroundShadeColourTableIsTurnedOnce() throws IOException {
        byte[] ppt = deck(p -> {
            p.createSlide();
            HSLFBackground bg = p.getSlideMasters().get(0).getBackground();
            HSLFFill f = bg.getFill();
            f.setFillType(7);
            f.setForegroundColor(Color.RED);
            f.setBackgroundColor(Color.BLUE);
            bg.setEscherProperty(EscherPropertyTypes.FILL__FOCUS, 100);
            EscherArrayProperty table = new EscherArrayProperty(EscherPropertyTypes.FILL__SHADECOLORS, true, 0);
            table.setNumberOfElementsInArray(2);
            table.setNumberOfElementsInMemory(2);
            table.setSizeOfElements(8);
            int[][] entries = {{0x0000FF, 0}, {0xFF0000, 0x10000}};
            for (int i = 0; i < entries.length; i++) {
                byte[] e = new byte[8];
                LittleEndian.putInt(e, 0, entries[i][0]);
                LittleEndian.putInt(e, 4, entries[i][1]);
                table.setElement(i, e);
            }
            bg.getEscherOptRecord().addEscherProperty(table);
            bg.getEscherOptRecord().sortProperties();
        });
        Path pdf = convert("master-table.ppt", ppt);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72);
            Color top = new Color(img.getRGB(360, 5));
            Color bottom = new Color(img.getRGB(360, 535));
            assertTrue(top.getRed() > top.getBlue() && bottom.getBlue() > bottom.getRed(), top + " " + bottom);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {4, 7})
    void aFullFocusShadeColourTableKeepsItsStopPositions(int fillType) throws IOException {
        byte[] ppt = deck(p -> {
            HSLFSlide slide = p.createSlide();
            HSLFAutoShape r = new HSLFAutoShape(ShapeType.RECT);
            r.setAnchor(new Rectangle2D.Double(100, 100, 400, 200));
            r.setLineColor(null);
            HSLFFill f = r.getFill();
            f.setFillType(fillType);
            f.setForegroundColor(Color.RED);
            f.setBackgroundColor(Color.BLUE);
            r.setEscherProperty(EscherPropertyTypes.FILL__FOCUS, 100);
            EscherArrayProperty table = new EscherArrayProperty(EscherPropertyTypes.FILL__SHADECOLORS, true, 0);
            table.setNumberOfElementsInArray(3);
            table.setNumberOfElementsInMemory(3);
            table.setSizeOfElements(8);
            int[][] entries = {{0x0000FF, 0}, {0x00FF00, 0x4000}, {0xFF0000, 0x10000}}; // red, green, blue
            for (int i = 0; i < entries.length; i++) {
                byte[] e = new byte[8];
                LittleEndian.putInt(e, 0, entries[i][0]);
                LittleEndian.putInt(e, 4, entries[i][1]);
                table.setElement(i, e);
            }
            r.getEscherOptRecord().addEscherProperty(table);
            r.getEscherOptRecord().sortProperties();
            slide.addShape(r);
        });
        try (HSLFSlideShow show = new HSLFSlideShow(new ByteArrayInputStream(ppt))) {
            ShadeTables.apply(show);
            HSLFAutoShape shape = (HSLFAutoShape) show.getSlides().get(0).getShapes().get(0);
            PaintStyle.GradientPaint paint = (PaintStyle.GradientPaint) shape.getFillStyle().getPaint();
            List<Color> colours = new ArrayList<>();
            for (ColorStyle c : paint.getGradientColors()) {
                colours.add(DrawPaint.applyColorTransform(c));
            }
            assertEquals(List.of(Color.RED, Color.GREEN, Color.BLUE), colours);
            float[] fractions = paint.getGradientFractions();
            assertEquals(3, fractions.length);
            assertEquals(0f, fractions[0], 1e-4f);
            assertEquals(0.25f, fractions[1], 1e-4f);
            assertEquals(1f, fractions[2], 1e-4f);
        }
        Path pdf = convert("shade-table-" + fillType + ".ppt", ppt);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            java.awt.image.BufferedImage img = new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72);
            Color top = new Color(img.getRGB(300, 110));
            Color bottom = new Color(img.getRGB(300, 294));
            assertTrue(top.getGreen() > 200 && top.getRed() < 40, "top " + top);
            assertTrue(bottom.getBlue() > bottom.getGreen() && bottom.getRed() < 40, "bottom " + bottom);
        }
    }

    @Test
    @Timeout(20)
    void manyShadedShapesStayCheapAndSmall() throws IOException {
        byte[] ppt = deck(p -> {
            HSLFSlide slide = p.createSlide();
            for (int i = 0; i < 200; i++) {
                HSLFAutoShape r = new HSLFAutoShape(ShapeType.RECT);
                r.setAnchor(new Rectangle2D.Double(i % 20, i / 20, 700, 520));
                r.setLineColor(null);
                HSLFFill f = r.getFill();
                f.setFillType(6);
                f.setForegroundColor(new Color(0, 0, 255));
                f.setBackgroundColor(new Color(255, 255, 0));
                slide.addShape(r);
            }
        });
        Path pdf = convert("many-shaded.ppt", ppt);
        assertTrue(java.nio.file.Files.size(pdf) < 500_000, String.valueOf(java.nio.file.Files.size(pdf)));
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            Color c = new Color(new org.apache.pdfbox.rendering.PDFRenderer(d).renderImageWithDPI(0, 72).getRGB(360, 270));
            assertTrue(c.getRed() + c.getGreen() + c.getBlue() > 150, c.toString());
        }
    }

    private static byte[] omitTitlePlaceholders(byte[] ppt) throws IOException {
        try (POIFSFileSystem fs = new POIFSFileSystem(new ByteArrayInputStream(ppt))) {
            byte[] stream;
            try (InputStream in = fs.createDocumentInputStream("PowerPoint Document")) {
                stream = in.readAllBytes();
            }
            for (int i = 0; i + 46 < stream.length; i++) {
                if ((stream[i + 2] & 0xFF) == 0xE9 && (stream[i + 3] & 0xFF) == 0x03 && stream[i + 4] == 40) {
                    stream[i + 45] = 1;
                    break;
                }
            }
            fs.createOrUpdateDocument(new ByteArrayInputStream(stream), "PowerPoint Document");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            fs.writeFilesystem(out);
            return out.toByteArray();
        }
    }
}
