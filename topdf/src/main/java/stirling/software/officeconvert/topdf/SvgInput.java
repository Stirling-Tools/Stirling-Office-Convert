package stirling.software.officeconvert.topdf;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipException;

import stirling.software.officeconvert.memory.Admission;
import stirling.software.officeconvert.topdf.OfficeToPdf.Format;
import stirling.software.officeconvert.topdf.OfficeToPdf.Options;
import stirling.software.officeconvert.topdf.OfficeToPdf.Result;
import stirling.software.officeconvert.topdf.html.SvgPages;
import stirling.software.officeconvert.topdf.pdf.PdfOutput;

final class SvgInput {

    static final long MAX_BYTES = 64L << 20;

    private SvgInput() {}

    static boolean is(Path source, Format requested) {
        if (requested != null) {
            return requested == Format.SVG;
        }
        Path name = source.getFileName();
        String n = name == null ? "" : name.toString().toLowerCase(Locale.ROOT);
        return n.endsWith(".svg") || n.endsWith(".svgz");
    }

    static long estimate(long bytes) {
        long v = 2 * Admission.BASE_BYTES + Math.max(0, bytes) * 48 + (48L << 20);
        return v < 0 ? Long.MAX_VALUE : v;
    }

    static Long estimate(Path source) throws IOException {
        return is(source, null) ? estimate(unpacked(source)) : null;
    }

    /**
     * The size of the SVG text: the file's size, or for gzip what it unpacks to, counted up to one byte past
     * {@link #MAX_BYTES}. A damaged gzip stream counts what unpacks before the damage.
     */
    private static long unpacked(Path source) throws IOException {
        long size = Files.size(source);
        try (InputStream in = new BufferedInputStream(Files.newInputStream(source))) {
            in.mark(2);
            byte[] head = in.readNBytes(2);
            if (head.length < 2 || (head[0] & 0xFF) != 0x1F || (head[1] & 0xFF) != 0x8B) {
                return size;
            }
            in.reset();
            long total = 0;
            try (InputStream z = new GZIPInputStream(in)) {
                byte[] buf = new byte[1 << 16];
                int n;
                while (total <= MAX_BYTES && (n = z.read(buf)) > 0) {
                    total += n;
                }
            } catch (ZipException | EOFException damaged) {
                // the drawing is refused only after unpacking up to the damage
            } catch (StackOverflowError deep) {
                // GZIPInputStream.read recurses once per gzip member that unpacks to nothing
                throw new IOException("The SVGZ file could not be unpacked: it has too many gzip members", deep);
            }
            return Math.max(size, Math.min(total, MAX_BYTES + 1));
        }
    }

    static Result render(Path source, Format requested, OutputStream sink, Options options) throws IOException {
        if (!is(source, requested)) {
            return null;
        }
        long bytes = Files.size(source);
        if (bytes > MAX_BYTES) {
            throw new IOException("The SVG file is larger than " + (MAX_BYTES >> 20) + " MB");
        }
        long unpacked = unpacked(source);
        if (unpacked > MAX_BYTES) {
            throw new IOException("The SVGZ file unpacks to more than " + (MAX_BYTES >> 20) + " MB");
        }
        List<String> warnings = new ArrayList<>();
        boolean truncated;
        try (Admission.Ticket _ = Admission.jvm().enter(estimate(unpacked));
                PdfOutput output = new PdfOutput(options.fontLibrary(), options.maxScratchBytes())) {
            truncated = SvgPages.draw(Files.readAllBytes(source), output, options.fontLibrary(), warnings);
            OfficeToPdf.stopIfInterrupted();
            output.save(sink);
        }
        return new Result(1, truncated, warnings);
    }
}
