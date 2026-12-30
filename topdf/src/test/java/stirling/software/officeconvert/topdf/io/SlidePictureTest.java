package stirling.software.officeconvert.topdf.io;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.Dimension;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.poi.hslf.usermodel.HSLFPictureShape;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.sl.usermodel.PictureData.PictureType;
import org.junit.jupiter.api.Test;

class SlidePictureTest {

    @Test
    void aLegacySlidePictureKeepsItsPixels() throws Exception {
        BufferedImage source = new BufferedImage(40, 20, BufferedImage.TYPE_3BYTE_BGR);
        for (int y = 0; y < source.getHeight(); y++) {
            for (int x = 0; x < source.getWidth(); x++) {
                source.setRGB(x, y, (x * 6) << 16 | (y * 12) << 8 | (x + y) * 4);
            }
        }
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(source, "png", png);
        try (HSLFSlideShow ppt = new HSLFSlideShow(); PDDocument doc = new PDDocument()) {
            ppt.setPageSize(new Dimension(80, 40));
            HSLFSlide slide = ppt.createSlide();
            HSLFPictureShape picture = slide.createPicture(ppt.addPicture(png.toByteArray(), PictureType.PNG));
            picture.setAnchor(new Rectangle2D.Double(0, 0, 80, 40));
            PDFormXObject form = SafeImageRenderer.drawForm(doc, slide, 80, 40, null);
            List<PDImageXObject> images = new ArrayList<>();
            collect(form.getResources(), images);
            assertEquals(1, images.size());
            BufferedImage drawn = images.get(0).getImage();
            assertEquals(source.getWidth(), drawn.getWidth());
            assertEquals(source.getHeight(), drawn.getHeight());
            assertArrayEquals(pixels(source), pixels(drawn));
        }
    }

    @Test
    void aDrawnPictureIsNotKeptDecodedWhileTheRestIsDrawn() throws Exception {
        try (PDDocument doc = new PDDocument()) {
            Metafiles.Checked g = new Metafiles.Checked(doc, 80, 40);
            WeakReference<BufferedImage> first = drawFresh(g, 0x204060);
            WeakReference<BufferedImage> second = drawFresh(g, 0x806040);
            for (int i = 0; i < 50 && (first.get() != null || second.get() != null); i++) {
                System.gc();
                Thread.sleep(10);
            }
            assertNull(first.get(), "the first picture is still decoded");
            assertNull(second.get(), "the second picture is still decoded");
            g.dispose();
            List<PDImageXObject> images = new ArrayList<>();
            collect(g.getXFormObject().getResources(), images);
            assertEquals(2, images.size());
            assertEquals(0x204060, images.get(0).getImage().getRGB(3, 3) & 0xFFFFFF);
            assertEquals(0x806040, images.get(1).getImage().getRGB(3, 3) & 0xFFFFFF);
        }
    }

    @Test
    void aPictureDrawnTwiceIsStoredOnce() throws Exception {
        BufferedImage picture = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        try (PDDocument doc = new PDDocument()) {
            Metafiles.Checked g = new Metafiles.Checked(doc, 80, 40);
            g.drawImage(picture, 0, 0, null);
            System.gc();
            g.drawImage(picture, 40, 0, null);
            g.dispose();
            List<PDImageXObject> images = new ArrayList<>();
            collect(g.getXFormObject().getResources(), images);
            assertEquals(1, images.size());
        }
    }

    // Only the weak reference leaves this frame, so nothing in the test keeps the picture alive
    private static WeakReference<BufferedImage> drawFresh(Metafiles.Checked g, int rgb) {
        BufferedImage picture = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                picture.setRGB(x, y, rgb);
            }
        }
        g.drawImage(picture, 0, 0, null);
        return new WeakReference<>(picture);
    }

    private static void collect(PDResources resources, List<PDImageXObject> out) throws Exception {
        assertNotNull(resources);
        for (COSName name : resources.getXObjectNames()) {
            PDXObject x = resources.getXObject(name);
            if (x instanceof PDImageXObject image) {
                out.add(image);
            } else if (x instanceof PDFormXObject inner && inner.getResources() != null) {
                collect(inner.getResources(), out);
            }
        }
    }

    private static int[] pixels(BufferedImage image) {
        int[] rgb = image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
        for (int i = 0; i < rgb.length; i++) {
            rgb[i] &= 0xFFFFFF;
        }
        return rgb;
    }
}
