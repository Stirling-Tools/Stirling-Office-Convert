package stirling.software.officeconvert.topdf.io;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.LinearGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.TexturePaint;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferByte;
import java.awt.image.ImageObserver;
import java.awt.image.IndexColorModel;
import java.awt.image.RenderedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.AttributedCharacterIterator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.graphics.form.PDFormXObject;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.poi.hemf.usermodel.HemfPicture;
import org.apache.poi.hwmf.draw.HwmfDrawProperties;
import org.apache.poi.hwmf.draw.HwmfGraphics;
import org.apache.poi.hwmf.draw.HwmfGraphicsState;
import org.apache.poi.hwmf.record.HwmfBrushStyle;
import org.apache.poi.hwmf.record.HwmfColorRef;
import org.apache.poi.hwmf.record.HwmfFill;
import org.apache.poi.hwmf.record.HwmfMisc;
import org.apache.poi.hwmf.record.HwmfPenStyle;
import org.apache.poi.hwmf.record.HwmfRecord;
import org.apache.poi.hwmf.record.HwmfTernaryRasterOp;
import org.apache.poi.hwmf.record.HwmfText;
import org.apache.poi.hwmf.usermodel.HwmfPicture;
import org.apache.poi.sl.draw.DrawFactory;
import org.apache.poi.sl.draw.Drawable;
import org.apache.poi.sl.usermodel.Background;
import org.apache.poi.sl.usermodel.MasterSheet;
import org.apache.poi.sl.usermodel.Sheet;
import org.apache.poi.sl.usermodel.Slide;

import de.rototor.pdfbox.graphics2d.IPdfBoxGraphics2DFontTextDrawer;
import de.rototor.pdfbox.graphics2d.IPdfBoxGraphics2DImageEncoder;
import de.rototor.pdfbox.graphics2d.PdfBoxGraphics2D;

final class Metafiles {

    static final long MAX_DRAW_CALLS = 2_000_000;

    private static final float MAX_SIDE = 14_400f;

    private static final float RASTER_DPI = 150f;

    private static final int EMR_COMMENT = 70;

    private static final int EMF_PLUS = 0x2B464D45;

    private static final int EMF_PLUS_HEADER = 0x4001;

    private static final int DUAL_MODE = 1;

    private static final java.util.Set<Integer> UNDRAWN_PLUS = java.util.Set.of(0x400C, 0x400D, 0x400E, 0x400F, 0x4010,
            0x4011, 0x4012, 0x4016, 0x4017, 0x4018, 0x4019, 0x401C, 0x4027, 0x4028, 0x4029, 0x402D, 0x402E, 0x402F,
            0x4035, 0x4037);

    private static final long RASTER_PIXELS = 8_000_000;

    private static final long PAINT_PIXELS = 250_000;

    private static final double PAINT_SCALE = 1;

    private static final long PAINT_BUDGET = 4_000_000;

    private static final int PAINT_SAMPLE = 8;

    private static final Map<PDDocument, AtomicLong> PAINTED = Collections.synchronizedMap(new WeakHashMap<>());

    private Metafiles() {}

    @FunctionalInterface
    private interface Painter {
        void paint(Graphics2D g, Rectangle2D bounds);
    }

    static DecodedPicture render(PDDocument doc, byte[] data, PictureDecoder.Kind kind) throws IOException {
        if (data.length > PictureDecoder.MAX_METAFILE_BYTES) {
            throw new IOException("The metafile is too large: " + data.length + " bytes");
        }
        if (kind != PictureDecoder.Kind.PICT) {
            MetafileGuard.check(data, kind == PictureDecoder.Kind.EMF, PictureDecoder.DECODE_PIXELS,
                    2 * PictureDecoder.DECODE_PIXELS);
        }
        Painter painter;
        Rectangle2D bounds;
        try {
            if (kind == PictureDecoder.Kind.PICT) {
                Pict pict = Pict.read(data);
                bounds = pict.bounds();
                painter = pict::draw;
            } else if (kind == PictureDecoder.Kind.EMF) {
                HemfPicture emf = new HemfPicture(new ByteArrayInputStream(data));
                return emf(doc, emf, movedTextWindow(emf) ? null : EmfFrames.of(emf.getHeader()),
                        dualMode(data) && undrawnPlus(data));
            } else {
                HwmfPicture wmf = new HwmfPicture(new ByteArrayInputStream(data));
                bounds = wmf.getBoundsInPoints();
                if (!(bounds.getWidth() > 0 && bounds.getHeight() > 0)) {
                    Rectangle2D raw = wmf.getBounds();
                    double k = 72.0 / (wmf.getPlaceableHeader() == null ? 1440
                            : wmf.getPlaceableHeader().getUnitsPerInch());
                    bounds = new Rectangle2D.Double(0, 0, Math.abs(raw.getWidth()) * k, Math.abs(raw.getHeight()) * k);
                }
                painter = (g, r) -> drawWmf(wmf, g, r);
            }
        } catch (RuntimeException e) {
            throw new IOException("The metafile could not be read: " + e.getMessage(), e);
        }
        return render(doc, kind, painter, bounds);
    }

