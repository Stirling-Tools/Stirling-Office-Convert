# Fidelity scorer: pixels, layout, text order/precision, pages, images, links, validity per kept output.
# Runs only inside fidelity.sh's sandbox; uses poppler, qpdf, Ghostscript and LibreOffice from the image.
import concurrent.futures, difflib, hashlib, html, json, os, re, shutil, signal, subprocess, sys, tempfile, time, zipfile
from collections import Counter
from pathlib import Path

MAX_PAGES = 20
GRID_X, GRID_Y = 40, 52
WORD = re.compile(r"[^\W_]{2,}")
TAG = re.compile(r"<[^>]*>")
OFFICE_SOURCES = {"doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf", "html", "htm", "txt", "csv"}
PAGED_ROUNDTRIP = {"docx", "pptx"}
TEXT_ONLY = {"html", "md", "txt", "epub", "xlsx", "csv"}


def sh(cmd, timeout=120, cwd=None):
    """Runs a tool in its own process group and kills the whole group on timeout."""
    p = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, cwd=cwd, start_new_session=True,
                         env={**os.environ, "HOME": os.environ.get("HOME", "/tmp")})
    try:
        out, err = p.communicate(timeout=timeout)
    except subprocess.TimeoutExpired:
        os.killpg(p.pid, signal.SIGKILL)
        p.communicate()
        raise RuntimeError(f"timeout: {cmd[0]}")
    return p.returncode, out, err


def soffice_pdf(src, outdir, profile):
    # LibreOffice will not load from the read-only mounts, so convert a plain-named copy.
    local = outdir / ("in." + src.suffix.lower().lstrip("."))
    shutil.copyfile(src, local)
    rc, _, err = sh(["soffice", f"-env:UserInstallation=file://{profile}", "--headless", "--norestore", "--nolockcheck",
                     "--nodefault", "--convert-to", "pdf", "--outdir", str(outdir), str(local)], timeout=180)
    local.unlink(missing_ok=True)
    pdf = outdir / "in.pdf"
    if not pdf.exists():
        raise RuntimeError(f"soffice failed rc={rc}: {err[-200:].decode(errors='replace')}")
    return pdf


def gs_pdf(src, out):
    rc, _, err = sh(["gs", "-q", "-dSAFER", "-dBATCH", "-dNOPAUSE", "-sDEVICE=pdfwrite", f"-sOutputFile={out}", str(src)], timeout=180)
    if rc != 0 or not out.exists():
        raise RuntimeError(f"gs failed: {err[-200:].decode(errors='replace')}")
    return out


def pages(pdf):
    rc, out, _ = sh(["pdfinfo", str(pdf)], timeout=60)
    m = re.search(rb"^Pages:\s+(\d+)", out, re.M)
    return int(m.group(1)) if m else None


def render(pdf, prefix):
    sh(["pdftoppm", "-gray", "-scale-to", "300", "-f", "1", "-l", str(MAX_PAGES), str(pdf), str(prefix)], timeout=180)
    files = sorted(prefix.parent.glob(prefix.name + "-*.pgm"), key=lambda p: int(p.stem.rsplit("-", 1)[1]))
    return [ink_map(f.read_bytes()) for f in files]


def ink_map(data):
    """Reads a binary PGM and returns a blurred GRID_Y x GRID_X map of mean darkness (robust to anti-aliasing)."""
    tokens, pos = [], 0
    while len(tokens) < 4:
        while data[pos:pos + 1].isspace():
            pos += 1
        if data[pos:pos + 1] == b"#":
            pos = data.index(b"\n", pos) + 1
            continue
        end = pos
        while not data[end:end + 1].isspace():
            end += 1
        tokens.append(data[pos:end]); pos = end
    w, h = int(tokens[1]), int(tokens[2])
    return grid(w, h, data[pos + 1:pos + 1 + w * h])


def grid(w, h, px):
    ink = [[0.0] * GRID_X for _ in range(GRID_Y)]
    cnt = [[0] * GRID_X for _ in range(GRID_Y)]
    for y in range(h):
        gy = y * GRID_Y // h
        row, irow, crow = px[y * w:(y + 1) * w], ink[gy], cnt[gy]
        for x in range(w):
            gx = x * GRID_X // w
            crow[gx] += 1
            irow[gx] += (255 - row[x]) / 255
    dens = [[ink[y][x] / cnt[y][x] if cnt[y][x] else 0.0 for x in range(GRID_X)] for y in range(GRID_Y)]
    return [[sum(dens[j][i] for j in range(max(0, y - 1), min(GRID_Y, y + 2)) for i in range(max(0, x - 1), min(GRID_X, x + 2))) / 9
             for x in range(GRID_X)] for y in range(GRID_Y)]


