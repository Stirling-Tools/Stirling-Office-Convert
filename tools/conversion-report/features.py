import hashlib
import json
import pathlib
import re
import subprocess
import sys
import zipfile
import zlib
from concurrent.futures import ProcessPoolExecutor

VERSION = "2026-12-08.1"
TIMEOUT = 60
# One worker per CPU shares the container's memory, so both a single part and a whole package are capped.
MAX_PART = 50_000_000
MAX_SCANNED = 256_000_000
PRODUCERS = [("word", r"microsoft.*word|word for"), ("office", r"microsoft"), ("libreoffice", r"libreoffice|openoffice"),
             ("tex", r"tex|dvipdf|xetex|luatex"), ("ghostscript", r"ghostscript|gpl ghostscript"),
             ("chrome", r"skia|chrom"), ("quartz", r"quartz|mac os"), ("itext", r"itext"), ("pdfbox", r"pdfbox"),
             ("reportlab", r"reportlab"), ("scanner", r"scan|xerox|canon|ricoh|kodak|fujitsu|hp digital"),
             ("wkhtmltopdf", r"wkhtml|qt "), ("prince", r"prince"), ("cairo", r"cairo")]
OFFICE_MARKERS = {
    "docx": [("tables", b"<w:tbl>"), ("text-boxes", b"txbxContent"), ("equations", b"<m:oMath"),
             ("tracked-changes", b"<w:ins "), ("columns", re.compile(rb'<w:cols [^>]*w:num="[2-9]')),
             ("fields", b"<w:fldChar"), ("footnotes", b"<w:footnoteReference")],
    "pptx": [("tables", b"<a:tbl>"), ("smartart", b"dgm"), ("charts", b"/charts/")],
    "xlsx": [("merged-cells", b"<mergeCell "), ("formulas", b"<f>"), ("hidden-sheets", b'state="hidden"'),
             ("print-area", b"_xlnm.Print_Area")],
}
FAMILY = {"docm": "docx", "dotx": "docx", "dotm": "docx", "xlsm": "xlsx", "xltx": "xlsx", "xltm": "xlsx",
          "pptm": "pptx", "ppsx": "pptx", "ppsm": "pptx", "potx": "pptx", "potm": "pptx"}


def run(cmd):
    try:
        p = subprocess.run(cmd, capture_output=True, timeout=TIMEOUT, text=True, errors="replace")
        return p.stdout if p.returncode == 0 else None
    except (subprocess.TimeoutExpired, OSError):
        return None


def pdf_features(path):
    tags = set()
    info = run(["pdfinfo", str(path)])
    if info is None:
        return ["unreadable"]
    fields = dict(line.split(":", 1) for line in info.splitlines() if ":" in line)
    pages = int(fields.get("Pages", "0").strip() or 0)
    tags.add("pages-1" if pages <= 1 else "pages-2-10" if pages <= 10 else "pages-11-100" if pages <= 100
             else "pages-100+")
    producer = (fields.get("Producer", "") + " " + fields.get("Creator", "")).lower()
    tags.add("producer-" + next((name for name, rx in PRODUCERS if re.search(rx, producer)), "other"))
    if fields.get("Tagged", "").strip() == "yes":
        tags.add("tagged")
    if fields.get("Form", "none").strip() not in ("none", ""):
        tags.add("form-" + fields["Form"].strip().lower())
    if fields.get("Encrypted", "no").strip().startswith("yes"):
        tags.add("encrypted")
    sizes = re.findall(r"Page\s+\d+\s+size:\s+([\d.]+) x ([\d.]+)", run(["pdfinfo", "-l", "20", str(path)]) or "")
    if len({(round(float(w)), round(float(h))) for w, h in sizes}) > 1:
        tags.add("mixed-page-sizes")
    if any(float(w) > float(h) for w, h in sizes):
        tags.add("landscape")
    fonts = run(["pdffonts", "-l", "20", str(path)])
    if fonts is not None:
        rows = [line for line in fonts.splitlines()[2:] if line.strip()]
        if not rows:
            tags.add("no-fonts")
        for line in rows:
            if "Type 3" in line:
                tags.add("type3-fonts")
            if "CID" in line:
                tags.add("cid-fonts")
            cols = line.split()
            if len(cols) >= 5 and cols[-5] == "no":
                tags.add("unembedded-fonts")
    text = run(["pdftotext", "-l", "20", "-q", str(path), "-"])
    if text is not None:
        per_page = len(re.sub(r"\s", "", text)) / max(1, min(pages, 20))
        tags.add("no-text-layer" if per_page < 20 else "little-text" if per_page < 200 else "text-layer")
    images = run(["pdfimages", "-l", "20", "-list", str(path)])
    if images is not None:
        count = max(0, len(images.splitlines()) - 2)
        if count:
            tags.add("images")
        if count and "no-text-layer" in tags:
            tags.add("scanned")
    return sorted(tags)