    static DecodedPicture emfPage(PDDocument doc, byte[] data) throws IOException {
        if (data.length > PictureDecoder.MAX_METAFILE_BYTES) {
            throw new IOException("The metafile is too large: " + data.length + " bytes");
        }
        MetafileGuard.check(data, true, PictureDecoder.DECODE_PIXELS, 2 * PictureDecoder.DECODE_PIXELS);
        try {
            HemfPicture emf = new HemfPicture(new ByteArrayInputStream(data));
            return emf(doc, emf, EmfFrames.page(emf.getHeader()), dualMode(data));
        } catch (RuntimeException e) {
            throw new IOException("The metafile could not be read: " + e.getMessage(), e);
        }
    }

    static DecodedPicture emf(PDDocument doc, HemfPicture emf) throws IOException {
        return emf(doc, emf, movedTextWindow(emf) ? null : EmfFrames.of(emf.getHeader()), false);
    }

    private static boolean movedTextWindow(HemfPicture emf) {
        boolean moved = false;
        int n = 0;
        for (org.apache.poi.hemf.record.emf.HemfRecord r : emf) {
            if (++n > 100_000) {
                return false;
            }
            if (r instanceof org.apache.poi.hemf.record.emf.HemfMisc.EmfSetMapMode m
                    && m.getMapMode() != org.apache.poi.hwmf.record.HwmfMapMode.MM_TEXT) {
                return false;
            }
            if (r instanceof org.apache.poi.hemf.record.emf.HemfWindowing.EmfSetWindowOrgEx o
                    && (o.getOrigin().getX() != 0 || o.getOrigin().getY() != 0)) {
                moved = true;
            }
        }
        return moved;
    }

    static boolean undrawnPlus(byte[] emf) {
        ByteBuffer b = ByteBuffer.wrap(emf).order(ByteOrder.LITTLE_ENDIAN);
        int at = 0;
        while (at >= 0 && at <= emf.length - 8) {
            int type = b.getInt(at);
            int size = b.getInt(at + 4);
            if (size < 8 || size > emf.length - at) {
                return false;
            }
            if (type == EMR_COMMENT && size >= 16 && b.getInt(at + 12) == EMF_PLUS) {
                int end = at + size;
                int p = at + 16;
                while (p <= end - 12) {
                    int record = b.getShort(p) & 0xFFFF;
                    int length = b.getInt(p + 4);
                    if (UNDRAWN_PLUS.contains(record)) {
                        return true;
                    }
                    if (length < 12) {
                        break;
                    }
                    p += length;
                }
            }
            at += size;
        }
        return false;
    }

    static boolean dualMode(byte[] emf) {
        if (emf.length < 8) {
            return false;
        }
        ByteBuffer b = ByteBuffer.wrap(emf).order(ByteOrder.LITTLE_ENDIAN);
        int at = b.getInt(4);
        return at > 0 && at <= emf.length - 20 && b.getInt(at) == EMR_COMMENT && b.getInt(at + 12) == EMF_PLUS
                && (b.getShort(at + 16) & 0xFFFF) == EMF_PLUS_HEADER && (b.getShort(at + 18) & DUAL_MODE) != 0;
    }