def visual(a_maps, b_maps, a_pages, b_pages):
    """Weighted Jaccard of ink per aligned page; missing pages score 0."""
    n = min(max(a_pages or 0, b_pages or 0), MAX_PAGES)
    if n == 0:
        return None, None, None
    sims, mins, sa, sb = [], 0.0, 0.0, 0.0
    for i in range(min(len(a_maps), len(b_maps))):
        a, b = a_maps[i], b_maps[i]
        lo = sum(min(x, y) for ra, rb in zip(a, b) for x, y in zip(ra, rb))
        hi = sum(max(x, y) for ra, rb in zip(a, b) for x, y in zip(ra, rb))
        sims.append(1.0 if hi < 1e-6 else lo / hi)
        mins += lo; sa += sum(map(sum, a)); sb += sum(map(sum, b))
    return (round(sum(sims) / n, 4), None if sa < 1e-6 else round(mins / sa, 4), None if sb < 1e-6 else round(mins / sb, 4))


def word_boxes(pdf, d):
    out = d / (pdf.stem + "-bbox.html")
    sh(["pdftotext", "-bbox", "-f", "1", "-l", str(MAX_PAGES), str(pdf), str(out)], timeout=180)
    if not out.exists():
        return []
    # pdftotext gives word boxes in the rotated (displayed) frame but page sizes unrotated, so swap for 90/270.
    rc, info, _ = sh(["pdfinfo", "-f", "1", "-l", str(MAX_PAGES), str(pdf)], timeout=60)
    rot = {int(n): int(r) for n, r in re.findall(rb"Page\s+(\d+) rot:\s+(\d+)", info)}
    result = []
    for i, page in enumerate(re.finditer(r'<page width="([\d.]+)" height="([\d.]+)">(.*?)</page>', out.read_text(errors="replace"), re.S)):
        w, h = float(page.group(1)) or 1, float(page.group(2)) or 1
        if rot.get(i + 1, 0) % 180 == 90:
            w, h = h, w
        words = []
        for m in re.finditer(r'<word xMin="([\d.]+)" yMin="([\d.]+)" xMax="([\d.]+)" yMax="([\d.]+)">(.*?)</word>', page.group(3)):
            x0, y0, x1, y1 = map(float, m.group(1, 2, 3, 4))
            for t in WORD.findall(html.unescape(m.group(5)).lower()):
                words.append((t, (x0 + x1) / 2 / w, (y0 + y1) / 2 / h))
        result.append(words[:3000])
    return result


def layout(a_pages, b_pages, n_a, n_b, tol=0.03):
    """Share of source words found on the same page within tol of their position (page-normalised)."""
    total = placed = 0
    for i, src in enumerate(a_pages):
        total += len(src)
        if i >= len(b_pages):
            continue
        pool = {}
        for t, x, y in b_pages[i]:
            pool.setdefault(t, []).append([x, y, False])
        for t, x, y in src:
            best, bd = None, tol
            for c in pool.get(t, ()):
                if not c[2]:
                    dd = ((c[0] - x) ** 2 + (c[1] - y) ** 2) ** 0.5
                    if dd <= bd:
                        best, bd = c, dd
            if best:
                best[2] = True; placed += 1
    return None if total < 20 else round(placed / total, 4)


def pdf_text(pdf):
    rc, out, _ = sh(["pdftotext", "-l", "300", "-enc", "UTF-8", str(pdf), "-"], timeout=180)
    return out.decode("utf-8", "replace")


def markup_text(s):
    s = re.sub(r"(?is)<(script|style)[^>]*>.*?</\1>", " ", s)
    return html.unescape(TAG.sub(" ", s))


ZIP_PARTS = {
    "docx": re.compile(r"word/(document|footnotes|endnotes|header\d*|footer\d*)\.xml"),
    "pptx": re.compile(r"ppt/slides/slide\d+\.xml"),
    "xlsx": re.compile(r"xl/sharedStrings\.xml|xl/worksheets/sheet\d+\.xml"),
    "epub": re.compile(r".*\.(xhtml|html|htm)"),
}


