package stirling.software.officeconvert.legacy;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

import org.apache.pdfbox.pdmodel.PDDocument;

import stirling.software.officeconvert.OfficeConvert;
import stirling.software.officeconvert.PdfToPptx;
import stirling.software.officeconvert.memory.Admission;
import stirling.software.officeconvert.slides.SlideConversion;

public final class PdfToPpt {

    private PdfToPpt() {}

    public static void convert(Path pdf, Path ppt, PdfToPptx.Options options) throws IOException {
        SlideConversion.convert(pdf, ppt, options, PptWriter::new);
    }

    public static void convert(PDDocument doc, OutputStream out, PdfToPptx.Options options) throws IOException {
        SlideConversion.convert(doc, out, options, PptWriter::new);
    }

    /** As {@link OfficeConvert#convert(Path, Path, OfficeConvert.Settings)} for a .ppt: on its own worker thread, stopped
     * with {@link OfficeConvert.TimedOut} at the settings' timeout. */
    public static void convert(Path pdf, Path ppt, OfficeConvert.Settings settings) throws IOException {
        Objects.requireNonNull(pdf, "pdf");
        Objects.requireNonNull(ppt, "ppt");
        Objects.requireNonNull(settings, "settings");
        Admission.readmitting(() -> {
            OfficeConvert.run(settings.timeout(), () -> {
                convert(pdf, ppt, settings.slides());
                return null;
            });
            return null;
        });
    }

    /** As {@link OfficeConvert#convert(PDDocument, OutputStream, OfficeConvert.Format, OfficeConvert.Settings)} for a
     * .ppt: the stream receives the file only once the conversion succeeded and stays open. */
    public static void convert(PDDocument doc, OutputStream out, OfficeConvert.Settings settings) throws IOException {
        Objects.requireNonNull(doc, "doc");
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(settings, "settings");
        // The worker writes a private file, so one that outlives the timeout never touches the caller's stream
        Path part = Files.createTempFile("office-convert-", ".part");
        try {
            OfficeConvert.run(settings.timeout(), () -> {
                try (OutputStream os = new BufferedOutputStream(Files.newOutputStream(part), 1 << 16)) {
                    convert(doc, os, settings.slides());
                } finally {
                    if (Thread.currentThread().isInterrupted()) {
                        deleteQuietly(part);
                    }
                }
                return null;
            });
            try {
                Files.copy(part, out);
                out.flush();
            } catch (InterruptedIOException e) {
                // the caller's own stream may have swallowed the interrupt that stopped it; not a socket timeout
                if (e.getClass() == InterruptedIOException.class) {
                    Thread.currentThread().interrupt();
                }
                throw e;
            }
        } finally {
            deleteQuietly(part);
        }
    }

    private static void deleteQuietly(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // an abandoned worker may still hold it open; it deletes the file itself when it stops
        }
    }
}
