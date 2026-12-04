# Lists files that failed, or scored more than a margin below their corpus+conversion average on any metric.
# Usage: python3 -I weak_files.py <label> [--margin=0.20] [--baseline=old.tsv]  -> results/<label>-weak.tsv and .md
import json, pathlib, statistics, sys, collections
R = pathlib.Path(__file__).resolve().parent / "results"
FAILED = {"crash", "timeout", "stuck", "invalid"}
OK = {"ok", "partial"}
# Fidelity metrics checked against their group average; images/links do not apply to txt, csv or xlsx.
FIDELITY = ["visual", "layout", "order", "precision", "pages", "images", "links"]
SKIP = {(c, m) for c in ("txt", "csv", "xlsx") for m in ("images", "links")}


def skipped(r, m):
    # SVG visual only counts when rendered by Chromium (svg_chromium.sh); librsvg mis-renders our SVG text.
    return (r["conversion"], m) in SKIP or (r["conversion"] == "svg" and m == "visual"
                                             and not str(r.get("renderer", "")).startswith("chromium"))
args = dict(a[2:].split("=", 1) for a in sys.argv[2:] if a.startswith("--"))
label, margin = sys.argv[1], float(args.get("margin", 0.20))
rows, fid = {}, {}
for shard in sorted(p for p in (R / label).iterdir() if p.is_dir()):
    for name, store in (("files.jsonl", rows), ("fidelity.jsonl", fid)):
        f = shard / name
        if f.exists():
            for l in f.read_text().splitlines():
                if l.strip():
                    r = json.loads(l); store[(r["corpus"], r["conversion"], r["file"])] = r
# metric -> {(corpus, conversion): [values]}
values = collections.defaultdict(lambda: collections.defaultdict(list))
for k, r in rows.items():
    if r["status"] in OK and r.get("quality") is not None:
        values["textKept"][k[:2]].append(r["quality"])
for k, r in fid.items():
    for m in FIDELITY:
        if r.get(m) is not None and not skipped(r, m):
            values[m][k[:2]].append(r[m])
means = {m: {g: statistics.mean(v) for g, v in groups.items()} for m, groups in values.items()}
weak = []  # (sort, key, reason, metric, value, mean, row)
for k, r in rows.items():
    if r["status"] in FAILED:
        weak.append(((0, -(r.get("peakHeapMB") or 0)), k, "failed", "status", None, None, r))
    elif r["status"] in OK and r.get("quality") is not None and r["quality"] < means["textKept"][k[:2]] - margin:
        weak.append(((1, r["quality"] - means["textKept"][k[:2]]), k, "below average", "textKept", r["quality"], means["textKept"][k[:2]], r))
errors = []
for k, r in fid.items():
    if r.get("error"):
        errors.append((k, r["error"]))
    if r.get("valid") is False:
        weak.append(((0, 0), k, "invalid output", "valid", 0, None, rows.get(k, {})))
    for m in FIDELITY:
        v, mean = r.get(m), means.get(m, {}).get(k[:2])
        if v is not None and mean is not None and not skipped(r, m) and v < mean - margin:
            weak.append(((1, v - mean), k, "below average", m, v, mean, rows.get(k, {})))
weak.sort(key=lambda w: w[0])
base = {}
if "baseline" in args:
    for l in pathlib.Path(args["baseline"]).read_text().splitlines()[1:]:
        f = l.split("\t")
        if len(f) > 3 and f[3] != "fixed":
            base[(f[0], f[1], f[2])] = f
cols = ["corpus", "conversion", "file", "reason", "metric", "status", "score", "groupMean", "gap", "peakHeapMB", "ms", "inputBytes", "note", "trend"]
tsv, keys = ["\t".join(cols)], set()
for _, k, why, metric, v, mean, r in weak:
    keys.add(k)
    trend = "" if not base else ("still weak" if k in base else "new")
    tsv.append("\t".join(str(x) for x in [*k, why, metric, r.get("status", ""), "" if v is None else v,
        "" if mean is None else f"{mean:.3f}", "" if v is None or mean is None else f"{v - mean:.3f}", r.get("peakHeapMB", ""),
        r.get("ms", ""), r.get("inputBytes", ""), (r.get("note") or "").replace("\t", " ").replace("\n", " ")[:200], trend]))
fixed = [k for k in base if k not in keys and k in rows]
for k in fixed:
    tsv.append("\t".join([*k, "fixed", "", rows[k]["status"], "", "", "", "", "", "", "", "fixed"]))
(R / f"{label}-weak.tsv").write_text("\n".join(tsv) + "\n")
md = [f"# Weak files: {label}\n",
      f"A file is weak if it failed (crash, timeout, stuck, invalid PDF/A or invalid output), or any metric is more than "
      f"{margin:.0%} below its corpus+conversion average. Metrics: text kept (runner), plus fidelity: {', '.join(FIDELITY)}. "
      "SVG visual counts only where rendered by Chromium; images and links are not scored for txt, csv or xlsx.\n",
      "| Corpus | Conversion | Files | Weak files | Weak % | Failed | " + " | ".join(["textKept", *FIDELITY]) + " |",
      "|---|---|---:|---:|---:|---:|" + "---:|" * (1 + len(FIDELITY))]
by_group = collections.defaultdict(lambda: collections.defaultdict(set))
for _, k, why, metric, *_ in weak:
    by_group[k[:2]][metric].add(k[2]); by_group[k[:2]]["any"].add(k[2])
groups = collections.Counter(k[:2] for k in rows)
for g in sorted(groups):
    c = by_group[g]
    md.append(f"| {g[0]} | {g[1]} | {groups[g]} | {len(c['any'])} | {len(c['any']) / groups[g]:.1%} | {len(c['status'])} | "
              + " | ".join(str(len(c[m])) if g in means.get(m, {}) else "-" for m in ["textKept", *FIDELITY]) + " |")
n_weak = len({w[1] for w in weak})
md.append(f"\nWeak files: {n_weak} of {len(rows)} ({n_weak / max(1, len(rows)):.1%})" + (f"; fixed since baseline: {len(fixed)}" if base else ""))
md.append(f"Fidelity rows: {len(fid)}; scorer errors (not counted as weak): {len(errors)}")
md.append(f"\nFull list: `{label}-weak.tsv`, one line per file and reason (failures by heap, then largest gap below average).")
(R / f"{label}-weak.md").write_text("\n".join(md) + "\n")
print(f"{label}: {n_weak} weak files of {len(rows)}, {len(fid)} fidelity rows, {len(errors)} scorer errors")
