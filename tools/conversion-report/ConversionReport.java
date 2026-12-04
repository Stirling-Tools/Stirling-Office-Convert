import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.verapdf.gf.foundry.VeraGreenfieldFoundryProvider;
import org.verapdf.pdfa.Foundries;
import org.verapdf.pdfa.PDFAParser;
import org.verapdf.pdfa.flavours.PDFAFlavour;
import org.verapdf.pdfa.results.ValidationResult;

import stirling.software.officeconvert.OfficeConvert;
import stirling.software.officeconvert.PdfToSvg;
import stirling.software.officeconvert.pdfa.PdfALevel;
import stirling.software.officeconvert.pdfa.PdfToPdfA;
import stirling.software.officeconvert.topdf.OfficeToPdf;

public final class ConversionReport {

    private static final Pattern TAG = Pattern.compile("<[^>]*>");

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]{2,}");

    private static final Set<String> TEXT_INPUTS = Set.of("txt", "text", "log", "asc", "csv", "tsv", "tab", "md",
            "markdown", "html", "htm", "xhtml", "fodt", "fods", "fodp");

    private static final Set<String> ZIP_INPUTS = Set.of("docx", "docm", "dotx", "pptx", "pptm", "ppsx", "xlsx",
            "xlsm", "odt", "ott", "ods", "odp", "odg", "epub", "uot", "uos", "uop");

    private static final int MAX_WORDS = 200_000;

    private record Corpus(String id, Path dir, Set<String> extensions, List<String> conversions, String visibility,
            String source) {}

    private record Outcome(String status, int pages, int warnings, Double quality, String note, long outputBytes) {

        Outcome(String status, int pages, int warnings, Double quality, String note) {
            this(status, pages, warnings, quality, note, -1);
        }
    }

    public static void main(String[] args) throws Exception {
        Map<String, String> opts = options(args);
        Path root = Path.of(opts.getOrDefault("corpus-root", "/corpus"));
        Path list = Path.of(opts.getOrDefault("corpora", "corpora.tsv"));
        Path out = Path.of(opts.getOrDefault("out", "results"));
        int limit = Integer.parseInt(opts.getOrDefault("limit", "150"));
        int timeout = Integer.parseInt(opts.getOrDefault("timeout", "120"));
        String only = opts.get("only");
        Set<String> keep = opts.containsKey("keep") ? Set.of(opts.get("keep").split(",")) : Set.of();
        List<Corpus> corpora = corpora(list, root, only);
        Files.createDirectories(out);
        Map<String, Object> machine = machine(opts);
        Files.writeString(out.resolve("machine.json"), json(machine));
        Path work = Files.createTempDirectory("report");
        VeraGreenfieldFoundryProvider.initialise();
        ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "convert");
            t.setDaemon(true);
            return t;
        });
        try (PrintWriter files = new PrintWriter(Files.newBufferedWriter(out.resolve("files.jsonl")))) {
            for (Corpus corpus : corpora) {
                List<Path> inputs = sample(corpus, limit);
                for (String conversion : corpus.conversions()) {
                    System.out.printf(Locale.ROOT, "%s %s: %d files%n", corpus.id(), conversion, inputs.size());
                    for (Path in : inputs) {
                        Map<String, Object> row = run(pool, corpus, conversion, in, work, timeout);
                        Path made = target(work, conversion);
                        if (keep.contains(conversion) && Files.exists(made)) {
                            copyTree(made, out.resolve("keep").resolve(corpus.id())
                                    .resolve(corpus.dir().relativize(in) + "." + conversion));
                        }
                        files.println(json(row));
                        files.flush();
                        if (row.get("status").equals("stuck")) {
                            pool.shutdownNow();
                            pool = Executors.newSingleThreadExecutor(r -> {
                                Thread t = new Thread(r, "convert");
                                t.setDaemon(true);
                                return t;
                            });
                        }
                    }
                }
            }
        }
        machine.put("finished", Instant.now().toString());
        Files.writeString(out.resolve("machine.json"), json(machine));
        System.exit(0);
    }

    private static Map<String, Object> run(ExecutorService pool, Corpus corpus, String conversion, Path in, Path work,
            int timeout) throws Exception {
        Path target = target(work, conversion);
        deleteTree(target);
        System.gc();
        List<MemoryPoolMXBean> heap = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> p.getType() == MemoryType.HEAP).toList();
        heap.forEach(MemoryPoolMXBean::resetPeakUsage);
        var os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        long cpuStart = os.getProcessCpuTime();
        long start = System.nanoTime();
        Outcome outcome;
        Future<Outcome> job = pool.submit(() -> convert(conversion, in, target, timeout));
        try {
            outcome = job.get(timeout + 30L, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            job.cancel(true);
            outcome = new Outcome("stuck", 0, 0, null, "no answer after " + (timeout + 30) + " s");
        } catch (java.util.concurrent.ExecutionException e) {
            outcome = classify(e.getCause());
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        long cpuMs = (os.getProcessCpuTime() - cpuStart) / 1_000_000;
        long peak = heap.stream().mapToLong(p -> p.getPeakUsage().getUsed()).sum();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("corpus", corpus.id());
        row.put("conversion", conversion);
        row.put("file", corpus.visibility().equals("public") ? corpus.dir().relativize(in).toString() : digest(in));
        row.put("inputBytes", Files.size(in));
        row.put("status", outcome.status());
        row.put("ms", ms);
        row.put("cpuMs", cpuMs);
        row.put("peakHeapMB", Math.round(peak / 1048576.0 * 10) / 10.0);
        row.put("outputBytes", outcome.outputBytes() >= 0 ? outcome.outputBytes() : Files.exists(target) ? Files.size(target) : 0);
        row.put("pages", outcome.pages());
        row.put("warnings", outcome.warnings());
        row.put("quality", outcome.quality());
        if (outcome.note() != null && corpus.visibility().equals("public")) {
            row.put("note", outcome.note());
        }
        return row;
    }

    private static Outcome convert(String conversion, Path in, Path target, int timeout) throws Exception {
        Duration limit = Duration.ofSeconds(timeout);
        switch (conversion) {
            case "pdf" -> {
                OfficeToPdf.Result r = OfficeToPdf.convert(in, target, OfficeToPdf.Options.defaults().timeout(limit));
                Double q = textRecall(sourceText(in), pdfText(target));
                String status = r.truncated() || r.pageLimitReached() ? "partial" : "ok";
                return new Outcome(status, r.pages(), r.warnings().size(), q, null);
            }
            case "svg" -> {
                Path dir = target;
                deleteTree(dir);
                Files.createDirectories(dir);
                PdfToSvg.Result r = PdfToSvg.convert(in, dir.resolve("out.svg"), PdfToSvg.Options.defaults());
                long bytes = 0;
                StringBuilder text = new StringBuilder();
                try (Stream<Path> s = Files.list(dir)) {
                    for (Path p : s.toList()) {
                        bytes += Files.size(p);
                        text.append(markupText(Files.readString(p, StandardCharsets.UTF_8))).append(' ');
                    }
                }
                return new Outcome("ok", r.pages(), 0, textRecall(pdfText(in), text.toString()), null, bytes);
            }
            default -> {
                if (conversion.startsWith("pdfa-")) {
                    return pdfa(conversion, in, target, limit);
                }
                OfficeConvert.Result r = OfficeConvert.convertWithResult(in, target,
                        OfficeConvert.Settings.defaults().timeout(limit));
                Double q = textRecall(pdfText(in), outputText(target));
                return new Outcome(r.partial() ? "partial" : "ok", r.pages(), r.warnings().size(), q, null);
            }
        }
    }

    private static Outcome pdfa(String conversion, Path in, Path target, Duration limit) throws Exception {
        PdfALevel level = PdfALevel.valueOf("A" + conversion.substring(5).toUpperCase(Locale.ROOT));
        PdfToPdfA.Result r = PdfToPdfA.convert(in, target,
                PdfToPdfA.Options.defaults().level(level).levelFallback(true).timeout(limit));
        PdfALevel got = r.achievedLevel();
        PDFAFlavour flavour = PDFAFlavour.fromString(got.part() + got.conformance().toLowerCase(Locale.ROOT));
        boolean compliant;
        try (InputStream s = Files.newInputStream(target);
                PDFAParser parser = Foundries.defaultInstance().createParser(s, flavour)) {
            ValidationResult v = Foundries.defaultInstance().createValidator(flavour, false).validate(parser);
            compliant = v.isCompliant();
        }
        String status = !compliant ? "invalid" : got == level ? "ok" : "partial";
        Double q = textRecall(pdfText(in), pdfText(target));
        return new Outcome(status, r.pages(), r.warnings().size(), q, got == level ? null : "reduced to " + got);
    }

    private static Outcome classify(Throwable e) {
        String name = e.getClass().getSimpleName();
        String status;
        if (name.contains("TimedOut") || e instanceof java.io.InterruptedIOException && name.contains("Time")) {
            status = "timeout";
        } else if (name.equals("UnsupportedFormatException") || e instanceof IllegalArgumentException) {
            status = "unsupported";
        } else if (name.contains("Encrypted") || name.contains("Password") || String.valueOf(e.getMessage())
                .toLowerCase(Locale.ROOT).contains("password")) {
            status = "password";
        } else if (e instanceof IOException) {
            status = "refused";
        } else {
            status = "crash";
        }
        String message = String.valueOf(e.getMessage());
        return new Outcome(status, 0, 0, null, name + ": " + message.substring(0, Math.min(160, message.length())));
    }

    private static Double textRecall(String source, String output) {
        if (source == null || output == null) {
            return null;
        }
        Map<String, Integer> want = words(source);
        int total = want.values().stream().mapToInt(Integer::intValue).sum();
        if (total < 20) {
            return null;
        }
        Map<String, Integer> have = words(output);
        int kept = 0;
        for (Map.Entry<String, Integer> e : want.entrySet()) {
            kept += Math.min(e.getValue(), have.getOrDefault(e.getKey(), 0));
        }
        return Math.round(1000.0 * kept / total) / 1000.0;
    }

    private static Map<String, Integer> words(String text) {
        Map<String, Integer> words = new HashMap<>();
        var m = WORD.matcher(text.toLowerCase(Locale.ROOT));
        int n = 0;
        while (m.find() && n++ < MAX_WORDS) {
            words.merge(m.group(), 1, Integer::sum);
        }
        return words;
    }

    private static String pdfText(Path pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            if (doc.isEncrypted()) {
                return null;
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(Math.min(doc.getNumberOfPages(), 300));
            return stripper.getText(doc);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static String sourceText(Path in) throws IOException {
        String ext = extension(in.getFileName().toString());
        if (TEXT_INPUTS.contains(ext) && Files.size(in) < 64L << 20) {
            String raw = Files.readString(in, StandardCharsets.ISO_8859_1);
            if (ext.equals("md") || ext.equals("markdown")) {
                String md = new String(Files.readAllBytes(in), StandardCharsets.UTF_8);
                md = md.replaceAll("\\]\\([^)\\s]*(\\s+\"[^\"]*\")?\\)", "]").replaceAll("(?m)^\\s*\\[[^\\]]+\\]:.*$", "")
                        .replaceAll("<https?://[^>]+>", " ");
                return markupText(md);
            }
            return ext.equals("txt") || ext.equals("csv")
                    || ext.equals("tsv") ? new String(Files.readAllBytes(in), StandardCharsets.UTF_8)
                    : markupText(raw.contains("charset=utf-8") || raw.contains("UTF-8")
                            ? new String(Files.readAllBytes(in), StandardCharsets.UTF_8) : raw);
        }
        if (ZIP_INPUTS.contains(ext)) {
            return zipText(in, ext);
        }
        return null;
    }

    private static String outputText(Path out) throws IOException {
        String ext = extension(out.getFileName().toString());
        if (Set.of("docx", "pptx", "xlsx", "odt", "odp", "ods", "epub").contains(ext)) {
            return zipText(out, ext);
        }
        if (ext.equals("azw3")) {
            return null;
        }
        return markupText(Files.readString(out, StandardCharsets.UTF_8));
    }

    private static String zipText(Path zip, String ext) throws IOException {
        StringBuilder text = new StringBuilder();
        try (ZipInputStream z = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null && text.length() < 32 << 20) {
                String name = e.getName();
                if (content(name, ext)) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    z.transferTo(bytes);
                    text.append(markupText(bytes.toString(StandardCharsets.UTF_8))).append(' ');
                }
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return text.toString();
    }

    private static boolean content(String name, String ext) {
        return switch (ext) {
            case "docx", "docm", "dotx" -> name.matches("word/(document|footnotes|endnotes|header\\d*|footer\\d*)\\.xml");
            case "pptx", "pptm", "ppsx" -> name.matches("ppt/slides/slide\\d+\\.xml");
            case "xlsx", "xlsm" -> name.equals("xl/sharedStrings.xml") || name.matches("xl/worksheets/sheet\\d+\\.xml");
            case "epub" -> name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm");
            default -> name.equals("content.xml") || name.endsWith(".xml") && !name.startsWith("META-INF");
        };
    }

    private static String markupText(String markup) {
        String s = markup.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ");
        s = TAG.matcher(s).replaceAll(" ");
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&nbsp;", " ");
    }

    private static List<Corpus> corpora(Path list, Path root, String only) throws IOException {
        List<Corpus> corpora = new ArrayList<>();
        for (String line : Files.readAllLines(list)) {
            if (line.isBlank() || line.startsWith("#") || line.startsWith("id\t")) {
                continue;
            }
            String[] f = line.split("\t");
            if (only != null && !Set.of(only.split(",")).contains(f[0])) {
                continue;
            }
            corpora.add(new Corpus(f[0], root.resolve(f[1]), Set.of(f[2].split(",")), List.of(f[3].split(",")), f[4],
                    f.length > 5 ? f[5] : ""));
        }
        return corpora;
    }

    private static List<Path> sample(Corpus corpus, int limit) throws IOException {
        List<Path> files;
        try (Stream<Path> s = Files.walk(corpus.dir())) {
            files = s.filter(Files::isRegularFile)
                    .filter(p -> corpus.extensions().contains(extension(p.getFileName().toString())))
                    .sorted(Comparator.comparing(p -> digest(corpus.dir().relativize(p).toString())))
                    .toList();
        }
        List<Path> chosen = new ArrayList<>(limit <= 0 ? files : files.subList(0, Math.min(limit, files.size())));
        chosen.sort(Comparator.naturalOrder());
        return chosen;
    }

    private static Map<String, Object> machine(Map<String, String> opts) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("label", opts.getOrDefault("label", System.getenv().getOrDefault("REPORT_LABEL", "unlabelled")));
        m.put("started", Instant.now().toString());
        m.put("hostCpu", System.getenv().getOrDefault("HOST_CPU", cpuModel()));
        m.put("hostCores", System.getenv().getOrDefault("HOST_CORES", ""));
        m.put("hostRamGB", System.getenv().getOrDefault("HOST_RAM_GB", ""));
        m.put("visibleCores", Runtime.getRuntime().availableProcessors());
        var os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        m.put("visibleRamGB", Math.round(os.getTotalMemorySize() / 1073741824.0 * 10) / 10.0);
        m.put("jvmMaxHeapMB", Runtime.getRuntime().maxMemory() / 1048576);
        m.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        m.put("arch", System.getProperty("os.arch"));
        m.put("java", System.getProperty("java.vm.vendor") + " " + System.getProperty("java.runtime.version"));
        m.put("container", System.getenv().getOrDefault("REPORT_CONTAINER", ""));
        String version = OfficeConvert.class.getPackage().getImplementationVersion();
        m.put("officeConvert", version == null ? "" : version);
        m.put("commit", System.getenv().getOrDefault("REPORT_COMMIT", ""));
        m.put("limitPerCorpus", Integer.parseInt(opts.getOrDefault("limit", "150")));
        m.put("timeoutSeconds", Integer.parseInt(opts.getOrDefault("timeout", "120")));
        return m;
    }

    private static String cpuModel() {
        try {
            for (String line : Files.readAllLines(Path.of("/proc/cpuinfo"))) {
                if (line.startsWith("model name")) {
                    return line.substring(line.indexOf(':') + 1).strip();
                }
            }
        } catch (IOException | RuntimeException e) {
            return "";
        }
        return "";
    }

    private static Map<String, String> options(String[] args) {
        Map<String, String> m = new HashMap<>();
        for (String a : args) {
            if (a.startsWith("--") && a.contains("=")) {
                m.put(a.substring(2, a.indexOf('=')), a.substring(a.indexOf('=') + 1));
            }
        }
        return m;
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name.toLowerCase(Locale.ROOT) : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String digest(Path p) {
        return digest(p.toString());
    }

    private static String digest(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 8);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Path target(Path work, String conversion) {
        return work.resolve(conversion.equals("svg") ? "svg" : "out." + extension(conversion.startsWith("pdfa-") ? "pdf" : conversion));
    }

    // Copies a kept output (file, or SVG page folder) outside the timed section.
    private static void copyTree(Path from, Path to) throws IOException {
        try (Stream<Path> s = Files.walk(from)) {
            for (Path p : s.toList()) {
                Path dest = to.resolve(from.relativize(p).toString());
                if (Files.isDirectory(p)) {
                    Files.createDirectories(dest);
                } else {
                    Files.createDirectories(dest.getParent());
                    Files.copy(p, dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
        }
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> s = Files.walk(dir)) {
            for (Path p : s.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        }
    }

    private static String json(Map<String, Object> map) {
        StringBuilder b = new StringBuilder("{");
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (b.length() > 1) {
                b.append(',');
            }
            b.append(quote(e.getKey())).append(':');
            Object v = e.getValue();
            b.append(v == null ? "null" : v instanceof Number || v instanceof Boolean ? v.toString() : quote(v.toString()));
        }
        return b.append('}').toString();
    }

    private static String quote(String s) {
        StringWriter w = new StringWriter();
        w.append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> w.append("\\\"");
                case '\\' -> w.append("\\\\");
                case '\n' -> w.append("\\n");
                case '\r' -> w.append("\\r");
                case '\t' -> w.append("\\t");
                default -> {
                    if (c < 0x20) {
                        w.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        w.append(c);
                    }
                }
            }
        }
        return w.append('"').toString();
    }
}
