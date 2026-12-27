import fnmatch
import json
import pathlib
import re
import statistics
from collections import Counter, defaultdict

OK = {"ok", "partial"}
REFUSED = {"refused", "password", "unsupported"}
FAILED = {"crash", "timeout", "stuck", "invalid"}
UNMEASURED = {"unvalidated"}
REFERENCE = "office-convert"
LOW_TEXT = 0.8
LOW_FIDELITY = 0.5
TABLE_ONLY = {"csv", "xlsx"}
FIDELITY_METRICS = ("visual", "layout", "recall", "precision", "order", "pages", "pageSize")
PEER_MARGIN = 0.2
PEER_METRICS = ("visual", "layout", "order", "precision", "pages", "pageSize")
MIN_GROUP = 5
MIN_LIFT = 2.0
MIN_DELTA = 0.02
MIN_SLICE = 20
MIN_GAP = 0.05
SLOWER_RATIO = 1.5
SLOWER_MS = 250
FRAMES_NOTE = "pdf-import-frames"
FRAMES_CONVERSIONS = {"txt", "html", "md", "epub"}


def frames(r):
    return bool(r.get("frames") or FRAMES_NOTE in (r.get("note") or "")
                or (r["engine"] == "libreoffice" and r["conversion"] in FRAMES_CONVERSIONS))


def load_features(path, version=None):
    features = {}
    if path.exists():
        for line in path.read_text().splitlines():
            if line.strip():
                r = json.loads(line)
                if version is None or r.get("version") == version:
                    features[(r["corpus"], r["file"])] = set(r["tags"])
    return features


def load_expectations(path):
    waivers = []
    if path.exists():
        for n, line in enumerate(path.read_text().splitlines(), 1):
            if not line.strip() or line.startswith("engine\t"):
                continue
            engine, corpus, conversion, match, problem, reason = (line.split("\t") + [""] * 6)[:6]
            if not reason.strip():
                raise ValueError(f"{path}:{n}: needs engine, corpus, conversion, match, problem and a reason")
            waivers.append({"engine": engine, "corpus": corpus, "conversion": conversion, "match": match,
                            "problem": problem, "reason": reason})
    return waivers


def note_signature(note):
    s = re.sub(r"'[^']*'|\"[^\"]*\"", "'…'", note)
    s = re.sub(r"(/[\w.\-]+)+", "/…", s)
    s = re.sub(r"\b0x[0-9a-fA-F]+\b|\b[0-9a-f]{8,}\b", "#", s)
    s = re.sub(r"\d+(\.\d+)?", "N", s)
    return s[:120]


def failure_signature(row):
    note = row.get("note")
    if note:
        return note_signature(note)
    return row.get("cause") or "no detail recorded"


SPREADSHEETS = {"xls", "xlsx", "xlsm", "xlsb", "xlt", "xltx", "ods", "fods", "csv"}


def printer_paper(f):
    return (f.get("kind") == "reference-office" and f.get("pageSize") == 0
            and f["file"].rsplit(".", 1)[-1].lower() in SPREADSHEETS)


