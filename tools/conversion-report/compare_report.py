# Head-to-head report: python3 -I compare_report.py <ours-label> <theirs-label> [--ours=Name] [--theirs=Name]
# Same files, same sandbox; scores are against the original source only (see the notes the report prints).
import json, pathlib, statistics, sys, collections
R = pathlib.Path(__file__).resolve().parent / "results"
args = dict(a[2:].split("=", 1) for a in sys.argv[3:] if a.startswith("--"))
OURS, THEIRS = sys.argv[1], sys.argv[2]
NAME_O, NAME_T = args.get("ours", "Office Convert"), args.get("theirs", "LibreOffice")
METRICS = ["recall", "precision", "order", "visual", "layout", "pages", "images", "links"]
LABELS = {"recall": "Text kept", "precision": "No junk text", "order": "Reading order", "visual": "Looks the same",
          "layout": "Words in place", "pages": "Page count", "images": "Images kept", "links": "Links kept"}
OK = {"ok", "partial"}
TIE = 0.02


def load(label):
    rows, fid, machine = {}, {}, {}
    for shard in sorted(p for p in (R / label).iterdir() if p.is_dir()):
        for name, store in (("files.jsonl", rows), ("fidelity.jsonl", fid)):
            f = shard / name
            if f.exists():
                for l in f.read_text().splitlines():
                    if l.strip():
                        r = json.loads(l); store[(r["corpus"], r["conversion"], r["file"])] = r
        if (shard / "machine.json").exists():
            machine = json.loads((shard / "machine.json").read_text())
    return rows, fid, machine


def neutral(f, m):
    """Drops metrics whose reference was LibreOffice's own rendering, which would let it mark its own work."""
    if f.get("kind") == "reference-lo" and m in ("visual", "layout", "pages", "images", "links"):
        return None
    if f.get("textRef") == "libreoffice" and m in ("recall", "precision", "order"):
        return None
    if f.get("conversion") == "svg" and m == "visual" and not str(f.get("renderer", "")).startswith("chromium"):
        return None
    if f.get("conversion") in ("txt", "csv", "xlsx") and m in ("images", "links"):
        return None
    return f.get(m)


def q(v, p):
    v = sorted(v)
    return None if not v else v[min(len(v) - 1, int(p * len(v)))]


def secs(v):
    return "-" if v is None else (f"{v / 1000:.2f} s" if v >= 1000 else f"{v:.0f} ms")


ro, fo, mo = load(OURS)
rt, ft, mt = load(THEIRS)
keys = [k for k in ro if k in rt]
by = collections.defaultdict(list)
for k in keys:
    by[k[1]].append(k)
out = [f"# {NAME_O} vs {NAME_T}\n",
       f"Same {len(keys)} conversions ({len({k[2] for k in keys})} public files, deterministic sample of 150 per corpus), same sandbox "
       f"(4 CPUs, 2.5 GB, no network), one file at a time, two runs side by side for both tools. Every score compares the output "
       f"with the original source (0-1, higher is better). A conversion that fails scores 0 in the overall columns.\n"]

summary = ["## Headline\n", f"| Conversion | Files | Converted: {NAME_O} | Converted: {NAME_T} | Overall quality: {NAME_O} | "
           f"Overall quality: {NAME_T} | Files where {NAME_O} is better | Files where {NAME_T} is better | Time p50: {NAME_O} | Time p50: {NAME_T} |",
           "|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|"]
