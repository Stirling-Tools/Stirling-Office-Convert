import argparse
import json
import pathlib
import statistics
from collections import Counter, defaultdict

import analysis
from analysis import FAILED, FRAMES_CONVERSIONS, FRAMES_NOTE, OK, REFERENCE, REFUSED, frames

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


FRAMES_TEXT = ("¹ LibreOffice opens a PDF with its writer_pdf_import filter, which puts each line of text in its own text "
               "frame. Its text, HTML, Markdown and EPUB exports leave frames out, so almost none of the text reaches the "
               "output. This is how LibreOffice imports PDFs, not a fault in the scoring.")
MIN_PAIRS = 20
TUNING_LEGEND = ("Office Convert was tuned against Office references on the **in-sample** corpora ({}); the others are "
                 "**held-out**. Headline comparisons use held-out corpora wherever they have at least "
                 f"{MIN_PAIRS} paired files.")
MAX_PAGES = 100_000
TEXT_PAGES = 300
FIDELITY = [("valid", "Valid"), ("visual", "Visual"), ("layout", "Layout"), ("recall", "Text recall"),
            ("precision", "Text precision"), ("order", "Order"), ("pages", "Pages"), ("images", "Images"),
            ("links", "Links")]
FIDELITY_LEGEND = """Fidelity is scored on a sample of files per corpus and conversion (up to 30, or every file with an
Office reference when the run asks for it), the same files for every engine, with poppler, qpdf, Ghostscript and LibreOffice in the same locked-down container. Scores are 0 to 1, higher is
better, averaged over the files where the measure applies. **Valid**: the output opens cleanly (zip test or qpdf check).
**Visual**: where the ink falls, on a 40 by 52 grid per page, pooled over the first 20 pages: ink both renders
share over ink either has, so a missing or extra page costs what it carries. **Layout**: share of source words on
the paired page within 3% of their place. **Text recall** and **Text precision**: words of the source found in the
output, and words of the output found in the source. **Order**: share of source words in the order poppler reads them. **Pages**:
page counts agree. **Images**: images in the output against the source, capped at 1. **Links**: source web links kept.
Outputs are compared with the source itself, never with another engine's output: Visual and Layout are scored where
the source is a PDF or PostScript file, or an Office file with a reference PDF exported by Microsoft Office (PDF
conversion), and the output is PDF, PDF/A or SVG; other Office sources get only the text read straight from the file
and validity. Pages are paired by their words, so an extra or missing page does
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


def fidelity_table(first, fid, engines, info=None):
    if not fid:
        return []
    scopes = ("held-out", "in-sample") if info is not None else (None,)
    out = [f"| {first} | Engine |" + (" Corpora |" if info is not None else "") + " Scored | "
           + " | ".join(n for _, n in FIDELITY) + " |",
           "|---|---|" + ("---|" if info is not None else "") + "---:|" + "---:|" * len(FIDELITY)]
    by_conv = defaultdict(list)
    for r in fid:
        by_conv[r["conversion"]].append(r)
    for conv in [k for k in NAMES if k in by_conv]:
        for e in engines:
            for scope in scopes:
                rs = [r for r in by_conv[conv] if r["engine"] == e and r.get("kind") != "reference-self"
                      and (scope is None or in_sample(info, r["corpus"]) == (scope == "in-sample"))]
                if not rs:
                    continue
                cells = []
                for key, _ in FIDELITY:
                    m, _ = fidelity_value(rs, key)
                    cells.append("–" if m is None else f"{m:.2f}")
                out.append(f"| {NAMES[conv]} | {engine_name(e)} |" + (f" {scope} |" if scope else "")
                           + f" {len(rs)} | " + " | ".join(cells) + " |")
    return out


def corpora():
    info = {}
    for line in (HERE / "corpora.tsv").read_text().splitlines()[1:]:
        if line.strip() and not line.startswith("#"):
            f = line.split("\t")
            info[f[0]] = {"visibility": f[4], "source": f[5] if len(f) > 5 else "",
                          "tuning": f[6] if len(f) > 6 and f[6] else "held-out"}
    return info


def is_public(info, corpus):
    return info.get(corpus, {}).get("visibility") == "public"


def in_sample(info, corpus):
    return info.get(corpus, {}).get("tuning") == "in-sample"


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
    quality = "–" if q is None else f"{100 * q:.1f}%" + (" ¹" if any(frames(r) for r in good) else "")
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


MEASURE_NAMES = {"converted": "Converted", "text": "Text kept", "visual": "Visual"}
SCENARIO_LEGEND = f"""Each table compares {engine_name(analysis.REFERENCE)} with one other engine on one conversion, over
the files both attempted (files the other engine does not support are left out), split by what the source files
contain. **Ahead** lists the source features where {engine_name(analysis.REFERENCE)} scores at least {analysis.MIN_GAP:.2f}
higher on the same files, **Behind** those where the other engine does, largest gaps first, each over at least
{analysis.MIN_SLICE} files. **Converted** is the share that produced output, **Text kept** the mean share of source words
kept, **Visual** the mean sampled visual score. **Against usual** is how far the gap on those files is from the gap over
all files of that conversion. Features come from `features.py` and are counted, not inferred; scenarios cover in-sample
and held-out corpora together."""


def skip_frames(other, conv, measure):
    return measure == "text" and other == "libreoffice" and conv in FRAMES_CONVERSIONS


def scenarios_section(items, described, limit=5):
    out = ["\n## Scenarios: where each engine wins\n", SCENARIO_LEGEND]
    if not described:
        out.append("\nNo source files have been described yet, so there are no features to split by: run "
                   "`sh features.sh <label>`, which writes `results/features.jsonl`.")
    for other in sorted({i["against"] for i in items}):
        out.append(f"\n### Against {engine_name(other)}\n")
        mine = [i for i in items if i["against"] == other]
        for conv in [k for k in NAMES if any(i["conversion"] == k for i in mine)]:
            rows_ = [i for i in mine if i["conversion"] == conv and not skip_frames(other, conv, i["measure"])]
            overall = {i["measure"]: i for i in rows_ if i["tag"] == "all files"}
            if not overall:
                continue
            summary = "; ".join(f"{MEASURE_NAMES[m].lower()} {overall[m]['ours']:.3f} against {overall[m]['theirs']:.3f}"
                                for m in MEASURE_NAMES if m in overall)
            files = max(o["files"] for o in overall.values())
            note = " Text kept is left out: see ¹ under the overview." if skip_frames(other, conv, "text") else ""
            out.append(f"**{NAMES[conv]}**, {files} files: {summary}.{note}\n")
            gap = lambda i: i["ours"] - i["theirs"]
            tagged = [i for i in rows_ if i["tag"] != "all files"]
            ahead = sorted((i for i in tagged if gap(i) >= analysis.MIN_GAP), key=lambda i: (-gap(i), i["tag"]))[:limit]
            behind = sorted((i for i in tagged if gap(i) <= -analysis.MIN_GAP), key=lambda i: (gap(i), i["tag"]))[:limit]
            if not ahead and not behind:
                if described:
                    out.append(f"No source feature shows a gap of {analysis.MIN_GAP:.2f} or more.\n")
                continue
            out.append(f"| | Source feature | Measure | Files | {engine_name(analysis.REFERENCE)} | {engine_name(other)} | "
                       "Gap | Against usual |\n|---|---|---|---:|---:|---:|---:|---:|")
            for label, group in (("Ahead", ahead), ("Behind", behind)):
                for i in group:
                    usual = overall[i["measure"]]["ours"] - overall[i["measure"]]["theirs"]
                    out.append(f"| {label} | `{i['tag']}` | {MEASURE_NAMES[i['measure']]} | {i['files']} | {i['ours']:.3f} | "
                               f"{i['theirs']:.3f} | {gap(i):+.3f} | {gap(i) - usual:+.3f} |")
            out.append("")
    return out


def compare_engines(rows, fid, engines, info):
    by = defaultdict(dict)
    for r in rows:
        by[(r["conversion"], r["corpus"], r["file"])][r["engine"]] = r
    visual = {(f["engine"], f["conversion"], f["corpus"], f["file"]): f["visual"] for f in fid
              if f.get("kind") not in ("no-reference", "reference-self") and f.get("visual") is not None}
    groups = defaultdict(list)
    for key, per in by.items():
        if REFERENCE not in per:
            continue
        scope = "in-sample" if in_sample(info, key[1]) else "held-out"
        for other, b in per.items():
            if other != REFERENCE and b["status"] != "unsupported":
                groups[(key[0], other, scope)].append((key, per[REFERENCE], b))
    out = []
    for conv in NAMES:
        for other in engines:
            held, ins = groups.get((conv, other, "held-out"), []), groups.get((conv, other, "in-sample"), [])
            if held or ins:
                scope, pairs = ("held-out", held) if len(held) >= MIN_PAIRS or not ins else ("all", held + ins)
                out.append(summarise(conv, other, scope, pairs, visual))
    return out


def summarise(conv, other, scope, pairs, visual):
    n = len(pairs)
    text = [(a["quality"], b["quality"]) for _, a, b in pairs if a["status"] in OK and b["status"] in OK
            and a.get("quality") is not None and b.get("quality") is not None]
    vis = [(visual[(REFERENCE, conv, c, f)], visual[(other, conv, c, f)]) for (_, c, f), _, _ in pairs
           if (REFERENCE, conv, c, f) in visual and (other, conv, c, f) in visual]
    times = [(a["ms"], b["ms"]) for _, a, b in pairs if a["status"] in OK and b["status"] in OK
             and not a.get("cold") and not b.get("cold") and a.get("ms") is not None and b.get("ms") is not None]
    mean = lambda xs, i: statistics.mean(x[i] for x in xs) if xs else None
    return {"conversion": conv, "against": other, "scope": scope, "files": n,
            "converted": (sum(a["status"] in OK for _, a, _ in pairs) / n, sum(b["status"] in OK for _, _, b in pairs) / n),
            "text": (len(text), mean(text, 0), mean(text, 1), sum(x - y >= 0.02 for x, y in text),
                     sum(y - x >= 0.02 for x, y in text)),
            "visual": (len(vis), mean(vis, 0), mean(vis, 1)),
            "time": (len(times), quantile([a for a, _ in times], 0.5), quantile([b for _, b in times], 0.5)),
            "frames": any(frames(b) for _, _, b in pairs)}


def where(c):
    return "held-out corpora" if c["scope"] == "held-out" else "all corpora, in-sample included"


def lead_bullets(comps, items):
    sides, speed = defaultdict(list), defaultdict(list)
    framed = [c for c in comps if c["frames"] and c["text"][0] >= MIN_PAIRS]
    if framed:
        names = ", ".join(NAMES[c["conversion"]].replace("PDF to ", "") for c in framed)
        lo = min(c["text"][1] for c in framed)
        hi = max(c["text"][1] for c in framed)
        top = max(c["text"][2] for c in framed)
        sides[REFERENCE].append((2.0, f"**PDF to {names} keep the text.** {engine_name(REFERENCE)} keeps "
                                      f"{100 * lo:.0f}–{100 * hi:.0f}% of the words, {engine_name(framed[0]['against'])} "
                                      f"at most {100 * top:.1f}%: its PDF import puts each line in a text frame, and "
                                      "these exports drop frames."))
    for c in comps:
        name, other, n = NAMES[c["conversion"]], engine_name(c["against"]), c["files"]
        if n < MIN_PAIRS:
            continue
        a, b = c["converted"]
        if abs(a - b) >= 0.01:
            sides[REFERENCE if a > b else c["against"]].append(
                (abs(a - b), f"**{name}** against {other}: {engine_name(REFERENCE)} converts {100 * a:.1f}% of {n} "
                             f"files, {other} {100 * b:.1f}% ({where(c)})."))
        k, x, y, wins, losses = c["text"]
        if k >= MIN_PAIRS and not c["frames"] and abs(x - y) >= 0.02 and (x > y) == (wins > losses):
            sides[REFERENCE if x > y else c["against"]].append(
                (abs(x - y), f"**{name}** against {other}: text kept {100 * x:.1f}% against {100 * y:.1f}% on {k} files "
                             f"both converted; {engine_name(REFERENCE)} better on {wins}, {other} on {losses} "
                             f"({where(c)})."))
        k, x, y = c["visual"]
        if k >= MIN_PAIRS and abs(x - y) >= 0.02:
            sides[REFERENCE if x > y else c["against"]].append(
                (abs(x - y), f"**{name}** against {other}: visual {x:.2f} against {y:.2f} on {k} sampled files "
                             f"({where(c)})."))
        k, x, y = c["time"]
        if k >= MIN_PAIRS and x and y and max(x, y) >= 1.5 * min(x, y):
            speed[REFERENCE if x < y else c["against"]].append(
                (max(x, y) / min(x, y), f"{name} {ms(min(x, y))} against {ms(max(x, y))}"
                                        + (f" ({other})" if x < y else "")))
    usual = {(i["against"], i["conversion"], i["measure"]): i["ours"] - i["theirs"] for i in items if i["tag"] == "all files"}
    feats = defaultdict(list)
    for i in items:
        if i["tag"] == "all files" or skip_frames(i["against"], i["conversion"], i["measure"]):
            continue
        g = i["ours"] - i["theirs"]
        shift = g - usual.get((i["against"], i["conversion"], i["measure"]), 0)
        if abs(g) >= analysis.MIN_GAP and abs(shift) >= analysis.MIN_GAP and (g > 0) == (shift > 0):
            feats[REFERENCE if g > 0 else i["against"]].append(
                (abs(g), f"**{NAMES[i['conversion']]}, sources with `{i['tag']}`** against {engine_name(i['against'])}: "
                         f"{MEASURE_NAMES[i['measure']].lower()} {i['ours']:.2f} against {i['theirs']:.2f} on "
                         f"{i['files']} files."))
    out = {}
    for side in set(sides) | set(feats) | set(speed):
        conv_ = sorted(sides[side], key=lambda t: (-t[0], t[1]))[:8 if side == REFERENCE else 6]
        out[side] = [t for _, t in conv_] + [t for _, t in sorted(feats[side], key=lambda t: (-t[0], t[1]))[:3]]
        if speed[side]:
            fastest = sorted(speed[side], key=lambda t: (-t[0], t[1]))[:4]
            out[side].append("**Faster typical conversion** (median time on files both converted, warm): "
                             + "; ".join(t for _, t in fastest) + ".")
    return out


def weak_points(rows, fid, scores, cs, info):
    found = []
    by_conv = defaultdict(list)
    for r in rows:
        if r["engine"] == REFERENCE:
            by_conv[r["conversion"]].append(r)
    for conv, rs in by_conv.items():
        q, n = mean_quality([r for r in rs if r["status"] in OK])
        if conv not in analysis.TABLE_ONLY and q is not None and n >= MIN_PAIRS and q < 0.9:
            found.append((q, f"**{NAMES.get(conv, conv)}** keeps {100 * q:.1f}% of the text over {n} files."))
        failed = sum(r["status"] in FAILED for r in rs) / len(rs)
        if failed >= 0.01:
            found.append((1 - failed * 10, f"**{NAMES.get(conv, conv)}** fails on {100 * failed:.1f}% of "
                                           f"{len(rs)} files."))
    by_fid = defaultdict(list)
    for f in fid:
        if f["engine"] == REFERENCE and f.get("kind") not in ("no-reference", "reference-self"):
            by_fid[f["conversion"]].append(f)
    for conv, fs in by_fid.items():
        for key, label in (("visual", "visual"), ("layout", "layout")):
            m, n = fidelity_value(fs, key)
            if m is not None and n >= MIN_PAIRS and m < 0.8 and conv != "svg":
                tuned = sum(in_sample(info, f["corpus"]) for f in fs if f.get(key) is not None)
                scope = "" if not tuned else " all from in-sample corpora" if tuned == n else f", {tuned} in-sample"
                found.append((m, f"**{NAMES.get(conv, conv)}** scores {m:.2f} {label} against its reference over "
                                 f"{n} sampled files{scope}."))
    olm = scores.get("olmocr", {}).get(REFERENCE)
    if olm:
        for suite, v in olm["suites"].items():
            if v.get("scored") and v["passed"] / v["scored"] < 0.5:
                found.append((v["passed"] / v["scored"], f"**olmOCR-Bench {SUITES.get(suite, suite).lower()}**: "
                                                         f"{100 * v['passed'] / v['scored']:.1f}% of tests pass."))
    icdar = scores.get("icdar2013", {}).get(REFERENCE)
    if icdar and icdar["precision"] < 0.8:
        found.append((icdar["precision"], f"**PDF to Excel adds text that is not a table**: ICDAR 2013 precision "
                                          f"{100 * icdar['precision']:.0f}%."))
    out = [t for _, t in sorted(found, key=lambda t: (t[0], t[1]))[:8]]
    out += [f"Largest cause to fix: {cause_title(c).replace('|', '/')} ({c['files']} files)." for c in list(cs)[:2]]
    return out


def opening(rows, comps, items, fid, scores, cs, engines, info):
    size = Counter(r["engine"] for r in rows if r["status"] != "unsupported")
    others = [engine_name(e) for e in sorted(engines, key=lambda e: (-size[e], e)) if e != REFERENCE]
    title = engine_name(REFERENCE) + " and " + (", ".join(others[:-1]) + " and " + others[-1] if len(others) > 1
                                                else "".join(others) or "nothing else")
    corpora_ = sorted({r["corpus"] for r in rows})
    files = len({(r["corpus"], r["file"]) for r in rows})
    tuned = [c for c in corpora_ if in_sample(info, c)]
    out = [f"# Conversion results: {title}\n",
           f"{files:,} source files over {len(corpora_)} corpora were converted by {title}, each in a locked-down "
           "container (no network, read-only, no capabilities, fixed CPU and memory). Comparisons below count only "
           "files both engines attempted. " + TUNING_LEGEND.format(", ".join(tuned) or "none") + "\n"]
    bullets = lead_bullets(comps, items)
    out.append(f"## Where {engine_name(REFERENCE)} leads\n")
    out.extend(f"- {b}" for b in bullets.get(REFERENCE, [f"Nothing measured on {MIN_PAIRS} or more paired files."]))
    for e in engines:
        if e != REFERENCE and bullets.get(e):
            out.append(f"\n## Where {engine_name(e)} leads\n")
            out.extend(f"- {b}" for b in bullets[e])
    out.append(f"\n## {engine_name(REFERENCE)}'s own weak points\n")
    out.extend(f"- {b}" for b in weak_points(rows, fid, scores, cs, info) or ["None measured."])
    out.append("")
    return out


def ratio_p50(values):
    v = quantile(values, 0.5)
    return "–" if v is None else f"{v:.2f}x"


def share(values):
    values = [float(v) for v in values if v is not None]
    return "–" if not values else f"{100 * statistics.mean(values):.0f}% of {len(values)}"


def outcome(r):
    if r.get("outcome"):
        return r["outcome"]
    s = r["status"]
    return "ok" if s in OK else "refused" if s in REFUSED else "timeout" if s in ("timeout", "stuck") else (
        "failed" if s in FAILED else None)


PROPERTY_LEGEND = {
    "Output size p50": "**Output size** is the output's size over the source's, the median over converted files.",
    "Fonts embedded": "**Fonts embedded** is the share of fonts on the first 20 pages of a PDF output that are embedded, "
                      "averaged over the fidelity sample (number of files after the share).",
    "Tagged": "**Tagged** is the share of sampled PDF outputs with a structure tree marked as tagged.",
    "Missing glyphs": "**Missing glyphs** is the share of outputs where a font lacks a glyph the text needs.",
    "Refused": "**Refused** counts files declined with a reason (unsupported, encrypted, unreadable), **Failed** "
               "crashes and invalid outputs, **Timed out** timeouts and hangs.",
}


def output_properties(rows, fid, engines):
    fx = {(f["engine"], f["corpus"], f["conversion"], f["file"]): f for f in fid}
    by = defaultdict(list)
    for r in rows:
        by[(r["conversion"], r["engine"])].append(r)
    header = ["Output size p50", "Fonts embedded", "Tagged", "Missing glyphs", "Refused", "Failed", "Timed out"]
    table = []
    for conv in NAMES:
        for e in engines:
            rs = by.get((conv, e))
            if not rs or all(r["status"] == "unsupported" for r in rs):
                continue
            ratios, fonts, tagged, missing = [], [], [], []
            for r in rs:
                f = fx.get((e, r["corpus"], conv, r["file"]), {})
                src = f.get("sourceBytes") or r.get("sourceBytes") or r.get("inputBytes")
                size = f.get("outputBytes") or r.get("outputBytes")
                if r["status"] in OK and src and size:
                    ratios.append(size / src)
                fonts.append(f.get("fontsEmbedded"))
                tagged.append(f.get("tagged"))
                g = f.get("missingGlyphs", r.get("missingGlyphs"))
                if g is not None:
                    missing.append(g > 0)
            counts = Counter(outcome(r) for r in rs)
            table.append([NAMES[conv], engine_name(e), ratio_p50(ratios), share(fonts), share(tagged), share(missing),
                          str(counts["refused"]), str(counts["failed"]), str(counts["timeout"])])
    keep = [i for i, h in enumerate(header) if h in ("Refused", "Failed", "Timed out")
            or any(row[i + 2] != "–" for row in table)]
    out = ["\n## Output properties\n", "| Conversion | Engine | " + " | ".join(header[i] for i in keep) + " |",
           "|---|---|" + "---:|" * len(keep)]
    out.extend("| " + " | ".join(row[:2] + [row[i + 2] for i in keep]) + " |" for row in table)
    out.append("\n" + " ".join(PROPERTY_LEGEND[header[i]] for i in keep if header[i] in PROPERTY_LEGEND))
    return out


def load_examples(target, info):
    index = target / "examples" / "index.jsonl"
    if not index.exists():
        return []
    entries = [json.loads(l) for l in index.read_text().splitlines() if l.strip()]
    return [{**e, "tuning": "in-sample" if in_sample(info, e["corpus"]) else "held-out"} for e in entries
            if is_public(info, e["corpus"]) and (target / e["image"]).exists()]


KIND_NAMES = {"ahead": f"{engine_name(REFERENCE)} ahead", "behind": f"{engine_name(REFERENCE)} behind",
              "typical": "typical"}


def example_block(e, heading="###"):
    ref = "Office's own PDF of the source" if e["reference"] == "office" else "the source PDF"
    return [f"{heading} {KIND_NAMES[e['kind']]}: `{e['file']}`\n",
            f"{e['corpus']} ({e['tuning']}{', tuned on' if e['tuning'] == 'in-sample' else ''}), {MEASURE_NAMES.get(e['measure'], e['measure']).lower() if e['measure'] != 'recall' else 'text recall'} "
            f"{e['ours']:.2f} for {engine_name(REFERENCE)} against {e['theirs']:.2f} for {engine_name(e['against'])}. "
            f"Scored in run `{e['lane']}`. First page, left to right: {ref}, {engine_name(REFERENCE)}, {engine_name(e['against'])}.\n",
            f"![{e['file']}]({e['image']})\n"]


def examples_page(entries, label):
    out = [f"# Examples: {engine_name(REFERENCE)} side by side\n", f"[All results](README.md) · machine `{label}`\n",
           "Files picked by the scores alone: for each conversion and engine, the public files where "
           f"{engine_name(REFERENCE)} leads or trails by the most, and the file nearest the typical gap. Only files whose "
           "outputs from both engines were kept by the run are eligible. In-sample files come from corpora "
           f"{engine_name(REFERENCE)} was tuned on.\n"]
    groups = defaultdict(list)
    for e in entries:
        groups[(e["conversion"], e["against"])].append(e)
    for (conv, other), es in sorted(groups.items()):
        out.append(f"## {NAMES.get(conv, conv)} against {engine_name(other)}\n")
        for e in es:
            out.extend(example_block(e))
    return "\n".join(out) + "\n"


def examples_section(entries, limit=4):
    if not entries:
        return []
    chosen = [e for e in entries if e["kind"] == "ahead"][:limit // 2]
    chosen += [e for e in entries if e["kind"] == "behind"][:limit - len(chosen)]
    out = ["\n## Examples\n", f"A few first pages side by side; every example is on [examples](examples.md).\n"]
    for e in chosen:
        out.extend(example_block(e, "####"))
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
           f"**Tuning:** {'in-sample (Office Convert was tuned on it)' if in_sample(info, corpus) else 'held-out'}  ",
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
    if any(frames(r) and r["status"] in OK for r in rows):
        out.append("\n" + FRAMES_TEXT)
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


def head_to_head_table(by_conv, engines, info):
    lines, framed = [], False
    for conv in [k for k in NAMES if k in by_conv]:
        for scope in ("held-out", "in-sample"):
            rows_ = [r for r in by_conv[conv] if in_sample(info, r["corpus"]) == (scope == "in-sample")]
            for other, n, ref, oth, wins, losses, ties in head_to_head(rows_, engines):
                mark = " ¹" if any(frames(r) for r in rows_ if r["engine"] == other) else ""
                framed |= bool(mark)
                lines.append(f"| {NAMES[conv]} | {engine_name(other)} | {scope} | {n} | {100 * ref:.1f}% | "
                             f"{100 * oth:.1f}%{mark} | {wins} | {losses} | {ties} |")
    if not lines:
        return []
    return (["\n## Head to head\n",
             f"| Conversion | Against | Corpora | Files | {engine_name(REFERENCE)} text kept | Other text kept | "
             f"{engine_name(REFERENCE)} better | Other better | Level |\n|---|---|---|---:|---:|---:|---:|---:|---:|"]
            + lines + ["", "**Corpora**: in-sample corpora are those Office Convert was tuned on; held-out ones were not."]
            + ([FRAMES_TEXT] if framed else []))


def index_page(machines, rows, scores, engines, info, label, fid=(), counts=None, cs=(), strong=(), changes=None,
               baseline=None, described=True, examples=()):
    comps = compare_engines(rows, fid, engines, info)
    out = opening(rows, comps, strong, fid, scores, cs, engines, info)
    notes = HERE / "summary.md"
    if notes.exists():
        out.append(notes.read_text().rstrip() + "\n")
    out.extend(examples_section(list(examples)))
    out.append("")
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
    if any(frames(r) and r["status"] in OK for r in rows):
        out.append("\n" + FRAMES_TEXT)
    out.extend(head_to_head_table(by_conv, engines, info))
    table = fidelity_table("Conversion", fid, engines, info)
    if table:
        out.append("\n## Fidelity\n")
        out.extend(table)
        out.append("")
        out.append(FIDELITY_LEGEND)
    out.extend(output_properties(rows, fid, engines))
    out.extend(benchmarks(scores, engines))
    out.extend(scenarios_section(strong, described))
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
    out.append("| Corpus | Source | Files | Conversions | File names | Tuning | To investigate |\n"
               "|---|---|---:|---|---|---|---:|")
    per_corpus = defaultdict(list)
    for r in rows:
        per_corpus[r["corpus"]].append(r)
    for c in sorted(per_corpus):
        rs = per_corpus[c]
        convs = ", ".join(k for k in NAMES if any(r["conversion"] == k for r in rs))
        vis = "published" if is_public(info, c) else "hashed"
        tuning = "in-sample" if in_sample(info, c) else "held-out"
        out.append(f"| [{c}]({c}.md) | {info.get(c, {}).get('source', '')} | {len({r['file'] for r in rs})} | "
                   f"{convs} | {vis} | {tuning} | [{counts.get(c, 0)}](issues/{c}.tsv) |")
    return "\n".join(out) + "\n"


def public_only(info, items):
    return [r for r in items if is_public(info, r["corpus"])]


MANIFEST = ".report-files"


def report_owned(target, corpora_names):
    owned = [target / n for n in ("README.md", "causes.md", "examples.md")]
    owned += [target / "issues" / n for n in ("all.tsv", "waived.tsv", "changes.tsv")]
    for c in corpora_names:
        owned += [target / f"{c}.md", target / "issues" / f"{c}.tsv"]
    return owned


def clean_public_target(target, corpora_names):
    """Remove every page and worklist a report writes, so none from an earlier or internal run survives.

    Only files a report wrote (its manifest) or could write go, so hand-written notes stay. Leaves examples/ alone:
    photos.sh owns it."""
    owned = report_owned(target, corpora_names)
    manifest = target / MANIFEST
    if manifest.is_file():
        owned += [target / n for n in manifest.read_text().splitlines() if n and ".." not in pathlib.PurePosixPath(n).parts]
    for f in owned:
        if f.is_file():
            f.unlink()


def write_manifest(target, corpora_names):
    """List the report's files, with any still there from earlier runs, so a public run can clear them all."""
    manifest = target / MANIFEST
    prior = manifest.read_text().splitlines() if manifest.is_file() else []
    names = sorted({p.relative_to(target).as_posix() for p in report_owned(target, corpora_names) if p.is_file()}
                   | {n for n in prior if n and ".." not in pathlib.PurePosixPath(n).parts and (target / n).is_file()})
    manifest.write_text("".join(n + "\n" for n in names))


