# Compares the 2.5 GB and 1 GB runs of the new corpora; writes markdown to stdout.
import json, pathlib, sys, collections
R = pathlib.Path(__file__).resolve().parent / "results"
hi, lo = sys.argv[1], sys.argv[2]
NEW = {"govdocs1-more-pdf", "govdocs1-more", "safedocs-cc"}
OK = {"ok", "partial"}
def load(label):
    rows = {}
    for f in sorted((R / label).glob("*/files.jsonl")):
        for l in f.read_text().splitlines():
            if l.strip():
                r = json.loads(l); rows[(r["corpus"], r["conversion"], r["file"])] = r
    return rows
H, Lo = load(hi), load(lo)
out = []
def p(s=""): out.append(s)
p(f"# Memory findings: {hi} (2.5 GB) vs {lo} (1 GB)\n")
p("## Status counts per corpus\n")
p("| Run | Corpus | Rows | ok | partial | crash | OOM crash | timeout | stuck | invalid | refused/unsupported/password |")
p("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
for name, rows in (("2.5g", H), ("1g", Lo)):
    by = collections.defaultdict(list)
    for r in rows.values(): by[r["corpus"]].append(r)
    for c in sorted(by):
        s = collections.Counter(r["status"] for r in by[c])
        oom = sum(1 for r in by[c] if r["status"] == "crash" and "OutOfMemory" in (r.get("note") or ""))
        p(f"| {name} | {c} | {len(by[c])} | {s['ok']} | {s['partial']} | {s['crash']} | {oom} | {s['timeout']} | {s['stuck']} | {s['invalid']} | {s['refused']+s['unsupported']+s['password']} |")
both = [k for k in H if k in Lo and k[0] in NEW]
p(f"\nCompared pairs (same corpus, conversion, file in both runs): {len(both)}\n")
reg = [(k, H[k], Lo[k]) for k in both if H[k]["status"] in OK and Lo[k]["status"] not in OK]
p(f"## Converted at 2.5 GB, failed at 1 GB ({len(reg)})\n")
p("| Corpus | Conversion | File | 2.5g heap MB | 1g status | 1g note |\n|---|---|---|---:|---|---|")
for k, a, b in sorted(reg, key=lambda x: -x[1]["peakHeapMB"]):
    p(f"| {k[0]} | {k[1]} | `{k[2]}` | {a['peakHeapMB']} | {b['status']} | {(b.get('note') or '').replace('|','/')[:120]} |")
imp = [k for k in both if H[k]["status"] not in OK and Lo[k]["status"] in OK]
p(f"\nConverted at 1 GB but not at 2.5 GB: {len(imp)}" + ("" if not imp else ": " + ", ".join(f"`{k[0]}/{k[1]}/{k[2]}` ({H[k]['status']})" for k in imp[:20])))
for name, rows in (("2.5g", H), ("1g", Lo)):
    big = sorted((r for r in rows.values() if r["peakHeapMB"] > 1024), key=lambda r: -r["peakHeapMB"])
    p(f"\n## Peak heap over 1 GB, {name} run ({len(big)})\n")
    if big:
        p("| Corpus | Conversion | File | Status | Peak heap MB | ms |\n|---|---|---|---|---:|---:|")
        for r in big[:60]:
            p(f"| {r['corpus']} | {r['conversion']} | `{r['file']}` | {r['status']} | {r['peakHeapMB']} | {r['ms']} |")
for name, rows in (("2.5g", H), ("1g", Lo)):
    st = [r for r in rows.values() if r["status"] == "stuck"]
    p(f"\n## Stuck ({name}): {len(st)}")
    for r in st: p(f"- {r['corpus']} {r['conversion']} `{r['file']}`: {r.get('note')}")
print("\n".join(out))