def has_marker(marker, part):
    return marker.search(part) if isinstance(marker, re.Pattern) else marker in part


def office_features(path, ext):
    ext = FAMILY.get(ext, ext)
    tags = set()
    pending = list(OFFICE_MARKERS.get(ext, []))
    try:
        with zipfile.ZipFile(path) as z:
            names = z.namelist()
            scanned = 0
            for info in z.infolist():
                if not pending or scanned > MAX_SCANNED:
                    break
                if not info.filename.endswith(".xml") or info.file_size >= MAX_PART:
                    continue
                part = z.read(info)
                scanned += len(part)
                tags.update(tag for tag, marker in pending if has_marker(marker, part))
                pending = [(tag, marker) for tag, marker in pending if tag not in tags]
    except (zipfile.BadZipFile, zlib.error, EOFError, OSError, RuntimeError, ValueError):
        return ["unreadable"]
    if any("/media/" in n for n in names):
        tags.add("images")
    if any("/charts/" in n for n in names):
        tags.add("charts")
    if any("embeddings/" in n for n in names):
        tags.add("embedded-objects")
    if ext == "xlsx":
        sheets = sum(1 for n in names if re.match(r"xl/worksheets/sheet\d+\.xml$", n))
        tags.add("sheets-1" if sheets <= 1 else "sheets-2+")
    if ext == "pptx":
        slides = sum(1 for n in names if re.match(r"ppt/slides/slide\d+\.xml$", n))
        tags.add("slides-1-10" if slides <= 10 else "slides-11+")
    return sorted(tags)


def describe(job):
    corpus, key, path = job
    ext = path.suffix.lower().lstrip(".")
    size = path.stat().st_size
    tags = ["ext-" + ext, "size-<100k" if size < 100_000 else "size-<1m" if size < 1_000_000 else
            "size-<10m" if size < 10_000_000 else "size-10m+"]
    if ext == "pdf":
        tags += pdf_features(path)
    elif FAMILY.get(ext, ext) in OFFICE_MARKERS:
        tags += office_features(path, ext)
    return {"corpus": corpus, "file": key, "tags": tags, "version": VERSION}


def main():
    corpora_tsv, root, keys_tsv, target = (pathlib.Path(a) for a in sys.argv[1:5])
    wanted = {}
    for line in keys_tsv.read_text().splitlines():
        corpus, _, file = line.partition("\t")
        wanted.setdefault(corpus, set()).add(file)
    done = set()
    if target.exists():
        for line in target.read_text().splitlines():
            if line.strip():
                r = json.loads(line)
                if r.get("version") == VERSION:
                    done.add((r["corpus"], r["file"]))
    jobs = []
    for line in corpora_tsv.read_text().splitlines()[1:]:
        cols = line.split("\t")
        if len(cols) < 5 or cols[0] not in wanted:
            continue
        corpus, rel, exts, public = cols[0], cols[1], set(cols[2].split(",")), cols[4] == "public"
        base = root / rel
        for p in sorted(base.rglob("*")):
            if not p.is_file() or p.suffix.lower().lstrip(".") not in exts:
                continue
            key = p.relative_to(base).as_posix() if public else hashlib.sha256(str(p).encode()).hexdigest()[:16]
            if key in wanted[corpus] and (corpus, key) not in done:
                jobs.append((corpus, key, p))
    print(f"describing {len(jobs)} files", file=sys.stderr, flush=True)
    with open(target, "a") as out, ProcessPoolExecutor() as pool:
        for i, r in enumerate(pool.map(describe, jobs, chunksize=16)):
            out.write(json.dumps(r) + "\n")
            if i % 1000 == 0:
                out.flush()
                print(i, file=sys.stderr, flush=True)


if __name__ == "__main__":
    main()
