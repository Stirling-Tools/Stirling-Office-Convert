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
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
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
    private static final int TEXT_PAGES = 300;

    private record Corpus(String id, Path dir, Set<String> extensions, List<String> conversions, String visibility,
            String source) {}

    private record Outcome(String status, int pages, int warnings, Double quality, String note, long outputBytes) {

        Outcome(String status, int pages, int warnings, Double quality, String note) {
            this(status, pages, warnings, quality, note, -1);
        }
    }

    private record Produced(String status, String level, String note) {}

    private record Measured(long ms, long cpuMs, Double heapMB, Double rssMB) {}

    private static final Set<String> LO_TO_PDF = Set.of("doc", "docx", "docm", "dot", "dotx", "odt", "ott", "fodt",
            "rtf", "txt", "text", "log", "tab", "csv", "tsv", "html", "htm", "xhtml", "md", "markdown", "xls", "xlsx",
            "xlsm", "ods", "ots", "fods", "ppt", "pptx", "pptm", "pps", "ppsx", "odp", "otp", "fodp", "odg", "svg",
            "psd", "wps", "wpd", "uot", "uos", "uop");

    private static final Pattern FIELD = Pattern.compile("\"(\\w+)\":\\s*\"?([^,\"}]*)\"?");

    public static void main(String[] args) throws Exception {
        Map<String, String> opts = options(args);
        if (opts.containsKey("selftest")) {
            System.exit(selftest() ? 0 : 1);
        }
        if (opts.containsKey("worker")) {
            worker();
            return;
        }
        if (opts.containsKey("single")) {
            single(opts);
            return;
        }
        Path root = Path.of(opts.getOrDefault("corpus-root", "/corpus"));
        Path list = Path.of(opts.getOrDefault("corpora", "corpora.tsv"));
        Path out = Path.of(opts.getOrDefault("out", "results"));
        int limit = Integer.parseInt(opts.getOrDefault("limit", "150"));
        int timeout = Integer.parseInt(opts.getOrDefault("timeout", "120"));
        String engine = opts.getOrDefault("engine", "office-convert");
        String only = opts.get("only");
        Set<String> keep = opts.containsKey("keep") ? Set.of(opts.get("keep").split(",")) : Set.of();
        String[] part = opts.getOrDefault("part", "0/1").split("/");
        int partIndex = Integer.parseInt(part[0]);
        int partCount = Integer.parseInt(part[1]);
        Set<String> onlyConversions = opts.containsKey("conversions") ? Set.of(opts.get("conversions").split(",")) : null;
        Set<String> onlyFiles = opts.containsKey("files") ? worklist(Path.of(opts.get("files"))) : null;
        List<Corpus> corpora = corpora(list, root, only);
        Files.createDirectories(out);
        Map<String, Object> machine = machine(opts);
        machine.put("engine", engine);
        machine.put("engineVersion", engineVersion(engine));
        Files.writeString(out.resolve("machine.json"), json(machine));
        Path work = Path.of(opts.getOrDefault("work", "/tmp/run"));
        Files.createDirectories(Path.of("/tmp/stirling-pdf/libre"));
        VeraGreenfieldFoundryProvider.initialise();
        ExecutorService pool = newPool();
        Set<String> finished = done(out.resolve("files.jsonl"));
        Path inflightFile = out.resolve("inflight");
        String inflight = Files.exists(inflightFile) ? Files.readString(inflightFile) : null;
        try (PrintWriter files = new PrintWriter(Files.newBufferedWriter(out.resolve("files.jsonl"),
                StandardOpenOption.CREATE, StandardOpenOption.APPEND))) {
            for (Corpus corpus : corpora) {
                if (onlyFiles != null && onlyFiles.stream().noneMatch(k -> k.startsWith(corpus.id() + "\t"))) {
                    continue;
                }
                List<Path> inputs = sample(corpus, onlyFiles == null ? limit : Integer.MAX_VALUE);
                for (String conversion : corpus.conversions()) {
                    if (onlyConversions != null && !onlyConversions.contains(conversion)) {
                        continue;
                    }
                    System.out.printf(Locale.ROOT, "%s %s: %d files%n", corpus.id(), conversion, inputs.size());
                    for (Path in : inputs) {
                        String file = corpus.visibility().equals("public") ? corpus.dir().relativize(in).toString()
                                : digest(in);
                        String key = corpus.id() + "\t" + conversion + "\t" + file;
                        if (Math.floorMod(file.hashCode(), partCount) != partIndex || finished.contains(key)
                                || onlyFiles != null && !onlyFiles.contains(key)) {
                            continue;
                        }
                        if (key.equals(inflight)) {
                            files.println(json(row(engine, corpus, conversion, in,
                                    new Outcome("crash", 0, 0, null, "runner died on this file", 0),
                                    new Measured(0, 0, null, null))));
                            files.flush();
                            continue;
                        }
                        Files.writeString(inflightFile, key);
                        Map<String, Object> row = engine.equals("office-convert-inprocess")
                                ? runInProcess(pool, corpus, conversion, in, work, timeout)
                                : WARM_ENGINES.contains(engine)
                                        ? runWarm(engine, corpus, conversion, in, work, timeout, opts)
                                        : runProcess(engine, corpus, conversion, in, work, timeout, opts);
                        if (keep.contains(conversion)) {
                            List<Path> made = outputs(work.resolve("out"), outputExtension(conversion));
                            if (!made.isEmpty()) {
                                Path copy = out.resolve("keep").resolve(corpus.id()).resolve(file + "." + conversion);
                                if (conversion.equals("svg")) {
                                    Files.createDirectories(copy);
                                    for (Path page : made) {
                                        Files.copy(page, copy.resolve(page.getFileName()),
                                                java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                                    }
                                } else {
                                    Files.createDirectories(copy.getParent());
                                    Files.copy(made.get(0), copy, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                                }
                            }
                        }
                        files.println(json(row));
                        files.flush();
                        if (row.get("status").equals("stuck")) {
                            pool.shutdownNow();
                            pool = newPool();
                        }
                    }
                }
            }
        }
        stopWorker(engine);
        Files.deleteIfExists(inflightFile);
        machine.put("finished", Instant.now().toString());
        Files.writeString(out.resolve("machine.json"), json(machine));
        System.exit(0);
    }

    private static ExecutorService newPool() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "convert");
            t.setDaemon(true);
            return t;
        });
    }

    private static void single(Map<String, String> opts) throws IOException {
        Path result = Path.of(opts.get("result"));
        Produced p;
        try {
            p = produce(opts.get("single"), Path.of(opts.get("in")), Path.of(opts.get("out")),
                    Integer.parseInt(opts.getOrDefault("timeout", "120")));
        } catch (Throwable e) {
            Outcome o = classify(e);
            p = new Produced(o.status(), null, o.note());
        }
        String note = p.note() == null ? "" : p.note().replace('\t', ' ').replace('\n', ' ');
        Files.writeString(result, p.status() + "\t" + (p.level() == null ? "" : p.level()) + "\t" + note);
        System.exit(0);
    }

    private static Produced produce(String conversion, Path in, Path outDir, int timeout) throws Exception {
        Duration limit = Duration.ofSeconds(timeout);
        Files.createDirectories(outDir);
        if (conversion.equals("pdf")) {
            OfficeToPdf.Result r = OfficeToPdf.convert(in, outDir.resolve("out.pdf"),
                    OfficeToPdf.Options.defaults().timeout(limit));
            return new Produced(r.truncated() || r.pageLimitReached() ? "partial" : "ok", null, null);
        }
        if (conversion.equals("svg")) {
            PdfToSvg.convert(in, outDir.resolve("out.svg"), PdfToSvg.Options.defaults());
            return new Produced("ok", null, null);
        }
        if (conversion.startsWith("pdfa-")) {
            PdfALevel level = PdfALevel.valueOf("A" + conversion.substring(5).toUpperCase(Locale.ROOT));
            PdfToPdfA.Result r = PdfToPdfA.convert(in, outDir.resolve("out.pdf"),
                    PdfToPdfA.Options.defaults().level(level).levelFallback(true).timeout(limit));
            PdfALevel got = r.achievedLevel();
            return new Produced(got == level ? "ok" : "partial", got.part() + got.conformance().toLowerCase(Locale.ROOT),
                    got == level ? null : "reduced to " + got);
        }
        OfficeConvert.Result r = OfficeConvert.convertWithResult(in, outDir.resolve("out." + conversion),
                OfficeConvert.Settings.defaults().timeout(limit));
        return new Produced(r.partial() ? "partial" : "ok", null, null);
    }

    private static Map<String, Object> runInProcess(ExecutorService pool, Corpus corpus, String conversion, Path in,
            Path work, int timeout) throws Exception {
        deleteTree(work);
        Path outDir = work.resolve("out");
        System.gc();
        List<MemoryPoolMXBean> heap = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> p.getType() == MemoryType.HEAP).toList();
        heap.forEach(MemoryPoolMXBean::resetPeakUsage);
        var os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        long cpuStart = os.getProcessCpuTime();
        long start = System.nanoTime();
        Produced produced;
        Future<Produced> job = pool.submit(() -> produce(conversion, in, outDir, timeout));
        try {
            produced = job.get(timeout + 30L, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            job.cancel(true);
            produced = new Produced("stuck", null, "no answer after " + (timeout + 30) + " s");
        } catch (java.util.concurrent.ExecutionException e) {
            Outcome o = classify(e.getCause());
            produced = new Produced(o.status(), null, o.note());
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        long cpuMs = (os.getProcessCpuTime() - cpuStart) / 1_000_000;
        double peak = heap.stream().mapToLong(p -> p.getPeakUsage().getUsed()).sum() / 1048576.0;
        Outcome outcome = safeAssess(conversion, in, outDir, produced);
        return row("office-convert-inprocess", corpus, conversion, in, outcome,
                new Measured(ms, cpuMs, Math.round(peak * 10) / 10.0, null));
    }

    private static Map<String, Object> runProcess(String engine, Corpus corpus, String conversion, Path in, Path work,
            int timeout, Map<String, String> opts) throws Exception {
        deleteTree(work);
        Path inDir = work.resolve("in");
        Path outDir = work.resolve("out");
        Files.createDirectories(inDir);
        Files.createDirectories(outDir);
        Files.createDirectories(work.resolve("tmp"));
        Path local = inDir.resolve("input." + extension(in.getFileName().toString()));
        Files.copy(in, local);
        List<String> command = command(engine, conversion, local, outDir, work, timeout, opts);
        if (command == null) {
            return row(engine, corpus, conversion, in,
                    new Outcome("unsupported", 0, 0, null, "not supported by " + engine), new Measured(0, 0, null, null));
        }
        Path report = work.resolve("measure.json");
        List<String> full = new ArrayList<>(List.of("python3", "-I", script(opts, "measure.py"), String.valueOf(timeout),
                report.toString(), "--"));
        full.addAll(command);
        Process p = new ProcessBuilder(full).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        if (!p.waitFor(timeout + 60L, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            p.waitFor();
        }
        Map<String, String> m = fields(Files.exists(report) ? Files.readString(report) : "");
        Measured measured = new Measured(number(m, "ms"), number(m, "cpuMs"), null,
                m.containsKey("rssMB") ? Double.parseDouble(m.get("rssMB")) : null);
        int rc = (int) number(m, "rc");
        Produced produced;
        if ("true".equals(m.get("timedOut")) || m.isEmpty()) {
            produced = new Produced("timeout", null, "killed after " + timeout + " s");
            if (engine.equals("libreoffice")) {
                deleteTree(Path.of("/tmp/lo-profile"));
            }
        } else if (engine.equals("office-convert")) {
            Path result = work.resolve("result.tsv");
            if (Files.exists(result)) {
                String[] f = Files.readString(result).split("\t", -1);
                produced = new Produced(f[0], f[1].isEmpty() ? null : f[1], f[2].isEmpty() ? null : f[2]);
            } else {
                produced = new Produced("crash", null, "process exited " + rc + " without a result");
            }
        } else {
            produced = rc == 0 ? new Produced("ok", null, null)
                    : new Produced(rc < 0 || rc >= 128 ? "crash" : "refused", null, "exit " + rc);
        }
        Outcome outcome = safeAssess(conversion, local, outDir, produced);
        return row(engine, corpus, conversion, in, outcome, measured);
    }

    // Engines run in one long-lived worker, so times are warm; cold rows are flagged and left out of timing.
    private static final Set<String> WARM_ENGINES = Set.of("office-convert", "libreoffice");

    private record Worker(Process process, java.io.Writer jobs, Set<String> warmed) {}

    private static Worker worker;

    private static Worker startWorker(String engine, Map<String, String> opts) throws IOException {
        Path tmp = Path.of("/tmp/worker-tmp");
        Files.createDirectories(tmp);
        List<String> cmd = engine.equals("libreoffice")
                ? List.of("python3", "-I", script(opts, "lo_worker.py"))
                // Heap is a share of the container limit and shrinks after each file's GC, so peak RSS stays per file.
                : List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-XX:MaxRAMPercentage=" + System.getenv().getOrDefault("CHILD_RAM", "55"),
                        "-XX:MinHeapFreeRatio=5", "-XX:MaxHeapFreeRatio=10", "-Djava.awt.headless=true",
                        "-Djava.io.tmpdir=" + tmp, "-cp", System.getProperty("java.class.path"), "ConversionReport", "--worker=1");
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        return new Worker(p, new java.io.OutputStreamWriter(p.getOutputStream(), StandardCharsets.UTF_8), new HashSet<>());
    }

    private static void stopWorker(String engine) {
        if (worker == null) {
            return;
        }
        worker.process().descendants().forEach(ProcessHandle::destroyForcibly);
        worker.process().destroyForcibly();
        try {
            worker.process().waitFor(30, TimeUnit.SECONDS);
            if (engine.equals("libreoffice")) {
                deleteTree(Path.of("/tmp/lo-profile"));
            }
        } catch (InterruptedException | IOException e) {
            Thread.currentThread().interrupt();
        }
        worker = null;
    }

    private static Map<String, Object> runWarm(String engine, Corpus corpus, String conversion, Path in, Path work,
            int timeout, Map<String, String> opts) throws Exception {
        deleteTree(work);
        Path inDir = work.resolve("in");
        Path outDir = work.resolve("out");
        Files.createDirectories(inDir);
        Files.createDirectories(outDir);
        Path local = inDir.resolve("input." + extension(in.getFileName().toString()));
        Files.copy(in, local);
        if (engine.equals("libreoffice") && command(engine, conversion, local, outDir, work, timeout, opts) == null) {
            return row(engine, corpus, conversion, in,
                    new Outcome("unsupported", 0, 0, null, "not supported by " + engine), new Measured(0, 0, null, null));
        }
        boolean fresh = worker == null || !worker.process().isAlive();
        // Office Convert enforces the timeout itself, so silence past it means stuck; LibreOffice has none of its own.
        boolean ownTimeout = !engine.equals("libreoffice");
        String[] f = call(engine, opts, String.join("\t", "convert", conversion, local.toString(), outDir.toString(),
                String.valueOf(timeout)), work.resolve("result.tsv"), ownTimeout ? timeout + 30 : timeout);
        // First file after a worker start, or first of its conversion in this worker: not warm, so not timed.
        boolean cold = (worker != null && worker.warmed().add(conversion)) || fresh;
        Measured measured = new Measured(0, 0, null, null);
        Outcome outcome;
        if (f == null || f.length < 7) {
            boolean died = f != null && f.length == 1;
            Produced produced = died ? new Produced("crash", null, f[0])
                    : ownTimeout ? new Produced("stuck", null, "no answer after " + (timeout + 30) + " s")
                    : new Produced("timeout", null, "killed after " + timeout + " s");
            outcome = safeAssess(conversion, local, outDir, produced);
        } else {
            measured = new Measured(Long.parseLong(f[3]), Long.parseLong(f[4]),
                    f[5].isEmpty() ? null : Double.valueOf(f[5]), f[6].isEmpty() ? null : Double.valueOf(f[6]));
            if (f[0].equals("crash")) {
                stopWorker(engine); // a crashed or out-of-memory worker is replaced so it cannot taint later files
            }
            // The Office Convert worker scores its own output after timing; LibreOffice's is scored by a Java helper.
            String[] a = f.length >= 10 ? f : assessIn(opts, conversion, local, outDir, work, f);
            outcome = a == null ? new Outcome(f[0], 0, 0, null, "assessment did not finish", treeSize(outDir))
                    : new Outcome(a[0], Integer.parseInt(a[7]), 0, a[8].isEmpty() ? null : Double.valueOf(a[8]),
                            a[2].isEmpty() ? null : a[2], Long.parseLong(a[9]));
        }
        Map<String, Object> row = row(engine, corpus, conversion, in, outcome, measured);
        row.put("cold", cold);
        return row;
    }

    private static Worker assessor;

    private static String[] assessIn(Map<String, String> opts, String conversion, Path local, Path outDir, Path work,
            String[] produced) throws Exception {
        if (assessor == null || !assessor.process().isAlive()) {
            assessor = startWorker("office-convert", opts);
        }
        Worker engineWorker = worker;
        worker = assessor;
        try {
            String[] a = call("office-convert", opts, String.join("\t", "assess", conversion, local.toString(),
                    outDir.toString(), produced[0], produced[1], produced[2]), work.resolve("assess.tsv"), 600);
            assessor = worker;
            return a != null && a.length >= 10 ? a : null;
        } finally {
            worker = engineWorker;
        }
    }

    // Sends one job to the current worker and waits for its result file; null if no answer in time, a one-element
    // array with the reason if the worker died.
    private static String[] call(String engine, Map<String, String> opts, String job, Path result, int waitSeconds)
            throws Exception {
        Files.deleteIfExists(result);
        for (int attempt = 0; ; attempt++) {
            if (worker == null || !worker.process().isAlive()) {
                stopWorker(engine);
                worker = startWorker(engine, opts);
            }
            try {
                worker.jobs().write(job + "\t" + result + "\n");
                worker.jobs().flush();
                break;
            } catch (IOException e) {
                stopWorker(engine);
                if (attempt > 0) {
                    throw e;
                }
            }
        }
        long deadline = System.nanoTime() + waitSeconds * 1_000_000_000L;
        while (!Files.exists(result) && worker.process().isAlive() && System.nanoTime() < deadline) {
            Thread.sleep(5);
        }
        if (Files.exists(result)) {
            return Files.readString(result).split("\t", -1);
        }
        String[] reason = worker.process().isAlive() ? null
                : new String[] {"worker died with exit " + worker.process().exitValue()};
        stopWorker(engine);
        return reason;
    }

    // Child side of runWarm, one tab-separated job per stdin line, result written atomically to the job's last field:
    // convert <conversion> <in> <out> <timeout> <result>  or  assess <conversion> <in> <out> <status> <level> <note> <result>.
    // Columns: status, level, note, ms, cpuMs, heapMB, rssMB, pages, quality, outputBytes.
    private static void worker() throws IOException {
        List<MemoryPoolMXBean> heap = ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> p.getType() == MemoryType.HEAP).toList();
        var os = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        var in = new java.io.BufferedReader(new java.io.InputStreamReader(System.in, StandardCharsets.UTF_8));
        VeraGreenfieldFoundryProvider.initialise();
        for (String line; (line = in.readLine()) != null; ) {
            String[] job = line.split("\t", -1);
            Path inPath = Path.of(job[2]), outDir = Path.of(job[3]);
            Path result = Path.of(job[job.length - 1]);
            long ms = 0, cpuMs = 0;
            String heapMB = "", rssMB = "";
            Produced p;
            if (job[0].equals("assess")) {
                p = new Produced(job[4], job[5].isEmpty() ? null : job[5], job[6].isEmpty() ? null : job[6]);
            } else {
                System.gc();
                heap.forEach(MemoryPoolMXBean::resetPeakUsage);
                resetPeakRss();
                long cpuStart = os.getProcessCpuTime();
                long start = System.nanoTime();
                try {
                    p = produce(job[1], inPath, outDir, Integer.parseInt(job[4]));
                } catch (Throwable e) {
                    Outcome o = classify(e);
                    p = new Produced(o.status(), null, o.note());
                }
                ms = (System.nanoTime() - start) / 1_000_000;
                cpuMs = (os.getProcessCpuTime() - cpuStart) / 1_000_000;
                heapMB = String.valueOf(Math.round(heap.stream().mapToLong(m -> m.getPeakUsage().getUsed()).sum()
                        / 104857.6) / 10.0);
                Double rss = peakRssMB();
                rssMB = rss == null ? "" : String.valueOf(rss);
            }
            Outcome o = safeAssess(job[1], inPath, outDir, p);
            String note = o.note() == null ? "" : o.note().replace('\t', ' ').replace('\n', ' ');
            Path tmp = result.resolveSibling(result.getFileName() + ".tmp");
            Files.writeString(tmp, String.join("\t", o.status(), p.level() == null ? "" : p.level(), note,
                    String.valueOf(ms), String.valueOf(cpuMs), heapMB, rssMB, String.valueOf(o.pages()),
                    o.quality() == null ? "" : String.valueOf(o.quality()), String.valueOf(Math.max(0, o.outputBytes()))));
            Files.move(tmp, result, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        }
    }

    // Linux: writing 5 to clear_refs resets the process's peak resident set size (VmHWM).
    private static void resetPeakRss() {
        try {
            Files.writeString(Path.of("/proc/self/clear_refs"), "5");
        } catch (IOException | RuntimeException e) {
            // not Linux or not allowed: peak RSS then covers the worker's lifetime
        }
    }

    private static Double peakRssMB() {
        try {
            java.util.regex.Matcher m = Pattern.compile("VmHWM:\\s+(\\d+) kB")
                    .matcher(Files.readString(Path.of("/proc/self/status")));
            return m.find() ? Math.round(Long.parseLong(m.group(1)) / 102.4) / 10.0 : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static List<String> command(String engine, String conversion, Path local, Path outDir, Path work,
            int timeout, Map<String, String> opts) throws IOException {
        if (engine.equals("office-convert")) {
            return List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                    "-Xmx" + opts.getOrDefault("child-heap", "1875m"), "-Djava.awt.headless=true",
                    "-Djava.io.tmpdir=" + work.resolve("tmp"), "-cp", System.getProperty("java.class.path"),
                    "ConversionReport", "--single=" + conversion, "--timeout=" + timeout, "--in=" + local,
                    "--out=" + outDir, "--result=" + work.resolve("result.tsv"));
        }
        if (!engine.equals("libreoffice")) {
            return toolCommand(engine, conversion, local, outDir, work, opts);
        }
        List<String> c = new ArrayList<>(List.of("soffice", "-env:UserInstallation=file:///tmp/lo-profile",
                "--headless", "--norestore"));
        String ext = extension(local.getFileName().toString());
        if (conversion.equals("pdf")) {
            if (!LO_TO_PDF.contains(ext)) {
                return null;
            }
            c.addAll(List.of("--convert-to", "pdf"));
        } else {
            String writer = "--infilter=writer_pdf_import";
            List<String> args = switch (conversion) {
                case "docx" -> List.of(writer, "--convert-to", "docx:MS Word 2007 XML");
                case "pptx" -> List.of("--infilter=impress_pdf_import", "--convert-to", "pptx");
                case "html" -> List.of(writer, "--convert-to", "html");
                case "txt" -> List.of(writer, "--convert-to", "txt:Text (encoded):UTF8");
                case "epub" -> List.of(writer, "--convert-to", "epub");
                case "md" -> List.of(writer, "--convert-to", "md");
                case "svg" -> List.of("--convert-to", "svg");
                case "pdfa-1b" -> pdfa(1);
                case "pdfa-2b" -> pdfa(2);
                case "pdfa-3b" -> pdfa(3);
                case "pdfa-4" -> pdfa(4);
                default -> null;
            };
            if (args == null) {
                return null;
            }
            c.addAll(args);
        }
        c.addAll(List.of("--outdir", outDir.toString(), local.toString()));
        return c;
    }

    private static List<String> pdfa(int version) {
        return List.of("--convert-to",
                "pdf:draw_pdf_Export:{\"SelectPdfVersion\":{\"type\":\"long\",\"value\":\"" + version + "\"}}");
    }

    private static Outcome safeAssess(String conversion, Path in, Path outDir, Produced p) throws IOException {
        try {
            return assess(conversion, in, outDir, p);
        } catch (Throwable t) {
            return new Outcome(p.status(), 0, 0, null, "assessment failed: " + t.getClass().getSimpleName(),
                    treeSize(outDir));
        }
    }

    private static Set<String> done(Path files) throws IOException {
        Set<String> keys = new HashSet<>();
        if (!Files.exists(files)) {
            return keys;
        }
        for (String line : Files.readAllLines(files)) {
            keys.add(jsonString(line, "corpus") + "\t" + jsonString(line, "conversion") + "\t"
                    + jsonString(line, "file"));
        }
        return keys;
    }

    private static Outcome assess(String conversion, Path in, Path outDir, Produced p) throws IOException {
        long bytes = treeSize(outDir);
        if (!p.status().equals("ok") && !p.status().equals("partial")) {
            return new Outcome(p.status(), 0, 0, null, p.note(), bytes);
        }
        List<Path> made = outputs(outDir, outputExtension(conversion));
        if (made.isEmpty()) {
            return new Outcome("refused", 0, 0, null, "no output", bytes);
        }
        Path main = made.get(0);
        String status = p.status();
        Double q;
        int pages;
        if (conversion.equals("pdf")) {
            q = textRecall(sourceText(in), wholePdfText(main));
            pages = pageCount(main);
        } else if (conversion.equals("svg")) {
            StringBuilder text = new StringBuilder();
            for (Path f : made) {
                text.append(markupText(Files.readString(f, StandardCharsets.UTF_8))).append(' ');
            }
            q = textRecall(pdfText(in), text.toString());
            pages = pageCount(in);
        } else if (conversion.startsWith("pdfa-")) {
            String flavour = p.level() != null ? p.level() : conversion.substring(5);
            if (!compliant(main, flavour)) {
                status = "invalid";
            }
            q = textRecall(pdfText(in), pdfText(main));
            pages = pageCount(main);
        } else {
            q = textRecall(pdfText(in), outputText(main));
            pages = pageCount(in);
        }
        return new Outcome(status, pages, 0, q, p.note(), bytes);
    }

    private static boolean compliant(Path pdf, String flavour) {
        PDFAFlavour f = PDFAFlavour.fromString(flavour);
        try (InputStream s = Files.newInputStream(pdf);
                PDFAParser parser = Foundries.defaultInstance().createParser(s, f)) {
            ValidationResult v = Foundries.defaultInstance().createValidator(f, false).validate(parser);
            return v.isCompliant();
        } catch (Exception e) {
            return false;
        }
    }

    private static Map<String, Object> row(String engine, Corpus corpus, String conversion, Path in, Outcome outcome,
            Measured measured) throws IOException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("engine", engine);
        row.put("corpus", corpus.id());
        row.put("conversion", conversion);
        row.put("file", corpus.visibility().equals("public") ? corpus.dir().relativize(in).toString() : digest(in));
        row.put("inputBytes", Files.size(in));
        row.put("status", outcome.status());
        row.put("ms", measured.ms());
        row.put("cpuMs", measured.cpuMs());
        row.put("peakHeapMB", measured.heapMB());
        row.put("peakRssMB", measured.rssMB());
        row.put("outputBytes", outcome.outputBytes() < 0 ? 0 : outcome.outputBytes());
        row.put("pages", outcome.pages());
        row.put("quality", outcome.quality());
        if (outcome.note() != null && corpus.visibility().equals("public")) {
            row.put("note", outcome.note());
        }
        if (outcome.note() != null) {
            row.put("cause", causeOf(outcome.note()));
        }
        return row;
    }

    private static String causeOf(String note) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([A-Za-z][A-Za-z0-9_.$]*):").matcher(note);
        return m.find() ? m.group(1) : "other";
    }

    private static String outputExtension(String conversion) {
        return conversion.startsWith("pdfa-") ? "pdf" : conversion;
    }

    private static List<Path> outputs(Path dir, String ext) throws IOException {
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(dir)) {
            return s.filter(Files::isRegularFile).filter(f -> {
                String e = extension(f.getFileName().toString());
                return e.equals(ext) || ext.equals("html") && e.equals("htm");
            }).sorted().toList();
        }
    }

    private static long treeSize(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return 0;
        }
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).mapToLong(f -> f.toFile().length()).sum();
        }
    }

    private static int pageCount(Path pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            return doc.getNumberOfPages();
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    private static String script(Map<String, String> opts, String name) {
        return Path.of(opts.getOrDefault("scripts", "/report/src")).resolve(name).toString();
    }

    private static String jsonString(String json, String key) {
        int i = json.indexOf("\"" + key + "\":\"");
        if (i < 0) {
            return null;
        }
        StringBuilder b = new StringBuilder();
        for (int j = i + key.length() + 4; j < json.length(); j++) {
            char c = json.charAt(j);
            if (c == '"') {
                break;
            }
            if (c == '\\') {
                char n = json.charAt(++j);
                switch (n) {
                    case 'n' -> b.append('\n');
                    case 'r' -> b.append('\r');
                    case 't' -> b.append('\t');
                    case 'u' -> {
                        b.append((char) Integer.parseInt(json.substring(j + 1, j + 5), 16));
                        j += 4;
                    }
                    default -> b.append(n);
                }
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }

    private static Map<String, String> fields(String json) {
        Map<String, String> m = new HashMap<>();
        var matcher = FIELD.matcher(json);
        while (matcher.find()) {
            m.put(matcher.group(1), matcher.group(2));
        }
        return m;
    }

    private static List<String> toolCommand(String engine, String conversion, Path local, Path outDir, Path work,
            Map<String, String> opts) throws IOException {
        Path engines = Path.of(script(opts, "engines.tsv"));
        String ext = extension(local.getFileName().toString());
        for (String line : Files.readAllLines(engines)) {
            String[] cols = line.split("\t");
            if (cols.length < 4 || cols[0].startsWith("#") || cols[0].equals("engine") || !cols[0].equals(engine)
                    || !cols[1].equals(conversion)) {
                continue;
            }
            if (!cols[2].equals("*") && !Set.of(cols[2].split(",")).contains(ext)) {
                continue;
            }
            List<String> c = new ArrayList<>();
            for (String part : cols[3].trim().split("\\s+")) {
                c.add(part.replace("{in}", local.toString()).replace("{outdir}", outDir.toString())
                        .replace("{work}", work.toString()).replace("{conversion}", conversion));
            }
            return c;
        }
        if (Files.readAllLines(engines).stream().noneMatch(l -> l.startsWith(engine + "\t"))) {
            throw new IllegalArgumentException("Unknown engine " + engine + ": add it to engines.tsv");
        }
        return null;
    }

    private static String toolVersion(String engine) {
        try {
            for (String line : Files.readAllLines(Path.of(script(Map.of(), "engines.tsv")))) {
                String[] cols = line.split("\t");
                if (cols.length >= 4 && cols[0].equals(engine) && cols[1].equals("version")) {
                    Process p = new ProcessBuilder(cols[3].trim().split("\\s+")).redirectErrorStream(true).start();
                    String v = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
                    p.waitFor(60, TimeUnit.SECONDS);
                    return engine + " " + v.lines().findFirst().orElse("").strip();
                }
            }
        } catch (IOException | InterruptedException e) {
            return engine;
        }
        return engine;
    }

    private static long number(Map<String, String> m, String key) {
        try {
            return (long) Double.parseDouble(m.getOrDefault(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String engineVersion(String engine) {
        if (!engine.equals("libreoffice") && !engine.startsWith("office-convert")) {
            return toolVersion(engine);
        }
        if (!engine.equals("libreoffice")) {
            String v = OfficeConvert.class.getPackage().getImplementationVersion();
            return "Office Convert " + (v == null ? System.getenv().getOrDefault("REPORT_COMMIT", "") : v);
        }
        try {
            Process p = new ProcessBuilder("soffice", "-env:UserInstallation=file:///tmp/lo-profile", "--version")
                    .redirectErrorStream(true).start();
            String v = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
            p.waitFor(60, TimeUnit.SECONDS);
            return v.replaceAll("\\s+[0-9a-f]{20,}.*", "");
        } catch (IOException | InterruptedException e) {
            return "LibreOffice";
        }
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
        var m = WORD.matcher(java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT));
        int n = 0;
        while (m.find() && n++ < MAX_WORDS) {
            words.merge(m.group(), 1, Integer::sum);
        }
        return words;
    }

    private static String wholePdfText(Path pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            if (doc.isEncrypted() || doc.getNumberOfPages() > TEXT_PAGES) {
                return null;
            }
            return new PDFTextStripper().getText(doc);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static String pdfText(Path pdf) {
        try (PDDocument doc = Loader.loadPDF(pdf.toFile())) {
            if (doc.isEncrypted()) {
                return null;
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setEndPage(Math.min(doc.getNumberOfPages(), TEXT_PAGES));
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
            return sourceZipText(in, ext);
        }
        return null;
    }

    private static final Pattern FALLBACK = Pattern.compile("(?s)<mc:Fallback>.*?</mc:Fallback>");
    private static final Pattern WORD_PARAGRAPH = Pattern.compile("(?s)<w:p[ >].*?</w:p>");
    private static final Pattern WORD_PIECE = Pattern.compile("<w:t(?: [^>]*)?>([^<]*)</w:t>|<w:(tab|br|cr)\\b[^>]*/>");
    private static final Pattern DRAWING_PARAGRAPH = Pattern.compile("(?s)<a:p>.*?</a:p>");
    private static final Pattern DRAWING_PIECE = Pattern.compile("<a:t>([^<]*)</a:t>|<a:br\\b[^>]*/>");
    private static final Pattern SHARED_STRING = Pattern.compile("(?s)<si>.*?</si>");
    private static final Pattern SHARED_PIECE = Pattern.compile("<t(?: [^>]*)?>([^<]*)</t>");
    private static final Pattern INLINE_STRING = Pattern.compile("(?s)<is>(.*?)</is>");
    private static final Pattern ODF_INLINE = Pattern.compile("</?text:(span|a|soft-page-break|bookmark[^ >]*)\\b[^>]*>");
    private static final Pattern ODF_HEADER = Pattern.compile("(?s)<style:(header|footer)(-left|-first)?>.*?</style:\\1\\2>");
    private static final Pattern ODF_SPACE = Pattern.compile("<text:(s|tab|line-break)\\b[^>]*/>");

    private static String sourceZipText(Path zip, String ext) {
        StringBuilder text = new StringBuilder();
        try (ZipInputStream z = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null && text.length() < 32 << 20) {
                String name = e.getName();
                String part = sourcePart(name, ext);
                if (part == null) {
                    continue;
                }
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                z.transferTo(bytes);
                String xml = bytes.toString(StandardCharsets.UTF_8);
                switch (part) {
                    case "word" -> joined(FALLBACK.matcher(xml).replaceAll(""), WORD_PARAGRAPH, WORD_PIECE, text);
                    case "drawing" -> joined(FALLBACK.matcher(xml).replaceAll(""), DRAWING_PARAGRAPH, DRAWING_PIECE, text);
                    case "shared" -> joined(xml, SHARED_STRING, SHARED_PIECE, text);
                    case "sheet" -> {
                        var m = INLINE_STRING.matcher(xml);
                        while (m.find()) {
                            var piece = SHARED_PIECE.matcher(m.group(1));
                            while (piece.find()) {
                                text.append(unescape(piece.group(1)));
                            }
                            text.append(' ');
                        }
                    }
                    case "odf" -> text.append(odfText(xml)).append(' ');
                    case "odf-styles" -> {
                        var m = ODF_HEADER.matcher(xml);
                        while (m.find()) {
                            text.append(odfText(m.group())).append(' ');
                        }
                    }
                    default -> text.append(markupText(xml)).append(' ');
                }
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return text.toString();
    }

    private static String sourcePart(String name, String ext) {
        return switch (ext) {
            case "docx", "docm", "dotx" -> name.matches("word/(document|footnotes|endnotes|header\\d*|footer\\d*)\\.xml")
                    ? "word" : null;
            case "pptx", "pptm", "ppsx" -> name.matches("ppt/slides/slide\\d+\\.xml") ? "drawing" : null;
            case "xlsx", "xlsm" -> name.equals("xl/sharedStrings.xml") ? "shared"
                    : name.matches("xl/worksheets/sheet\\d+\\.xml") ? "sheet" : null;
            case "odt", "ott", "ods", "odp", "odg" -> name.equals("content.xml") ? "odf"
                    : name.equals("styles.xml") ? "odf-styles" : null;
            case "epub" -> name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm") ? "markup" : null;
            default -> name.endsWith(".xml") && !name.startsWith("META-INF") ? "markup" : null;
        };
    }

    private static boolean selftest() throws IOException {
        Path dir = Files.createTempDirectory("measure");
        String visible = "Quarterly revenue grew strongly across every region this year while costs stayed flat and the "
                + "board approved another round of hiring for engineering support sales marketing operations finance legal";
        String[] words = visible.split(" ");
        StringBuilder runs = new StringBuilder("<w:document><w:body><w:p>");
        for (String w : words) {
            int half = w.length() / 2;
            runs.append("<w:r><w:t>").append(w, 0, half).append("</w:t></w:r><w:proofErr/><w:r><w:t>")
                    .append(w.substring(half)).append("</w:t></w:r><w:r><w:tab/></w:r>");
        }
        runs.append("<w:r><w:delText>deletedword</w:delText></w:r><w:r><w:instrText>HYPERLINK fieldcode</w:instrText></w:r>")
                .append("</w:p><mc:AlternateContent><mc:Choice><w:p><w:r><w:t>boxed</w:t></w:r></w:p></mc:Choice>")
                .append("<mc:Fallback><w:p><w:r><w:t>boxed</w:t></w:r></w:p></mc:Fallback></mc:AlternateContent>")
                .append("</w:body></w:document>");
        Path docx = zip(dir.resolve("t.docx"), Map.of("word/document.xml", runs.toString()));
        StringBuilder shared = new StringBuilder("<sst>");
        for (String w : words) {
            shared.append("<si><r><t>").append(w, 0, 1).append("</t></r><r><t>").append(w.substring(1)).append("</t></r></si>");
        }
        shared.append("</sst>");
        Path xlsx = zip(dir.resolve("t.xlsx"), Map.of("xl/sharedStrings.xml", shared.toString(),
                "xl/worksheets/sheet1.xml", "<sheetData><row><c><v>0.333333333</v></c><c><f>SUM(A1:B2)</f><v>42</v></c>"
                        + "<c t=\"inlineStr\"><is><t>boxed</t></is></c></row></sheetData>"));
        StringBuilder odf = new StringBuilder("<office:text><text:p>");
        for (String w : words) {
            odf.append("<text:span>").append(w, 0, 2).append("</text:span>").append(w.substring(2)).append("<text:s/>");
        }
        odf.append("boxed</text:p></office:text>");
        Path odt = zip(dir.resolve("t.odt"), Map.of("content.xml", odf.toString(),
                "styles.xml", "<office:styles><text:p>unusedstyletext</text:p></office:styles><style:master-page>"
                        + "<style:header><text:p>boxed</text:p></style:header></style:master-page>",
                "settings.xml", "<config:config-item>PrinterName ViewAreaTop</config:config-item>",
                "meta.xml", "<meta:generator>GeneratorName</meta:generator>"));
        String printed = visible + " boxed";
        boolean ok = true;
        for (Path p : List.of(docx, xlsx, odt)) {
            Double kept = textRecall(sourceText(p), printed);
            Double extra = textRecall(printed, sourceText(p));
            boolean pass = kept != null && kept == 1.0 && extra != null && extra >= 0.99
                    && words(sourceText(p)).getOrDefault("boxed", 0) == 1;
            ok &= pass;
            System.out.printf(Locale.ROOT, "measure  %-34s %s (kept %s)%n", p.getFileName(), pass ? "PASS" : "FAIL", kept);
        }
        String pdfWords = "The ﬁnance ofﬁce";
        Double ligatureKept = textRecall("the finance office " + visible, pdfWords + " " + visible);
        boolean ligatures = ligatureKept != null && ligatureKept == 1.0;
        ok &= ligatures;
        System.out.printf(Locale.ROOT, "measure  %-34s %s%n", "ligatures normalised", ligatures ? "PASS" : "FAIL");
        deleteTree(dir);
        return ok;
    }

    private static Path zip(Path target, Map<String, String> entries) throws IOException {
        try (java.util.zip.ZipOutputStream z = new java.util.zip.ZipOutputStream(Files.newOutputStream(target))) {
            for (Map.Entry<String, String> e : entries.entrySet()) {
                z.putNextEntry(new ZipEntry(e.getKey()));
                z.write(e.getValue().getBytes(StandardCharsets.UTF_8));
                z.closeEntry();
            }
        }
        return target;
    }

    private static String odfText(String xml) {
        return markupText(ODF_SPACE.matcher(ODF_INLINE.matcher(xml).replaceAll("")).replaceAll(" "));
    }

    private static void joined(String xml, Pattern paragraph, Pattern piece, StringBuilder text) {
        var p = paragraph.matcher(xml);
        while (p.find()) {
            var m = piece.matcher(p.group());
            while (m.find()) {
                text.append(m.group(1) != null ? unescape(m.group(1)) : " ");
            }
            text.append(' ');
        }
    }

    private static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&apos;", "'").replace("&#39;", "'");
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

    private static Set<String> worklist(Path tsv) throws IOException {
        Set<String> keys = new HashSet<>();
        for (String line : Files.readAllLines(tsv)) {
            String[] cols = line.split("\t", 4);
            if (cols.length >= 3 && !cols[0].equals("corpus")) {
                keys.add(cols[0] + "\t" + cols[1] + "\t" + cols[2]);
            }
        }
        return keys;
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