    private static DecodedPicture emf(PDDocument doc, HemfPicture emf, EmfFrames.Placement place, boolean emfOnly)
            throws IOException {
        Rectangle2D bounds = place == null ? emf.getBoundsInPoints()
                : new Rectangle2D.Double(0, 0, place.widthPoints(), place.heightPoints());
        Painter painter = (g, r) -> {
            if (place == null) {
                EmfDrawing.draw(emf, g, r, emfOnly);
            } else {
                g.setRenderingHint(Drawable.EMF_FORCE_HEADER_BOUNDS, true);
                EmfDrawing.draw(emf, g, place.target(r), emfOnly);
            }
        };
        return render(doc, PictureDecoder.Kind.EMF, painter, bounds);
    }

    private static DecodedPicture render(PDDocument doc, PictureDecoder.Kind kind, Painter painter, Rectangle2D bounds)
            throws IOException {
        float w = side(bounds.getWidth());
        float h = side(bounds.getHeight());
        stopIfInterrupted();
        try {
            return vector(doc, kind, painter, w, h);
        } catch (Stop e) {
            throw e.io();
        } catch (IOException | RuntimeException e) {
            stopIfInterrupted();
        } catch (StackOverflowError e) {
            throw new IOException("The metafile nests too deeply to draw", e);
        } catch (OutOfMemoryError e) {
            throw new IOException("The metafile needs too much memory to draw", e);
        }
        try {
            return raster(doc, kind, painter, w, h);
        } catch (Stop e) {
            throw e.io();
        } catch (RuntimeException e) {
            throw new IOException("The metafile could not be drawn: " + e.getMessage(), e);
        } catch (StackOverflowError e) {
            throw new IOException("The metafile nests too deeply to draw", e);
        } catch (OutOfMemoryError e) {
            throw new IOException("The metafile needs too much memory to draw", e);
        }
    }

    // POI's own WMF drawing, except that a pattern copy fills its rectangle with the brush as Windows does
    static void drawWmf(HwmfPicture wmf, Graphics2D g, Rectangle2D target) {
        HwmfGraphicsState state = new HwmfGraphicsState();
        state.backup(g);
        try {
            Rectangle2D inner = wmf.getInnnerBounds();
            if (inner == null) {
                inner = wmf.getBounds();
            }
            g.translate(target.getCenterX(), target.getCenterY());
            g.scale(target.getWidth() / inner.getWidth(), target.getHeight() / inner.getHeight());
            g.translate(-inner.getCenterX(), -inner.getCenterY());
            HwmfGraphics ctx = new HwmfGraphics(g, inner);
            HwmfDrawProperties props = ctx.getProperties();
            props.setViewportOrg(inner.getX(), inner.getY());
            props.setViewportExt(inner.getWidth(), inner.getHeight());
            List<HwmfRecord> records = wmf.getRecords();
            for (int i = 0; i < records.size(); i++) {
                HwmfRecord r = records.get(i);
                if (r instanceof HwmfFill.WmfPatBlt blt && blt.getRasterOperation() == HwmfTernaryRasterOp.PATCOPY) {
                    fillWith(ctx, blt.getBounds(), null);
                    continue;
                }
                if (i + 1 < records.size() && r instanceof HwmfFill.WmfStretchDib mask
                        && records.get(i + 1) instanceof HwmfFill.WmfStretchDib paint && masked(ctx, mask, paint)) {
                    i++;
                    continue;
                }
                if (r instanceof HwmfText.WmfExtTextOut text && text.getOptions().isOpaque()
                        && text.getBounds() != null && !text.getBounds().isEmpty()) {
                    fillWith(ctx, text.getBounds(), ctx.getProperties().getBackgroundColor());
                }
                r.draw(ctx);
            }
        } finally {
            state.restore(g);
        }
    }

    static boolean hasMaskedBitmaps(HwmfPicture wmf) {
        List<HwmfRecord> records = wmf.getRecords();
        for (int i = 0; i + 1 < records.size(); i++) {
            if (records.get(i) instanceof HwmfFill.WmfStretchDib mask
                    && records.get(i + 1) instanceof HwmfFill.WmfStretchDib paint && pair(mask, paint)) {
                return true;
            }
        }
        return false;
    }