def problem_list(engine, rows, fid, scores):
    found = {}

    def entry(corpus, conversion, file):
        return found.setdefault((corpus, conversion, file), {"engine": engine, "corpus": corpus,
                                                             "conversion": conversion, "file": file,
                                                             "problems": []})

    for r in rows:
        if r["engine"] != engine:
            continue
        problems = []
        if r["status"] in UNMEASURED:
            continue
        if r["status"] not in OK:
            problems.append("status:" + r["status"])
        elif r["status"] == "partial":
            problems.append("partial")
        if r["conversion"] not in TABLE_ONLY and r.get("quality") is not None and r["quality"] < LOW_TEXT:
            problems.append("text")
        if problems:
            e = entry(r["corpus"], r["conversion"], r["file"])
            e["problems"] += problems
            e.update(status=r["status"], textKept=r.get("quality"), note=(r.get("note") or "")[:200],
                     signature=failure_signature(r) if r["status"] not in OK else "")
    scored = [f for f in fid if f["engine"] == engine and f.get("kind") not in ("no-reference", "reference-self")]
    peers = defaultdict(list)
    for f in scored:
        for k in PEER_METRICS:
            if f.get(k) is not None:
                peers[(f["corpus"], f["conversion"], k)].append(f[k])
    peer_mean = {k: statistics.mean(v) for k, v in peers.items() if len(v) >= MIN_GROUP}
    below = {}
    for f in scored:
        bad = [k for k in ("visual", "layout") if f.get(k) is not None and f[k] < LOW_FIDELITY
               and f["conversion"] != "svg" and f.get("kind") != "reference-office-odf" and not printer_paper(f)]
        below[(f["corpus"], f["conversion"], f["file"])] = [
            k for k in PEER_METRICS if f.get(k) is not None and (f["corpus"], f["conversion"], k) in peer_mean
            and f[k] < peer_mean[(f["corpus"], f["conversion"], k)] - PEER_MARGIN]
        if f["conversion"] not in TABLE_ONLY and f.get("recall") is not None and f["recall"] < LOW_TEXT:
            bad.append("recall")
        if f.get("valid") is False and (f["conversion"] == "pdf" or f["conversion"].startswith("pdfa-")):
            bad.append("invalid-output")
        if bad:
            e = entry(f["corpus"], f["conversion"], f["file"])
            e["problems"] += bad
            e.update(visual=f.get("visual"), layout=f.get("layout"), recall=f.get("recall"), valid=f.get("valid"))
    for key, measures in below.items():
        if measures and key in found:
            found[key]["belowPeers"] = measures
    for file, s in scores.get("olmocr", {}).get(engine, {}).get("files", {}).items():
        if s["passed"] < s["scored"]:
            suite = file.split("/", 1)[0]
            e = entry("olmocr-bench", "md", file)
            e["problems"] += sorted({f"olmocr:{t.split(':', 1)[0]}:{suite}" for t in s["failed"]})
            e["benchmark"] = f"{s['passed']}/{s['scored']} tests; failed " + ", ".join(s["failed"])
    for d in scores.get("icdar2013", {}).get(engine, {}).get("files", []):
        if d["expected"] and (d["recall"] < LOW_FIDELITY or d["precision"] < LOW_FIDELITY):
            e = entry("icdar2013", "xlsx", d["file"])
            e["problems"].append("icdar")
            e["benchmark"] = f"precision {d['precision']:.2f}, recall {d['recall']:.2f}"
    for e in found.values():
        e["problems"] = list(dict.fromkeys(e["problems"]))
    return list(found.values())


def waiver_matches(w, e, tags):
    if w["engine"] not in ("*", e["engine"]) or w["corpus"] not in ("*", e["corpus"]):
        return False
    if w["conversion"] not in ("*", e["conversion"]):
        return False
    match = w["match"]
    if match.startswith("file:"):
        return fnmatch.fnmatch(e["file"], match[5:])
    if match.startswith("tag:"):
        return match[4:] in tags
    return match == "*"


def apply_expectations(entries, waivers, features):
    open_, waived = [], []
    for e in entries:
        tags = features.get((e["corpus"], e["file"]), set())
        kept, reasons = [], []
        for p in e["problems"]:
            hit = next((w for w in waivers if waiver_matches(w, e, tags) and fnmatch.fnmatch(p, w["problem"])), None)
            if hit:
                reasons.append(f"{p}: {hit['reason']}")
            else:
                kept.append(p)
        if reasons:
            waived.append({**e, "problems": [p for p in e["problems"] if p not in kept], "reasons": reasons})
        if kept:
            open_.append({**e, "problems": kept})
    return open_, waived


def severity(e):
    failed = e.get("status") in FAILED or e.get("status") in REFUSED
    measured = [e[k] for k in ("textKept", "visual", "layout", "recall") if isinstance(e.get(k), float)]
    return (not failed, min(measured) if measured else 1.0, e["corpus"], e["conversion"], e["file"])


