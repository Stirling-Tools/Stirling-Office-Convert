import argparse
import json
import os
import pathlib
import shutil
import statistics
import struct
import sys
import tempfile
import zlib
from collections import defaultdict

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import report
from analysis import OK, REFERENCE

PER_SIDE = 2
TYPICAL = 1
MIN_GAP = 0.02
WIDTHS = (500, 420, 340, 280, 220)
BUDGET = 8_000_000
GAP_PX = 12
OFFICE_APPS = {"doc": "word", "docx": "word", "docm": "word", "dot": "word", "dotx": "word", "dotm": "word",
               "rtf": "word", "odt": "word", "xls": "excel", "xlsx": "excel", "xlsm": "excel", "xlsb": "excel",
               "xlt": "excel", "xltx": "excel", "ods": "excel", "ppt": "powerpoint", "pptx": "powerpoint",
               "pptm": "powerpoint", "pps": "powerpoint", "ppsx": "powerpoint", "pot": "powerpoint",
               "potx": "powerpoint", "odp": "powerpoint"}
ROUNDTRIP = {"docx", "pptx", "xlsx"}


def paged(conv):
    return conv == "pdf" or conv.startswith("pdfa-") or conv in ROUNDTRIP


def kept_outputs(lane):
    found = {}
    for keep in sorted(lane.glob("*/*/keep")):
        engine = keep.parent.parent.name
        for corpus_dir in sorted(p for p in keep.iterdir() if p.is_dir()):
            for p in corpus_dir.rglob("*"):
                if not p.is_file():
                    continue
                file, _, conv = p.relative_to(corpus_dir).as_posix().rpartition(".")
                if file and paged(conv):
                    found.setdefault((engine, corpus_dir.name, conv, file), p.relative_to(lane).as_posix())
    return found


def office_references(results):
    refs = set()
    for index in sorted((results / "office-ref").glob("*/index.jsonl")):
        for line in index.read_text().splitlines():
            if line.strip():
                r = json.loads(line)
                if r.get("status") == "ok":
                    refs.add((r["corpus"], r["file"]))
    return refs


def gap_of(a, b, fa, fb):
    for key in ("visual", "recall"):
        if fa.get(key) is not None and fb.get(key) is not None:
            return key, float(fa[key]), float(fb[key])
    if a.get("quality") is not None and b.get("quality") is not None:
        return "text", a["quality"], b["quality"]
    return None


def candidates(results, lanes, info, refs):
    out = []
    for name in lanes:
        lane = results / name
        if not lane.is_dir():
            continue
        _, rows, _ = report.load(lane)
        fid = {(f["engine"], f["corpus"], f["conversion"], f["file"]): f for f in report.load_fidelity(lane)}
        kept = kept_outputs(lane)
        by_key = defaultdict(dict)
        for r in rows:
            if info.get(r["corpus"], {}).get("visibility") == "public" and r["status"] in OK and paged(r["conversion"]):
                by_key[(r["corpus"], r["conversion"], r["file"])][r["engine"]] = r
        for (corpus, conv, file), per in sorted(by_key.items()):
            ext = file.rsplit(".", 1)[-1].lower()
            reference = "source" if ext == "pdf" else "office" if (corpus, file) in refs and ext in OFFICE_APPS else None
            if REFERENCE not in per or reference is None or (REFERENCE, corpus, conv, file) not in kept:
                continue
            for other, b in sorted(per.items()):
                if other == REFERENCE or (other, corpus, conv, file) not in kept:
                    continue
                g = gap_of(per[REFERENCE], b, fid.get((REFERENCE, corpus, conv, file), {}),
                           fid.get((other, corpus, conv, file), {}))
                if g is None:
                    continue
                out.append({"lane": name, "corpus": corpus, "conversion": conv, "file": file, "against": other,
                            "measure": g[0], "ours": g[1], "theirs": g[2], "gap": g[1] - g[2], "reference": reference,
                            "tuning": info[corpus].get("tuning", "held-out"),
                            "ourOutput": kept[(REFERENCE, corpus, conv, file)],
                            "theirOutput": kept[(other, corpus, conv, file)]})
    return out


def pick(cands, per_side=PER_SIDE, typical=TYPICAL):
    groups = defaultdict(list)
    for c in cands:
        groups[(c["conversion"], c["against"])].append(c)
    picks = []
    for (conv, other), cs in sorted(groups.items()):
        cs.sort(key=lambda c: (-c["gap"], c["corpus"], c["file"]))
        ahead = [c for c in cs if c["gap"] >= MIN_GAP][:per_side]
        behind = [c for c in reversed(cs) if c["gap"] <= -MIN_GAP][:per_side]
        chosen = {id(c) for c in ahead + behind}
        median = statistics.median(c["gap"] for c in cs)
        rest = sorted((c for c in cs if id(c) not in chosen), key=lambda c: (abs(c["gap"] - median), c["corpus"], c["file"]))
        for kind, group in (("ahead", ahead), ("behind", behind), ("typical", rest[:typical])):
            for i, c in enumerate(group):
                picks.append({**c, "kind": kind, "id": f"{conv}-{other}-{kind}-{i + 1}"})
    return picks