    private static boolean pair(HwmfFill.WmfStretchDib mask, HwmfFill.WmfStretchDib paint) {
        return mask.getRasterOperation() == HwmfTernaryRasterOp.SRCAND
                && paint.getRasterOperation() == HwmfTernaryRasterOp.SRCPAINT
                && mask.getDstBounds().equals(paint.getDstBounds())
                && mask.getSrcBounds().equals(paint.getSrcBounds());
    }

    private static boolean masked(HwmfGraphics ctx, HwmfFill.WmfStretchDib mask, HwmfFill.WmfStretchDib paint) {
        if (!pair(mask, paint)) {
            return false;
        }
        BufferedImage m = image(mask);
        BufferedImage p = image(paint);
        if (m == null || p == null || m.getWidth() != p.getWidth() || m.getHeight() != p.getHeight()) {
            return false;
        }
        BufferedImage out = new BufferedImage(p.getWidth(), p.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < p.getHeight(); y++) {
            for (int x = 0; x < p.getWidth(); x++) {
                int under = m.getRGB(x, y) & 0xFFFFFF;
                if (under == 0) {
                    out.setRGB(x, y, 0xFF000000 | p.getRGB(x, y));
                } else if (under != 0xFFFFFF) {
                    return false;
                }
            }
        }
        HwmfDrawProperties props = ctx.getProperties();
        HwmfMisc.WmfSetBkMode.HwmfBkMode mode = props.getBkMode();
        props.setRasterOp3(HwmfTernaryRasterOp.SRCCOPY);
        props.setBkMode(HwmfMisc.WmfSetBkMode.HwmfBkMode.TRANSPARENT);
        ctx.drawImage(out, paint.getSrcBounds(), paint.getDstBounds());
        props.setBkMode(mode);
        return true;
    }

    private static BufferedImage image(HwmfFill.WmfStretchDib dib) {
        try {
            byte[] b = dib.getBitmap().getBMPData();
            if (b == null || b.length < 54) {
                return null;
            }
            ByteBuffer in = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
            int header = in.getInt(14);
            int w = in.getInt(18);
            int h = in.getInt(22);
            long rows = Math.abs((long) h);
            if (w <= 0 || rows == 0 || w * rows > SafeImageRenderer.MAX_IMAGE_PIXELS) {
                return null;
            }
            if (in.getShort(28) != 1) {
                return dib.getImage(Color.BLACK, Color.WHITE, false);
            }
            int bits = in.getInt(10);
            int stride = (w + 31) / 32 * 4;
            if (in.getInt(30) != 0 || header < 40 || 14L + header + 8 > b.length || bits < 0
                    || stride * rows > b.length - (long) bits) {
                return null;
            }
            int[] palette = {in.getInt(14 + header) & 0xFFFFFF, in.getInt(14 + header + 4) & 0xFFFFFF};
            IndexColorModel colours = new IndexColorModel(1, 2, palette, 0, false, -1, DataBuffer.TYPE_BYTE);
            BufferedImage out = new BufferedImage(w, (int) rows, BufferedImage.TYPE_BYTE_BINARY, colours);
            byte[] packed = ((DataBufferByte) out.getRaster().getDataBuffer()).getData();
            int line = (w + 7) / 8;
            for (int y = 0; y < rows; y++) {
                int row = bits + (int) (h > 0 ? rows - 1 - y : y) * stride;
                System.arraycopy(b, row, packed, y * line, line);
            }
            return out;
        } catch (RuntimeException e) {
            return null;
        }
    }

    // A rectangle filled without its outline, with the current brush or else a solid colour
    private static void fillWith(HwmfGraphics ctx, Rectangle2D area, HwmfColorRef colour) {
        HwmfDrawProperties now = ctx.getProperties();
        HwmfPenStyle pen = now.getPenStyle();
        HwmfBrushStyle style = now.getBrushStyle();
        HwmfColorRef brush = now.getBrushColor();
        now.setPenStyle(HwmfPenStyle.valueOf(5));
        if (colour != null) {
            now.setBrushStyle(HwmfBrushStyle.BS_SOLID);
            now.setBrushColor(colour);
        }
        try {
            ctx.fill(area);
        } finally {
            now.setPenStyle(pen);
            now.setBrushStyle(style);
            now.setBrushColor(brush);
        }
    }

