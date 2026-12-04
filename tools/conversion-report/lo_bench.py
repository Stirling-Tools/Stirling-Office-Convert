# Runs LibreOffice on the same (corpus, conversion, file) list as one of our shards, writing files.jsonl + keep/ in our layout.
# Sandbox only (lo_bench.sh). One file at a time; a fresh soffice per file, so times include LibreOffice start-up.
import json, os, shutil, signal, subprocess, sys, time
from pathlib import Path

PDF_IN = {  # conversion -> (import filter, export filter); None = LibreOffice cannot do it
    "docx": ("writer_pdf_import", "docx:MS Word 2007 XML"),
    "pptx": ("impress_pdf_import", "pptx:Impress MS PowerPoint 2007 XML"),
    "html": ("writer_pdf_import", "html:HTML (StarWriter)"),
    "md": ("writer_pdf_import", "md"),
    "txt": ("writer_pdf_import", "txt:Text (encoded):UTF8"),
    "epub": ("writer_pdf_import", "epub"),
    "svg": ("draw_pdf_import", "svg:draw_svg_Export"),
    "pdfa-2b": ("draw_pdf_import", 'pdf:draw_pdf_Export:{"SelectPdfVersion":{"type":"long","value":"2"}}'),
    "xlsx": None,
    "csv": None,
}


def soffice(args, timeout):
    p = subprocess.Popen(["soffice", "-env:UserInstallation=file:///tmp/lo-profile", "--headless", "--norestore",
                          "--nolockcheck", "--nodefault", *args], stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                         start_new_session=True)
    try:
        _, err = p.communicate(timeout=timeout)
        return p.returncode, err.decode(errors="replace")
    except subprocess.TimeoutExpired:
        os.killpg(p.pid, signal.SIGKILL)
        p.communicate()
        return None, "timeout"


def convert(src, conv, work, timeout):
    shutil.rmtree(work, ignore_errors=True); work.mkdir()
    local = work / ("in." + src.suffix.lower().lstrip("."))
    shutil.copyfile(src, local)
    if conv == "pdf":
        args = ["--convert-to", "pdf"]
    else:
        spec = PDF_IN.get(conv)
        if spec is None:
            return "unsupported", None, "LibreOffice has no PDF import for this target"
        args = [f"--infilter={spec[0]}", "--convert-to", spec[1]]
    out_dir = work / "o"; out_dir.mkdir()
    rc, err = soffice([*args, "--outdir", str(out_dir), str(local)], timeout)
    made = [p for p in out_dir.iterdir() if p.is_file()]
    if rc is None:
        return "timeout", None, f"no result after {timeout} s"
    if not made:
        return "crash", None, (err.strip().splitlines() or ["no output"])[-1][:160]
    return "ok", made[0], None


def main():
    opts = dict(a[2:].split("=", 1) for a in sys.argv[1:] if a.startswith("--"))
    corpora = {}
    for line in Path(opts["corpora"]).read_text().splitlines()[1:]:
        f = line.split("\t")
        if len(f) >= 2:
            corpora[f[0]] = Path(opts["corpus-root"]) / f[1]
    ours, out = Path(opts["ours"]), Path(opts["out"])
    timeout = int(opts.get("timeout", "120"))
    jobs = [json.loads(l) for l in (ours / "files.jsonl").read_text().splitlines() if l.strip()]
    done = set()
    rows_file = out / "files.jsonl"
    if rows_file.exists():
        done = {(r["corpus"], r["conversion"], r["file"]) for r in map(json.loads, rows_file.read_text().splitlines()) if r}
    # Start-up cost of a fresh soffice on an empty text file, reported so times can be read either way.
    work = Path("/tmp/lo-work")
    tiny = Path("/tmp/empty.txt"); tiny.write_text("x")
    starts = []
    for _ in range(3):
        t0 = time.perf_counter(); convert(tiny, "pdf", work, 60); starts.append((time.perf_counter() - t0) * 1000)
    (out / "machine.json").write_text(json.dumps({"tool": "LibreOffice " + subprocess.run(["soffice", "--version"], capture_output=True, text=True).stdout.strip(),
                                                   "startupMs": round(sorted(starts)[1]), "cpus": os.cpu_count(), "timeoutSeconds": timeout}))
    print(f"{len(jobs)} jobs, {len(done)} done, LibreOffice start-up about {round(sorted(starts)[1])} ms", flush=True)
    with open(rows_file, "a") as fh:
        for i, j in enumerate(jobs):
            key = (j["corpus"], j["conversion"], j["file"])
            if key in done or j["corpus"] not in corpora:
                continue
            src = corpora[j["corpus"]] / j["file"]
            t0 = time.perf_counter()
            status, made, note = convert(src, j["conversion"], work, timeout)
            ms = round((time.perf_counter() - t0) * 1000)
            row = {"corpus": j["corpus"], "conversion": j["conversion"], "file": j["file"], "inputBytes": src.stat().st_size,
                   "status": status, "ms": ms, "outputBytes": made.stat().st_size if made else -1, "note": note}
            if made:
                keep = out / "keep" / j["corpus"] / (j["file"] + "." + j["conversion"])
                keep.parent.mkdir(parents=True, exist_ok=True)
                if j["conversion"] == "svg":
                    keep.mkdir(exist_ok=True); shutil.copyfile(made, keep / "out.svg")
                else:
                    shutil.copyfile(made, keep)
            fh.write(json.dumps(row) + "\n"); fh.flush()
            if i % 200 == 0:
                print(f"{i}/{len(jobs)}", flush=True)


if __name__ == "__main__":
    main()