def read_pgm(path):
    data = path.read_bytes()
    tokens, pos = [], 0
    while len(tokens) < 4:
        while data[pos:pos + 1].isspace():
            pos += 1
        end = pos
        while not data[end:end + 1].isspace():
            end += 1
        tokens.append(data[pos:end])
        pos = end
    w, h = int(tokens[1]), int(tokens[2])
    px = data[pos + 1:pos + 1 + w * h]
    return w, h, [px[y * w:(y + 1) * w] for y in range(h)]


def compose(panels, max_height):
    height = min(max_height, max(h for _, h, _ in panels))
    width = sum(w + 2 for w, _, _ in panels) + GAP_PX * (len(panels) - 1)
    rows = []
    for y in range(height + 2):
        line = bytearray()
        for i, (w, h, px) in enumerate(panels):
            if i:
                line += b"\xff" * GAP_PX
            if y == 0 or y == height + 1:
                line += b"\x80" * (w + 2)
            else:
                line += b"\x80" + (px[y - 1] if y - 1 < h else b"\xff" * w) + b"\x80"
        rows.append(bytes(line))
    return width, height + 2, rows


def png(width, height, rows):
    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xffffffff)

    raw = b"".join(b"\x00" + r for r in rows)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 0, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 9)) + chunk(b"IEND", b""))


def render_panel(pdf, width, work, name):
    import triage
    prefix = work / name
    triage.render_first(pdf, prefix, ("-scale-to-x", str(width), "-scale-to-y", "-1"))
    pgm = next(iter(sorted(work.glob(name + "-*.pgm"))), None)
    return read_pgm(pgm) if pgm else None


def page_pdf(path, conv, work, profile):
    import triage
    if conv in ROUNDTRIP:
        (work / "rt").mkdir(exist_ok=True)
        return triage.soffice_pdf(path, work / "rt", profile)
    return path


def render(args):
    import score_fidelity as sf
    picks = [json.loads(l) for l in pathlib.Path(args.picks).read_text().splitlines() if l.strip()]
    corpora = {}
    for line in pathlib.Path(args.corpora).read_text().splitlines()[1:]:
        f = line.split("\t")
        if len(f) >= 5 and f[4] == "public":
            corpora[f[0]] = pathlib.Path(args.corpus_root) / f[1]
    results, out = pathlib.Path(args.results), pathlib.Path(args.out)
    work_root = pathlib.Path(tempfile.mkdtemp())
    profile = work_root / "lo"
    pdfs = {}
    for p in picks:
        if p["corpus"] not in corpora:
            continue
        work = work_root / p["id"]
        work.mkdir()
        src = corpora[p["corpus"]] / p["file"]
        ref = src if p["reference"] == "source" else sf.office_reference(p["corpus"], src, src.suffix.lower()[1:])[0]
        lane = results / p["lane"]
        views = [ref, page_pdf(lane / p["ourOutput"], p["conversion"], work, profile),
                 page_pdf(lane / p["theirOutput"], p["conversion"], work, profile)]
        if all(v is not None and v.exists() for v in views):
            pdfs[p["id"]] = (p, views, work)
        else:
            print(f"skip {p['id']}: no page to render", flush=True)
    (out / "examples").mkdir(parents=True, exist_ok=True)
    for width in WIDTHS:
        images = {}
        for pid, (p, views, work) in pdfs.items():
            panels = [render_panel(v, width, work, f"w{width}-{i}") for i, v in enumerate(views)]
            if all(panels):
                images[pid] = png(*compose(panels, int(width * 1.42)))
        if sum(map(len, images.values())) <= BUDGET or width == WIDTHS[-1]:
            break
    with open(out / "examples" / "index.jsonl", "w") as index:
        for pid, data in images.items():
            (out / "examples" / f"{pid}.png").write_bytes(data)
            index.write(json.dumps({**pdfs[pid][0], "image": f"examples/{pid}.png", "panelWidth": width,
                                    "bytes": len(data)}) + "\n")
    print(f"{len(images)} images, {sum(map(len, images.values()))} bytes, panels {width} px", flush=True)
    shutil.rmtree(work_root, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="mode", required=True)
    s = sub.add_parser("select")
    s.add_argument("--results", type=pathlib.Path, default=report.HERE / "results")
    s.add_argument("--lanes", required=True)
    s.add_argument("--per-side", type=int, default=PER_SIDE)
    s.add_argument("--typical", type=int, default=TYPICAL)
    r = sub.add_parser("render")
    for k in ("picks", "corpora", "corpus-root", "results", "out"):
        r.add_argument("--" + k, required=True)
    args = ap.parse_args()
    if args.mode == "render":
        return render(args)
    info = report.corpora()
    cands = candidates(args.results, args.lanes.split(","), info, office_references(args.results))
    for p in pick(cands, args.per_side, args.typical):
        print(json.dumps(p))


if __name__ == "__main__":
    main()