    private static DecodedPicture vector(PDDocument doc, PictureDecoder.Kind kind, Painter painter, float w, float h)
            throws IOException {
        Checked g = new Checked(doc, w, h);
        try {
            SafeImageRenderer.install(g);
            g.setRenderingHint(Drawable.FONT_HANDLER, MetafileFonts.INSTANCE);
            painter.paint(g, new Rectangle2D.Double(0, 0, w, h));
        } finally {
            g.dispose();
        }
        if (g.stopped != null) {
            throw g.stopped;
        }
        return DecodedPicture.vector(kind, g.getXFormObject(), w, h);
    }

    static PDFormXObject sheet(PDDocument doc, Sheet<?, ?> sheet, float w, float h, IPdfBoxGraphics2DFontTextDrawer text)
            throws IOException {
        return sheetPart(doc, sheet, w, h, text, g -> SafeImageRenderer.draw(g, sheet));
    }

    static PDFormXObject shapes(PDDocument doc, Sheet<?, ?> sheet,
            List<? extends org.apache.poi.sl.usermodel.Shape<?, ?>> shapes, float w, float h,
            IPdfBoxGraphics2DFontTextDrawer text) throws IOException {
        return sheetPart(doc, sheet, w, h, text, g -> {
            for (org.apache.poi.sl.usermodel.Shape<?, ?> shape : shapes) {
                SafeImageRenderer.draw(g, shape);
            }
        });
    }

    // Background, master and each shape on a form of its own, so one that fails loses only itself
    static List<PDFormXObject> sheetParts(PDDocument doc, Sheet<?, ?> sheet, float w, float h,
            IPdfBoxGraphics2DFontTextDrawer text, Consumer<Throwable> skipped) throws IOException {
        List<Consumer<Graphics2D>> parts = new ArrayList<>();
        parts.add(g -> {
            Background<?, ?> bg = sheet.getBackground();
            if (bg != null) {
                DrawFactory.getInstance(g).getDrawable(bg).draw(g);
            }
        });
        parts.add(g -> {
            MasterSheet<?, ?> master = sheet.getMasterSheet();
            if (sheet.getFollowMasterGraphics() && master != null) {
                DrawFactory.getInstance(g).getDrawable(master).draw(g);
            }
        });
        try {
            for (org.apache.poi.sl.usermodel.Shape<?, ?> shape : sheet.getShapes()) {
                parts.add(g -> SafeImageRenderer.draw(g, shape));
            }
        } catch (RuntimeException e) {
            skipped.accept(e);
        }
        List<PDFormXObject> forms = new ArrayList<>();
        for (Consumer<Graphics2D> part : parts) {
            try {
                forms.add(sheetPart(doc, sheet, w, h, text, part));
            } catch (InterruptedIOException e) {
                throw e;
            } catch (IOException | RuntimeException | StackOverflowError e) {
                stopIfInterrupted();
                skipped.accept(e);
            }
        }
        return forms;
    }

    private static PDFormXObject sheetPart(PDDocument doc, Sheet<?, ?> sheet, float w, float h,
            IPdfBoxGraphics2DFontTextDrawer text, Consumer<Graphics2D> painter) throws IOException {
        Checked g = new Checked(doc, w, h);
        g.countText = true;
        try {
            if (text != null) {
                g.setFontTextDrawer(text);
            }
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            SafeImageRenderer.install(g);
            if (sheet instanceof Slide<?, ?>) {
                g.setRenderingHint(Drawable.CURRENT_SLIDE, sheet);
            }
            painter.accept(g);
        } catch (Stop e) {
            throw e.io();
        } catch (UncheckedIOException e) {
            throw e.getCause();
        } finally {
            g.dispose();
        }
        if (g.stopped != null) {
            throw g.stopped.io();
        }
        return g.getXFormObject();
    }