def shared_features(group_keys, population_keys, features):
    described = [k for k in group_keys if k in features]
    population = [k for k in population_keys if k in features]
    if len(described) < MIN_GROUP or not population:
        return []
    in_group = Counter(t for k in described for t in features[k])
    overall = Counter(t for k in population for t in features[k])
    shared = []
    for tag, n in in_group.items():
        share, base = n / len(described), overall[tag] / len(population)
        if n >= MIN_GROUP and base > 0 and share / base >= MIN_LIFT and share >= 0.2:
            shared.append({"tag": tag, "files": n, "share": share, "overall": base})
    return sorted(shared, key=lambda s: -s["share"] / s["overall"])[:5]


def failing_elsewhere(problem, key, others):
    verdicts = []
    for measures in others:
        m = measures.get(key)
        if m is None or m.get("status") == "unsupported" or m.get("status") in UNMEASURED:
            continue
        if problem.startswith("status:") or problem == "partial":
            verdicts.append(m.get("status") not in ("ok",))
        elif problem == "text" and m.get("text") is not None:
            verdicts.append(m["text"] < LOW_TEXT)
        elif problem in ("visual", "layout") and m.get(problem) is not None:
            verdicts.append(m[problem] < LOW_FIDELITY)
        elif problem == "recall" and m.get("recall") is not None:
            verdicts.append(m["recall"] < LOW_TEXT)
        elif problem.startswith("olmocr:") and m.get("olmocr") is not None:
            verdicts.append(problem.split(":")[1] in m["olmocrFailed"])
    return all(verdicts) if verdicts else None


def causes(entries, rows, features, public, others=()):
    groups = defaultdict(list)
    for e in entries:
        for p in e["problems"]:
            if p.startswith("status:"):
                groups[("failure", "", p, e.get("signature") or "")].append(e)
            else:
                groups[("quality", e["conversion"], p, "")].append(e)
    attempted = defaultdict(list)
    for r in rows:
        attempted[(r["engine"], r["conversion"])].append((r["corpus"], r["file"]))
    base_rates = {}

    def base_rate(engine, conversions, problem):
        key = (engine, tuple(sorted(conversions)), problem)
        if key not in base_rates:
            verdicts = [failing_elsewhere(problem, (corpus, c, file), others)
                        for c in conversions for corpus, file in attempted.get((engine, c), [])]
            compared = [v for v in verdicts if v is not None]
            base_rates[key] = sum(compared) / len(compared) if compared else None
        return base_rates[key]

    out = []
    for (kind, conversion, problem, signature), members in groups.items():
        engine = members[0]["engine"]
        keys = [(m["corpus"], m["file"]) for m in members]
        population = [k for c in {m["conversion"] for m in members} for k in attempted.get((engine, c), [])] or keys
        examples = [m for m in sorted(members, key=severity) if m["corpus"] in public][:5]
        verdicts = [failing_elsewhere(problem, (m["corpus"], m["conversion"], m["file"]), others) for m in members]
        compared = [v for v in verdicts if v is not None]
        out.append({"kind": kind, "engine": engine, "conversion": conversion, "problem": problem,
                    "signature": signature, "files": len(members),
                    "conversions": Counter(m["conversion"] for m in members).most_common(),
                    "corpora": Counter(m["corpus"] for m in members).most_common(),
                    "examples": [(m["corpus"], m["file"]) for m in examples],
                    "shared": shared_features(keys, population, features),
                    "elsewhere": (sum(compared) / len(compared), len(compared),
                                  base_rate(engine, {m["conversion"] for m in members}, problem))
                    if compared else None})
    return sorted(out, key=lambda c: (-c["files"], c["conversion"], c["problem"]))


