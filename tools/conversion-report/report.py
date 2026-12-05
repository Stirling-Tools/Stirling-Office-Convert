import argparse
import json
import pathlib
import statistics
from collections import Counter, defaultdict

import analysis
from analysis import FAILED, OK, REFERENCE, REFUSED

HERE = pathlib.Path(__file__).resolve().parent
ENGINES = {"office-convert": "Office Convert", "libreoffice": "LibreOffice",
           "office-convert-inprocess": "Office Convert (in-process)"}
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
SUITES = {
    "baseline": "Baseline (output not blank, no runaway repeats)",
    "multi_column": "Multi-column reading order",
    "table_tests": "Tables (cell neighbours and headings)",
    "headers_footers": "Headers and footers left out",
    "long_tiny_text": "Long tiny text",
    "old_scans": "Old scans",
    "arxiv_math": "arXiv maths",
    "old_scans_math": "Old scans maths",
}
COLUMNS = ("| {first} | Engine | Files | Converted | Clean | Refused | Failed | Text kept | Time p50 | Time p95 | "
           "CPU p50 | Memory p50 | Memory p95 | Pages/s |\n"
           "|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
LEGEND = """**Converted**: produced output (clean or partial). **Clean**: no truncation, fallback or reduced level.
**Refused**: declined with a reason (encrypted, unsupported, unreadable). **Failed**: crash, timeout, or PDF/A output
that veraPDF rejects. **Text kept**: share of the source's words found in the output, averaged over files where it
can be measured; text that does not print (hidden text, hidden sheets, rows, columns and slides, unused headers) is
not counted. **Time**, **CPU** and **Memory** are per file over converted files. Office Convert and LibreOffice
run warm in one long-lived process each; the first file of each conversion after a start is not timed. A crash, timeout
or hang is run once more in a fresh process and only the second result is recorded. Memory is the peak resident set
size of the engine's process while it converted the file, which includes what a warm process still held from earlier
files; it is left empty when the peak cannot be reset for each file. Other tools start a fresh process per file, so
their times include start-up. A PDF/A output that veraPDF could not check is counted as neither converted nor failed.
**Head to head** compares text kept on the files every engine converted, counting a win when one engine keeps at least
2 points more."""


MAX_PAGES = 100_000
TEXT_PAGES = 300
FIDELITY = [("valid", "Valid"), ("visual", "Visual"), ("layout", "Layout"), ("recall", "Text recall"),
            ("precision", "Text precision"), ("order", "Order"), ("pages", "Pages"), ("images", "Images"),
            ("links", "Links")]
FIDELITY_LEGEND = """Fidelity is scored on a sample of up to 30 files per corpus and conversion, the same files for every
engine, with poppler, qpdf, Ghostscript and LibreOffice in the same locked-down container. Scores are 0 to 1, higher is
better, averaged over the files where the measure applies. **Valid**: the output opens cleanly (zip test or qpdf check).
**Visual**: where the ink falls, on a 40 by 52 grid per page, pooled over the first 20 pages: ink both renders
share over ink either has, so a missing or extra page costs what it carries. **Layout**: share of source words on
the paired page within 3% of their place. **Text recall** and **Text precision**: words of the source found in the
output, and words of the output found in the source. **Order**: share of source words in the order poppler reads them. **Pages**:
page counts agree. **Images**: images in the output against the source, capped at 1. **Links**: source web links kept.
Outputs are compared with the source itself, never with another engine's output: Visual and Layout are scored only
where the source is a PDF or PostScript file and the output is PDF, PDF/A or SVG, and for Office sources only the text
read straight from the file and validity are scored. Pages are paired by their words, so an extra or missing page does
not shift the rest. Visual and Layout are left empty when the source does not render or uses fonts it does not
embed, since the reference would show a stand-in font. For SVG, Visual compares Chromium's render with poppler's, so
it is agreement between two renderers."""


def engine_name(e):
    return ENGINES.get(e, e)


def pct(n, d):
    return "–" if d == 0 else f"{100 * n / d:.1f}%"


def quantile(values, q):
    values = sorted(v for v in values if v is not None)
    if not values:
        return None
    return values[min(len(values) - 1, int(q * len(values)))]


def ms(v):
    if v is None:
        return "–"
    return f"{v / 1000:.1f} s" if v >= 1000 else f"{v:.0f} ms"


def mb(v):
    return "–" if v is None else f"{v:.0f} MB"


def memory(r):
    return r.get("peakRssMB") if r.get("peakRssMB") is not None else r.get("peakHeapMB")


def mean_quality(rows):
    q = [r["quality"] for r in rows if r.get("quality") is not None]
    return (statistics.mean(q), len(q)) if q else (None, 0)


def load(run, overlays=()):
    machines, rows, scores = {}, [], defaultdict(dict)
    seen = set()
    for layer, is_base in [(o, False) for o in overlays] + [(run, True)]:
        for engine_dir in sorted(p for p in layer.iterdir() if p.is_dir()):
            engine = engine_dir.name
            for shard in sorted(p for p in engine_dir.iterdir() if p.is_dir()):
                if is_base and (shard / "machine.json").exists():
                    m = json.loads((shard / "machine.json").read_text())
                    prev = machines.get(engine, {})
                    started = min(filter(None, [prev.get("started"), m.get("started")]))
                    finished = max([prev.get("finished") or "", m.get("finished") or ""])
                    machines[engine] = {**m, "started": started, "finished": finished}
                if (shard / "files.jsonl").exists():
                    for line in (shard / "files.jsonl").read_text().splitlines():
                        if line.strip():
                            r = json.loads(line)
                            r.setdefault("engine", engine)
                            if r["conversion"] == "pdf" and (r.get("pages") or 0) > TEXT_PAGES:
                                r["quality"] = None
                            key = (r["engine"], r["corpus"], r["conversion"], r["file"])
                            if key not in seen:
                                seen.add(key)
                                rows.append(r)
                for name in ("olmocr", "icdar2013"):
                    f = shard / f"{name}-score.json"
                    if f.exists() and f.stat().st_size and engine not in scores[name]:
                        scores[name][engine] = json.loads(f.read_text())
    return machines, rows, scores


def mixed_versions(rows, fid):
    mixed = []
    for name, field, group in (("conversion rows", "measure", rows), ("fidelity rows", "scorer", fid)):
        by_engine = defaultdict(Counter)
        for r in group:
            by_engine[r["engine"]][r.get(field) or "unversioned"] += 1
        versions = {v for counts in by_engine.values() for v in counts}
        if len(versions) > 1:
            mixed.append(f"{name}: " + "; ".join(f"{e} " + ", ".join(f"{v} x{n}" for v, n in sorted(c.items()))
                                                for e, c in sorted(by_engine.items())))
    return mixed


def load_fidelity(run):
    latest = {}
    if not run.is_dir():
        return []
    for f in sorted(run.glob("*/*/fidelity.jsonl")):
        engine = f.parent.parent.name
        for line in f.read_text().splitlines():
            if line.strip():
                r = json.loads(line)
                r["engine"] = engine
                latest[(engine, r["corpus"], r["conversion"], r["file"])] = r
    return list(latest.values())


def fidelity_value(rows, key):
    v = [float(r[key]) for r in rows if r.get(key) is not None]
    return (statistics.mean(v), len(v)) if v else (None, 0)


def fidelity_table(first, fid, engines):
    if not fid:
        return []
    out = [f"| {first} | Engine | Scored | " + " | ".join(n for _, n in FIDELITY) + " |",
           "|---|---|---:|" + "---:|" * len(FIDELITY)]
    by_conv = defaultdict(list)
    for r in fid:
        by_conv[r["conversion"]].append(r)
    for conv in [k for k in NAMES if k in by_conv]:
        for e in engines:
            rs = [r for r in by_conv[conv] if r["engine"] == e and r.get("kind") != "reference-self"]
            if not rs:
                continue
            cells = []
            for key, _ in FIDELITY:
                m, _ = fidelity_value(rs, key)
                cells.append("–" if m is None else f"{m:.2f}")
            out.append(f"| {NAMES[conv]} | {engine_name(e)} | {len(rs)} | " + " | ".join(cells) + " |")
    return out


def corpora():
    info = {}
    for line in (HERE / "corpora.tsv").read_text().splitlines()[1:]:
        if line.strip() and not line.startswith("#"):
            f = line.split("\t")
            info[f[0]] = {"visibility": f[4], "source": f[5] if len(f) > 5 else ""}
    return info


def order_engines(engines):
    return sorted(engines, key=lambda e: (e != REFERENCE, e))


def stats_row(first, engine, rows):
    n = len(rows)
    if n and all(r["status"] == "unsupported" for r in rows):
        return f"| {first} | {engine_name(engine)} | {n} | not supported | | | | | | | | | | |"
    ok = sum(r["status"] in OK for r in rows)
    clean = sum(r["status"] == "ok" for r in rows)
    refused = sum(r["status"] in REFUSED for r in rows)
    failed = sum(r["status"] in FAILED for r in rows)
    good = [r for r in rows if r["status"] in OK]
    q, _ = mean_quality(good)
    warm = [r for r in good if not r.get("cold")]
    t = [r["ms"] for r in warm]
    cpu = [r.get("cpuMs") for r in warm]
    mem = [memory(r) for r in good]
    counted = [r for r in warm if (r.get("pages") or 0) <= MAX_PAGES]
    pages = sum(r.get("pages") or 0 for r in counted)
    secs = sum(r["ms"] for r in counted) / 1000
    rate = f"{pages / secs:.0f}" if secs > 0 else "–"
    quality = "–" if q is None else f"{100 * q:.1f}%"
    return (f"| {first} | {engine_name(engine)} | {n} | {pct(ok, n)} | {pct(clean, n)} | {pct(refused, n)} | "
            f"{pct(failed, n)} | {quality} | {ms(quantile(t, 0.5))} | {ms(quantile(t, 0.95))} | "
            f"{ms(quantile(cpu, 0.5))} | {mb(quantile(mem, 0.5))} | {mb(quantile(mem, 0.95))} | {rate} |")


def head_to_head(rows, engines):
    by_file = defaultdict(dict)
    for r in rows:
        if r["status"] in OK and r.get("quality") is not None:
            by_file[(r["corpus"], r["file"])][r["engine"]] = r["quality"]
    out = []
    for other in engines:
        if other == REFERENCE:
            continue
        pairs = [(v[REFERENCE], v[other]) for v in by_file.values() if REFERENCE in v and other in v]
        if not pairs:
            continue
        ref = statistics.mean(a for a, _ in pairs)
        oth = statistics.mean(b for _, b in pairs)
        wins = sum(a - b >= 0.02 for a, b in pairs)
        losses = sum(b - a >= 0.02 for a, b in pairs)
        out.append((other, len(pairs), ref, oth, wins, losses, len(pairs) - wins - losses))
    return out


def head_to_head_line(rows, engines):
    lines = []
    for other, n, ref, oth, wins, losses, ties in head_to_head(rows, engines):
        lines.append(f"**Head to head** on {n} files both converted: {engine_name(REFERENCE)} keeps "
                     f"{100 * ref:.1f}% of the text, {engine_name(other)} {100 * oth:.1f}%. "
                     f"{engine_name(REFERENCE)} better on {wins}, {engine_name(other)} better on {losses}, "
                     f"level on {ties}.")
    return lines


def weakest(rows, info, limit=10):
    worst = [r for r in rows if info.get(r["corpus"], {}).get("visibility") == "public"
             and (r["status"] in FAILED or r.get("quality") is not None and r["quality"] < 0.5)]
    worst.sort(key=lambda r: (r["status"] not in FAILED, r.get("quality") or 0))
    return worst[:limit]


ISSUE_COLUMNS = ("corpus", "conversion", "file", "problems", "status", "signature", "textKept", "visual", "layout",
                 "recall", "valid", "benchmark", "note")
TAG_NAMES = {"all files": "all files"}


def fmt(v):
    if v is None:
        return ""
    if isinstance(v, float):
        return f"{v:.3f}"
    if isinstance(v, list):
        return ",".join(map(str, v))
    return str(v)


def issues_tsv(entries, columns=ISSUE_COLUMNS):
    lines = ["\t".join(columns)]
    for e in sorted(entries, key=analysis.severity):
        lines.append("\t".join(fmt(e.get(c)).replace("\t", " ").replace("\n", " ") for c in columns))
    return "\n".join(lines) + "\n"


ISSUES_LEGEND = f"""Every Office Convert file with an open problem is in a tab-separated worklist, one row per file and
conversion, worst first. A problem is a failure or refusal (`status:…`), partial output, text kept under
{analysis.LOW_TEXT:.0%} (`text`; not for CSV and Excel, which hold tables only), sampled fidelity with visual or layout
under {analysis.LOW_FIDELITY} (not for SVG, whose rendering depends on the viewer, nor for ODF sources measured against
Microsoft Office, whose own ODF import moves page margins, nor for spreadsheets whose Excel reference came out on other
paper because the reference machine's printer lacks the paper the sheet asks for) or text recall under
{analysis.LOW_TEXT:.0%}, a PDF output that does not open, an olmOCR-Bench test failed
(`olmocr:<test>:<suite>`) or an ICDAR table under {analysis.LOW_FIDELITY} precision or recall. Problems matched by
`expectations.tsv` move to [issues/waived.tsv](issues/waived.tsv) with their reason. A score
{analysis.PEER_MARGIN} below the mean of its corpus and conversion is shown as `belowPeers` on a row that already has
a problem, but never opens one by itself. Hashed corpora list the file's
digest. Rerun a worklist with `FILES=<worklist> run.sh`."""

CAUSES_LEGEND = f"""A **failure** cause groups files by status and error: the error message with numbers, paths and quoted
text removed, or only the error type for hashed corpora. A **quality** cause groups files by conversion and problem.
**Shared features** are source-file features at least {analysis.MIN_LIFT:.0f} times as common in the group as in every
file tried for that conversion, held by at least a fifth of the group and {analysis.MIN_GROUP} files. They point at what
the files have in common, which is where to look first; they are not proof of the cause. Features come from
`features.py`: poppler and qpdf for PDFs, the zip entries for Office files. **Other engines also fail** is the share of
the group's files, among those another engine also handled, where every other engine fails the same check, next to the
same share over every file of those conversions. A group share far above the all-files share points at the source files
or at the measure rather than at {engine_name(analysis.REFERENCE)}; when both are high, the other engine is no guide."""


def cause_title(c):
    if c["kind"] == "failure":
        convs = ", ".join(NAMES.get(k, k).replace("PDF to ", "") for k, _ in c["conversions"][:4])
        more = f" +{len(c['conversions']) - 4}" if len(c["conversions"]) > 4 else ""
        return f"{c['problem'][7:]}: {c['signature']} ({convs}{more})"
    return f"{NAMES.get(c['conversion'], c['conversion'])}: {PROBLEM_NAMES.get(c['problem'].split(':')[0], c['problem'])}" + (
        f" ({c['problem'].split(':', 1)[1]})" if ":" in c["problem"] else "")


PROBLEM_NAMES = {"text": "text kept under 80%", "visual": "visual under 0.5", "layout": "layout under 0.5",
                 "recall": "text recall under 80%", "invalid-output": "output does not open", "partial": "partial output",
                 "olmocr": "olmOCR-Bench test failed", "icdar": "ICDAR table under 0.5",
                 "visual-below-peers": "visual 0.2 below its corpus", "layout-below-peers": "layout 0.2 below its corpus",
                 "order-below-peers": "order 0.2 below its corpus", "pages-below-peers": "page count 0.2 below its corpus",
                 "precision-below-peers": "text precision 0.2 below its corpus"}


def shared_text(c):
    return "; ".join(f"`{s['tag']}` {100 * s['share']:.0f}% vs {100 * s['overall']:.0f}%" for s in c["shared"]) or "–"


def causes_table(cs, limit=None):
    out = ["| Cause | Files | Other engines also fail | Corpora | Shared features | Examples |",
           "|---|---:|---:|---|---|---|"]
    for c in cs[:limit]:
        elsewhere = "–" if c["elsewhere"] is None else (
            f"{100 * c['elsewhere'][0]:.0f}% of {c['elsewhere'][1]}"
            + ("" if c["elsewhere"][2] is None else f" (all files {100 * c['elsewhere'][2]:.0f}%)"))
        corpora_ = ", ".join(f"[{k}]({k}.md) {n}" for k, n in c["corpora"][:4])
        examples = "<br>".join(f"{k}: `{f}`" for k, f in c["examples"][:3]) or "hashed only"
        out.append(f"| {cause_title(c).replace('|', '/')} | {c['files']} | {elsewhere} | {corpora_} | {shared_text(c)} | "
                   f"{examples} |")
    return out


def causes_page(cs, waived, label):
    out = [f"# Causes to fix: {engine_name(analysis.REFERENCE)}\n", f"[All results](README.md) · machine `{label}`\n",
           CAUSES_LEGEND, ""]
    for kind, title in (("failure", "Failures and refusals"), ("quality", "Quality")):
        group = [c for c in cs if c["kind"] == kind]
        out.append(f"\n## {title}\n")
        out.extend(causes_table(group) if group else ["None."])
    reasons = Counter(r.split(": ", 1)[1] for w in waived for r in w["reasons"])
    if reasons:
        out.append("\n## Won't fix\n")
        out.append("Problems matched by `expectations.tsv`, listed in [issues/waived.tsv](issues/waived.tsv).\n")
        out.append("| Reason | Problems |\n|---|---:|")
        out.extend(f"| {r} | {n} |" for r, n in reasons.most_common())
    return "\n".join(out) + "\n"


STRENGTHS_LEGEND = f"""Compared only on files both engines attempted, leaving out files the other engine does not
support. **Converted** is the share that produced output, **Text kept** the mean share of source words kept, **Visual**
the mean sampled visual score. **Better than usual** and **Worse than usual** list source features, covering at least
{analysis.MIN_SLICE} files, where {engine_name(analysis.REFERENCE)}'s lead or lag differs from its overall one for that conversion
by at least {analysis.MIN_GAP:.2f}, with the gap on those files: they show where it pulls ahead or falls behind
relative to its usual standing, even when it leads overall."""


def strengths_section(items, limit=8):
    if not items:
        return []
    out = ["\n## Strengths and weaknesses by feature\n", STRENGTHS_LEGEND]
    measure_names = {"converted": "Converted", "text": "Text kept", "visual": "Visual"}
    for other in sorted({i["against"] for i in items}):
        out.append(f"\n### Against {engine_name(other)}\n")
        out.append(f"| Conversion | Measure | Files | {engine_name(analysis.REFERENCE)} | {engine_name(other)} | "
                   "Better than usual | Worse than usual |\n|---|---|---:|---:|---:|---|---|")
        mine = [i for i in items if i["against"] == other]
        for conv in [k for k in NAMES if any(i["conversion"] == k for i in mine)]:
            for measure in ("converted", "text", "visual"):
                rows_ = [i for i in mine if i["conversion"] == conv and i["measure"] == measure]
                overall = next((i for i in rows_ if i["tag"] == "all files"), None)
                if overall is None:
                    continue
                tagged = [i for i in rows_ if i["tag"] != "all files"]
                usual = overall["ours"] - overall["theirs"]
                shift = lambda i: (i["ours"] - i["theirs"]) - usual
                lead = sorted((i for i in tagged if shift(i) >= analysis.MIN_GAP), key=lambda i: -shift(i))
                lag = sorted((i for i in tagged if shift(i) <= -analysis.MIN_GAP), key=shift)
                cell = lambda xs: ", ".join(f"`{i['tag']}` {i['ours'] - i['theirs']:+.2f}" for i in xs[:limit]) or "–"
                out.append(f"| {NAMES[conv]} | {measure_names[measure]} | {overall['files']} | {overall['ours']:.3f} | "
                           f"{overall['theirs']:.3f} | {cell(lead)} | {cell(lag)} |")
    return out


def changes_section(changes, baseline):
    out = [f"\n## Changes since `{baseline}`\n",
           f"Per-file changes of at least {analysis.MIN_DELTA} on a measured score, or between producing output and "
           f"not. Times count as slower above {analysis.SLOWER_RATIO}x and {analysis.SLOWER_MS} ms, and are noisy. "
           "Every change is in [issues/changes.tsv](issues/changes.tsv).\n",
           "| Measure | Regressions | Improvements |", "|---|---:|---:|"]
    count = Counter((c["measure"], c["change"]) for c in changes)
    for m in sorted({c["measure"] for c in changes}):
        out.append(f"| {m} | {count[(m, 'regression')] + count[(m, 'slower')]} | {count[(m, 'improvement')]} |")
    if not changes:
        out.append("| none | 0 | 0 |")
    return out


def changes_tsv(changes):
    lines = ["corpus\tconversion\tfile\tchange\tmeasure\tbefore\tafter"]
    order = {"regression": 0, "slower": 1, "improvement": 2}
    for c in sorted(changes, key=lambda c: (order[c["change"]], c["key"])):
        lines.append("\t".join(list(c["key"]) + [c["change"], c["measure"], fmt(c["before"]), fmt(c["after"])]))
    return "\n".join(lines) + "\n"


def biggest_gaps(rows, info, engines, limit=10):
    by_file = defaultdict(dict)
    for r in rows:
        if info.get(r["corpus"], {}).get("visibility") == "public":
            by_file[r["file"]][r["engine"]] = r
    gaps = []
    for f, per in by_file.items():
        if REFERENCE not in per:
            continue
        for other in engines:
            if other == REFERENCE or other not in per:
                continue
            a = per[REFERENCE].get("quality") if per[REFERENCE]["status"] in OK else 0.0
            b = per[other].get("quality") if per[other]["status"] in OK else 0.0
            if per[other]["status"] == "unsupported" or a is None or b is None:
                continue
            gaps.append((abs(a - b), f, other, a, b))
    gaps.sort(reverse=True)
    return [g for g in gaps if g[0] >= 0.2][:limit]


def corpus_page(corpus, rows, engines, info, label, fid=(), issue_count=0):
    meta = info.get(corpus, {})
    files = len({r["file"] for r in rows})
    out = [f"# {corpus}\n", f"[All results](README.md) · machine `{label}`\n",
           f"**Source:** {meta.get('source', '')}  ",
           f"**Files:** {files}  ",
           f"**File names:** {'published' if meta.get('visibility') == 'public' else 'hashed (not a public corpus)'}  ",
           f"**To investigate:** [{issue_count} files](issues/{corpus}.tsv)\n"]
    by_conv = defaultdict(list)
    for r in rows:
        by_conv[r["conversion"]].append(r)
    out.append(COLUMNS.format(first="Conversion"))
    for conv in [k for k in NAMES if k in by_conv]:
        per = defaultdict(list)
        for r in by_conv[conv]:
            per[r["engine"]].append(r)
        for e in engines:
            if e in per:
                out.append(stats_row(NAMES[conv], e, per[e]))
    out.append("")
    out.append(LEGEND)
    table = fidelity_table("Conversion", fid, engines)
    if table:
        out.append("\n## Fidelity\n")
        out.extend(table)
        out.append("\nSee [how fidelity is scored](README.md#fidelity).")
    for conv in [k for k in NAMES if k in by_conv]:
        conv_rows = by_conv[conv]
        out.append(f"\n## {NAMES[conv]}\n")
        out.extend(head_to_head_line(conv_rows, engines) or ["Only one engine converts this."])
        gaps = biggest_gaps(conv_rows, info, engines)
        if gaps:
            out.append("\n<details><summary>Biggest differences</summary>\n")
            out.append("| File | Engine | " + engine_name(REFERENCE) + " text kept | Other text kept |\n|---|---|---:|---:|")
            for _, f, other, a, b in gaps:
                out.append(f"| `{f}` | {engine_name(other)} | {100 * a:.0f}% | {100 * b:.0f}% |")
            out.append("\n</details>")
        worst = weakest([r for r in conv_rows if r["engine"] == REFERENCE], info)
        if worst:
            out.append(f"\n<details><summary>Weakest files: {engine_name(REFERENCE)}</summary>\n")
            out.append("| File | Status | Text kept | Note |\n|---|---|---:|---|")
            for r in worst:
                q = "–" if r.get("quality") is None else f"{100 * r['quality']:.0f}%"
                note = (r.get("note") or "").replace("|", "/")[:100]
                out.append(f"| `{r['file']}` | {r['status']} | {q} | {note} |")
            out.append("\n</details>")
    return "\n".join(out) + "\n"


def benchmarks(scores, engines):
    out = []
    olm = scores.get("olmocr", {})
    icdar = scores.get("icdar2013", {})
    if not olm and not icdar:
        return out
    out.append("\n## Public benchmarks\n")
    if olm:
        es = [e for e in engines if e in olm]
        out.append("### olmOCR-Bench, PDF to Markdown\n")
        out.append("| Suite | " + " | ".join(engine_name(e) for e in es) + " |\n|---|" + "---:|" * len(es))
        out.append("| **Score** | " + " | ".join(f"**{100 * olm[e]['score']:.1f}%**" for e in es) + " |")
        suites = list(olm[es[0]]["suites"])
        for name in suites:
            cells = []
            for e in es:
                v = olm[e]["suites"].get(name, {})
                cells.append(pct(v["passed"], v["scored"]) if v.get("scored") else "not scored")
            out.append(f"| {SUITES.get(name, name)} | " + " | ".join(cells) + " |")
        out.append("\nThe score is the mean pass rate of the scored suites, as in the official benchmark. The maths "
                   "suites need a KaTeX renderer and are not scored, so totals compare with each other but not with "
                   "published olmOCR-Bench totals. Some header, footer, tiny-text and scan tests check that text "
                   "is left out, which an empty output passes, so read those suites together with Baseline, which fails "
                   "blank output. Fuzzy text matching is a standard-library port of the official "
                   "checks and can differ slightly on tests that allow edits.")
    out.append("\n### ICDAR 2013 Table Competition, PDF to Excel\n")
    out.append("| Engine | Precision | Recall | F1 | Mean per document F1 |\n|---|---:|---:|---:|---:|")
    for e in engines:
        if e in icdar:
            s = icdar[e]
            out.append(f"| {engine_name(e)} | {100 * s['precision']:.1f}% | {100 * s['recall']:.1f}% | "
                       f"{s['f1']:.3f} | {s['docF1']:.3f} |")
        else:
            out.append(f"| {engine_name(e)} | not supported | | | |")
    out.append("\nThe competition's structure measure: each non-empty cell's nearest neighbour to the right and below, "
               "compared by text with the ground truth over 125 documents. Every sheet is scored, so text kept outside "
               "tables counts against precision.")
    return out


def machine_table(machines, engines):
    first = machines[engines[0]]
    out = ["## Machine\n", "| | |\n|---|---|"]
    for k, name in [("hostCpu", "CPU"), ("hostCores", "Host cores"), ("hostRamGB", "Host RAM (GB)"),
                    ("container", "Each run in"), ("visibleCores", "Cores per run"), ("os", "OS"), ("arch", "Arch"),
                    ("java", "Java"), ("commit", "Office Convert commit"), ("timeoutSeconds", "Timeout per file (s)")]:
        out.append(f"| {name} | {first.get(k, '')} |")
    for e in engines:
        version = machines[e].get("engineVersion", "")
        lines = [l for l in version.splitlines() if engine_name(e).split()[0] in l]
        out.append(f"| {engine_name(e)} | {(lines[-1] if lines else version).strip()} |")
    started = min(m.get("started", "") for m in machines.values())
    finished = max(m.get("finished", "") for m in machines.values())
    out.append(f"| Run | {started[:16].replace('T', ' ')} to {finished[:16].replace('T', ' ')} UTC |")
    out.append("\nOne file converts at a time in each container, and up to eight containers ran side by side on the same machine.\n")
    return out


def index_page(machines, rows, scores, engines, info, label, fid=(), counts=None, cs=(), strong=(), changes=None,
               baseline=None):
    out = []
    notes = HERE / "summary.md"
    if notes.exists():
        out.append(notes.read_text().rstrip() + "\n")
    out.extend(machine_table(machines, engines))
    by_conv = defaultdict(list)
    for r in rows:
        by_conv[r["conversion"]].append(r)
    out.append("## Overview\n")
    out.append(COLUMNS.format(first="Conversion"))
    for conv in [k for k in NAMES if k in by_conv]:
        per = defaultdict(list)
        for r in by_conv[conv]:
            per[r["engine"]].append(r)
        for e in engines:
            if e in per:
                out.append(stats_row(NAMES[conv], e, per[e]))
    out.append("")
    out.append(LEGEND)
    h2h = []
    for conv in [k for k in NAMES if k in by_conv]:
        for other, n, ref, oth, wins, losses, ties in head_to_head(by_conv[conv], engines):
            h2h.append(f"| {NAMES[conv]} | {engine_name(other)} | {n} | {100 * ref:.1f}% | {100 * oth:.1f}% | "
                       f"{wins} | {losses} | {ties} |")
    if h2h:
        out.append("\n## Head to head\n")
        out.append(f"| Conversion | Against | Files | {engine_name(REFERENCE)} text kept | Other text kept | "
                   f"{engine_name(REFERENCE)} better | Other better | Level |\n|---|---|---:|---:|---:|---:|---:|---:|")
        out.extend(h2h)
    table = fidelity_table("Conversion", fid, engines)
    if table:
        out.append("\n## Fidelity\n")
        out.extend(table)
        out.append("")
        out.append(FIDELITY_LEGEND)
    out.extend(benchmarks(scores, engines))
    out.extend(strengths_section(strong))
    if changes is not None:
        out.extend(changes_section(changes, baseline))
    counts = counts or {}
    out.append("\n## Biggest causes to fix\n")
    out.append(f"The {min(15, len(cs))} largest of {len(cs)} causes; every cause, its shared features and the won't-fix "
               "list are on [causes](causes.md).\n")
    out.extend(causes_table(list(cs), 15))
    out.append("\n## Files to investigate\n")
    out.append(f"{sum(counts.values())} {engine_name(REFERENCE)} files across all corpora: "
               "[issues/all.tsv](issues/all.tsv). Each corpus also has its own list, linked below.\n")
    out.append(ISSUES_LEGEND)
    out.append("\n## Corpora\n")
    out.append("| Corpus | Source | Files | Conversions | File names | To investigate |\n|---|---|---:|---|---|---:|")
    per_corpus = defaultdict(list)
    for r in rows:
        per_corpus[r["corpus"]].append(r)
    for c in sorted(per_corpus):
        rs = per_corpus[c]
        convs = ", ".join(k for k in NAMES if any(r["conversion"] == k for r in rs))
        vis = "published" if info.get(c, {}).get("visibility") == "public" else "hashed"
        out.append(f"| [{c}]({c}.md) | {info.get(c, {}).get('source', '')} | {len({r['file'] for r in rs})} | "
                   f"{convs} | {vis} | [{counts.get(c, 0)}](issues/{c}.tsv) |")
    return "\n".join(out) + "\n"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("label")
    parser.add_argument("target", type=pathlib.Path)
    parser.add_argument("--fidelity")
    parser.add_argument("--baseline")
    parser.add_argument("--baseline-fidelity")
    parser.add_argument("--overlay", action="append", default=[])
    parser.add_argument("--allow-mixed-versions", action="store_true")
    args = parser.parse_args()
    machines, rows, scores = load(HERE / "results" / args.label, [HERE / "results" / o for o in args.overlay])
    fid = load_fidelity(HERE / "results" / (args.fidelity or f"{args.label}-fid"))
    mixed = mixed_versions(rows, fid)
    if mixed and not args.allow_mixed_versions:
        raise SystemExit("Rows were scored by different versions of the measures, so their numbers do not compare:\n  "
                         + "\n  ".join(mixed) + "\nRerun the older rows, or pass --allow-mixed-versions.")
    engines = order_engines({r["engine"] for r in rows})
    info = corpora()
    public = {c for c, m in info.items() if m.get("visibility") == "public"}
    features = analysis.load_features(HERE / "results" / "features.jsonl")
    waivers = analysis.load_expectations(HERE / "expectations.tsv")
    found, waived = analysis.apply_expectations(analysis.problem_list(REFERENCE, rows, fid, scores), waivers, features)
    others = [analysis.per_file_measures(e, rows, fid, scores) for e in engines if e != REFERENCE]
    cs = analysis.causes(found, rows, features, public, others)
    strong = analysis.strengths(rows, fid, features, engines)
    changes = None
    if args.baseline:
        _, base_rows, base_scores = load(HERE / "results" / args.baseline)
        base_fid = load_fidelity(HERE / "results" / (args.baseline_fidelity or f"{args.baseline}-fid"))
        mixed = mixed_versions(rows + base_rows, fid + base_fid)
        if mixed and not args.allow_mixed_versions:
            raise SystemExit("The baseline was scored by different versions of the measures:\n  " + "\n  ".join(mixed)
                             + "\nRerun the baseline, or pass --allow-mixed-versions.")
        changes = analysis.compare(REFERENCE, (rows, fid, scores), (base_rows, base_fid, base_scores))
    target = args.target
    target.mkdir(parents=True, exist_ok=True)
    issues_dir = target / "issues"
    issues_dir.mkdir(exist_ok=True)
    (issues_dir / "all.tsv").write_text(issues_tsv(found))
    (issues_dir / "waived.tsv").write_text(issues_tsv(waived, ISSUE_COLUMNS + ("reasons",)))
    if changes is not None:
        (issues_dir / "changes.tsv").write_text(changes_tsv(changes))
    (target / "causes.md").write_text(causes_page(cs, waived, args.label))
    per_corpus = defaultdict(list)
    for r in rows:
        per_corpus[r["corpus"]].append(r)
    counts = {}
    for c, rs in per_corpus.items():
        mine = [e for e in found if e["corpus"] == c]
        counts[c] = len(mine)
        (issues_dir / f"{c}.tsv").write_text(issues_tsv(mine))
        (target / f"{c}.md").write_text(corpus_page(c, rs, engines, info, args.label,
                                                    [r for r in fid if r["corpus"] == c], len(mine)))
    (target / "README.md").write_text(index_page(machines, rows, scores, engines, info, args.label, fid, counts, cs,
                                                 strong, changes, args.baseline))


if __name__ == "__main__":
    main()