def output_text(path, conv, pdf=None):
    if pdf is not None:
        return pdf_text(pdf)
    if conv in ("docx", "pptx"):
        # Only real text runs (w:t / a:t), joined within a paragraph; skips mc:Fallback copies and XML values such as offsets.
        run, para = (r"<w:t(?:\s[^>]*)?>([^<]*)</w:t>", "</w:p>") if conv == "docx" else (r"<a:t(?:\s[^>]*)?>([^<]*)</a:t>", "</a:p>")
        with zipfile.ZipFile(path) as z:
            xml = " ".join(re.sub(r"(?s)<mc:Fallback>.*?</mc:Fallback>", " ", z.read(n).decode("utf-8", "replace"))
                           for n in z.namelist() if ZIP_PARTS[conv].fullmatch(n))
        return html.unescape(" ".join("".join(re.findall(run, p)) for p in xml.split(para)))
    if conv in ZIP_PARTS:
        with zipfile.ZipFile(path) as z:
            return " ".join(markup_text(z.read(n).decode("utf-8", "replace")) for n in z.namelist() if ZIP_PARTS[conv].fullmatch(n))
    raw = path.read_text("utf-8", errors="replace")
    if conv == "md":
        raw = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", raw)
        return markup_text(raw)
    return markup_text(raw) if conv in ("html", "svg") else raw


def words(text, cap=200_000):
    return [m.group().lower() for _, m in zip(range(cap), WORD.finditer(text))]


def text_scores(src, out):
    a, b = words(src), words(out)
    if len(a) < 20:
        return None, None, None
    ca, cb = Counter(a), Counter(b)
    common = sum((ca & cb).values())
    sa, sb = a[:3000], b[:6000]
    order = sum(m.size for m in difflib.SequenceMatcher(None, sa, sb, autojunk=False).get_matching_blocks()) / len(sa)
    return round(common / len(a), 4), (round(common / len(b), 4) if b else 0.0), round(order, 4)


IMG_PDF = re.compile(rb"/Subtype\s*/Image\b")
URI_PDF = re.compile(rb"/URI\s*\(([^)]*)\)")
HREF = re.compile(r"""\b(?:xlink:)?href\s*=\s*["']([^"']+)["']""", re.I)
MD_LINK = re.compile(r"\]\(\s*<?([^)\s>]+)>?(?:\s+\"[^\"]*\")?\s*\)|<((?:https?://|mailto:)[^>\s]+)>", re.I)


def norm_links(urls):
    """Keeps http(s) and mailto targets; mailto compared case-insensitively, trailing slash and punctuation ignored."""
    out = set()
    for u in urls:
        u = html.unescape(u).strip().rstrip("/.,;")
        if u.lower().startswith(("http://", "https://", "mailto:")):
            out.add(u.lower() if u.lower().startswith("mailto:") else u)
    return out


def pdf_objects(pdf, d):
    flat = d / (pdf.stem + "-flat.pdf")
    rc, _, _ = sh(["qpdf", "--object-streams=disable", "--stream-data=preserve", str(pdf), str(flat)], timeout=180)
    data = flat.read_bytes() if flat.exists() else pdf.read_bytes()
    links = norm_links(u.decode("latin-1").replace("\\(", "(").replace("\\)", ")") for u in URI_PDF.findall(data))
    return len(IMG_PDF.findall(data)), links


def output_objects(path, conv, d):
    """Image count and hyperlink targets (not namespace or schema URLs) of an output."""
    if conv == "pdf" or conv.startswith("pdfa-"):
        return pdf_objects(path, d)
    if conv in ("docx", "pptx", "xlsx", "epub"):
        with zipfile.ZipFile(path) as z:
            names = z.namelist()
            imgs = sum(1 for n in names if re.search(r"(^|/)media/|\.(png|jpe?g|gif|bmp|tiff?|emf|wmf|svg)$", n, re.I) and not n.endswith("/"))
            targets = []
            for n in names:
                if n.endswith(".rels"):
                    for rel in re.findall(r"<Relationship\b[^>]*>", z.read(n).decode("utf-8", "replace")):
                        t = re.search(r'\bTarget="([^"]*)"', rel)
                        if t and 'TargetMode="External"' in rel:
                            targets.append(t.group(1))
                elif n.endswith((".xhtml", ".html", ".htm")):
                    targets += HREF.findall(z.read(n).decode("utf-8", "replace"))
            return imgs, norm_links(targets)
    if conv == "svg":
        text = " ".join(p.read_text("utf-8", "replace") for p in path.glob("*.svg"))
        return len(re.findall(r"<image\b", text)), norm_links(HREF.findall(text))
    text = path.read_text("utf-8", errors="replace")
    if conv == "md":
        return len(re.findall(r"!\[[^\]]*\]\(", text)), norm_links(a or b for a, b in MD_LINK.findall(text))
    return len(re.findall(r"<img\b", text, re.I)), norm_links(HREF.findall(text))