def per_file_measures(engine, rows, fid, scores):
    measures = defaultdict(dict)
    for r in rows:
        if r["engine"] == engine:
            m = measures[(r["corpus"], r["conversion"], r["file"])]
            m["status"] = r["status"]
            m["ms"] = None if r.get("cold") else r.get("ms")
            if r.get("quality") is not None and not frames(r):
                m["text"] = r["quality"]
    for f in fid:
        if f["engine"] == engine:
            m = measures[(f["corpus"], f["conversion"], f["file"])]
            for k in FIDELITY_METRICS:
                if f.get(k) is not None:
                    m[k] = f[k]
    for file, s in scores.get("olmocr", {}).get(engine, {}).get("files", {}).items():
        m = measures[("olmocr-bench", "md", file)]
        m["olmocr"] = s["passed"] / s["scored"] if s["scored"] else None
        m["olmocrFailed"] = {t.split(":", 1)[0] for t in s["failed"]}
    for d in scores.get("icdar2013", {}).get(engine, {}).get("files", []):
        if d["expected"]:
            p, r = d["precision"], d["recall"]
            measures[("icdar2013", "xlsx", d["file"])]["icdar"] = 2 * p * r / (p + r) if p + r else 0.0
    return measures


def compare(engine, current, baseline):
    cur, base = per_file_measures(engine, *current), per_file_measures(engine, *baseline)
    changes = []
    for key in sorted(cur.keys() & base.keys()):
        a, b = base[key], cur[key]
        if a.get("status") in UNMEASURED or b.get("status") in UNMEASURED:
            continue
        if "status" in a and "status" in b and (a["status"] in OK) != (b["status"] in OK):
            changes.append({"key": key, "change": "regression" if a["status"] in OK else "improvement",
                            "measure": "status", "before": a["status"], "after": b["status"]})
            continue
        for k in ("text", "olmocr", "icdar") + FIDELITY_METRICS:
            if a.get(k) is not None and b.get(k) is not None and round(abs(b[k] - a[k]), 4) >= MIN_DELTA:
                changes.append({"key": key, "change": "improvement" if b[k] > a[k] else "regression",
                                "measure": k, "before": a[k], "after": b[k]})
        if a.get("ms") and b.get("ms") and b["ms"] > a["ms"] * SLOWER_RATIO and b["ms"] - a["ms"] >= SLOWER_MS:
            changes.append({"key": key, "change": "slower", "measure": "time", "before": a["ms"], "after": b["ms"]})
    return changes


def strengths(rows, fid, features, engines):
    if REFERENCE not in engines:
        return []
    by_key = defaultdict(dict)
    for r in rows:
        by_key[(r["corpus"], r["conversion"], r["file"])][r["engine"]] = r
    fid_by_key = defaultdict(dict)
    for f in fid:
        if f.get("kind") not in ("no-reference", "reference-self"):
            fid_by_key[(f["corpus"], f["conversion"], f["file"])][f["engine"]] = f
    out = []
    for other in engines:
        if other == REFERENCE:
            continue
        slices = defaultdict(lambda: defaultdict(list))
        for (corpus, conversion, file), per in by_key.items():
            if REFERENCE not in per or other not in per or per[other]["status"] == "unsupported":
                continue
            tags = {"all files"} | features.get((corpus, file), set())
            a, b = per[REFERENCE], per[other]
            for tag in tags:
                s = slices[(conversion, tag)]
                s["converted"].append((a["status"] in OK, b["status"] in OK))
                if a.get("quality") is not None and b.get("quality") is not None and not frames(b):
                    s["text"].append((a["quality"], b["quality"]))
                f = fid_by_key.get((corpus, conversion, file), {})
                if f.get(REFERENCE, {}).get("visual") is not None and f.get(other, {}).get("visual") is not None:
                    s["visual"].append((f[REFERENCE]["visual"], f[other]["visual"]))
        for (conversion, tag), s in slices.items():
            for measure, pairs in s.items():
                if len(pairs) < MIN_SLICE:
                    continue
                ours = statistics.mean(float(x) for x, _ in pairs)
                theirs = statistics.mean(float(y) for _, y in pairs)
                out.append({"against": other, "conversion": conversion, "tag": tag, "measure": measure,
                                "files": len(pairs), "ours": ours, "theirs": theirs})
    return out
