import argparse
import fnmatch
import json
import statistics
import sys
from collections import defaultdict
from pathlib import Path

FAILED = {"crash", "timeout", "stuck", "error"}


def read_rows(paths, engine):
    rows = []
    for p in map(Path, paths):
        files = sorted(p.glob("**/fidelity.jsonl")) + sorted(p.glob("**/files.jsonl")) if p.is_dir() else [p]
        if p.is_file() and p.name == "fidelity.jsonl" and (p.parent / "files.jsonl").exists():
            files.append(p.parent / "files.jsonl")
        if not files:
            raise SystemExit(f"no fidelity.jsonl or files.jsonl under {p}")
        for f in files:
            machine = f.parent / "machine.json"
            if machine.exists() and json.loads(machine.read_text()).get("engine", engine) != engine:
                continue
            for line in f.read_text().splitlines():
                if line.strip():
                    r = json.loads(line)
                    if "scorer" in r or r.get("engine", engine) == engine:
                        rows.append(r)
    return rows


def index(rows):
    side = defaultdict(dict)
    for r in rows:
        side[(r["corpus"], r["conversion"], r["file"])]["fid" if "scorer" in r else "run"] = r
    return dict(side)


def versions(side, keys):
    return {side[k]["fid"].get("scorer") or "unversioned" for k in keys if "fid" in side.get(k, {})}


def read_allow(path):
    """Accepted exceptions: corpus, conversion, file and change are fnmatch patterns, the reason is required."""
    allow = []
    for n, line in enumerate(Path(path).read_text().splitlines(), 1):
        cols = line.split("\t")
        if not line.strip() or line.startswith("#") or cols[0] == "corpus":
            continue
        if len(cols) < 5 or not cols[3].strip() or not cols[4].strip():
            raise ValueError(f"{path}:{n}: needs corpus, conversion, file, change and a reason")
        allow.append({"key": tuple(cols[:3]), "change": cols[3].strip(), "reason": cols[4].strip(), "used": 0})
    return allow


def read_files(path):
    keys = []
    for line in Path(path).read_text().splitlines():
        cols = line.split("\t")
        if len(cols) >= 3 and cols[0] != "corpus" and not line.startswith("#"):
            keys.append(tuple(cols[:3]))
    return keys


def status(e):
    return e["run"].get("status") if "run" in e else None


def pages(e):
    if "fid" in e and e["fid"].get("pagesOut") is not None:
        return e["fid"]["pagesOut"]
    return e["run"].get("pages") if "run" in e else None


def visual(e):
    return e["fid"].get("visual") if "fid" in e else None


def ref_pages(b, c):
    for e in (c, b):
        if "fid" in e and e["fid"].get("pagesIn") is not None:
            return e["fid"]["pagesIn"]
    return None


def classify(key, b, c, threshold):
    out = []
    bs, cs = status(b), status(c)
    bv, cv = visual(b), visual(c)
    bp, cp, ref = pages(b), pages(c), ref_pages(b, c)
    item = lambda change, fail, before, after: out.append(
        {"key": key, "change": change, "fail": fail, "before": before, "after": after,
         "pagesBefore": bp, "pagesAfter": cp, "refPages": ref})
    if not c:
        item("missing", True, bs or bv, None)
        return out
    flipped = bs == "ok" and cs is not None and cs != "ok"
    if flipped:
        item("ok->non-ok", True, bs, cs)
    elif bs is not None and bs != "ok" and cs == "ok":
        item("non-ok->ok", False, bs, cs)
    elif bs is not None and cs is not None and bs != cs:
        item("status", False, bs, cs)
    if cs in FAILED and bs not in FAILED:
        item("new " + cs, False, bs, cs)
    bk, ck = b.get("fid", {}).get("kind"), c.get("fid", {}).get("kind")
    if bv is not None and cv is not None:
        if bk != ck:
            item("kind", False, bk, ck)
        else:
            delta = round(cv - bv, 4)
            if delta <= -threshold:
                item("down", True, bv, cv)
            elif delta >= threshold:
                item("up", False, bv, cv)
    elif bv is not None and not flipped:
        item("unscored", True, bv, c.get("fid", {}).get("error"))
    if bp is not None and cp is not None and bp != cp:
        away = ref is not None and abs(cp - ref) > abs(bp - ref)
        item("pages away" if away else "pages", away, bp, cp)
    return out


def reference_moved(b, c):
    rb, rc = b.get("fid", {}).get("reference"), c.get("fid", {}).get("reference")
    return rb is not None and rc is not None and rb != rc


