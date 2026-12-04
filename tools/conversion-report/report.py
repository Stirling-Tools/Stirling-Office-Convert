import json
import pathlib
import statistics
import sys
from collections import defaultdict

HERE = pathlib.Path(__file__).resolve().parent
OK = {"ok", "partial"}
REFUSED = {"refused", "password", "unsupported"}
FAILED = {"crash", "timeout", "stuck", "invalid"}
NAMES = {
    "docx": "PDF to Word (DOCX)",
    "pptx": "PDF to PowerPoint (PPTX)",
    "xlsx": "PDF to Excel (XLSX)",
    "csv": "PDF to CSV",
    "html": "PDF to HTML",
    "md": "PDF to Markdown",
    "txt": "PDF to text",
    "epub": "PDF to EPUB",
    "svg": "PDF to SVG",
    "pdfa-1b": "PDF to PDF/A-1b",
    "pdfa-2b": "PDF to PDF/A-2b",
    "pdfa-2u": "PDF to PDF/A-2u",
    "pdfa-3b": "PDF to PDF/A-3b",
    "pdfa-4": "PDF to PDF/A-4",
    "pdf": "To PDF",
}


def pct(n, d):
    return "–" if d == 0 else f"{100 * n / d:.1f}%"


def quantile(values, q):
    if not values:
        return None
    values = sorted(values)
    return values[min(len(values) - 1, int(q * len(values)))]


def ms(v):
    if v is None:
        return "–"
    return f"{v / 1000:.1f} s" if v >= 1000 else f"{v:.0f} ms"


def mb(v):
    return "–" if v is None else f"{v:.0f} MB"


def quality(rows):
    q = [r["quality"] for r in rows if r.get("quality") is not None]
    if not q:
        return "–", "–"
    return f"{100 * statistics.mean(q):.1f}%", f"{len(q)}"


def load(run):
    machine = {}
    rows = []
    for shard in sorted(p for p in run.iterdir() if p.is_dir()):
        if (shard / "machine.json").exists():
            machine = json.loads((shard / "machine.json").read_text())
        if (shard / "files.jsonl").exists():
            for line in (shard / "files.jsonl").read_text().splitlines():
                if line.strip():
                    rows.append(json.loads(line))
    return machine, rows


def corpora():
    info = {}
    for line in (HERE / "corpora.tsv").read_text().splitlines()[1:]:
        if line.strip() and not line.startswith("#"):
            f = line.split("\t")
            info[f[0]] = {"visibility": f[4], "source": f[5] if len(f) > 5 else ""}
    return info


def summary_row(label, rows):
    n = len(rows)
    ok = sum(r["status"] in OK for r in rows)
    clean = sum(r["status"] == "ok" for r in rows)
    refused = sum(r["status"] in REFUSED for r in rows)
    failed = sum(r["status"] in FAILED for r in rows)
    good = [r for r in rows if r["status"] in OK]
    q, qn = quality(good)
    t = [r["ms"] for r in good]
    cpu = [r.get("cpuMs", 0) for r in good]
    heap = [r["peakHeapMB"] for r in good]
    pages = sum(r.get("pages", 0) for r in good)
    secs = sum(t) / 1000
    rate = f"{pages / secs:.0f}" if secs > 0 else "–"
    return (f"| {label} | {n} | {pct(ok, n)} | {pct(clean, n)} | {pct(refused, n)} | {pct(failed, n)} | {q} | "
            f"{ms(quantile(t, 0.5))} | {ms(quantile(t, 0.95))} | {ms(quantile(cpu, 0.5))} | "
            f"{mb(quantile(heap, 0.5))} | {mb(quantile(heap, 0.95))} | {rate} |")


HEADER = ("| {first} | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | CPU p50 | "
          "Heap p50 | Heap p95 | Pages/s |\n|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|")


def main():
    label = sys.argv[1]
    target = pathlib.Path(sys.argv[2])
    run = HERE / "results" / label
    machine, rows = load(run)
    info = corpora()
    by_conversion = defaultdict(list)
    for r in rows:
        key = r["conversion"]
        by_conversion[key].append(r)
    order = [k for k in NAMES if k in by_conversion]
    out = []
    notes = HERE / "summary.md"
    if notes.exists():
        out.append(notes.read_text().rstrip() + "\n")
    out.append("## Machine\n")
    out.append("| | |\n|---|---|")
    for k, name in [("hostCpu", "CPU"), ("hostCores", "Host cores"), ("hostRamGB", "Host RAM (GB)"),
                    ("container", "Run in"), ("visibleCores", "Cores used"), ("jvmMaxHeapMB", "JVM max heap (MB)"),
                    ("java", "Java"), ("os", "OS"), ("arch", "Arch"), ("commit", "Office Convert commit"),
                    ("timeoutSeconds", "Timeout per file (s)"), ("started", "Run started")]:
        out.append(f"| {name} | {machine.get(k, '')} |")
    out.append("\nOne file converts at a time in each container, so times are single-conversion latency.\n")
    out.append("## Overview\n")
    out.append(HEADER.format(first="Conversion"))
    for k in order:
        out.append(summary_row(NAMES[k], by_conversion[k]))
    out.append("")
    out.append(LEGEND)
    for k in order:
        out.append(f"\n## {NAMES[k]}\n")
        out.append(HEADER.format(first="Corpus"))
        per = defaultdict(list)
        for r in by_conversion[k]:
            per[r["corpus"]].append(r)
        for corpus in sorted(per, key=lambda c: -len(per[c])):
            out.append(summary_row(corpus, per[corpus]))
        worst = [r for r in by_conversion[k] if info.get(r["corpus"], {}).get("visibility") == "public"
                 and (r["status"] in FAILED or r.get("quality") is not None and r["quality"] < 0.5)]
        if worst:
            worst.sort(key=lambda r: (r["status"] not in FAILED, r.get("quality") or 0))
            out.append("\n<details><summary>Weakest public files</summary>\n")
            out.append("| Corpus | File | Status | Text kept | Note |\n|---|---|---|---:|---|")
            for r in worst[:15]:
                q = "–" if r.get("quality") is None else f"{100 * r['quality']:.0f}%"
                note = (r.get("note") or "").replace("|", "/")[:100]
                out.append(f"| {r['corpus']} | `{r['file']}` | {r['status']} | {q} | {note} |")
            out.append("\n</details>")
    out.append("\n## Corpora\n")
    out.append("| Corpus | Source | Published names |\n|---|---|---|")
    seen = sorted({r["corpus"] for r in rows})
    for c in seen:
        i = info.get(c, {})
        out.append(f"| {c} | {i.get('source', '')} | {'yes' if i.get('visibility') == 'public' else 'hashed'} |")
    target.write_text("\n".join(out) + "\n")


LEGEND = """**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, over a limit). **Failed**: crash, timeout, or PDF/A
output that veraPDF rejects. **Text kept**: share of the source's words found in the output (PDFBox text of the
input PDF, or the source document's own text), averaged over files where it can be measured. **Time**, **CPU** and
**Heap** are per file over converted files; CPU above wall time means the conversion used more than one core."""


if __name__ == "__main__":
    main()
