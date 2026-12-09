package stirling.software.officeconvert.topdf.ppt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.poi.hslf.usermodel.HSLFPictureData;
import org.apache.poi.hslf.usermodel.HSLFPictureShape;
import org.apache.poi.hslf.usermodel.HSLFSlide;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.sl.usermodel.PictureData.PictureType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import stirling.software.officeconvert.topdf.OfficeToPdf;

class PptMaskedWmfTest {

    @TempDir
    Path dir;

    private static void stretchDib(ByteBuffer b, int rop, int colour0, int colour1, int size) {
        b.putInt(54).putShort((short) 0x0F43).putInt(rop).putShort((short) 0);
        b.putShort((short) 8).putShort((short) 8).putShort((short) 0).putShort((short) 0);
        b.putShort((short) 100).putShort((short) 100).putShort((short) 0).putShort((short) 0);
        b.putInt(40).putInt(8).putInt(8).putShort((short) 1).putShort((short) 1).putInt(0).putInt(size);
        b.putInt(0).putInt(0).putInt(2).putInt(0);
        b.putInt(colour0).putInt(colour1);
        for (int row = 0; row < 8; row++) {
            b.put((byte) 0x0F).put((byte) 0).put((byte) 0).put((byte) 0);
        }
    }

    private static byte[] wmf(int maskSize, int paint0, int paint1) {
        ByteBuffer b = ByteBuffer.allocate(22 + 18 + 10 + 10 + 108 + 108 + 6).order(ByteOrder.LITTLE_ENDIAN);
        short[] placeable = {(short) 0xCDD7, (short) 0x9AC6, 0, 0, 0, 100, 100, 100, 0, 0};
        short sum = 0;
        for (short s : placeable) {
            b.putShort(s);
            sum ^= s;
        }
        b.putShort(sum);
        b.putShort((short) 1).putShort((short) 9).putShort((short) 0x0300).putInt(b.capacity() / 2 - 11)
                .putShort((short) 0).putInt(54).putShort((short) 0);
        b.putInt(5).putShort((short) 0x020B).putShort((short) 0).putShort((short) 0);
        b.putInt(5).putShort((short) 0x020C).putShort((short) 100).putShort((short) 100);
        stretchDib(b, 0x008800C6, 0xFFFFFF, 0x000000, maskSize);
        stretchDib(b, 0x00EE0086, paint0, paint1, 32);
        b.putInt(3).putShort((short) 0);
        return b.array();
    }

    private BufferedImage render(byte[] wmf) throws IOException {
        byte[] ppt;
        try (HSLFSlideShow show = new HSLFSlideShow(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            HSLFSlide slide = show.createSlide();
            HSLFPictureData data = show.addPicture(wmf, PictureType.WMF);
            HSLFPictureShape pic = slide.createPicture(data);
            pic.setAnchor(new Rectangle2D.Double(100, 100, 200, 200));
            show.write(out);
            ppt = out.toByteArray();
        }
        Path in = dir.resolve("masked.ppt");
        Files.write(in, ppt);
        Path pdf = dir.resolve("masked.pdf");
        OfficeToPdf.convert(in, pdf);
        try (PDDocument d = Loader.loadPDF(pdf.toFile())) {
            return new PDFRenderer(d).renderImageWithDPI(0, 72);
        }
    }

    @Test
    void aMaskAndImagePairDrawsOnlyTheMaskedPartOfTheImage() throws IOException {
        BufferedImage img = render(wmf(32, 0x000000, 0xFF0000));
        assertEquals(0xFFFFFF, img.getRGB(150, 200) & 0xFFFFFF, "left half stays clear");
        assertEquals(0xFF0000, img.getRGB(250, 200) & 0xFFFFFF, "right half shows the image");
    }

    @Test
    void anImageColouredUnderTheClearPartOfTheMaskOrsIntoTheWhiteSlide() throws IOException {
        BufferedImage img = render(wmf(32, 0x00FF00, 0xFF0000));
        assertEquals(0xFFFFFF, img.getRGB(150, 200) & 0xFFFFFF, "left half stays white");
        assertEquals(0xFF0000, img.getRGB(250, 200) & 0xFFFFFF, "right half shows the image");
    }

    @Test
    void aMaskThatCannotBeReadLeavesTheImageToBeDrawn() throws IOException {
        BufferedImage img = render(wmf(100_000_001, 0x000000, 0xFF0000));
        assertNotEquals(0xFFFFFF, img.getRGB(250, 200) & 0xFFFFFF, "the picture is still drawn");
    }
}
