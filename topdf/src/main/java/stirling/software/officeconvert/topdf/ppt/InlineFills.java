package stirling.software.officeconvert.topdf.ppt;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherComplexProperty;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.hslf.blip.DIB;
import org.apache.poi.hslf.usermodel.HSLFGroupShape;
import org.apache.poi.hslf.usermodel.HSLFPictureData;
import org.apache.poi.hslf.usermodel.HSLFShape;
import org.apache.poi.hslf.usermodel.HSLFSheet;
import org.apache.poi.hslf.usermodel.HSLFSlideShow;
import org.apache.poi.sl.usermodel.PictureData.PictureType;
import org.apache.poi.util.LittleEndian;

import stirling.software.officeconvert.topdf.io.PictureDecoder;

final class InlineFills {

    private static final int MAX_DEPTH = 64;

    private static final int MAX_BYTES = 32 << 20;

    private InlineFills() {}

    static void apply(HSLFSlideShow ppt) {
        for (HSLFSheet sheet : ppt.getSlides()) {
            shapes(ppt, sheet.getShapes(), 0);
        }
        for (HSLFSheet sheet : ppt.getSlideMasters()) {
            shapes(ppt, sheet.getShapes(), 0);
        }
        for (HSLFSheet sheet : ppt.getTitleMasters()) {
            shapes(ppt, sheet.getShapes(), 0);
        }
    }

    private static void shapes(HSLFSlideShow ppt, List<HSLFShape> list, int depth) {
        if (list == null || depth > MAX_DEPTH) {
            return;
        }
        for (HSLFShape s : list) {
            if (s instanceof HSLFGroupShape g) {
                shapes(ppt, g.getShapes(), depth + 1);
            }
            try {
                fix(ppt, s);
            } catch (IOException | RuntimeException e) {
                continue;
            }
        }
    }

    private static void fix(HSLFSlideShow ppt, HSLFShape s) throws IOException {
        AbstractEscherOptRecord opt = s.getEscherOptRecord();
        if (opt == null || !(opt.lookup(EscherPropertyTypes.FILL__PATTERNTEXTURE) instanceof EscherComplexProperty c)) {
            return;
        }
        byte[] blip = c.getComplexData();
        if (blip.length < 25 || blip.length > MAX_BYTES) {
            return;
        }
        int inst = LittleEndian.getUShort(blip, 0) >> 4;
        PictureType type = switch (LittleEndian.getUShort(blip, 2)) {
            case 0xF01D -> PictureType.JPEG;
            case 0xF01E -> PictureType.PNG;
            case 0xF01F -> PictureType.DIB;
            case 0xF029 -> PictureType.TIFF;
            default -> null;
        };
        long size = LittleEndian.getUInt(blip, 4);
        int start = 8 + 16 + ((inst & 1) == 1 ? 16 : 0) + 1;
        if (type == null || size + 8 > blip.length || start >= 8 + size) {
            return;
        }
        byte[] data = Arrays.copyOfRange(blip, start, (int) (8 + size));
        if (type == PictureType.TIFF) {
            data = png(data);
            type = PictureType.PNG;
        } else if (type == PictureType.DIB) {
            data = DIB.addBMPHeader(data);
        }
        if (data == null) {
            return;
        }
        HSLFPictureData picture = ppt.addPicture(data, type);
        opt.removeEscherProperty(EscherPropertyTypes.FILL__PATTERNTEXTURE);
        s.getFill().setPictureData(picture);
    }

    private static byte[] png(byte[] tiff) throws IOException {
        BufferedImage image = PictureDecoder.readRaster(tiff, PictureDecoder.DECODE_PIXELS);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        return image != null && ImageIO.write(image, "png", out) ? out.toByteArray() : null;
    }
}