def run_keys(run):
    keys = set()
    for f in sorted(run.glob("*/*/files.jsonl")):
        for line in f.read_text().splitlines():
            if line.strip():
                r = json.loads(line)
                keys.add((r.get("engine", f.parent.parent.name), r["corpus"], r["conversion"], r["file"]))
    return keys


def fid_key(f):
    return f["engine"], f["corpus"], f["conversion"], f["file"]


def overlay_fidelity(res, overlays, fid):
    """A file an overlay reran keeps only that overlay's fidelity, none if the rerun was not scored: the base run's
    scores describe the output the rerun replaced."""
    owner = {}
    for o in overlays:
        for k in run_keys(res / o):
            owner.setdefault(k, o)
    kept = [f for f in fid if fid_key(f) not in owner]
    for o in overlays:
        kept += [f for f in load_fidelity(res / o) if owner.get(fid_key(f)) == o]
    return kept


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("label")
    parser.add_argument("target", type=pathlib.Path)
    parser.add_argument("--fidelity")
    parser.add_argument("--baseline")
    parser.add_argument("--baseline-fidelity")
    parser.add_argument("--overlay", action="append", default=[])
    parser.add_argument("--allow-mixed-versions", action="store_true")
    parser.add_argument("--public", action="store_true", help="only public corpora, for publication")
    parser.add_argument("--results", type=pathlib.Path, default=HERE / "results")
    args = parser.parse_args()
    write(args)


