package stirling.software.officeconvert.topdf.ppt;

import java.awt.color.ColorSpace;
import java.awt.image.BufferedImage;
import java.awt.image.ComponentColorModel;
import java.awt.image.DataBuffer;
import java.awt.image.Raster;
import java.util.function.UnaryOperator;

import org.apache.poi.ddf.AbstractEscherOptRecord;
import org.apache.poi.ddf.EscherPropertyTypes;
import org.apache.poi.ddf.EscherSimpleProperty;
import org.apache.poi.hslf.usermodel.HSLFPictureShape;
import org.apache.poi.sl.usermodel.PictureShape;

final class PictureLevels {

    private static final int NORMAL_CONTRAST = 0x10000;

    private PictureLevels() {}

    static UnaryOperator<BufferedImage> filter(PictureShape<?, ?> shape) {
        if (!(shape instanceof HSLFPictureShape p)) {
            return null;
        }
        try {
            AbstractEscherOptRecord opt = p.getEscherOptRecord();
            int contrast = value(opt, EscherPropertyTypes.BLIP__CONTRASTSETTING, NORMAL_CONTRAST);
            int bright = value(opt, EscherPropertyTypes.BLIP__BRIGHTNESSSETTING, 0);
            if (contrast == NORMAL_CONTRAST && bright == 0 || contrast < 0) {
                return null;
            }
            // Above 0x10000 the value is still the slope in 16.16: PowerPoint stores x% as 50/(100-x)
            int[] map = map(contrast / (double) NORMAL_CONTRAST, bright / 32768.0);
            return img -> levels(img, map);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static int value(AbstractEscherOptRecord opt, EscherPropertyTypes type, int fallback) {
        return opt != null && opt.lookup(type) instanceof EscherSimpleProperty p ? p.getPropertyValue() : fallback;
    }

    private static int[] map(double contrast, double bright) {
        double b = Math.max(-1, Math.min(1, bright));
        double offset = 128 + 255 * b / (1 + Math.abs(b));
        int[] map = new int[256];
        for (int i = 0; i < 256; i++) {
            map[i] = (int) Math.max(0, Math.min(255, Math.round(contrast * (i - 128) + offset)));
        }
        return map;
    }

    private static BufferedImage levels(BufferedImage src, int[] map) {
        // ImageIO tags greyscale as linear CS_GRAY, so getRGB would lift the samples the unfiltered path writes raw
        int transfer = src.getRaster().getTransferType();
        if (src.getColorModel() instanceof ComponentColorModel cm && !cm.isAlphaPremultiplied()
                && (transfer == DataBuffer.TYPE_BYTE || transfer == DataBuffer.TYPE_USHORT)
                && cm.getColorSpace().getType() == ColorSpace.TYPE_GRAY && cm.getNumColorComponents() == 1) {
            return grayLevels(src, cm, map);
        }
        int w = src.getWidth();
        int h = src.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            src.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                int px = row[x];
                row[x] = px & 0xFF000000 | map[px >> 16 & 0xFF] << 16 | map[px >> 8 & 0xFF] << 8 | map[px & 0xFF];
            }
            out.setRGB(0, y, w, 1, row, 0, w);
        }
        return out;
    }

    private static BufferedImage grayLevels(BufferedImage src, ComponentColorModel cm, int[] map) {
        int w = src.getWidth();
        int h = src.getHeight();
        Raster raster = src.getRaster();
        int grayMax = (1 << cm.getComponentSize(0)) - 1;
        int alphaMax = cm.hasAlpha() ? (1 << cm.getComponentSize(1)) - 1 : 0;
        BufferedImage out = new BufferedImage(w, h,
                cm.hasAlpha() ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_BYTE_GRAY);
        int[] gray = new int[w];
        int[] alpha = new int[w];
        for (int y = 0; y < h; y++) {
            raster.getSamples(0, y, w, 1, 0, gray);
            for (int x = 0; x < w; x++) {
                gray[x] = map[(int) ((long) gray[x] * 255 / grayMax)];
            }
            if (cm.hasAlpha()) {
                raster.getSamples(0, y, w, 1, 1, alpha);
                for (int x = 0; x < w; x++) {
                    gray[x] = (int) ((long) alpha[x] * 255 / alphaMax) << 24 | gray[x] * 0x010101;
                }
                out.setRGB(0, y, w, 1, gray, 0, w);
            } else {
                out.getRaster().setSamples(0, y, w, 1, 0, gray);
            }
        }
        return out;
    }
}
