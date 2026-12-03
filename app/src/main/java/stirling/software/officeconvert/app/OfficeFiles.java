package stirling.software.officeconvert.app;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

import stirling.software.officeconvert.topdf.OfficeToPdf;
import stirling.software.officeconvert.topdf.io.LegacyOffice;
import stirling.software.officeconvert.topdf.rtf.RtfPackage;
import stirling.software.officeconvert.topdf.odf.OdfDocument;
import stirling.software.officeconvert.topdf.odf.OdfPackage;
import stirling.software.officeconvert.topdf.text.TextFormats;
import stirling.software.officeconvert.topdf.thumbnail.OleThumbnail;

final class OfficeFiles {

    private record Kind(String contentType, String extension) {}

    private static final String OOXML = "application/vnd.openxmlformats-officedocument.";

    private static final List<Kind> KINDS = List.of(
            new Kind(OOXML + "wordprocessingml.document.main+xml", "docx"),
            new Kind("application/vnd.ms-word.document.macroEnabled.main+xml", "docm"),
            new Kind(OOXML + "wordprocessingml.template.main+xml", "dotx"),
            new Kind("application/vnd.ms-word.template.macroEnabledTemplate.main+xml", "dotm"),
            new Kind(OOXML + "presentationml.presentation.main+xml", "pptx"),
            new Kind("application/vnd.ms-powerpoint.presentation.macroEnabled.main+xml", "pptm"),
            new Kind(OOXML + "presentationml.slideshow.main+xml", "ppsx"),
            new Kind("application/vnd.ms-powerpoint.slideshow.macroEnabled.main+xml", "ppsm"),
            new Kind(OOXML + "presentationml.template.main+xml", "potx"),
            new Kind("application/vnd.ms-powerpoint.template.macroEnabled.main+xml", "potm"),
            new Kind(OOXML + "spreadsheetml.sheet.main+xml", "xlsx"),
            new Kind("application/vnd.ms-excel.sheet.macroEnabled.main+xml", "xlsm"),
            new Kind(OOXML + "spreadsheetml.template.main+xml", "xltx"),
            new Kind("application/vnd.ms-excel.template.macroEnabled.main+xml", "xltm"),
            new Kind("application/vnd.ms-visio.drawing.main+xml", "vsdx"),
            new Kind("application/vnd.ms-visio.drawing.macroEnabled.main+xml", "vsdm"),
            new Kind("application/vnd.ms-visio.stencil.main+xml", "vssx"),
            new Kind("application/vnd.ms-visio.template.main+xml", "vstx"),
            new Kind("application/vnd.ms-package.xps-fixeddocumentsequence+xml", "xps"),
            new Kind("application/vnd.openxps-fixeddocumentsequence+xml", "oxps"));

    private static final List<Map.Entry<String, String>> MAIN_PARTS = List.of(Map.entry("word/document.xml", "docx"),
            Map.entry("ppt/presentation.xml", "pptx"), Map.entry("xl/workbook.xml", "xlsx"));

    private static final int MAX_TYPES_BYTES = 1 << 20;

    static final String NOT_OFFICE = "That file is not a PDF or a Word, PowerPoint or Excel document.";

    static final String LEGACY = "Only Word, PowerPoint and Excel files (97-2003, Word 6.0/95 and Excel 5.0/95) convert"
            + " from the binary formats. Save the file as .docx, .pptx or .xlsx.";

    /** A file this demo does not convert at all, as opposed to a damaged one. */
    static final class Unsupported extends IOException {
        Unsupported(String message) {
            super(message);
        }
    }

    private OfficeFiles() {}

    static String family(String extension) {
        return switch (extension) {
            case "docx", "docm", "dotx", "dotm", "doc", "dot", "rtf", "odt", "ott", "fodt", "odm", "sxw", "stw", "xml",
                    "pages", "ofd", "uof", "uot", "wps", "wpt" -> "docx";
            case "pptx", "pptm", "ppsx", "ppsm", "potx", "potm", "ppt", "pps", "pot", "odp", "otp", "fodp", "odg", "otg",
                    "fodg", "sxi", "sti", "sxd", "std", "key", "vsdx", "vsdm", "vssx", "vssm", "vstx", "vstm", "vsd", "vss",
                    "vst", "vsw", "pub", "xps", "oxps", "uop", "dps", "dpt" -> "pptx";
            case "xlsx", "xlsm", "xltx", "xltm", "xls", "xlt", "xlsb", "ods", "ots", "fods", "sxc", "stc", "slk", "sylk",
                    "dif", "dbf", "numbers", "wk1", "wks", "wk3", "wk4", "123", "uos", "et", "ett" -> "xlsx";
            case "txt", "text", "log", "asc" -> "docx";
            case "csv", "tsv", "tab" -> "xlsx";
            default -> throw new IllegalArgumentException("Not an Office extension: " + extension);
        };
    }