def write(args):
    res = args.results
    machines, rows, scores = load(res / args.label, [res / o for o in args.overlay])
    fid = overlay_fidelity(res, args.overlay, load_fidelity(res / (args.fidelity or f"{args.label}-fid")))
    info = corpora()
    if args.public:
        rows, fid = public_only(info, rows), public_only(info, fid)
        if not rows:
            raise SystemExit(f"no public rows in {args.label}; nothing to publish")
    mixed = mixed_versions(rows, fid)
    if mixed and not args.allow_mixed_versions:
        raise SystemExit("Rows were scored by different versions of the measures, so their numbers do not compare:\n  "
                         + "\n  ".join(mixed) + "\nRerun the older rows, or pass --allow-mixed-versions.")
    frames_keys = {(f["engine"], f["corpus"], f["conversion"], f["file"]) for f in fid if FRAMES_NOTE in (f.get("note") or "")}
    for r in rows:
        if (r["engine"], r["corpus"], r["conversion"], r["file"]) in frames_keys:
            r["frames"] = True
    engines = order_engines({r["engine"] for r in rows})
    machines = {e: m for e, m in machines.items() if e in engines}
    public = {c for c, m in info.items() if m.get("visibility") == "public"}
    features = analysis.load_features(res / "features.jsonl", features_version())
    waivers = analysis.load_expectations(HERE / "expectations.tsv")
    found, waived = analysis.apply_expectations(analysis.problem_list(REFERENCE, rows, fid, scores), waivers, features)
    if args.public:
        found, waived = public_only(info, found), public_only(info, waived)
    others = [analysis.per_file_measures(e, rows, fid, scores) for e in engines if e != REFERENCE]
    cs = analysis.causes(found, rows, features, public, others)
    strong = analysis.strengths(rows, fid, features, engines)
    changes = None
    if args.baseline:
        _, base_rows, base_scores = load(res / args.baseline)
        base_fid = load_fidelity(res / (args.baseline_fidelity or f"{args.baseline}-fid"))
        if args.public:
            base_rows, base_fid = public_only(info, base_rows), public_only(info, base_fid)
        mixed = mixed_versions(rows + base_rows, fid + base_fid)
        if mixed and not args.allow_mixed_versions:
            raise SystemExit("The baseline was scored by different versions of the measures:\n  " + "\n  ".join(mixed)
                             + "\nRerun the baseline, or pass --allow-mixed-versions.")
        changes = analysis.compare(REFERENCE, (rows, fid, scores), (base_rows, base_fid, base_scores))
    target = args.target
    target.mkdir(parents=True, exist_ok=True)
    issues_dir = target / "issues"
    issues_dir.mkdir(exist_ok=True)
    if args.public:
        clean_public_target(target, info)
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
    examples = load_examples(target, info)
    if examples:
        (target / "examples.md").write_text(examples_page(examples, args.label))
    (target / "README.md").write_text(index_page(machines, rows, scores, engines, info, args.label, fid, counts, cs,
                                                 strong, changes, args.baseline, bool(features), examples))
    write_manifest(target, per_corpus)


def features_version():
    import features
    return features.VERSION


if __name__ == "__main__":
    main()