    private static DecodedPicture raster(PDDocument doc, PictureDecoder.Kind kind, Painter painter, float w, float h)
            throws IOException {
        double scale = Math.min(RASTER_DPI / 72f, Math.sqrt(RASTER_PIXELS / ((double) w * h)));
        int pw = Math.max(1, (int) Math.round(w * scale));
        int ph = Math.max(1, (int) Math.round(h * scale));
        BufferedImage img = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            SafeImageRenderer.install(g);
            g.setRenderingHint(Drawable.FONT_HANDLER, MetafileFonts.INSTANCE);
            painter.paint(g, new Rectangle2D.Double(0, 0, pw, ph));
        } finally {
            g.dispose();
        }
        stopIfInterrupted();
        PDImageXObject image = FlateImages.encode(doc, img);
        return DecodedPicture.raster(kind, image, w, h);
    }

    private static float side(double v) throws IOException {
        if (!(v > 0) || Double.isInfinite(v)) {
            throw new IOException("The metafile has no drawable size");
        }
        return (float) Math.max(1, Math.min(MAX_SIDE, v));
    }

    private static void stopIfInterrupted() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedIOException("Conversion interrupted");
        }
    }

    private static final class Stop extends RuntimeException {

        private final boolean interrupted;

        Stop(boolean interrupted) {
            super(interrupted ? "Conversion interrupted" : "The metafile draws too much", null, false, false);
            this.interrupted = interrupted;
        }

        IOException io() {
            return interrupted ? new InterruptedIOException(getMessage()) : new IOException(getMessage());
        }
    }

    // Bitmaps inside a metafile go through FlateImages too, a decoded JPEG as its own bytes, each one encoded once
    private static final class Bitmaps implements IPdfBoxGraphics2DImageEncoder {

        private final Map<Image, PDImageXObject> done = new IdentityHashMap<>();

        @Override
        public PDImageXObject encodeImage(PDDocument doc, PDPageContentStream stream, Image image,
                IPdfBoxGraphics2DImageEncoderEnv env) {
            PDImageXObject known = done.get(image);
            if (known != null) {
                return known;
            }
            try {
                PDImageXObject x = image instanceof JpegRaster jpeg ? jpeg.encode(doc)
                        : FlateImages.encode(doc, buffered(image));
                done.put(image, x);
                return x;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        private static BufferedImage buffered(Image image) {
            if (image instanceof BufferedImage b) {
                return b;
            }
            int w = Math.max(1, image.getWidth(null));
            int h = Math.max(1, image.getHeight(null));
            BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = b.createGraphics();
            try {
                g.drawImage(image, 0, 0, null);
            } finally {
                g.dispose();
            }
            return b;
        }
    }

    static final class Checked extends PdfBoxGraphics2D {

        private final AtomicLong painted;

        private long calls;

        private Stop stopped;

        private boolean countText;

        Checked(PDDocument doc, float w, float h) throws IOException {
            super(doc, w, h);
            setImageEncoder(new Bitmaps());
            painted = PAINTED.computeIfAbsent(doc, d -> new AtomicLong());
        }

        private void tick() {
            if (stopped == null && Thread.currentThread().isInterrupted()) {
                stopped = new Stop(true);
            } else if (stopped == null && ++calls > MAX_DRAW_CALLS) {
                stopped = new Stop(false);
            }
            if (stopped != null) {
                throw stopped;
            }
        }

        @Override
        public void draw(Shape s) {
            tick();
            if (s != null && !known(getPaint())) {
                paintRaster((getStroke() == null ? new BasicStroke() : getStroke()).createStrokedShape(s));
                return;
            }
            super.draw(s);
        }

        @Override
        public void fill(Shape s) {
            tick();
            if (s != null && !known(getPaint())) {
                paintRaster(s);
                return;
            }
            super.fill(s);
        }

        private static boolean known(Paint p) {
            return p == null || p instanceof Color || p instanceof GradientPaint || p instanceof TexturePaint
                    || p instanceof LinearGradientPaint || p instanceof RadialGradientPaint
                    || p instanceof org.apache.pdfbox.pdmodel.graphics.shading.ShadingPaint
                    || p.getClass().getName().startsWith("org.apache.pdfbox.");
        }

        private void paintRaster(Shape s) {
            Rectangle2D b = s.getBounds2D();
            if (b.isEmpty() || !Double.isFinite(b.getWidth()) || !Double.isFinite(b.getHeight())) {
                return;
            }
            AffineTransform t = getTransform();
            double scale = PAINT_SCALE * Math.max(1e-3, Math.sqrt(Math.abs(t.getDeterminant())));
            scale = Math.min(scale, Math.sqrt(PAINT_PIXELS / (b.getWidth() * b.getHeight())));
            if (!(scale > 0)) {
                return;
            }
            int pw = (int) Math.max(1, Math.min(MAX_SIDE, Math.ceil(b.getWidth() * scale)));
            int ph = (int) Math.max(1, Math.min(MAX_SIDE, Math.ceil(b.getHeight() * scale)));
            if (painted.addAndGet((long) pw * ph) > PAINT_BUDGET) {
                paintAverage(s, b);
                return;
            }
            BufferedImage img = rasterise(s, b, pw, ph);
            if (img == null) {
                return;
            }
            Paint paint = getPaint();
            setPaint(Color.BLACK);
            try {
                super.drawImage(img, new AffineTransform(b.getWidth() / pw, 0, 0, b.getHeight() / ph, b.getX(),
                        b.getY()), null);
            } finally {
                setPaint(paint);
            }
        }

        private void paintAverage(Shape s, Rectangle2D b) {
            BufferedImage img = rasterise(s, b, PAINT_SAMPLE, PAINT_SAMPLE);
            if (img == null) {
                return;
            }
            long r = 0;
            long gr = 0;
            long bl = 0;
            long a = 0;
            int n = 0;
            for (int y = 0; y < PAINT_SAMPLE; y++) {
                for (int x = 0; x < PAINT_SAMPLE; x++) {
                    int argb = img.getRGB(x, y);
                    int alpha = argb >>> 24;
                    r += ((argb >> 16) & 0xFF) * alpha;
                    gr += ((argb >> 8) & 0xFF) * alpha;
                    bl += (argb & 0xFF) * alpha;
                    a += alpha;
                    n += alpha > 0 ? 1 : 0;
                }
            }
            if (a == 0) {
                return;
            }
            Paint paint = getPaint();
            setPaint(new Color((int) (r / a), (int) (gr / a), (int) (bl / a), (int) Math.min(255, a / n)));
            try {
                super.fill(s);
            } finally {
                setPaint(paint);
            }
        }

        private BufferedImage rasterise(Shape s, Rectangle2D b, int pw, int ph) {
            BufferedImage img = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
            Graphics2D ig = img.createGraphics();
            try {
                ig.setRenderingHints(getRenderingHints());
                ig.scale(pw / b.getWidth(), ph / b.getHeight());
                ig.translate(-b.getX(), -b.getY());
                ig.setPaint(getPaint());
                ig.fill(s);
                return img;
            } catch (RuntimeException e) {
                return null;
            } finally {
                ig.dispose();
            }
        }

        @Override
        public boolean drawImage(Image img, AffineTransform xform, ImageObserver obs) {
            tick();
            return super.drawImage(img, xform, obs);
        }

        @Override
        public boolean drawImage(Image img, int x, int y, ImageObserver observer) {
            tick();
            return super.drawImage(img, x, y, observer);
        }

        @Override
        public boolean drawImage(Image img, int x, int y, int width, int height, ImageObserver observer) {
            tick();
            return super.drawImage(img, x, y, width, height, observer);
        }

        @Override
        public boolean drawImage(Image img, int dx1, int dy1, int dx2, int dy2, int sx1, int sy1, int sx2, int sy2,
                ImageObserver observer) {
            tick();
            return super.drawImage(img, dx1, dy1, dx2, dy2, sx1, sy1, sx2, sy2, observer);
        }

        @Override
        public void drawRenderedImage(RenderedImage img, AffineTransform xform) {
            tick();
            if (img instanceof JpegRaster jpeg) {
                super.drawImage(jpeg, xform, null);
                return;
            }
            if (img instanceof BufferedImage b && !b.isAlphaPremultiplied()) {
                super.drawImage(b, xform, null);
                return;
            }
            super.drawRenderedImage(img, xform);
        }

        @Override
        public void drawString(String str, float x, float y) {
            tick();
            super.drawString(str, x, y);
        }

        @Override
        public void drawString(AttributedCharacterIterator iterator, float x, float y) {
            if (countText) {
                tick();
            }
            super.drawString(iterator, x, y);
        }

        @Override
        public void drawGlyphVector(GlyphVector g, float x, float y) {
            tick();
            super.drawGlyphVector(g, x, y);
        }
    }
}
