# Summarises fidelity.jsonl rows per conversion and corpus: python3 -I fidelity_report.py <label> -> results/<label>-fidelity.md
import json, pathlib, statistics, sys, collections
R = pathlib.Path(__file__).resolve().parent / "results"
METRICS = ["visual", "inkRecall", "inkPrecision", "layout", "recall", "precision", "order", "pages", "images", "links"]
label = sys.argv[1]
rows = [json.loads(l) for f in sorted((R / label).glob("*/fidelity.jsonl")) for l in f.read_text().splitlines() if l.strip()]
def avg(rs, m):
    v = [r[m] for r in rs if r.get(m) is not None and not (m in ("images", "links") and r["conversion"] in ("txt", "csv", "xlsx"))]
    return "-" if not v else f"{statistics.mean(v):.3f} ({len(v)})"
out = [f"# Fidelity: {label}\n", NOTES := """Scores are 0-1, higher is better; each cell is the mean (files measured).
- **visual**: page renders compared as ink maps (weighted Jaccard of darkness on a 40x52 grid, lightly blurred); missing pages score 0.
  **inkRecall** = share of source ink present in the output, **inkPrecision** = share of output ink present in the source.
- **layout**: share of source words found on the same page within 3% of their position (poppler word boxes).
- **recall / precision / order**: word overlap with the source (poppler text, independent of the runner's PDFBox score) and
  the share of source words in the same order.
- **pages**: page-count agreement; **images**: images in output / source (capped at 1); **links**: source URLs kept.
- **kind**: `direct` compares the output with the source PDF (PDF/A); `roundtrip` renders our docx/pptx with LibreOffice;
  `reference-lo` / `reference-gs` compare our PDF with LibreOffice's or Ghostscript's render of the source (agreement, not
  ground truth); `text` has no page renders. SVG pages are rendered by headless Chromium (svg_chromium.sh), falling back
  to librsvg 2.50 (indicative only) where no Chromium render exists; see each row's `renderer`.
- images and links are not scored for txt, csv and xlsx, which do not carry them.
"""]
out.append("## By conversion\n")
out.append("| Conversion | Kind | Files | Errors | Valid | " + " | ".join(METRICS) + " |")
out.append("|---|---|---:|---:|---:|" + "---:|" * len(METRICS))
by = collections.defaultdict(list)
for r in rows:
    by[r["conversion"]].append(r)
for conv in sorted(by):
    rs = by[conv]
    kinds = ",".join(sorted({r.get("kind", "?") for r in rs if r.get("kind")}))
    valid = [r["valid"] for r in rs if "valid" in r]
    out.append(f"| {conv} | {kinds} | {len(rs)} | {sum(1 for r in rs if r.get('error'))} | "
               f"{'-' if not valid else f'{sum(valid) / len(valid):.1%}'} | " + " | ".join(avg(rs, m) for m in METRICS) + " |")
out.append("\n## By corpus and conversion\n")
out.append("| Corpus | Conversion | Files | " + " | ".join(METRICS) + " |")
out.append("|---|---|---:|" + "---:|" * len(METRICS))
byc = collections.defaultdict(list)
for r in rows:
    byc[(r["corpus"], r["conversion"])].append(r)
for (c, conv) in sorted(byc):
    rs = byc[(c, conv)]
    out.append(f"| {c} | {conv} | {len(rs)} | " + " | ".join(avg(rs, m) for m in METRICS) + " |")
errs = collections.Counter(r["error"].split(":")[0] + ": " + r["error"].split(":", 1)[1][:60] for r in rows if r.get("error"))
if errs:
    out.append("\n## Scorer errors\n")
    out += [f"- {n} x {e}" for e, n in errs.most_common(15)]
(R / f"{label}-fidelity.md").write_text("\n".join(out) + "\n")
print(f"{label}: {len(rows)} fidelity rows")