detail = ["\n## Per metric (files both tools converted)\n"]
totals = collections.Counter()
for conv in sorted(by):
    ks = by[conv]
    conv_o = [k for k in ks if ro[k]["status"] in OK]
    conv_t = [k for k in ks if rt[k]["status"] in OK]
    # Overall quality per file: mean of its neutral metrics, 0 if the conversion failed.
    def overall(k, rows, fid):
        if rows[k]["status"] not in OK:
            return 0.0
        vals = [neutral(fid.get(k, {}), m) for m in METRICS]
        vals = [v for v in vals if v is not None]
        return statistics.mean(vals) if vals else None
    pairs = [(overall(k, ro, fo), overall(k, rt, ft)) for k in ks]
    pairs = [(a, b) for a, b in pairs if a is not None and b is not None]
    better_o = sum(1 for a, b in pairs if a - b > TIE)
    better_t = sum(1 for a, b in pairs if b - a > TIE)
    totals.update(files=len(ks), ok_o=len(conv_o), ok_t=len(conv_t), better_o=better_o, better_t=better_t)
    mo_ = statistics.mean(a for a, _ in pairs) if pairs else None
    mt_ = statistics.mean(b for _, b in pairs) if pairs else None
    summary.append(f"| {conv} | {len(ks)} | {len(conv_o) / len(ks):.1%} | {len(conv_t) / len(ks):.1%} | "
                   f"{'-' if mo_ is None else f'{mo_:.3f}'} | {'-' if mt_ is None else f'{mt_:.3f}'} | {better_o} | {better_t} | "
                   f"{secs(q([ro[k]['ms'] for k in conv_o], 0.5))} | {secs(q([rt[k]['ms'] for k in conv_t], 0.5))} |")
    both = [k for k in ks if ro[k]["status"] in OK and rt[k]["status"] in OK]
    lines = []
    for m in METRICS:
        pv = [(neutral(fo.get(k, {}), m), neutral(ft.get(k, {}), m)) for k in both]
        pv = [(a, b) for a, b in pv if a is not None and b is not None]
        if pv:
            lines.append(f"| {LABELS[m]} | {len(pv)} | {statistics.mean(a for a, _ in pv):.3f} | {statistics.mean(b for _, b in pv):.3f} | "
                         f"{sum(1 for a, b in pv if a - b > TIE)} | {sum(1 for a, b in pv if b - a > TIE)} |")
    if lines:
        detail += [f"\n### {conv}\n", f"| Metric | Files | {NAME_O} | {NAME_T} | {NAME_O} better | {NAME_T} better |",
                   "|---|---:|---:|---:|---:|---:|", *lines]
    reasons = collections.Counter((rt[k].get("note") or rt[k]["status"])[:70] for k in ks if rt[k]["status"] not in OK)
    if reasons:
        detail.append(f"\n{NAME_T} failures: " + "; ".join(f"{n} x {r}" for r, n in reasons.most_common(3)))
    reasons = collections.Counter((ro[k].get("note") or ro[k]["status"])[:70] for k in ks if ro[k]["status"] not in OK)
    if reasons:
        detail.append(f"\n{NAME_O} failures: " + "; ".join(f"{n} x {r}" for r, n in reasons.most_common(3)))
summary.append(f"| **All** | {totals['files']} | {totals['ok_o'] / totals['files']:.1%} | {totals['ok_t'] / totals['files']:.1%} | | | "
               f"**{totals['better_o']}** | **{totals['better_t']}** | | |")
notes = [f"\n## How to read this, and where it could be unfair\n",
         f"- **Overall quality** is the mean of a file's measurable scores below; a failed conversion counts as 0. 'Better' needs a gap over {TIE}.",
         "- **Text kept / No junk text / Reading order** use poppler text of the source PDF, or the source file itself for txt, csv and html.",
         "  For doc, xls and ppt there is no independent reader in the sandbox, so those text scores are left out for both tools.",
         "- **Looks the same / Words in place** compare page renders and word positions with the source PDF. docx and pptx have to be",
         f"  rendered by LibreOffice for both tools, which if anything favours {NAME_T}'s own files. Office to PDF has no neutral render of",
         "  the source except PostScript (Ghostscript), so its visual, page, image and link scores are left out.",
         f"- **SVG**: rendered by headless Chromium. {NAME_T} exports only the first page, so later pages count as missing.",
         f"- **Time** is wall time per file. {NAME_T} starts a fresh soffice per file (about {mt.get('startupMs', '?')} ms of start-up, measured);",
         f"  {NAME_O} runs warm in one JVM, but its times also include the runner's own checks (PDFBox text scoring on every",
         "  file, veraPDF validation for PDF/A), which inflates them.",
         f"- {NAME_T} cannot convert PDF to xlsx or csv; those count as failures.",
         f"- {NAME_T}: {mt.get('tool', '?')}. {NAME_O}: commit {mo.get('commit', '?')}."]
out += summary + notes + detail
(R / f"{OURS}-vs-{THEIRS}.md").write_text("\n".join(out) + "\n")
print(f"wrote results/{OURS}-vs-{THEIRS}.md: {len(keys)} pairs, {NAME_O} better on {totals['better_o']} files, {NAME_T} better on {totals['better_t']}")