def compare(base, cand, threshold=0.02, allow=(), files=None, mixed=False):
    keys = sorted(set(files) if files is not None else cand)
    if files is not None and not keys:
        return ["the expected file list is empty"], [], 2
    if files is not None and keys and not any(k in base for k in keys):
        return ["baseline holds none of the expected files"], [], 2
    vb, vc = versions(base, keys), versions(cand, keys)
    if len(vb | vc) > 1 and not mixed:
        return [f"refusing to compare rows of different scorer versions: baseline {sorted(vb)}, "
                f"candidate {sorted(vc)}"], [], 2
    moved = [k for k in keys if k in base and k in cand and reference_moved(base[k], cand[k])]
    if moved and not mixed:
        return [f"baseline and candidate used different Office references for {len(moved)} files"], [], 2
    items, groups = [], defaultdict(list)
    for key in keys:
        b, c = base.get(key), cand.get(key, {})
        if b is None:
            groups[key[:2]].append((key, None))
            if files is None or key in cand:
                continue
            b = {}
        else:
            groups[key[:2]].append((key, (b, c)))
        for it in classify(key, b, c, threshold):
            for a in allow if it["fail"] else ():
                if (all(fnmatch.fnmatchcase(k, p) for k, p in zip(key, a["key"]))
                        and fnmatch.fnmatchcase(it["change"], a["change"])):
                    a["used"] += 1
                    it["allowed"] = a["reason"]
                    break
            items.append(it)
    lines = [f"scorer {', '.join(sorted(vb | vc)) or 'none'}"]
    for side, name in ((base, "baseline"), (cand, "candidate")):
        if not any("run" in e for e in side.values()):
            lines.append(f"note: no files.jsonl rows on the {name} side, status not compared")
    if files is None and set(base) - set(cand):
        lines.append(f"note: {len(set(base) - set(cand))} baseline files not in the candidate are ignored; "
                     "pass --files to require them")
    by_group = defaultdict(list)
    for it in items:
        by_group[it["key"][:2]].append(it)
    for g in sorted(groups):
        pairs = [p for _, p in groups[g] if p]
        vis = [(visual(b), visual(c)) for b, c in pairs if visual(b) is not None and visual(c) is not None]
        its = by_group[g]
        count = lambda *names: sum(1 for it in its if it["change"] in names)
        med = (f"median visual {statistics.median(v[0] for v in vis):.4f} -> "
               f"{statistics.median(v[1] for v in vis):.4f}" if vis else "no visual scores")
        lines.append(f"{g[0]} {g[1]}: {len(pairs)} compared, {med}, {count('up')} up, {count('down')} down, "
                     f"ok->non-ok {count('ok->non-ok')}, non-ok->ok {count('non-ok->ok')}, "
                     f"pages changed {count('pages', 'pages away')} ({count('pages away')} away from reference), "
                     f"new failures {sum(1 for it in its if it['change'].startswith('new '))}, "
                     f"missing {count('missing')}, unscored {count('unscored')}, "
                     f"not in baseline {sum(1 for _, p in groups[g] if p is None)}")
        order = ["down", "ok->non-ok", "missing", "unscored", "pages away", "pages", "new crash", "new timeout",
                 "new stuck", "new error", "status", "kind", "non-ok->ok", "up"]
        for it in sorted(its, key=lambda it: (order.index(it["change"]), it["key"])):
            tag = "ok   " if "allowed" in it else "FAIL " if it["fail"] else "     "
            lines.append(f"  {tag}{it['change'].upper():11s} {fmt(it['before'])} -> {fmt(it['after'])} "
                         f"pages {fmt(it['pagesBefore'])}->{fmt(it['pagesAfter'])} ref {fmt(it['refPages'])} "
                         f"{it['key'][2]}" + (f"  (accepted: {it['allowed']})" if "allowed" in it else ""))
    failing = [it for it in items if it["fail"] and "allowed" not in it]
    accepted = [it for it in items if it["fail"] and "allowed" in it]
    unused = [a for a in allow if not a["used"]]
    for a in unused:
        lines.append(f"note: exception matched nothing: {' '.join(a['key'])} {a['change']}")
    lines.append(f"gate: {'FAIL' if failing else 'PASS'}, {len(failing)} regressions, {len(accepted)} accepted, "
                 f"threshold {threshold}")
    return lines, items, 1 if failing else 0


def fmt(v):
    return "-" if v is None else f"{v:.3f}" if isinstance(v, float) else str(v)


def main():
    ap = argparse.ArgumentParser(description="Gate a candidate fidelity run against a baseline")
    ap.add_argument("--baseline", nargs="+", required=True, help="fidelity.jsonl, files.jsonl or run folders")
    ap.add_argument("--candidate", nargs="+", required=True)
    ap.add_argument("--files", help="worklist of expected files (corpus, conversion, file)")
    ap.add_argument("--threshold", type=float, default=0.02)
    ap.add_argument("--allow", help="TSV of accepted exceptions: corpus, conversion, file, change, reason")
    ap.add_argument("--engine", default="office-convert")
    ap.add_argument("--tsv", help="write every change here")
    ap.add_argument("--allow-mixed-versions", action="store_true")
    a = ap.parse_args()
    base, cand = index(read_rows(a.baseline, a.engine)), index(read_rows(a.candidate, a.engine))
    try:
        allow = read_allow(a.allow) if a.allow else []
    except ValueError as e:
        print(e, file=sys.stderr)
        sys.exit(2)
    lines, items, code = compare(base, cand, a.threshold, allow, read_files(a.files) if a.files else None,
                                 a.allow_mixed_versions)
    print("\n".join(lines), file=sys.stderr if code == 2 else sys.stdout)
    if a.tsv:
        with open(a.tsv, "w") as f:
            f.write("corpus\tconversion\tfile\tchange\tbefore\tafter\tpagesBefore\tpagesAfter\trefPages\tverdict\treason\n")
            for it in items:
                verdict = "accepted" if it["fail"] and "allowed" in it else "fail" if it["fail"] else "info"
                f.write("\t".join([*it["key"], it["change"]] + [fmt(it[k]) for k in
                        ("before", "after", "pagesBefore", "pagesAfter", "refPages")]
                        + [verdict, it.get("allowed", "")]) + "\n")
    sys.exit(code)


if __name__ == "__main__":
    main()
