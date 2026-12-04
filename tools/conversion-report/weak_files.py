# Lists files that failed or scored more than a margin below their corpus+conversion average.
# Usage: python3 -I weak_files.py <label> [--margin=0.20] [--baseline=old.tsv]  -> results/<label>-weak.tsv and .md
import json, pathlib, statistics, sys, collections
R = pathlib.Path(__file__).resolve().parent / "results"
FAILED = {"crash", "timeout", "stuck", "invalid"}
OK = {"ok", "partial"}
args = dict(a[2:].split("=", 1) for a in sys.argv[2:] if a.startswith("--"))
label, margin = sys.argv[1], float(args.get("margin", 0.20))
rows = {}
for f in sorted((R / label).glob("*/files.jsonl")):
    for l in f.read_text().splitlines():
        if l.strip():
            r = json.loads(l); rows[(r["corpus"], r["conversion"], r["file"])] = r
groups = collections.defaultdict(list)
for k, r in rows.items():
    groups[k[:2]].append(r)
weak = []
for (corpus, conv), rs in groups.items():
    q = [r["quality"] for r in rs if r["status"] in OK and r.get("quality") is not None]
    mean = statistics.mean(q) if q else None
    for r in rs:
        if r["status"] in FAILED:
            weak.append((0, -(r["peakHeapMB"] or 0), corpus, conv, r, mean, "failed"))
        elif mean is not None and r["status"] in OK and r.get("quality") is not None and r["quality"] < mean - margin:
            weak.append((1, r["quality"] - mean, corpus, conv, r, mean, "below average"))
weak.sort(key=lambda w: w[:2])
base = {}
if "baseline" in args:
    for l in pathlib.Path(args["baseline"]).read_text().splitlines()[1:]:
        f = l.split("\t")
        if len(f) > 3 and f[3] != "fixed":
            base[(f[0], f[1], f[2])] = f
cols = ["corpus", "conversion", "file", "reason", "status", "quality", "groupMean", "gap", "peakHeapMB", "ms", "inputBytes", "note", "trend"]
tsv, keys = ["\t".join(cols)], set()
for _, _, corpus, conv, r, mean, why in weak:
    k = (corpus, conv, r["file"]); keys.add(k)
    q = r.get("quality")
    gap = "" if q is None or mean is None else f"{q - mean:.3f}"
    trend = "" if not base else ("still weak" if k in base else "new")
    tsv.append("\t".join(str(x) for x in [corpus, conv, r["file"], why, r["status"], "" if q is None else q,
        "" if mean is None else f"{mean:.3f}", gap, r["peakHeapMB"], r["ms"], r.get("inputBytes", ""),
        (r.get("note") or "").replace("\t", " ").replace("\n", " ")[:200], trend]))
fixed = [k for k in base if k not in keys and k in rows]
for k in fixed:
    tsv.append("\t".join([*k, "fixed", rows[k]["status"], str(rows[k].get("quality", "")), "", "", str(rows[k]["peakHeapMB"]), str(rows[k]["ms"]), "", "", "fixed"]))
(R / f"{label}-weak.tsv").write_text("\n".join(tsv) + "\n")
md = [f"# Weak files: {label}\n", f"Failed (crash, timeout, stuck, invalid PDF/A), or text kept more than {margin:.0%} below the corpus+conversion average.\n"]
md.append("| Corpus | Conversion | Files | Avg text kept | Failed | Below average | Weak % |\n|---|---|---:|---:|---:|---:|---:|")
cnt = collections.Counter((w[2], w[3], w[6]) for w in weak)
for (corpus, conv), rs in sorted(groups.items()):
    q = [r["quality"] for r in rs if r["status"] in OK and r.get("quality") is not None]
    a, b = cnt[(corpus, conv, "failed")], cnt[(corpus, conv, "below average")]
    md.append(f"| {corpus} | {conv} | {len(rs)} | {'-' if not q else f'{statistics.mean(q):.1%}'} | {a} | {b} | {(a + b) / len(rs):.1%} |")
md.append(f"\nTotal weak: {len(weak)} of {len(rows)} ({len(weak) / max(1, len(rows)):.1%})" + (f"; fixed since baseline: {len(fixed)}" if base else ""))
md.append(f"\nFull list: `{label}-weak.tsv` (sorted: failures by heap, then largest gap below average).")
(R / f"{label}-weak.md").write_text("\n".join(md) + "\n")
print(f"{label}: {len(weak)} weak of {len(rows)}")