def recompute_text(out_file, shard, corpora):
    """Re-derives docx/pptx text scores from the files (no rendering) after the run-text extraction fix."""
    rows = [json.loads(l) for l in Path(out_file).read_text().splitlines() if l.strip()]
    changed = 0
    for r in rows:
        if r.get("error") or r["conversion"] not in ("docx", "pptx"):
            continue
        try:
            src = corpora[r["corpus"]] / r["file"]
            out = shard / "keep" / r["corpus"] / (r["file"] + "." + r["conversion"])
            r["recall"], r["precision"], r["order"] = text_scores(pdf_text(src), output_text(out, r["conversion"]))
            changed += 1
        except Exception as e:
            print(f"recompute failed {r['file']}: {e}", flush=True)
    Path(out_file).write_text("".join(json.dumps(r) + "\n" for r in rows))
    print(f"recomputed text for {changed} docx/pptx rows", flush=True)


def recompute_links(out_file, shard, corpora):
    """Re-derives images/links for existing rows (no rendering); rows compared against LibreOffice/Ghostscript renders keep theirs."""
    rows = [json.loads(l) for l in Path(out_file).read_text().splitlines() if l.strip()]
    changed = 0
    for r in rows:
        if r.get("error") or not str(r.get("kind", "")) in ("direct", "roundtrip", "text"):
            continue
        d = Path(tempfile.mkdtemp())
        try:
            src = corpora[r["corpus"]] / r["file"]
            out = shard / "keep" / r["corpus"] / (r["file"] + "." + r["conversion"])
            imgs_in, links_in = pdf_objects(src, d)
            imgs_out, links_out = output_objects(out, r["conversion"], d)
            if r["conversion"] in ("txt", "csv", "xlsx"):
                imgs_in, links_in = 0, set()
            r.update(imagesIn=imgs_in, imagesOut=imgs_out, images=ratio(imgs_out, imgs_in),
                     linksIn=len(links_in), linksOut=len(links_out), links=ratio(len(links_in & links_out), len(links_in)))
            changed += 1
        except Exception as e:
            print(f"recompute failed {r['file']}: {e}", flush=True)
        finally:
            shutil.rmtree(d, ignore_errors=True)
    Path(out_file).write_text("".join(json.dumps(r) + "\n" for r in rows))  # only this file is writable in the sandbox
    print(f"recomputed images/links for {changed} rows", flush=True)


def ratio(got, want):
    return None if not want else round(min(got, want) / want, 4)


UNITS = {"px": 1, "pt": 4 / 3, "pc": 16, "mm": 96 / 25.4, "cm": 96 / 2.54, "in": 96, "": 1}


def svg_size(f):
    """CSS pixel size of an SVG from its root width/height, falling back to the viewBox."""
    head = f.read_bytes()[:4096].decode("utf-8", "replace")
    root = re.search(r"<svg\b[^>]*>", head, re.S)
    attrs = dict(re.findall(r'([\w:-]+)="([^"]*)"', root.group(0))) if root else {}
    def length(v):
        m = re.fullmatch(r"\s*([\d.]+)\s*(px|pt|pc|mm|cm|in)?\s*", v or "")
        return float(m.group(1)) * UNITS[m.group(2) or ""] if m else None
    w, h = length(attrs.get("width")), length(attrs.get("height"))
    if not (w and h) and attrs.get("viewBox"):
        w, h = map(float, attrs["viewBox"].split()[2:4])
    return w or 816, h or 1056


def svg_pages(svg_dir):
    return sorted(svg_dir.glob("*.svg"), key=lambda p: int(p.stem.rsplit("-", 1)[1]) if "-" in p.stem else 1)


def svg_jobs(keep, out):
    """Lists SVG pages for svg_chromium.sh: relative path, CSS width, height, and scale to a 300 px long side."""
    lines = []
    for d in sorted(keep.glob("**/*.svg")):
        if d.is_dir():
            for f in svg_pages(d)[:MAX_PAGES]:
                w, h = svg_size(f)
                lines.append(f"{f.relative_to(keep)}\t{round(w)}\t{round(h)}\t{300 / max(w, h):.5f}")
    Path(out).write_text("\n".join(lines) + "\n")
    print(f"{len(lines)} SVG pages listed")


