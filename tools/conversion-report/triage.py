import hashlib
import html
import os
import pathlib
import resource
import shutil
import signal
import struct
import subprocess
import sys
import tempfile
import zlib
from collections import defaultdict

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import score_fidelity as sf

SCALE = 700
RENDER_MEMORY = 1536 << 20
TEXT_CHARS = 2500
TEXT_OUTPUTS = {"html", "md", "txt", "csv", "epub"}
PAGED_ROUNDTRIP = {"docx", "pptx", "xlsx", "odt", "odp", "ods"}
OFFICE_SOURCES = set(sf.REFERENCE_APPS) | {"xlsb", "ods", "odp", "odt"}


def pgm_pixels(data):
    """Width, height and pixel bytes of a binary PGM; ValueError when the header or pixels are cut short."""
    tokens, pos = [], 0
    while len(tokens) < 4 and pos < len(data):
        while pos < len(data) and data[pos:pos + 1].isspace():
            pos += 1
        end = pos
        while end < len(data) and not data[end:end + 1].isspace():
            end += 1
        if end > pos:
            tokens.append(data[pos:end])
        pos = end
    if len(tokens) < 4:
        raise ValueError("truncated PGM header")
    w, h = int(tokens[1]), int(tokens[2])
    px = data[pos + 1:pos + 1 + w * h]
    if len(px) < w * h:
        raise ValueError("truncated PGM pixel data")
    return w, h, px


def png_from_pgm(pgm, target):
    w, h, px = pgm_pixels(pgm.read_bytes())
    raw = b"".join(b"\x00" + px[y * w:(y + 1) * w] for y in range(h))

    def chunk(kind, body):
        return struct.pack(">I", len(body)) + kind + body + struct.pack(">I", zlib.crc32(kind + body) & 0xffffffff)

    target.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 0, 0, 0, 0))
                       + chunk(b"IDAT", zlib.compress(raw, 6)) + chunk(b"IEND", b""))


def limit_memory():
    resource.setrlimit(resource.RLIMIT_AS, (RENDER_MEMORY, RENDER_MEMORY))


def bounded(cmd, timeout=120, capped=True):
    p = subprocess.Popen(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, start_new_session=True,
                         preexec_fn=limit_memory if capped else None)
    try:
        p.wait(timeout=timeout)
    except subprocess.TimeoutExpired:
        os.killpg(p.pid, signal.SIGKILL)
        p.wait()


def render_first(pdf, prefix, scale=("-scale-to", str(SCALE))):
    bounded(["pdftoppm", "-gray", *scale, "-f", "1", "-l", "1", str(pdf), str(prefix)])


def soffice_pdf(src, work, profile):
    local = work / ("in" + src.suffix.lower())
    shutil.copyfile(src, local)
    bounded(["soffice", f"-env:UserInstallation=file://{profile}", "--headless", "--norestore", "--convert-to", "pdf",
             "--outdir", str(work), str(local)], timeout=180, capped=False)
    out = work / "in.pdf"
    return out if out.exists() else None


def first_page(pdf, target, work):
    prefix = work / ("p" + hashlib.sha1(str(target).encode()).hexdigest()[:8])
    render_first(pdf, prefix)
    pgm = next(iter(sorted(work.glob(prefix.name + "-*.pgm"))), None)
    if pgm is None:
        return False
    png_from_pgm(pgm, target)
    return True


def svg_page(svg_dir, target):
    files = sorted(svg_dir.glob("*.svg"))
    if not files:
        return False
    shutil.copyfile(files[0], target.with_suffix(".svg"))
    return True


def reference_pdf(src, work, profile, corpus=""):
    ext = src.suffix.lower().lstrip(".")
    if ext == "pdf":
        return src
    if ext == "ps":
        return sf.gs_pdf(src, work / "ref.pdf")
    if ext in OFFICE_SOURCES:
        ref, _ = sf.office_reference(corpus, src, ext)
        if ref is not None:
            return ref
        (work / "ref").mkdir(exist_ok=True)
        return soffice_pdf(src, work / "ref", profile)
    return None


def output_view(out, conv, target, work, profile):
    if conv == "svg" and out.is_dir():
        return "svg" if svg_page(out, target) else None
    if conv == "pdf" or conv.startswith("pdfa-"):
        return "png" if first_page(out, target, work) else None
    if conv in PAGED_ROUNDTRIP:
        (work / "rt").mkdir(exist_ok=True)
        rendered = soffice_pdf(out, work / "rt", profile)
        return "png" if rendered and first_page(rendered, target, work) else None
    if conv in TEXT_OUTPUTS:
        text = sf.output_text(out, conv)
        target.with_suffix(".txt").write_text((text or "")[:TEXT_CHARS])
        return "txt"
    return None


def groups_of(e):
    """The causes a worklist row belongs to, one per problem: status plus signature, or conversion plus problem."""
    found = []
    for problem in e.get("problems", "").split(","):
        group = (problem[7:], e.get("signature", "")) if problem.startswith("status:") else (e["conversion"], problem)
        if group not in found:
            found.append(group)
    return found


