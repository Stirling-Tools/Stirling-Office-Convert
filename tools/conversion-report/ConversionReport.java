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

    private static final String UNSPACED = "\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsThai}\\p{IsLao}\\p{IsKhmer}\\p{IsMyanmar}";

    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}&&[" + UNSPACED + "]]|[\\p{L}\\p{N}&&[^" + UNSPACED
            + "]]{2,}");

    private static final Pattern INVISIBLE = Pattern.compile("[\u00AD\u200B-\u200D\u2060\uFEFF]");

    private static final Set<String> RETRIED = Set.of("crash", "timeout", "stuck");

    private static final Set<String> TEXT_INPUTS = Set.of("txt", "text", "log", "asc", "csv", "tsv", "tab", "md",
            "markdown", "html", "htm", "xhtml", "fodt", "fods", "fodp");

    private static final Set<String> ZIP_INPUTS = Set.of("docx", "docm", "dotx", "pptx", "pptm", "ppsx", "xlsx",
            "xlsm", "odt", "ott", "ods", "odp", "odg", "epub", "uot", "uos", "uop");

    private static final String MEASURE_VERSION = "2026-12-08.1";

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

    private record Measured(long ms, Long cpuMs, Double heapMB, Double rssMB) {}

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
        dropTornTail(out.resolve("files.jsonl"));
        Set<String> finished = done(out.resolve("files.jsonl"));
        Path inflightFile = out.resolve("inflight");
        String[] inflight = Files.exists(inflightFile) ? Files.readString(inflightFile).split("\n") : new String[0];
        String diedKey = inflight.length > 0 ? inflight[0] : null;
        int diedRuns = inflight.length > 1 ? Integer.parseInt(inflight[1].strip()) : 1;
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
                        int runs = key.equals(diedKey) ? diedRuns : 0;
                        if (runs >= 2) {
                            Map<String, Object> died = row(engine, corpus, conversion, in,
                                    new Outcome("crash", 0, 0, null, "runner died on this file twice", 0),
                                    new Measured(0, null, null, null));
                            died.put("retried", true);
                            died.put("firstStatus", "crash");
                            files.println(json(died));
                            files.flush();
                            continue;
                        }
                        Files.writeString(inflightFile, key + "\n" + (runs + 1));
                        Map<String, Object> row = engine.equals("office-convert-inprocess")
                                ? runInProcess(pool, corpus, conversion, in, work, timeout)
                                : WARM_ENGINES.contains(engine)
                                        ? runWarm(engine, corpus, conversion, in, work, timeout, opts)
                                        : runProcess(engine, corpus, conversion, in, work, timeout, opts);
                        if (runs == 1 && !row.containsKey("retried")) {
                            row.put("retried", true);
                            row.put("firstStatus", "crash");
                        }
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
            boolean partial = r.truncated() || r.pageLimitReached();
            String why = String.join("; ", r.warnings());
            return new Produced(partial ? "partial" : "ok", null,
                    partial && !why.isEmpty() ? why.substring(0, Math.min(300, why.length())) : null);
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
        String why = String.join("; ", r.warnings());
        return new Produced(r.partial() ? "partial" : "ok", null,
                r.partial() && !why.isEmpty() ? why.substring(0, Math.min(300, why.length())) : null);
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
                    new Outcome("unsupported", 0, 0, null, "not supported by " + engine), new Measured(0, null, null, null));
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

    private static final Set<String> WARM_ENGINES = Set.of("office-convert", "libreoffice");

    private record Worker(Process process, java.io.Writer jobs, Set<String> warmed) {}

    private static Worker worker;

    private static Worker startWorker(String engine, Map<String, String> opts, String ram) throws IOException {
        Path tmp = Path.of("/tmp/worker-tmp");
        Files.createDirectories(tmp);
        List<String> cmd = engine.equals("libreoffice")
                ? List.of("python3", "-I", script(opts, "lo_worker.py"))
                : List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                        "-XX:MaxRAMPercentage=" + ram,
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
        boolean fresh = worker == null || !worker.process().isAlive();
        Map<String, Object> row = attemptWarm(engine, corpus, conversion, in, work, timeout, opts);
        String first = (String) row.get("status");
        if (!RETRIED.contains(first)) {
            return row;
        }
        stopWorker(engine);
        if (fresh) {
            return row;
        }
        row = attemptWarm(engine, corpus, conversion, in, work, timeout, opts);
        row.put("retried", true);
        row.put("firstStatus", first);
        if (RETRIED.contains(row.get("status"))) {
            stopWorker(engine);
        }
        return row;
    }

    private static Map<String, Object> attemptWarm(String engine, Corpus corpus, String conversion, Path in, Path work,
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
                    new Outcome("unsupported", 0, 0, null, "not supported by " + engine), new Measured(0, null, null, null));
        }
        boolean fresh = worker == null || !worker.process().isAlive();
        boolean ownTimeout = !engine.equals("libreoffice");
        Path result = work.resolve("result.tsv");
        String[] f = call(engine, opts, String.join("\t", "convert", conversion, local.toString(), outDir.toString(),
                String.valueOf(timeout)), result, ownTimeout ? timeout + 30 : timeout,
                ownTimeout ? null : result.resolveSibling(result.getFileName() + ".started"));
        boolean cold = (worker != null && worker.warmed().add(conversion)) || fresh;
        Measured measured = new Measured(0, null, null, null);
        Outcome outcome;
        if (f == null || f.length < 7) {
            boolean died = f != null && f.length == 1;
            Produced produced = died ? new Produced("crash", null, f[0])
                    : ownTimeout ? new Produced("stuck", null, "no answer after " + (timeout + 30) + " s")
                    : new Produced("timeout", null, "killed after " + timeout + " s");
            outcome = safeAssess(conversion, local, outDir, produced);
        } else {
            measured = new Measured(Long.parseLong(f[3]), f[4].isEmpty() ? null : Long.valueOf(f[4]),
                    f[5].isEmpty() ? null : Double.valueOf(f[5]), f[6].isEmpty() ? null : Double.valueOf(f[6]));
            String[] a = f.length >= 10 ? f : assessIn(opts, conversion, local, outDir, work, f);
            outcome = a == null ? new Outcome(unassessed(conversion, f[0]), 0, 0, null, "assessment did not finish",
                    treeSize(outDir))
                    : new Outcome(a[0], Integer.parseInt(a[7]), 0, a[8].isEmpty() ? null : Double.valueOf(a[8]),
                            a[2].isEmpty() ? null : a[2], Long.parseLong(a[9]));
        }
        Map<String, Object> row = row(engine, corpus, conversion, in, outcome, measured);
        row.put("cold", cold);
        return row;
    }

    private static String unassessed(String conversion, String status) {
        return conversion.startsWith("pdfa-") && (status.equals("ok") || status.equals("partial")) ? "unvalidated" : status;
    }

    private static Worker assessor;

    private static String[] assessIn(Map<String, String> opts, String conversion, Path local, Path outDir, Path work,
            String[] produced) throws Exception {
        if (assessor == null || !assessor.process().isAlive()) {
            assessor = startWorker("office-convert", opts, System.getenv().getOrDefault("ASSESS_RAM", "25"));
        }
        Worker engineWorker = worker;
        worker = assessor;
        try {
            String[] a = call("office-convert", opts, String.join("\t", "assess", conversion, local.toString(),
                    outDir.toString(), produced[0], produced[1], produced[2]), work.resolve("assess.tsv"), 600, null);
            assessor = worker;
            return a != null && a.length >= 10 ? a : null;
        } finally {
            worker = engineWorker;
        }
    }

    private static String[] call(String engine, Map<String, String> opts, String job, Path result, int waitSeconds,
            Path started) throws Exception {
        Files.deleteIfExists(result);
        if (started != null) {
            Files.deleteIfExists(started);
        }
        for (int attempt = 0; ; attempt++) {
            if (worker == null || !worker.process().isAlive()) {
                stopWorker(engine);
                worker = startWorker(engine, opts, System.getenv().getOrDefault("CHILD_RAM", "55"));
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
        long startBy = System.nanoTime() + 120_000_000_000L;
        while (started != null && !Files.exists(started) && !Files.exists(result) && worker.process().isAlive()
                && System.nanoTime() < startBy) {
            Thread.sleep(5);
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
                boolean perFile = resetPeakRss();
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
                Double rss = perFile ? peakRssMB() : null;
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

    private static boolean resetPeakRss() {
        try {
            Files.writeString(Path.of("/proc/self/clear_refs"), "5");
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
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
            return new Outcome(unassessed(conversion, p.status()), 0, 0, null,
                    "assessment failed: " + t.getClass().getSimpleName(), treeSize(outDir));
        }
    }

    /** Cuts a last row with no newline, left by a crash mid-write, so it is rerun and the next row starts clean. */
    private static void dropTornTail(Path files) throws IOException {
        if (!Files.exists(files)) {
            return;
        }
        byte[] data = Files.readAllBytes(files);
        if (data.length == 0 || data[data.length - 1] == '\n') {
            return;
        }
        int end = data.length - 1;
        while (end >= 0 && data[end] != '\n') {
            end--;
        }
        try (java.nio.channels.FileChannel channel = java.nio.channels.FileChannel.open(files, StandardOpenOption.WRITE)) {
            channel.truncate(end + 1);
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
            Boolean compliant = compliant(main, flavour);
            q = textRecall(pdfText(in), pdfText(main));
            pages = pageCount(main);
            if (compliant == null) {
                return new Outcome("unvalidated", pages, 0, q, "veraPDF could not validate the output", bytes);
            }
            if (!compliant) {
                status = "invalid";
            }
        } else {
            q = textRecall(pdfText(in), outputText(main));
            pages = pageCount(in);
        }
        return new Outcome(status, pages, 0, q, p.note(), bytes);
    }

    private static Boolean compliant(Path pdf, String flavour) {
        PDFAFlavour f = PDFAFlavour.fromString(flavour);
        try (InputStream s = Files.newInputStream(pdf);
                PDFAParser parser = Foundries.defaultInstance().createParser(s, f)) {
            ValidationResult v = Foundries.defaultInstance().createValidator(f, false).validate(parser);
            return v.isCompliant();
        } catch (Exception e) {
            return null;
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
        row.put("measure", MEASURE_VERSION);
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
        } else if (name.equals("UnsupportedFormatException") || e instanceof IllegalArgumentException
                && String.valueOf(e.getMessage()).startsWith("No output format")) {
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
        var m = WORD.matcher(INVISIBLE.matcher(java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC))
                .replaceAll("").toLowerCase(Locale.ROOT));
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

    private static final Set<String> PLAIN_INPUTS = Set.of("txt", "text", "log", "asc", "csv", "tsv", "tab");

    private static String decoded(Path in) throws IOException {
        byte[] bytes = Files.readAllBytes(in);
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            return new String(bytes, java.nio.charset.Charset.forName("windows-1252"));
        }
    }

    private static String sourceText(Path in) throws IOException {
        String ext = extension(in.getFileName().toString());
        if (TEXT_INPUTS.contains(ext) && Files.size(in) < 64L << 20) {
            String raw = decoded(in);
            if (PLAIN_INPUTS.contains(ext)) {
                return raw;
            }
            if (ext.equals("md") || ext.equals("markdown")) {
                raw = raw.replaceAll("\\]\\([^)\\s]*(\\s+\"[^\"]*\")?\\)", "]").replaceAll("(?m)^\\s*\\[[^\\]]+\\]:.*$", "")
                        .replaceAll("<https?://[^>]+>", " ");
            }
            return markupText(raw);
        }
        if (ZIP_INPUTS.contains(ext)) {
            return zipText(in, ext, false);
        }
        return null;
    }

    private static final long MAX_PACKAGE_CHARS = 128L << 20;
    private static final Pattern FALLBACK = Pattern.compile("(?s)<mc:Fallback>.*?</mc:Fallback>");
    private static final Pattern WORD_TOKEN = Pattern.compile("<w:r(?: [^>]*)?>|</w:r>|<w:pPr(?: [^>]*)?>|</w:pPr>"
            + "|<w:vanish(?: [^>]*)?/>|<w:t(?: [^>]*)?>([^<]*)</w:t>|<w:(?:tab|br|cr)\\b[^>]*/>|</w:p>");
    private static final Pattern SWITCHED_OFF = Pattern.compile("w:val=\"(?:0|false|off)\"");
    private static final Pattern SECTION = Pattern.compile("(?s)<w:sectPr(?: [^>/]*)?>.*?</w:sectPr>");
    private static final Pattern HEADER_REF = Pattern.compile("<w:(header|footer)Reference\\b[^>]*>");
    private static final Pattern RELATIONSHIP = Pattern.compile("<Relationship\\b[^>]*>");
    private static final Pattern DRAWING_PARAGRAPH = Pattern.compile("(?s)<a:p>.*?</a:p>");
    private static final Pattern DRAWING_PIECE = Pattern.compile("<a:t>([^<]*)</a:t>|<a:br\\b[^>]*/>");
    private static final Pattern HIDDEN_SLIDE = Pattern.compile("<p:sld\\b[^>]*\\bshow=\"(?:0|false)\"");
    private static final Pattern SHARED_STRING = Pattern.compile("(?s)<si/>|<si>.*?</si>");
    private static final Pattern PHONETIC = Pattern.compile("(?s)<rPh\\b.*?</rPh>");
    private static final Pattern SHARED_PIECE = Pattern.compile("<t(?: [^>]*)?>([^<]*)</t>");
    private static final Pattern SHEET = Pattern.compile("<sheet\\b[^>]*>");
    private static final Pattern SHEET_ID = Pattern.compile("\\b\\w+:id=\"([^\"]*)\"");
    private static final Pattern COLUMN = Pattern.compile("<col\\b[^>]*>");
    private static final Pattern ROW = Pattern.compile("(?s)<row\\b([^>/]*)(?:/>|>(.*?)</row>)");
    private static final Pattern CELL = Pattern.compile("(?s)<c\\b([^>/]*)(?:/>|>(.*?)</c>)");
    private static final Pattern CELL_VALUE = Pattern.compile("<v>([^<]*)</v>");
    private static final Pattern INLINE_STRING = Pattern.compile("(?s)<is>(.*?)</is>");
    private static final Pattern ODF_INLINE = Pattern.compile("</?text:(span|a|soft-page-break|bookmark[^ >]*)\\b[^>]*>");
    private static final Pattern ODF_HEADER =
            Pattern.compile("(?s)<style:((?:header|footer)(?:-left|-first)?)(\\s[^>]*)?(?<!/)>(.*?)</style:\\1>");
    private static final Pattern ODF_HIDDEN = Pattern.compile("\\bstyle:display\\s*=\\s*[\"']false[\"']");
    private static final Pattern ODF_SPACE = Pattern.compile("<text:(s|tab|line-break)\\b[^>]*/>");

    private static String packageKind(String ext) {
        return switch (ext) {
            case "docx", "docm", "dotx" -> "word";
            case "pptx", "pptm", "ppsx" -> "slides";
            case "xlsx", "xlsm" -> "sheets";
            case "odt", "ott", "ods", "odp", "odg" -> "odf";
            case "epub" -> "epub";
            default -> "markup";
        };
    }

    private static boolean packagePart(String name, String kind) {
        return switch (kind) {
            case "word" -> name.matches("word/(document|settings|footnotes|endnotes|header\\d*|footer\\d*)\\.xml"
                    + "|word/_rels/document\\.xml\\.rels");
            case "slides" -> name.matches("ppt/slides/slide\\d+\\.xml");
            case "sheets" -> name.matches("xl/workbook\\.xml|xl/_rels/workbook\\.xml\\.rels|xl/sharedStrings\\.xml"
                    + "|xl/worksheets/[^/]+\\.xml");
            case "odf" -> name.equals("content.xml") || name.equals("styles.xml");
            case "epub" -> name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm");
            default -> name.endsWith(".xml") && !name.startsWith("META-INF");
        };
    }

    private static String zipText(Path zip, String ext, boolean values) {
        String kind = packageKind(ext);
        Map<String, String> parts = new java.util.TreeMap<>();
        long size = 0;
        try (ZipInputStream z = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry e;
            while ((e = z.getNextEntry()) != null) {
                if (!packagePart(e.getName(), kind)) {
                    continue;
                }
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                z.transferTo(bytes);
                size += bytes.size();
                if (size > MAX_PACKAGE_CHARS) {
                    return null;
                }
                parts.put(e.getName(), bytes.toString(StandardCharsets.UTF_8));
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        switch (kind) {
            case "word" -> {
                Set<String> used = usedHeaders(parts);
                for (Map.Entry<String, String> part : parts.entrySet()) {
                    String name = part.getKey();
                    if (name.matches("word/(document|footnotes|endnotes)\\.xml") || used.contains(name)) {
                        wordText(part.getValue(), text);
                    }
                }
            }
            case "slides" -> {
                for (String xml : parts.values()) {
                    if (!HIDDEN_SLIDE.matcher(xml).find()) {
                        joined(FALLBACK.matcher(xml).replaceAll(""), DRAWING_PARAGRAPH, DRAWING_PIECE, text);
                    }
                }
            }
            case "sheets" -> sheetText(parts, values, text);
            case "odf" -> {
                text.append(odfText(parts.getOrDefault("content.xml", ""))).append(' ');
                var m = ODF_HEADER.matcher(parts.getOrDefault("styles.xml", ""));
                while (m.find()) {
                    if (m.group(2) == null || !ODF_HIDDEN.matcher(m.group(2)).find()) {
                        text.append(odfText(m.group(3))).append(' ');
                    }
                }
            }
            default -> parts.values().forEach(xml -> text.append(markupText(xml)).append(' '));
        }
        return text.toString();
    }

    private static void wordText(String part, StringBuilder text) {
        var m = WORD_TOKEN.matcher(FALLBACK.matcher(part).replaceAll(""));
        java.util.ArrayDeque<Boolean> runs = new java.util.ArrayDeque<>();
        int hidden = 0;
        boolean paragraphProperties = false;
        while (m.find()) {
            String token = m.group();
            if (m.group(1) != null) {
                if (hidden == 0) {
                    text.append(unescape(m.group(1)));
                }
            } else if (token.startsWith("<w:r")) {
                if (!token.endsWith("/>")) {
                    runs.push(false);
                }
            } else if (token.equals("</w:r>")) {
                if (!runs.isEmpty() && runs.pop()) {
                    hidden--;
                }
            } else if (token.startsWith("<w:pPr")) {
                paragraphProperties = true;
            } else if (token.equals("</w:pPr>")) {
                paragraphProperties = false;
            } else if (token.startsWith("<w:vanish")) {
                if (!paragraphProperties && !runs.isEmpty() && !runs.peek() && !SWITCHED_OFF.matcher(token).find()) {
                    runs.pop();
                    runs.push(true);
                    hidden++;
                }
            } else {
                text.append(' ');
            }
        }
        text.append(' ');
    }

    private static boolean switchedOn(String xml, String element) {
        var m = Pattern.compile("<" + element + "(?: [^>]*)?/?>").matcher(xml);
        return m.find() && !SWITCHED_OFF.matcher(m.group()).find();
    }

    private static String attribute(String tag, String name) {
        var m = Pattern.compile("\\b" + name + "=\"([^\"]*)\"").matcher(tag);
        return m.find() ? m.group(1) : null;
    }

    private static Map<String, String> relationships(String rels, String folder) {
        Map<String, String> targets = new HashMap<>();
        var m = RELATIONSHIP.matcher(rels);
        while (m.find()) {
            String id = attribute(m.group(), "Id");
            String target = attribute(m.group(), "Target");
            if (id != null && target != null && !m.group().contains("TargetMode=\"External\"")) {
                targets.put(id, target.startsWith("/") ? target.substring(1) : folder + target);
            }
        }
        return targets;
    }

    private static Set<String> usedHeaders(Map<String, String> parts) {
        Set<String> used = new HashSet<>();
        String document = parts.get("word/document.xml");
        String rels = parts.get("word/_rels/document.xml.rels");
        if (document == null || rels == null) {
            return used;
        }
        Map<String, String> targets = relationships(rels, "word/");
        boolean evenAndOdd = switchedOn(parts.getOrDefault("word/settings.xml", ""), "w:evenAndOddHeaders");
        Map<String, String> current = new HashMap<>();
        var section = SECTION.matcher(document);
        while (section.find()) {
            var ref = HEADER_REF.matcher(section.group());
            while (ref.find()) {
                current.put(ref.group(1) + " " + attribute(ref.group(), "w:type"), attribute(ref.group(), "r:id"));
            }
            boolean titlePage = switchedOn(section.group(), "w:titlePg");
            for (Map.Entry<String, String> e : current.entrySet()) {
                String type = e.getKey().substring(e.getKey().indexOf(' ') + 1);
                boolean shown = type.equals("default") || type.equals("first") && titlePage
                        || type.equals("even") && evenAndOdd;
                if (shown && targets.containsKey(e.getValue())) {
                    used.add(targets.get(e.getValue()));
                }
            }
        }
        return used;
    }

    private static boolean flagged(String attributes, String name) {
        String v = attribute(attributes, name);
        return v != null && (v.equals("1") || v.equals("true"));
    }

    private static int columnOf(String reference) {
        int column = 0;
        for (int i = 0; i < reference.length() && Character.isLetter(reference.charAt(i)); i++) {
            column = column * 26 + Character.toUpperCase(reference.charAt(i)) - 'A' + 1;
        }
        return column;
    }

    private static String stringItem(String xml) {
        StringBuilder b = new StringBuilder();
        var piece = SHARED_PIECE.matcher(PHONETIC.matcher(xml).replaceAll(""));
        while (piece.find()) {
            b.append(unescape(piece.group(1)));
        }
        return b.toString();
    }

    private static List<String> visibleSheets(Map<String, String> parts) {
        String workbook = parts.get("xl/workbook.xml");
        String rels = parts.get("xl/_rels/workbook.xml.rels");
        List<String> sheets = new ArrayList<>();
        if (workbook == null || rels == null) {
            parts.keySet().stream().filter(n -> n.matches("xl/worksheets/sheet\\d+\\.xml")).forEach(sheets::add);
            return sheets;
        }
        Map<String, String> targets = relationships(rels, "xl/");
        var sheet = SHEET.matcher(workbook);
        while (sheet.find()) {
            String state = attribute(sheet.group(), "state");
            var id = SHEET_ID.matcher(sheet.group());
            if ((state == null || state.equals("visible")) && id.find() && parts.containsKey(targets.get(id.group(1)))) {
                sheets.add(targets.get(id.group(1)));
            }
        }
        return sheets;
    }

    private static void sheetText(Map<String, String> parts, boolean values, StringBuilder text) {
        List<String> shared = new ArrayList<>();
        var item = SHARED_STRING.matcher(parts.getOrDefault("xl/sharedStrings.xml", ""));
        while (item.find()) {
            shared.add(stringItem(item.group()));
        }
        int[] sharedWords = new int[shared.size()];
        java.util.Arrays.fill(sharedWords, -1);
        int appendedWords = 0;
        for (String name : visibleSheets(parts)) {
            String xml = parts.get(name);
            List<int[]> hiddenColumns = new ArrayList<>();
            var column = COLUMN.matcher(xml);
            while (column.find()) {
                String min = attribute(column.group(), "min");
                String max = attribute(column.group(), "max");
                if (flagged(column.group(), "hidden") && min != null && max != null) {
                    hiddenColumns.add(new int[] {Integer.parseInt(min), Integer.parseInt(max)});
                }
            }
            var row = ROW.matcher(xml);
            while (row.find()) {
                if (row.group(2) == null || flagged(row.group(1), "hidden")) {
                    continue;
                }
                var cell = CELL.matcher(row.group(2));
                while (cell.find()) {
                    if (cell.group(2) == null) {
                        continue;
                    }
                    String reference = attribute(cell.group(1), "r");
                    int at = reference == null ? 0 : columnOf(reference);
                    if (hiddenColumns.stream().anyMatch(c -> at >= c[0] && at <= c[1])) {
                        continue;
                    }
                    String type = attribute(cell.group(1), "t");
                    var value = CELL_VALUE.matcher(cell.group(2));
                    if ("s".equals(type)) {
                        int index = value.find() && value.group(1).strip().matches("\\d{1,9}")
                                ? Integer.parseInt(value.group(1).strip()) : -1;
                        // Each visible copy prints, so a repeated string counts once per cell; the bounds stop a
                        // long string repeated over many cells from growing the text past what the measure reads.
                        if (index >= 0 && index < shared.size() && appendedWords < MAX_WORDS
                                && text.length() < MAX_PACKAGE_CHARS) {
                            if (sharedWords[index] < 0) {
                                sharedWords[index] = words(shared.get(index)).values().stream()
                                        .mapToInt(Integer::intValue).sum();
                            }
                            appendedWords += sharedWords[index];
                            text.append(shared.get(index)).append(' ');
                        }
                    } else if ("inlineStr".equals(type)) {
                        var inline = INLINE_STRING.matcher(cell.group(2));
                        while (inline.find()) {
                            text.append(stringItem(inline.group(1))).append(' ');
                        }
                    } else if (values && value.find()) {
                        text.append(unescape(value.group(1))).append(' ');
                    }
                }
            }
        }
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
        StringBuilder cells = new StringBuilder("<sheetData><row><c><v>0.333333333</v></c><c><f>SUM(A1:B2)</f><v>42</v></c>"
                + "<c t=\"inlineStr\"><is><t>boxed</t></is></c>");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            shared.append("<si><r><t>").append(w, 0, 1).append("</t></r><r><t>").append(w.substring(1)).append("</t></r></si>");
            cells.append("<c t=\"s\"><v>").append(i).append("</v></c>");
        }
        shared.append("</sst>");
        cells.append("</row></sheetData>");
        Path xlsx = zip(dir.resolve("t.xlsx"), Map.of("xl/sharedStrings.xml", shared.toString(),
                "xl/worksheets/sheet1.xml", cells.toString()));
        StringBuilder odf = new StringBuilder("<office:text><text:p>");
        for (String w : words) {
            odf.append("<text:span>").append(w, 0, 2).append("</text:span>").append(w.substring(2)).append("<text:s/>");
        }
        odf.append("boxed</text:p></office:text>");
        Path odt = zip(dir.resolve("t.odt"), Map.of("content.xml", odf.toString(),
                "styles.xml", "<office:styles><text:p>unusedstyletext</text:p></office:styles><style:master-page>"
                        + "<style:header><text:p>pageheading</text:p></style:header></style:master-page>",
                "settings.xml", "<config:config-item>PrinterName ViewAreaTop</config:config-item>",
                "meta.xml", "<meta:generator>GeneratorName</meta:generator>"));
        String printed = visible + " boxed";
        boolean ok = true;
        for (Path p : List.of(docx, xlsx, odt)) {
            String expected = p.equals(odt) ? printed + " pageheading" : printed;
            Double kept = textRecall(sourceText(p), expected);
            Double extra = textRecall(expected, sourceText(p));
            boolean pass = kept != null && kept == 1.0 && extra != null && extra >= 0.99
                    && words(sourceText(p)).getOrDefault("boxed", 0) == 1;
            ok &= pass;
            System.out.printf(Locale.ROOT, "measure  %-34s %s (kept %s)%n", p.getFileName(), pass ? "PASS" : "FAIL", kept);
        }
        ok &= printedOnly(dir);
        ok &= repeatedSharedString(dir, words);
        ok &= tornTail(dir);
        String pdfWords = "The ﬁnance ofﬁce";
        Double ligatureKept = textRecall("the finance office " + visible, pdfWords + " " + visible);
        boolean ligatures = ligatureKept != null && ligatureKept == 1.0;
        ok &= ligatures;
        System.out.printf(Locale.ROOT, "measure  %-34s %s%n", "ligatures normalised", ligatures ? "PASS" : "FAIL");
        deleteTree(dir);
        return ok;
    }

    private static boolean repeatedSharedString(Path dir, String[] words) throws IOException {
        StringBuilder shared = new StringBuilder("<sst>");
        StringBuilder cells = new StringBuilder("<sheetData><row r=\"1\">");
        for (int i = 0; i < words.length; i++) {
            shared.append("<si><t>").append(words[i]).append("</t></si>");
            cells.append("<c t=\"s\"><v>").append(i).append("</v></c>");
        }
        cells.append("<c t=\"s\"><v>0</v></c></row></sheetData>");
        String source = sourceText(zip(dir.resolve("repeated.xlsx"), Map.of(
                "xl/sharedStrings.xml", shared.append("</sst>").toString(), "xl/worksheets/sheet1.xml", cells.toString())));
        String once = String.join(" ", words);
        Double onceKept = textRecall(source, once);
        Double twiceKept = textRecall(source, once + " " + words[0]);
        boolean pass = onceKept != null && onceKept < 1.0 && twiceKept != null && twiceKept == 1.0;
        System.out.printf(Locale.ROOT, "measure  %-34s %s%n", "shared string counted per cell", pass ? "PASS" : "FAIL");
        return pass;
    }

    private static boolean tornTail(Path dir) throws IOException {
        Path files = dir.resolve("files.jsonl");
        String whole = "{\"corpus\":\"c\",\"conversion\":\"pdf\",\"file\":\"a\",\"status\":\"ok\"}\n";
        Files.writeString(files, whole + "{\"corpus\":\"c\",\"conversion\":\"pdf\",\"file\":\"b\",\"sta");
        dropTornTail(files);
        boolean pass = Files.readString(files).equals(whole) && done(files).equals(Set.of("c\tpdf\ta"));
        Files.writeString(files, whole);
        dropTornTail(files);
        pass &= Files.readString(files).equals(whole);
        System.out.printf(Locale.ROOT, "measure  %-34s %s%n", "torn last row dropped", pass ? "PASS" : "FAIL");
        return pass;
    }

    private static boolean printedOnly(Path dir) throws IOException {
        String header = "<w:hdr><w:p><w:r><w:t>%s</w:t></w:r></w:p></w:hdr>";
        String rels = "<Relationships><Relationship Id=\"rId1\" Target=\"header1.xml\"/><Relationship Id=\"rId2\" "
                + "Target=\"header2.xml\"/><Relationship Id=\"rId3\" Target=\"/word/header3.xml\"/></Relationships>";
        String body = "<w:document><w:body><w:p><w:pPr><w:rPr><w:vanish/></w:rPr></w:pPr><w:r><w:t>shownword </w:t></w:r>"
                + "<w:r><w:rPr><w:b/><w:vanish/></w:rPr><w:t>hiddenword </w:t></w:r><w:r><w:rPr><w:vanish w:val=\"0\"/>"
                + "</w:rPr><w:t>unhiddenword </w:t></w:r><w:r><w:rPr><w:vanish w:val=\"true\"/></w:rPr><w:t>hiddentoo </w:t>"
                + "</w:r><w:r><w:t>afterword</w:t></w:r></w:p><w:sectPr><w:headerReference w:type=\"default\" "
                + "r:id=\"rId1\"/><w:headerReference w:type=\"first\" r:id=\"rId2\"/><w:headerReference w:type=\"even\" "
                + "r:id=\"rId3\"/>%s</w:sectPr></w:body></w:document>";
        Map<String, String> word = new HashMap<>(Map.of("word/_rels/document.xml.rels", rels,
                "word/header1.xml", header.formatted("defaulthead"), "word/header2.xml", header.formatted("firsthead"),
                "word/header3.xml", header.formatted("evenhead"), "word/header4.xml", header.formatted("orphanhead")));
        word.put("word/document.xml", body.formatted(""));
        word.put("word/settings.xml", "<w:settings><w:evenAndOddHeaders w:val=\"false\"/></w:settings>");
        Map<String, Integer> plain = words(sourceText(zip(dir.resolve("plain.docx"), word)));
        word.put("word/document.xml", body.formatted("<w:titlePg/>"));
        word.put("word/settings.xml", "<w:settings><w:evenAndOddHeaders/></w:settings>");
        Map<String, Integer> both = words(sourceText(zip(dir.resolve("both.docx"), word)));
        String sheet = "<worksheet><cols><col min=\"3\" max=\"4\" hidden=\"1\"/></cols><sheetData><row r=\"1\">"
                + "<c r=\"A1\" t=\"s\"><v>%d</v></c><c r=\"B1\" s=\"2\"/><c r=\"C1\" t=\"s\"><v>5</v></c></row>"
                + "<row r=\"2\" hidden=\"1\"><c r=\"A2\" t=\"s\"><v>2</v></c></row><row r=\"3\"/></sheetData></worksheet>";
        Map<String, Integer> sheets = words(sourceText(zip(dir.resolve("hidden.xlsx"), Map.of(
                "xl/workbook.xml", "<workbook><sheets><sheet name=\"a\" sheetId=\"1\" r:id=\"rId1\"/><sheet name=\"b\" "
                        + "sheetId=\"2\" state=\"hidden\" r:id=\"rId2\"/><sheet name=\"c\" sheetId=\"3\" "
                        + "state=\"veryHidden\" r:id=\"rId3\"/></sheets></workbook>",
                "xl/_rels/workbook.xml.rels", "<Relationships><Relationship Id=\"rId1\" Target=\"worksheets/sheet1.xml\"/>"
                        + "<Relationship Id=\"rId2\" Target=\"worksheets/sheet2.xml\"/><Relationship Id=\"rId3\" "
                        + "Target=\"worksheets/sheet3.xml\"/></Relationships>",
                "xl/sharedStrings.xml", "<sst><si/><si><t>shownvalue</t><rPh><t>phoneticvalue</t></rPh></si><si><t>"
                        + "hiddenrowvalue</t></si><si><t>hiddensheetvalue</t></si><si><t>veryhiddenvalue</t></si><si><t>"
                        + "hiddencolumnvalue</t></si><si><t>unusedvalue</t></si></sst>",
                "xl/worksheets/sheet1.xml", sheet.formatted(1), "xl/worksheets/sheet2.xml", sheet.formatted(3),
                "xl/worksheets/sheet3.xml", sheet.formatted(4)))));
        String slide = "<p:sld%s><a:p><a:r><a:t>%s</a:t></a:r></a:p></p:sld>";
        Map<String, Integer> slides = words(sourceText(zip(dir.resolve("hidden.pptx"), Map.of(
                "ppt/slides/slide1.xml", slide.formatted("", "shownslide"),
                "ppt/slides/slide2.xml", slide.formatted(" show=\"0\"", "hiddenslide")))));
        Map<String, Integer> pageStyles = words(sourceText(zip(dir.resolve("headers.odt"), Map.of(
                "content.xml", "<office:text><text:p>bodyword</text:p></office:text>",
                "styles.xml", "<style:master-page><style:header><text:p>plainhead</text:p></style:header>"
                        + "<style:header-left style:display=\"false\"><text:p>hiddenleft</text:p></style:header-left>"
                        + "<style:header-first style:display=\"false\"/>"
                        + "<style:footer style:display=\"true\"><text:p>shownfoot</text:p></style:footer>"
                        + "<style:footer-first><text:p>firstfoot</text:p></style:footer-first></style:master-page>"))));
        Map<String, Integer> wrapped = words("第一章 概要\nこの文書は変換の\n試験です ภาษาไทย");
        Map<String, Integer> unwrapped = words("第一章 概要 この文書は変換の試験です ภาษาไทย");
        Map<String, Boolean> checks = new LinkedHashMap<>();
        checks.put("word hidden text left out", plain.keySet().containsAll(Set.of("shownword", "unhiddenword", "afterword"))
                && !plain.containsKey("hiddenword") && !plain.containsKey("hiddentoo"));
        checks.put("word unused headers left out", plain.containsKey("defaulthead") && !plain.containsKey("firsthead")
                && !plain.containsKey("evenhead") && !plain.containsKey("orphanhead"));
        checks.put("word first and even headers used", both.keySet().containsAll(Set.of("defaulthead", "firsthead",
                "evenhead")) && !both.containsKey("orphanhead"));
        checks.put("excel hidden cells left out", sheets.keySet().equals(Set.of("shownvalue")));
        checks.put("powerpoint hidden slide left out", slides.keySet().equals(Set.of("shownslide")));
        checks.put("odf page headers and footers", pageStyles.keySet().equals(Set.of("bodyword", "plainhead",
                "shownfoot", "firstfoot")));
        checks.put("unspaced scripts per character", wrapped.equals(unwrapped) && wrapped.getOrDefault("第", 0) == 1);
        checks.put("soft hyphen joined", words("con\u00ADversion").containsKey("conversion"));
        checks.put("html entities decoded", words(markupText("<p>caf&eacute; na&#239;ve &#x4e2d; &yuml;x &bogus; fin</p>"))
                .keySet().equals(Set.of("café", "naïve", "中", "ÿx", "fin")));
        checks.put("unsupported only when declared", classify(new IllegalArgumentException("too deep")).status()
                .equals("crash") && classify(new IllegalArgumentException("No output format for x")).status()
                        .equals("unsupported"));
        boolean ok = true;
        for (Map.Entry<String, Boolean> check : checks.entrySet()) {
            ok &= check.getValue();
            System.out.printf(Locale.ROOT, "measure  %-34s %s%n", check.getKey(), check.getValue() ? "PASS" : "FAIL");
        }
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

    private static final String[] LATIN1 = ("nbsp iexcl cent pound curren yen brvbar sect uml copy ordf laquo not shy reg "
            + "macr deg plusmn sup2 sup3 acute micro para middot cedil sup1 ordm raquo frac14 frac12 frac34 iquest Agrave "
            + "Aacute Acirc Atilde Auml Aring AElig Ccedil Egrave Eacute Ecirc Euml Igrave Iacute Icirc Iuml ETH Ntilde "
            + "Ograve Oacute Ocirc Otilde Ouml times Oslash Ugrave Uacute Ucirc Uuml Yacute THORN szlig agrave aacute acirc "
            + "atilde auml aring aelig ccedil egrave eacute ecirc euml igrave iacute icirc iuml eth ntilde ograve oacute "
            + "ocirc otilde ouml divide oslash ugrave uacute ucirc uuml yacute thorn yuml").split(" ");
    private static final String[] OTHER_ENTITIES = ("amp 38 lt 60 gt 62 quot 34 apos 39 OElig 338 oelig 339 Scaron 352 "
            + "scaron 353 Yuml 376 ndash 8211 mdash 8212 lsquo 8216 rsquo 8217 sbquo 8218 ldquo 8220 rdquo 8221 bdquo 8222 "
            + "dagger 8224 bull 8226 hellip 8230 euro 8364 trade 8482 minus 8722").split(" ");
    private static final Map<String, Integer> ENTITIES = entityTable();
    private static final Pattern ENTITY = Pattern.compile("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[A-Za-z][A-Za-z0-9]{1,31});");

    private static Map<String, Integer> entityTable() {
        Map<String, Integer> table = new HashMap<>();
        for (int i = 0; i < LATIN1.length; i++) {
            table.put(LATIN1[i], 160 + i);
        }
        for (int i = 0; i < OTHER_ENTITIES.length; i += 2) {
            table.put(OTHER_ENTITIES[i], Integer.parseInt(OTHER_ENTITIES[i + 1]));
        }
        return table;
    }

    private static String unescape(String s) {
        if (s.indexOf('&') < 0) {
            return s;
        }
        return ENTITY.matcher(s).replaceAll(m -> {
            String name = m.group(1);
            Integer code = name.charAt(0) != '#' ? ENTITIES.get(name)
                    : name.charAt(1) == 'x' || name.charAt(1) == 'X' ? Integer.valueOf(name.substring(2), 16)
                    : Integer.valueOf(name.substring(1));
            return code == null || !Character.isValidCodePoint(code) ? " "
                    : java.util.regex.Matcher.quoteReplacement(Character.toString(code));
        });
    }

    private static String outputText(Path out) throws IOException {
        String ext = extension(out.getFileName().toString());
        if (Set.of("docx", "pptx", "xlsx", "odt", "odp", "ods", "epub").contains(ext)) {
            return zipText(out, ext, true);
        }
        if (ext.equals("azw3")) {
            return null;
        }
        String raw = decoded(out);
        return PLAIN_INPUTS.contains(ext) ? raw : markupText(raw);
    }

    private static String markupText(String markup) {
        String s = markup.replaceAll("(?is)<(script|style)[^>]*>.*?</\\1>", " ");
        return unescape(TAG.matcher(s).replaceAll(" "));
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
        if (!Files.isDirectory(corpus.dir())) {
            System.out.printf(Locale.ROOT, "%s: corpus folder %s not found, skipped%n", corpus.id(), corpus.dir());
            return List.of();
        }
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