class Cdp:
    """Minimal DevTools-protocol client over a stdlib WebSocket (client frames masked, no extensions)."""

    def __init__(self, ws_url, timeout=60):
        import base64, socket, urllib.parse
        u = urllib.parse.urlparse(ws_url)
        self.sock = socket.create_connection((u.hostname, u.port), timeout=timeout)
        key = base64.b64encode(os.urandom(16)).decode()
        self.sock.sendall((f"GET {u.path} HTTP/1.1\r\nHost: {u.hostname}:{u.port}\r\nUpgrade: websocket\r\n"
                           f"Connection: Upgrade\r\nSec-WebSocket-Key: {key}\r\nSec-WebSocket-Version: 13\r\n\r\n").encode())
        head = b""
        while b"\r\n\r\n" not in head:
            head += self.sock.recv(1)
        if b" 101 " not in head.split(b"\r\n", 1)[0]:
            raise RuntimeError("websocket upgrade refused")
        self.next_id = 0

    def _read(self, n):
        buf = b""
        while len(buf) < n:
            chunk = self.sock.recv(n - len(buf))
            if not chunk:
                raise RuntimeError("devtools connection closed")
            buf += chunk
        return buf

    def _recv(self):
        data = b""
        while True:
            b0, b1 = self._read(2)
            n = b1 & 0x7F
            if n == 126:
                n = int.from_bytes(self._read(2), "big")
            elif n == 127:
                n = int.from_bytes(self._read(8), "big")
            payload = self._read(n)
            if b0 & 0x0F == 8:
                raise RuntimeError("devtools closed the socket")
            if b0 & 0x0F in (0, 1, 2):
                data += payload
                if b0 & 0x80:
                    return json.loads(data)

    def call(self, method, wait_event=None, **params):
        self.next_id += 1
        msg = json.dumps({"id": self.next_id, "method": method, "params": params}).encode()
        n = len(msg)
        head = bytes([0x81]) + (bytes([0x80 | n]) if n < 126 else bytes([0x80 | 126]) + n.to_bytes(2, "big") if n < 65536
                                 else bytes([0x80 | 127]) + n.to_bytes(8, "big"))
        mask = os.urandom(4)
        self.sock.sendall(head + mask + bytes(b ^ mask[i % 4] for i, b in enumerate(msg)))
        result, seen = None, wait_event is None
        while result is None or not seen:
            m = self._recv()
            if m.get("id") == self.next_id:
                if "error" in m:
                    raise RuntimeError(f"{method}: {m['error']}")
                result = m.get("result", {})
            elif m.get("method") == wait_event:
                seen = True
        return result


def cdp_render(jobs, keep_url_root, out_dir, port=9222):
    """Screenshots each SVG page listed in jobs.tsv through Chromium's DevTools port."""
    import base64, urllib.request
    for _ in range(30):
        try:
            urllib.request.urlopen(f"http://127.0.0.1:{port}/json/version", timeout=5).read()
            break
        except OSError:
            time.sleep(1)
    req = urllib.request.Request(f"http://127.0.0.1:{port}/json/new?about:blank", method="PUT")
    target = json.loads(urllib.request.urlopen(req, timeout=30).read())
    cdp = Cdp(target["webSocketDebuggerUrl"])
    cdp.call("Page.enable")
    done = failed = 0
    for line in Path(jobs).read_text().splitlines():
        if not line.strip():
            continue
        rel, w, h, dsf = line.split("\t")
        png = Path(out_dir) / (rel + ".png")
        if png.exists() and png.stat().st_size:
            continue
        png.parent.mkdir(parents=True, exist_ok=True)
        try:
            cdp.call("Emulation.setDeviceMetricsOverride", width=int(w), height=int(h), deviceScaleFactor=float(dsf), mobile=False)
            cdp.call("Page.navigate", wait_event="Page.loadEventFired", url=f"{keep_url_root}/{rel}")
            shot = cdp.call("Page.captureScreenshot", format="png", captureBeyondViewport=False)
            png.write_bytes(base64.b64decode(shot["data"]))
            done += 1
        except Exception as e:
            failed += 1
            print(f"failed {rel}: {e}", flush=True)
            if isinstance(e, (OSError, RuntimeError)) and "closed" in str(e):
                raise
    print(f"rendered {done} SVG pages, {failed} failed", flush=True)


def chromium_maps(svg_dir, png_root, keep_root):
    """Ink maps from Chromium screenshots made by svg_chromium.sh, or None if any page is missing."""
    pages = svg_pages(svg_dir)
    maps = []
    for f in pages[:MAX_PAGES]:
        png = png_root / (str(f.relative_to(keep_root)) + ".png")
        if not png.exists():
            return None
        pgm = Path(tempfile.mkdtemp()) / "p.pgm"
        rc, _, err = sh(["magick", str(png), "-background", "white", "-flatten", "-colorspace", "Gray", "-resize", "300x300", "-depth", "8", str(pgm)], timeout=60)
        if rc != 0:
            raise RuntimeError(f"magick failed: {err[-120:]!r}")
        maps.append(ink_map(pgm.read_bytes()))
        shutil.rmtree(pgm.parent, ignore_errors=True)
    return maps, len(pages)