def sample(lines, per):
    """Header plus the rows that bring some cause of theirs closer to `per` examples."""
    header, seen = lines[0].split("\t"), defaultdict(int)
    kept = [lines[0]]
    for line in lines[1:]:
        short = [g for g in groups_of(dict(zip(header, line.split("\t")))) if seen[g] < per]
        for g in short:
            seen[g] += 1
        if short:
            kept.append(line)
    return kept


def sources(corpora, root):
    found, private = {}, set()
    for line in corpora.read_text().splitlines()[1:]:
        cols = line.split("\t")
        if len(cols) >= 5:
            found[cols[0]] = root / cols[1]
            if cols[4] != "public":
                private.add(cols[0])
    return found, private


def main():
    opts = dict(a[2:].split("=", 1) for a in sys.argv[1:] if a.startswith("--") and "=" in a)
    if "sample" in opts:
        print("\n".join(sample(pathlib.Path(opts["sample"]).read_text().splitlines(), int(opts["per"]))))
        return
    worklist, keep, out = pathlib.Path(opts["worklist"]), pathlib.Path(opts["keep"]), pathlib.Path(opts["out"])
    corpus_dirs, private = sources(pathlib.Path(opts["corpora"]), pathlib.Path(opts["corpus-root"]))
    lines = worklist.read_text().splitlines()
    header = lines[0].split("\t")
    entries = [dict(zip(header, line.split("\t"))) for line in lines[1:] if line.strip()]
    digests = {}
    groups = defaultdict(list)
    work_root = pathlib.Path(tempfile.mkdtemp())
    profile = work_root / "lo"
    (out / "img").mkdir(parents=True, exist_ok=True)
    for i, e in enumerate(entries):
        corpus, conv, file = e["corpus"], e["conversion"], e["file"]
        if corpus not in corpus_dirs:
            continue
        if corpus in private:
            if corpus not in digests:
                digests[corpus] = {hashlib.sha256(str(p).encode()).hexdigest()[:16]: p
                                   for p in corpus_dirs[corpus].rglob("*") if p.is_file()}
            src = digests[corpus].get(file)
        else:
            src = corpus_dirs[corpus] / file
        kept = keep / corpus / (file + "." + conv)
        stem = f"{i:05d}"
        work = work_root / stem
        work.mkdir()
        view = {"entry": e, "src": None, "out": None}
        try:
            ref = reference_pdf(src, work, profile, corpus) if src is not None else None
            if ref is not None and first_page(ref, out / "img" / f"{stem}-src.png", work):
                view["src"] = f"img/{stem}-src.png"
            if kept.exists():
                kind = output_view(kept, conv, out / "img" / f"{stem}-out.png", work, profile)
                if kind == "png":
                    view["out"] = ("img", f"img/{stem}-out.png")
                elif kind == "svg":
                    view["out"] = ("img", f"img/{stem}-out.svg")
                elif kind == "txt":
                    view["out"] = ("text", (out / "img" / f"{stem}-out.txt").read_text())
        except Exception as ex:
            view["error"] = f"{type(ex).__name__}: {str(ex)[:200]}"
        finally:
            shutil.rmtree(work, ignore_errors=True)
        for group in groups_of(e):
            groups[group].append(view)
        print(f"{i + 1}/{len(entries)}", flush=True)
    page = ["<!doctype html><meta charset=utf-8><title>Triage</title><style>"
            "body{font:14px system-ui;margin:20px}td{vertical-align:top;padding:6px;border-top:1px solid #ccc}"
            "img{max-width:420px;border:1px solid #999}pre{max-width:420px;max-height:560px;overflow:auto;"
            "white-space:pre-wrap;font-size:11px;border:1px solid #999;margin:0}</style>"]
    for (first, second), views in sorted(groups.items(), key=lambda g: -len(g[1])):
        page.append(f"<h2>{html.escape(first)}: {html.escape(second)} ({len(views)})</h2><table>"
                    "<tr><th>File</th><th>Source</th><th>Output</th></tr>")
        for v in views:
            e = v["entry"]
            facts = "<br>".join(f"{html.escape(k)}: {html.escape(e[k])}" for k in
                                ("problems", "status", "textKept", "visual", "layout", "recall", "benchmark", "note")
                                if e.get(k))
            src = f"<img src='{v['src']}'>" if v["src"] else "no render"
            if v["out"] is None:
                outv = html.escape(v.get("error", "no output kept"))
            elif v["out"][0] == "img":
                outv = f"<img src='{v['out'][1]}'>"
            else:
                outv = f"<pre>{html.escape(v['out'][1])}</pre>"
            page.append(f"<tr><td><b>{html.escape(e['corpus'])}</b> {html.escape(e['conversion'])}<br>"
                        f"<code>{html.escape(e['file'])}</code><br>"
                        f"{facts}</td><td>{src}</td><td>{outv}</td></tr>")
        page.append("</table>")
    (out / "index.html").write_text("\n".join(page))
    shutil.rmtree(work_root, ignore_errors=True)


if __name__ == "__main__":
    main()