    static String textExtension(String name) {
        if (name == null) {
            return null;
        }
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return TextFormats.kind(ext) == null ? null : ext;
    }

    /** The extension the converter should see for an upload: from its content where that settles it, else from the
     * name it was uploaded with when the converter reads that kind. */
    static String extension(Path upload, String name) throws IOException {
        try {
            String ext = extension(upload);
            return "encrypted".equals(ext) ? named(name, "docx") : ext;
        } catch (IOException e) {
            String n = named(name, null);
            if (n == null) {
                throw e;
            }
            return n;
        }
    }

    private static String named(String name, String fallback) {
        if (name == null) {
            return fallback;
        }
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        return !ext.isEmpty() && OfficeToPdf.Format.recognises(Path.of("x." + ext)) ? ext : fallback;
    }

    static String extension(Path zip) throws IOException {
        if (RtfPackage.isRtf(zip)) {
            return "rtf";
        }
        OdfDocument.Kind odf = OdfPackage.sniff(zip);
        if (odf != null) {
            return switch (odf) {
                case TEXT -> "odt";
                case SPREADSHEET -> "ods";
                case PRESENTATION -> "odp";
            };
        }
        if (ole2(zip)) {
            String kind = LegacyOffice.kind(zip);
            if ("xls".equals(kind) || "ppt".equals(kind) || "doc".equals(kind) || "encrypted".equals(kind)) {
                return kind;
            }
            OleThumbnail.Kind drawing = OleThumbnail.kind(zip);
            if (drawing != null) {
                return drawing == OleThumbnail.Kind.PUBLISHER ? "pub" : "vsd";
            }
            throw new Unsupported(LEGACY);
        }
        try (ZipFile file = new ZipFile(zip.toFile())) {
            ZipEntry mimetype = file.getEntry("mimetype");
            String mime = mimetype == null ? "" : read(file, mimetype).trim();
            if (mime.startsWith("application/vnd.oasis.opendocument.graphics")) {
                return "odg";
            }
            if (mime.startsWith("application/vnd.sun.xml.")) {
                String k = mime.substring("application/vnd.sun.xml.".length());
                return k.startsWith("calc") ? "sxc" : k.startsWith("impress") ? "sxi" : k.startsWith("draw") ? "sxd"
                        : "sxw";
            }
            if (mime.startsWith("application/vnd.oasis.opendocument")) {
                throw new IOException("OpenDocument charts, formulas and databases are not supported; text documents,"
                        + " spreadsheets, presentations and drawings are.");
            }
            ZipEntry types = file.getEntry("[Content_Types].xml");
            String xml = types == null ? "" : read(file, types);
            for (Kind k : KINDS) {
                if (xml.contains(k.contentType())) {
                    return k.extension();
                }
            }
            for (Map.Entry<String, String> part : MAIN_PARTS) {
                if (file.getEntry(part.getKey()) != null) {
                    return part.getValue();
                }
            }
            throw new IOException("This zip file holds no Word, PowerPoint or Excel document.");
        } catch (ZipException e) {
            throw new IOException("This document is damaged: it is not a readable Office package.", e);
        }
    }

    private static boolean ole2(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            byte[] head = in.readNBytes(4);
            return head.length == 4 && (head[0] & 0xff) == 0xd0 && (head[1] & 0xff) == 0xcf && head[2] == 0x11
                    && (head[3] & 0xff) == 0xe0;
        }
    }

    private static String read(ZipFile file, ZipEntry entry) throws IOException {
        try (InputStream in = file.getInputStream(entry)) {
            return new String(in.readNBytes(MAX_TYPES_BYTES), StandardCharsets.UTF_8);
        }
    }
}