def svg_maps(svg_dir):
    """Renders each SVG page with librsvg + cairo (ctypes) and returns ink maps."""
    import ctypes as C
    rsvg, cairo = C.CDLL("librsvg-2.so.2"), C.CDLL("libcairo.so.2")
    class Dim(C.Structure):
        _fields_ = [("width", C.c_int), ("height", C.c_int), ("em", C.c_double), ("ex", C.c_double)]
    class Rect(C.Structure):
        _fields_ = [("x", C.c_double), ("y", C.c_double), ("width", C.c_double), ("height", C.c_double)]
    rsvg.rsvg_handle_new_from_file.restype = C.c_void_p
    rsvg.rsvg_handle_new_from_file.argtypes = [C.c_char_p, C.POINTER(C.c_void_p)]
    rsvg.rsvg_handle_get_dimensions.argtypes = [C.c_void_p, C.POINTER(Dim)]
    rsvg.rsvg_handle_render_document.argtypes = [C.c_void_p, C.c_void_p, C.POINTER(Rect), C.POINTER(C.c_void_p)]
    cairo.cairo_image_surface_create.restype = C.c_void_p
    cairo.cairo_create.restype = C.c_void_p
    cairo.cairo_create.argtypes = [C.c_void_p]
    cairo.cairo_set_source_rgb.argtypes = [C.c_void_p, C.c_double, C.c_double, C.c_double]
    for f in ("cairo_paint", "cairo_destroy"):
        getattr(cairo, f).argtypes = [C.c_void_p]
    for f in ("cairo_surface_flush", "cairo_surface_destroy", "cairo_image_surface_get_stride"):
        getattr(cairo, f).argtypes = [C.c_void_p]
    cairo.cairo_image_surface_get_data.restype = C.POINTER(C.c_ubyte)
    cairo.cairo_image_surface_get_data.argtypes = [C.c_void_p]
    files = sorted(svg_dir.glob("*.svg"), key=lambda p: int(p.stem.rsplit("-", 1)[1]) if "-" in p.stem else 1)
    maps = []
    for f in files[:MAX_PAGES]:
        err = C.c_void_p()
        h = rsvg.rsvg_handle_new_from_file(str(f).encode(), C.byref(err))
        if not h:
            raise RuntimeError(f"librsvg could not load {f.name}")
        dim = Dim(); rsvg.rsvg_handle_get_dimensions(h, C.byref(dim))
        scale = 300 / max(dim.width, dim.height, 1)
        w, hh = max(1, round(dim.width * scale)), max(1, round(dim.height * scale))
        surf = cairo.cairo_image_surface_create(0, w, hh)
        cr = cairo.cairo_create(surf)
        cairo.cairo_set_source_rgb(cr, 1.0, 1.0, 1.0); cairo.cairo_paint(cr)
        rsvg.rsvg_handle_render_document(h, cr, C.byref(Rect(0, 0, w, hh)), C.byref(err))
        cairo.cairo_surface_flush(surf)
        stride, data = cairo.cairo_image_surface_get_stride(surf), cairo.cairo_image_surface_get_data(surf)
        raw = C.string_at(data, stride * hh)
        gray = bytearray(w * hh)
        for y in range(hh):
            row = raw[y * stride:y * stride + 4 * w]
            gray[y * w:(y + 1) * w] = bytes((row[i + 2] * 299 + row[i + 1] * 587 + row[i] * 114) // 1000 for i in range(0, 4 * w, 4))
        maps.append(grid(w, hh, gray))
        cairo.cairo_destroy(cr); cairo.cairo_surface_destroy(surf)
    return maps, len(files)


def score(job):
    src, out, conv, key, workdir = job
    t0 = time.time()
    d = Path(tempfile.mkdtemp(dir=workdir))
    profile = Path(workdir) / f"lo-{os.getpid()}"
    row = {"corpus": key[0], "conversion": conv, "file": key[2]}
    try:
        ext = src.suffix.lower().lstrip(".")
        if ext == "pdf":
            ref, row["kind"] = src, "direct" if conv.startswith("pdfa-") or conv == "svg" else ("roundtrip" if conv in PAGED_ROUNDTRIP else "text")
        elif ext == "ps":
            ref, row["kind"] = gs_pdf(src, d / "ref.pdf"), "reference-gs"
        elif ext in OFFICE_SOURCES:
            (d / "ref").mkdir()
            ref, row["kind"] = soffice_pdf(src, d / "ref", profile), "reference-lo"
        else:
            raise RuntimeError(f"no reference for .{ext}")
        out_pdf, out_pages = None, None
        if conv == "pdf" or conv.startswith("pdfa-"):
            out_pdf = out
        elif conv in PAGED_ROUNDTRIP:
            (d / "rt").mkdir()
            out_pdf = soffice_pdf(out, d / "rt", profile)
        if conv in ("docx", "pptx", "xlsx", "epub"):
            with zipfile.ZipFile(out) as z:
                row["valid"] = z.testzip() is None
        elif out_pdf is not None and conv != "svg":
            rc, _, _ = sh(["qpdf", "--check", str(out_pdf)], timeout=180)
            row["valid"] = rc in (0, 3)
        row["pagesIn"] = pages(ref)
        if conv == "svg":
            keep_root = out.parents[len(Path(key[2]).parts)]  # <shard>/keep
            chromium = chromium_maps(out, keep_root.parent / "svgpng", keep_root)
            if chromium:
                (maps, row["pagesOut"]), row["renderer"] = chromium, "chromium (svg_chromium.sh)"
            else:
                maps, row["pagesOut"] = svg_maps(out)
            row["pages"] = ratio(min(row["pagesIn"] or 0, row["pagesOut"]), max(row["pagesIn"] or 0, row["pagesOut"]))
            row["visual"], row["inkRecall"], row["inkPrecision"] = visual(render(ref, d / "a"), maps, row["pagesIn"], row["pagesOut"])
            row.setdefault("renderer", "librsvg-2.50 (fallback; run svg_chromium.sh first)")
        if out_pdf is not None:
            row["pagesOut"] = out_pages or pages(out_pdf)
            row["pages"] = ratio(min(row["pagesIn"] or 0, row["pagesOut"] or 0), max(row["pagesIn"] or 0, row["pagesOut"] or 0))
            row["visual"], row["inkRecall"], row["inkPrecision"] = visual(render(ref, d / "a"), render(out_pdf, d / "b"), row["pagesIn"], row["pagesOut"])
            row["layout"] = layout(word_boxes(ref, d), word_boxes(out_pdf, d), row["pagesIn"], row["pagesOut"])
        if conv != "svg":
            # Source text straight from the source where it can be read without another converter.
            if ext in ("txt", "csv"):
                src_text, row["textRef"] = src.read_text("utf-8", errors="replace"), "source"
            elif ext in ("html", "htm"):
                src_text, row["textRef"] = markup_text(src.read_text("utf-8", errors="replace")), "source"
            else:
                src_text = pdf_text(ref)
                row["textRef"] = {"pdf": "source", "ps": "ghostscript"}.get(ext, "libreoffice")
            row["recall"], row["precision"], row["order"] = text_scores(src_text, output_text(out, conv, out_pdf if conv == "pdf" or conv.startswith("pdfa-") else None))
        imgs_in, links_in = pdf_objects(ref, d)
        imgs_out, links_out = output_objects(out, conv, d)
        if conv in ("txt", "csv", "xlsx"):  # formats that do not carry pictures or links
            imgs_in, links_in = 0, set()
        row.update(imagesIn=imgs_in, imagesOut=imgs_out, images=ratio(imgs_out, imgs_in),
                   linksIn=len(links_in), linksOut=len(links_out), links=ratio(len(links_in & links_out), len(links_in)))
    except Exception as e:
        row["error"] = f"{type(e).__name__}: {str(e)[:200]}"
    finally:
        shutil.rmtree(d, ignore_errors=True)
    row["ms"] = int((time.time() - t0) * 1000)
    return row


def selftest(workdir):
    """Synthetic checks with expected ranges per metric; exits non-zero if any fails."""
    d = Path(tempfile.mkdtemp(dir=workdir)); profile = d / "lo"
    def doc(name, seed, per_line, lines):
        text = [" ".join(f"w{seed}x{(i * 7 + j) % 997}" for j in range(per_line)) for i in range(lines)]
        p = d / f"{name}.txt"; p.write_text(chr(10).join(text)); (d / name).mkdir()
        return soffice_pdf(p, d / name, profile)
    a = doc("a", 1, 9, 220)
    same_layout = doc("b", 2, 9, 220)
    other_layout = doc("c", 3, 2, 70)
    drop, rev, blank = d / "drop.pdf", d / "rev.pdf", d / "blank.pdf"
    sh(["qpdf", str(a), "--pages", str(a), "1,3-z", "--", str(drop)])
    sh(["qpdf", str(a), "--pages", str(a), "z-1", "--", str(rev)])
    n = pages(a)
    ps = d / "blank.ps"; ps.write_text("%!PS" + chr(10) + ("showpage" + chr(10)) * n)
    gs_pdf(ps, blank)
    cases = {
        "identical": (a, {"visual": (0.99, 1), "layout": (0.99, 1), "recall": (0.99, 1), "order": (0.99, 1)}),
        "same layout, other words": (same_layout, {"visual": (0.7, 1), "layout": (0, 0.05), "recall": (0, 0.05)}),
        "other layout": (other_layout, {"visual": (0, 0.6), "layout": (0, 0.05), "recall": (0, 0.05)}),
        "dropped page": (drop, {"visual": (0, 1 - 0.9 / n), "layout": (0, 1 - 0.9 / n), "precision": (0.99, 1)}),
        # uniform text pages look alike as ink, so reordering must show in layout and order
        "reversed pages": (rev, {"layout": (0, 0.6), "recall": (0.99, 1), "order": (0, 0.6)}),
        "blank": (blank, {"visual": (0, 0.05), "layout": (0, 0.05), "recall": (0, 0.05)}),
    }
    ok = True
    print(f"reference pages: {n}")
    for i, (name, (other, want)) in enumerate(cases.items()):
        got = {"visual": visual(render(a, d / f"ra{i}"), render(other, d / f"rb{i}"), n, pages(other))[0],
               "layout": layout(word_boxes(a, d), word_boxes(other, d), n, pages(other))}
        got["recall"], got["precision"], got["order"] = text_scores(pdf_text(a), pdf_text(other))
        bad = [k for k, (lo, hi) in want.items() if got[k] is None or not lo <= got[k] <= hi]
        ok &= not bad
        print(f"{name:26s} " + " ".join(f"{k}={v}" for k, v in got.items()) + ("  PASS" if not bad else f"  FAIL {bad}"))
    shutil.rmtree(d, ignore_errors=True)
    return ok


def main():
    opts = dict(a[2:].split("=", 1) if "=" in a else (a[2:], "1") for a in sys.argv[1:] if a.startswith("--"))
    workdir = Path(opts.get("tmp", "/tmp"))
    if "svg-jobs" in opts:
        svg_jobs(Path(opts["svg-jobs"]), opts["out"])
        if "cdp-render" in opts:
            cdp_render(opts["out"], opts["cdp-render"], Path(opts["out"]).parent)
        return
    if "selftest" in opts:
        sys.exit(0 if selftest(workdir) else 1)
    corpora = {}
    for line in Path(opts["corpora"]).read_text().splitlines()[1:]:
        f = line.split("\t")
        if len(f) >= 2:
            corpora[f[0]] = Path(opts["corpus-root"]) / f[1]
    shard, out = Path(opts["shard"]), Path(opts["out"])
    if "recompute-text" in opts:
        return recompute_text(out, shard, corpora)
    if "recompute-links" in opts:
        return recompute_links(out, shard, corpora)
    limit = int(opts.get("limit", "0"))
    done = set()
    if out.exists():
        for l in out.read_text().splitlines():
            if l.strip():
                r = json.loads(l); done.add((r["corpus"], r["conversion"], r["file"]))
    groups = {}
    for l in (shard / "files.jsonl").read_text().splitlines():
        r = json.loads(l)
        if r["status"] not in ("ok", "partial") or r["corpus"] not in corpora:
            continue
        kept = shard / "keep" / r["corpus"] / (r["file"] + "." + r["conversion"])
        if kept.exists():
            groups.setdefault((r["corpus"], r["conversion"]), []).append((r["file"], kept))
    jobs = []
    for (corpus, conv), items in sorted(groups.items()):
        items.sort(key=lambda it: hashlib.sha1(it[0].encode()).hexdigest())
        for f, kept in items[:limit] if limit > 0 else items:
            if (corpus, conv, f) not in done:
                jobs.append((corpora[corpus] / f, kept, conv, (corpus, conv, f), workdir))
    print(f"{len(jobs)} outputs to score, {len(done)} already done", flush=True)
    workers = int(opts.get("workers", "2"))
    with open(out, "a") as fh, concurrent.futures.ProcessPoolExecutor(workers) as pool:
        for i, row in enumerate(pool.map(score, jobs, chunksize=1)):
            fh.write(json.dumps(row) + "\n"); fh.flush()
            if i % 50 == 0:
                print(f"{i + 1}/{len(jobs)}", flush=True)


if __name__ == "__main__":
    main()
