import concurrent.futures, difflib, hashlib, html, json, os, re, shutil, signal, subprocess, sys, tempfile, time, zipfile
from collections import Counter
from pathlib import Path

SCORER_VERSION = "2026-12-08.1"
SVG_RENDER_VERSION = "2"  # bump to redo the cached Chromium renders in svgpng/
MAX_PAGES = 20
MAX_PAGE_WORDS = 50_000
LAYOUT_TOLERANCE_PT = 18.0
GRID_X, GRID_Y = 40, 52
UNSPACED = "\u0e00-\u0eff\u1000-\u109f\u1780-\u17ff\u3040-\u30ff\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff\U00020000-\U0002fa1f"
WORD = re.compile(f"(?=[^\\W_])[{UNSPACED}]|(?:(?![{UNSPACED}])[^\\W_]){{2,}}")
INVISIBLE = re.compile("[\u00ad\u200b-\u200d\u2060\ufeff]")
TAG = re.compile(r"<[^>]*>")
TEXT_SOURCES = {"txt", "text", "csv", "tsv", "html", "htm", "xhtml", "md", "markdown"}
XML_SOURCES = {"docx", "docm", "dotx", "pptx", "pptm", "ppsx", "xlsx", "xlsm", "odt", "ods", "odp"}


def sh(cmd, timeout=120, cwd=None):
    p = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.PIPE, cwd=cwd, start_new_session=True,
                         env={**os.environ, "HOME": os.environ.get("HOME", "/tmp"), "TMPDIR": "/tmp"})
    try:
        out, err = p.communicate(timeout=timeout)
    except subprocess.TimeoutExpired:
        os.killpg(p.pid, signal.SIGKILL)
        p.communicate()
        raise RuntimeError(f"timeout: {cmd[0]}")
    return p.returncode, out, err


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


def visual(a_maps, b_maps, a_pages, b_pages, pairs=None):
    if not a_pages or len(a_maps) < min(a_pages, MAX_PAGES) or not b_maps and b_pages:
        return None, None, None
    if pairs is not None:
        pairs = [(i, j) for i, j in pairs if i < len(a_maps) and j < len(b_maps)]
    if pairs is None or 2 * len(pairs) < min(len(a_maps), len(b_maps)):
        pairs = index_pairs(len(a_maps), len(b_maps))
    ink = lambda m: sum(map(sum, m))
    sa, sb = sum(ink(m) for m in a_maps), sum(ink(m) for m in b_maps)
    lo = sum(sum(min(x, y) for ra, rb in zip(a_maps[i], b_maps[j]) for x, y in zip(ra, rb)) for i, j in pairs)
    hi = sa + sb - lo
    if hi < 1e-6:
        return 1.0, None, None
    return round(lo / hi, 4), None if sa < 1e-6 else round(lo / sa, 4), None if sb < 1e-6 else round(lo / sb, 4)


def index_pairs(n_a, n_b):
    return [(i, i) for i in range(min(n_a, n_b))]


def page_similarity(a, b):
    if len(a) < 5 or len(b) < 5:
        return None
    ca, cb = Counter(t for t, _, _ in a), Counter(t for t, _, _ in b)
    return sum((ca & cb).values()) / sum((ca | cb).values())


def pair_pages(a_pages, b_pages, threshold=0.3):
    n, m = len(a_pages), len(b_pages)
    sims = [[page_similarity(a, b) for b in b_pages] for a in a_pages]
    if not any(s is not None for row in sims for s in row):
        return index_pairs(n, m)
    gain = [[(s if s is not None and s >= threshold else (threshold if s is None and i == j else 0.0)) for j, s in enumerate(row)]
            for i, row in enumerate(sims)]
    best = [[0.0] * (m + 1) for _ in range(n + 1)]
    for i in range(n - 1, -1, -1):
        for j in range(m - 1, -1, -1):
            take = best[i + 1][j + 1] + gain[i][j] if gain[i][j] > 0 else -1.0
            best[i][j] = max(take, best[i + 1][j], best[i][j + 1])
    pairs, i, j = [], 0, 0
    while i < n and j < m:
        if gain[i][j] > 0 and best[i][j] == best[i + 1][j + 1] + gain[i][j]:
            pairs.append((i, j)); i += 1; j += 1
        elif best[i][j] == best[i + 1][j]:
            i += 1
        else:
            j += 1
    return pairs


def word_boxes(pdf, d):
    out = d / (pdf.stem + "-bbox.html")
    sh(["pdftotext", "-bbox", "-f", "1", "-l", str(MAX_PAGES), str(pdf), str(out)], timeout=180)
    if not out.exists():
        return []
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
            for t in WORD.findall(INVISIBLE.sub("", html.unescape(m.group(5))).lower()):
                words.append((t, (x0 + x1) / 2, (y0 + y1) / 2))
        result.append(words[:MAX_PAGE_WORDS])
    return result


def page_shift(src, out):
    a, b = Counter(t for t, _, _ in src), Counter(t for t, _, _ in out)
    pos = {t: (x, y) for t, x, y in out if b[t] == 1}
    pairs = [(pos[t][0] - x, pos[t][1] - y) for t, x, y in src if a[t] == 1 and t in pos]
    if len(pairs) < 5:
        return 0.0, 0.0
    xs, ys = sorted(p[0] for p in pairs), sorted(p[1] for p in pairs)
    return xs[len(xs) // 2], ys[len(ys) // 2]


def layout(a_pages, b_pages, n_a, n_b, tol=LAYOUT_TOLERANCE_PT, pairs=None):
    total = sum(len(src) for src in a_pages)
    placed = 0
    for i, j in (pair_pages(a_pages, b_pages) if pairs is None else pairs):
        src, out = a_pages[i], b_pages[j]
        dx, dy = page_shift(src, out)
        pool = {}
        for t, x, y in out:
            pool.setdefault(t, []).append([x - dx, y - dy, False])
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


def unembedded_fonts(pdf):
    rc, out, _ = sh(["pdffonts", "-l", str(MAX_PAGES), str(pdf)], timeout=60)
    rows = out.decode("utf-8", "replace").splitlines()[2:]
    return any(len(r.split()) >= 5 and r.split()[-5] == "no" and "Type 3" not in r for r in rows)


def fonts_embedded(pdf):
    rc, out, _ = sh(["pdffonts", "-f", "1", "-l", str(MAX_PAGES), str(pdf)], timeout=60)
    rows = [r for r in out.decode("utf-8", "replace").splitlines()[2:] if len(r.split()) >= 5]
    if rc != 0 or not rows:
        return None
    return round(sum(r.split()[-5] == "yes" or "Type 3" in r for r in rows) / len(rows), 4)


def show_object(pdf, ref):
    rc, out, _ = sh(["qpdf", f"--show-object={ref}", str(pdf)], timeout=60)
    return out.decode("latin-1") if rc in (0, 3) else ""


def tagged(pdf):
    root = re.search(r"/Root\s+(\d+)\s+(\d+)\s+R", show_object(pdf, "trailer"))
    catalog = show_object(pdf, f"{root.group(1)},{root.group(2)}") if root else ""
    if not catalog:
        return None
    mark = re.search(r"/MarkInfo\s*(?:(<<.*?>>)|(\d+)\s+(\d+)\s+R)", catalog, re.S)
    if mark and mark.group(2):
        mark_info = show_object(pdf, f"{mark.group(2)},{mark.group(3)}")
    else:
        mark_info = mark.group(1) if mark else ""
    return bool(re.search(r"/StructTreeRoot\b", catalog)) and bool(re.search(r"/Marked\s+true\b", mark_info))


def pdf_measures(src, out, row):
    try:
        row["sourceBytes"] = src.stat().st_size
        row["outputBytes"] = sum(f.stat().st_size for f in out.rglob("*") if f.is_file()) if out.is_dir() else out.stat().st_size
        row["fontsEmbedded"] = fonts_embedded(out)
        row["tagged"] = tagged(out)
    except Exception as e:
        row["measureError"] = f"{type(e).__name__}: {str(e)[:200]}"


OUTCOMES = {"ok": "ok", "partial": "ok", "refused": "refused", "password": "refused", "unsupported": "refused",
            "crash": "failed", "invalid": "failed", "timeout": "timeout", "stuck": "timeout"}
PDF_IMPORT = {"txt", "html", "md", "epub"}


def outcome(status):
    return OUTCOMES.get(status)


def pdf_text(pdf):
    rc, out, _ = sh(["pdftotext", "-l", "300", "-enc", "UTF-8", str(pdf), "-"], timeout=180)
    return out.decode("utf-8", "replace")


def markup_text(s):
    s = re.sub(r"(?is)<(script|style|mc:Fallback)[^>]*>.*?</\1>", " ", s)
    return html.unescape(TAG.sub(" ", s))


EPUB_PART = re.compile(r".*\.(xhtml|html|htm)")
FALLBACK = re.compile(r"(?s)<mc:Fallback>.*?</mc:Fallback>")
WORD_TOKEN = re.compile(r"<w:r(?: [^>]*)?>|</w:r>|<w:pPr(?: [^>]*)?>|</w:pPr>|<w:vanish(?: [^>]*)?/>"
                        r"|<w:t(?: [^>]*)?>([^<]*)</w:t>|<w:(?:tab|br|cr)\b[^>]*/>|</w:p>")
SWITCHED_OFF = re.compile(r'w:val="(?:0|false|off)"')
SECTION = re.compile(r"(?s)<w:sectPr(?: [^>/]*)?>.*?</w:sectPr>")
HEADER_REF = re.compile(r"<w:(header|footer)Reference\b[^>]*>")
ALWAYS_PRINTED = re.compile(r"word/(document|footnotes|endnotes)\.xml")
HIDDEN_SLIDE = re.compile(r'<p:sld\b[^>]*\bshow="(?:0|false)"')
DRAWING_RUN = re.compile(r"<a:t(?:\s[^>]*)?>([^<]*)</a:t>")
SHARED_STRING = re.compile(r"(?s)<si/>|<si>.*?</si>")
PHONETIC = re.compile(r"(?s)<rPh\b.*?</rPh>")
STRING_PIECE = re.compile(r"<t(?: [^>]*)?>([^<]*)</t>")
ROW = re.compile(r"(?s)<row\b([^>/]*)(?:/>|>(.*?)</row>)")
CELL = re.compile(r"(?s)<c\b([^>/]*)(?:/>|>(.*?)</c>)")


def attribute(tag, name):
    m = re.search(rf'\b{name}="([^"]*)"', tag)
    return m.group(1) if m else None


def switched_on(xml, element):
    m = re.search(rf"<{element}(?: [^>]*)?/?>", xml)
    return bool(m) and not SWITCHED_OFF.search(m.group())


def read_part(z, name):
    return z.read(name).decode("utf-8", "replace") if name in z.namelist() else None


def relationships(rels, folder):
    targets = {}
    for rel in re.findall(r"<Relationship\b[^>]*>", rels):
        rid, target = attribute(rel, "Id"), attribute(rel, "Target")
        if rid and target and 'TargetMode="External"' not in rel:
            targets[rid] = target[1:] if target.startswith("/") else folder + target
    return targets


def word_part_text(xml):
    out, runs, hidden, paragraph_properties = [], [], 0, False
    for m in WORD_TOKEN.finditer(FALLBACK.sub("", xml)):
        token = m.group()
        if m.group(1) is not None:
            if not hidden:
                out.append(m.group(1))
        elif token.startswith("<w:r"):
            if not token.endswith("/>"):
                runs.append(False)
        elif token == "</w:r>":
            if runs and runs.pop():
                hidden -= 1
        elif token.startswith("<w:pPr"):
            paragraph_properties = True
        elif token == "</w:pPr>":
            paragraph_properties = False
        elif token.startswith("<w:vanish"):
            if not paragraph_properties and runs and not runs[-1] and not SWITCHED_OFF.search(token):
                runs[-1] = True
                hidden += 1
        else:
            out.append(" ")
    return html.unescape("".join(out))


def used_headers(z):
    document, rels = read_part(z, "word/document.xml"), read_part(z, "word/_rels/document.xml.rels")
    if document is None or rels is None:
        return set()
    targets = relationships(rels, "word/")
    even_and_odd = switched_on(read_part(z, "word/settings.xml") or "", "w:evenAndOddHeaders")
    used, current = set(), {}
    for section in SECTION.findall(document):
        for ref in HEADER_REF.finditer(section):
            current[(ref.group(1), attribute(ref.group(), "w:type"))] = attribute(ref.group(), "r:id")
        title_page = switched_on(section, "w:titlePg")
        for (_, kind), rid in current.items():
            if (kind == "default" or kind == "first" and title_page or kind == "even" and even_and_odd) and rid in targets:
                used.add(targets[rid])
    return used


def word_text(z):
    used = used_headers(z)
    return " ".join(word_part_text(z.read(n).decode("utf-8", "replace")) for n in sorted(z.namelist())
                    if ALWAYS_PRINTED.fullmatch(n) or n in used)


def slides_text(z):
    out = []
    for n in sorted(z.namelist()):
        if re.fullmatch(r"ppt/slides/slide\d+\.xml", n):
            xml = z.read(n).decode("utf-8", "replace")
            if not HIDDEN_SLIDE.search(xml):
                out += ["".join(DRAWING_RUN.findall(p)) for p in FALLBACK.sub(" ", xml).split("</a:p>")]
    return html.unescape(" ".join(out))


def string_item(xml):
    return html.unescape("".join(STRING_PIECE.findall(PHONETIC.sub("", xml))))


def column_of(reference):
    column = 0
    for ch in reference:
        if not ch.isalpha():
            break
        column = column * 26 + ord(ch.upper()) - 64
    return column


def visible_sheets(z):
    names = z.namelist()
    workbook, rels = read_part(z, "xl/workbook.xml"), read_part(z, "xl/_rels/workbook.xml.rels")
    if workbook is None or rels is None:
        return sorted(n for n in names if re.fullmatch(r"xl/worksheets/sheet\d+\.xml", n))
    targets = relationships(rels, "xl/")
    sheets = []
    for sheet in re.findall(r"<sheet\b[^>]*>", workbook):
        rid = re.search(r'\b\w+:id="([^"]*)"', sheet)
        if attribute(sheet, "state") in (None, "visible") and rid and targets.get(rid.group(1)) in names:
            sheets.append(targets[rid.group(1)])
    return sheets


def sheets_text(z, values):
    shared = [string_item(m) for m in SHARED_STRING.findall(read_part(z, "xl/sharedStrings.xml") or "")]
    out, referenced = [], set()
    for name in visible_sheets(z):
        xml = z.read(name).decode("utf-8", "replace")
        hidden_columns = [(int(attribute(c, "min")), int(attribute(c, "max"))) for c in re.findall(r"<col\b[^>]*>", xml)
                          if attribute(c, "hidden") in ("1", "true") and attribute(c, "min") and attribute(c, "max")]
        for row_attributes, cells in ROW.findall(xml):
            if attribute(row_attributes, "hidden") in ("1", "true"):
                continue
            for cell_attributes, content in CELL.findall(cells):
                at = column_of(attribute(cell_attributes, "r") or "")
                if not content or any(lo <= at <= hi for lo, hi in hidden_columns):
                    continue
                kind, value = attribute(cell_attributes, "t"), re.search(r"<v>([^<]*)</v>", content)
                if kind == "s":
                    if value and re.fullmatch(r"\d{1,9}", value.group(1).strip()):
                        referenced.add(int(value.group(1)))
                elif kind == "inlineStr":
                    out += [string_item(inline) for inline in re.findall(r"(?s)<is>(.*?)</is>", content)]
                elif values and value:
                    out.append(html.unescape(value.group(1)))
    return " ".join(out + [shared[i] for i in sorted(referenced) if i < len(shared)])


def office_text(z, kind, values=False):
    if kind == "docx":
        return word_text(z)
    if kind == "pptx":
        return slides_text(z)
    return sheets_text(z, values)


def decoded(path):
    data = path.read_bytes()
    try:
        return data.decode("utf-8")
    except UnicodeDecodeError:
        return data.decode("cp1252", "replace")


def output_text(path, conv, pdf=None):
    if pdf is not None:
        return pdf_text(pdf)
    if conv in ("docx", "pptx", "xlsx"):
        with zipfile.ZipFile(path) as z:
            return office_text(z, conv, values=True)
    if conv == "epub":
        with zipfile.ZipFile(path) as z:
            return " ".join(markup_text(z.read(n).decode("utf-8", "replace")) for n in z.namelist() if EPUB_PART.fullmatch(n))
    raw = decoded(path)
    if conv == "md":
        raw = re.sub(r"!?\[([^\]]*)\]\([^)]*\)", r"\1", raw)
        return markup_text(raw)
    return markup_text(raw) if conv in ("html", "svg") else raw


def source_text(src, ext):
    if ext in ("txt", "text", "csv", "tsv"):
        return decoded(src)
    if ext in ("html", "htm", "xhtml"):
        return markup_text(decoded(src))
    if ext in ("md", "markdown"):
        return output_text(src, "md")
    if ext in XML_SOURCES:
        with zipfile.ZipFile(src) as z:
            if ext.startswith("doc"):
                return office_text(z, "docx")
            if ext.startswith("pp"):
                return office_text(z, "pptx")
            if ext.startswith("xls"):
                return office_text(z, "xlsx")
            if "content.xml" in z.namelist():
                return markup_text(re.sub(r"(?s)<office:(meta|settings|styles)>.*?</office:\1>", " ",
                                          z.read("content.xml").decode("utf-8", "replace")))
    return None


def words(text, cap=200_000):
    return [m.group().lower() for _, m in zip(range(cap), WORD.finditer(INVISIBLE.sub("", text)))]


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
    out = set()
    for u in urls:
        u = html.unescape(u).strip().rstrip("/.,;")
        if u.lower().startswith(("http://", "https://", "mailto:")):
            out.add(u.lower() if u.lower().startswith("mailto:") else u)
    return out


IMAGE_OBJECT = re.compile(rb"(\d+)\s+0\s+obj\s*<<(?:(?!endobj).){0,4000}?/Subtype\s*/Image\b", re.S)
MASK_REF = re.compile(rb"/S?Mask\s+(\d+)\s+0\s+R")
INLINE_IMAGE = re.compile(rb"(?<![A-Za-z0-9])BI\s*/(?:W|Width|H|Height|BPC|BitsPerComponent|CS|ColorSpace|IM|ImageMask|F|Filter)\b")


def image_count(flat, d):
    data = flat.read_bytes()
    images = {m.group(1) for m in IMAGE_OBJECT.finditer(data)}
    masks = set(MASK_REF.findall(data))
    inline = 0
    if len(data) < 64 * 1024 * 1024:
        plain = d / (flat.stem + "-plain.pdf")
        sh(["qpdf", "--object-streams=disable", "--stream-data=uncompress", "--decode-level=generalized", str(flat), str(plain)], timeout=180)
        if plain.exists():
            inline = len(INLINE_IMAGE.findall(plain.read_bytes()))
    return len(images - masks) + inline


def pdf_objects(pdf, d):
    flat = d / (pdf.stem + "-flat.pdf")
    rc, _, _ = sh(["qpdf", "--object-streams=disable", "--stream-data=preserve", str(pdf), str(flat)], timeout=180)
    if not flat.exists():
        flat = pdf
    data = flat.read_bytes()
    links = norm_links(u.decode("latin-1").replace("\\(", "(").replace("\\)", ")") for u in URI_PDF.findall(data))
    return image_count(flat, d), links


def zip_objects(z):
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


def output_objects(path, conv, d):
    if conv == "pdf" or conv.startswith("pdfa-"):
        return pdf_objects(path, d)
    if conv in ("docx", "pptx", "xlsx", "epub"):
        with zipfile.ZipFile(path) as z:
            return zip_objects(z)
    if conv == "svg":
        text = " ".join(p.read_text("utf-8", "replace") for p in path.glob("*.svg"))
        return len(re.findall(r"<image\b", text)), norm_links(HREF.findall(text))
    text = path.read_text("utf-8", errors="replace")
    if conv == "md":
        return len(re.findall(r"!\[[^\]]*\]\(", text)), norm_links(a or b for a, b in MD_LINK.findall(text))
    return len(re.findall(r"<img\b", text, re.I)), norm_links(HREF.findall(text))


def ratio(got, want):
    return None if not want else round(min(got, want) / want, 4)


UNITS = {"px": 1, "pt": 4 / 3, "pc": 16, "mm": 96 / 25.4, "cm": 96 / 2.54, "in": 96, "": 1}


def svg_size(f):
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
    lines = []
    for d in sorted(keep.glob("**/*.svg")):
        if d.is_dir():
            for f in svg_pages(d)[:MAX_PAGES]:
                w, h = svg_size(f)
                lines.append(f"{f.relative_to(keep)}\t{round(w)}\t{round(h)}\t{300 / max(w, h):.5f}")
    Path(out).write_text("\n".join(lines) + "\n")
    print(f"{len(lines)} SVG pages listed")


class Cdp:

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


def page_url(keep_url_root, rel):
    import urllib.parse
    return f"{keep_url_root}/{urllib.parse.quote(rel, safe='/')}"


def drop_torn_tail(path):
    """Cut a last line that has no newline, so a run killed mid-write resumes and appends on a clean line."""
    if not path.exists() or not path.stat().st_size:
        return
    data = path.read_bytes()
    if not data.endswith(b"\n"):
        os.truncate(path, data.rfind(b"\n") + 1)


def cdp_render(jobs, keep_url_root, out_dir, port=9222):
    import base64, urllib.request
    stamp = Path(out_dir) / "render-version"
    reuse = stamp.exists() and stamp.read_text().strip() == SVG_RENDER_VERSION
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
        if reuse and png.exists() and png.stat().st_size:
            continue
        png.parent.mkdir(parents=True, exist_ok=True)
        png.unlink(missing_ok=True)
        try:
            cdp.call("Emulation.setDeviceMetricsOverride", width=int(w), height=int(h), deviceScaleFactor=float(dsf), mobile=False)
            cdp.call("Page.navigate", wait_event="Page.loadEventFired", url=page_url(keep_url_root, rel))
            shot = cdp.call("Page.captureScreenshot", format="png", captureBeyondViewport=False)
            png.write_bytes(base64.b64decode(shot["data"]))
            done += 1
        except Exception as e:
            failed += 1
            print(f"failed {rel}: {e}", flush=True)
            if isinstance(e, (OSError, RuntimeError)) and "closed" in str(e):
                raise
    stamp.write_text(SVG_RENDER_VERSION + "\n")
    print(f"rendered {done} SVG pages, {failed} failed", flush=True)


def chromium_maps(svg_dir, png_root, keep_root):
    pgs = svg_pages(svg_dir)
    maps = []
    for f in pgs[:MAX_PAGES]:
        png = png_root / (str(f.relative_to(keep_root)) + ".png")
        if not png.exists():
            return None
        pgm = Path(tempfile.mkdtemp()) / "p.pgm"
        rc, _, err = sh(["magick", str(png), "-background", "white", "-flatten", "-colorspace", "Gray", "-resize", "300x300", "-depth", "8", str(pgm)], timeout=60)
        if rc != 0:
            raise RuntimeError(f"magick failed: {err[-120:]!r}")
        maps.append(ink_map(pgm.read_bytes()))
        shutil.rmtree(pgm.parent, ignore_errors=True)
    return maps, len(pgs)


REFERENCE_APPS = {ext: app for app, exts in {
    "word": ("doc", "docx", "docm", "dot", "dotx", "dotm", "rtf", "odt"),
    "excel": ("xls", "xlsx", "xlsm", "xlsb", "xlt", "xltx", "ods"),
    "powerpoint": ("ppt", "pptx", "pptm", "pps", "ppsx", "pot", "potx", "odp")}.items() for ext in exts}
OFFICE_REF = Path(os.environ.get("OFFICE_REF", "/score/src/results/office-ref"))
_reference_index = {}


def office_reference(corpus, src, ext):
    app = REFERENCE_APPS.get(ext)
    if app is None:
        return None, None
    if app not in _reference_index:
        rows = {}
        index = OFFICE_REF / app / "index.jsonl"
        if index.exists():
            for line in index.read_text().splitlines():
                r = json.loads(line)
                if r.get("status") == "ok":
                    rows[(r["corpus"], r["digest"])] = r["version"]
        _reference_index[app] = rows
    digest = hashlib.sha256(str(src).encode()).hexdigest()[:16]
    pdf = OFFICE_REF / app / "pdf" / corpus / f"{digest}.pdf"
    version = _reference_index[app].get((corpus, digest))
    return (pdf, version) if version and pdf.exists() else (None, None)


def first_page_size(pdf):
    rc, out, _ = sh(["pdfinfo", "-f", "1", "-l", "1", str(pdf)], timeout=60)
    m = re.search(rb"Page\s+1 size:\s+([\d.]+) x ([\d.]+)", out)
    r = re.search(rb"Page\s+1 rot:\s+(\d+)", out)
    if not m:
        return None
    w, h = float(m.group(1)), float(m.group(2))
    return (h, w) if r and int(r.group(1)) % 180 == 90 else (w, h)


def sizes_match(a, b, tolerance=0.02):
    if not a or not b:
        return None
    return 1.0 if all(abs(x - y) <= tolerance * max(x, y) for x, y in zip(a, b)) else 0.0


def page_size_match(ref, out, tolerance=0.02):
    return sizes_match(first_page_size(ref), first_page_size(out), tolerance)


def declared_pages(src, ext):
    if ext not in ("docx", "docm", "dotx", "pptx", "pptm", "ppsx"):
        return None, None
    try:
        with zipfile.ZipFile(src) as z:
            names = set(z.namelist())
            if ext.startswith("doc"):
                xml = read_part(z, "word/document.xml") if "word/document.xml" in names else ""
                m = re.search(r"<w:sectPr\b.*?<w:pgSz\b([^>]*)>", xml, re.S)
                if not m:
                    return None, None
                w, h = attribute(m.group(1), "w:w"), attribute(m.group(1), "w:h")
                return None, (float(w) / 20, float(h) / 20) if w and h else None
            pres = read_part(z, "ppt/presentation.xml") if "ppt/presentation.xml" in names else ""
            size = re.search(r"<p:sldSz\b([^>]*)>", pres)
            ids = re.findall(r"<p:sldId\b[^>]*\br:id=\"([^\"]+)\"", pres)
            rels = read_part(z, "ppt/_rels/presentation.xml.rels") if "ppt/_rels/presentation.xml.rels" in names else ""
            targets = dict(re.findall(r"<Relationship\b[^>]*\bId=\"([^\"]+)\"[^>]*\bTarget=\"([^\"]+)\"", rels))
            visible = 0
            for rid in ids:
                part = "ppt/" + targets.get(rid, "").lstrip("/").removeprefix("ppt/")
                xml = read_part(z, part) if part in names else ""
                if not re.search(r"<p:sld\b[^>]*\bshow=\"(0|false)\"", xml):
                    visible += 1
            cx = attribute(size.group(1), "cx") if size else None
            cy = attribute(size.group(1), "cy") if size else None
            return visible or None, (float(cx) / 12700, float(cy) / 12700) if cx and cy else None
    except (OSError, ValueError, zipfile.BadZipFile, RuntimeError):
        return None, None


ODF = {"odt", "ods", "odp", "odg", "fodt", "fods", "fodp", "fodg"}


def score(job):
    src, out, conv, key, workdir, engine, status = job
    t0 = time.time()
    d = Path(tempfile.mkdtemp(dir=workdir))
    row = {"corpus": key[0], "conversion": conv, "file": key[2], "output": output_digest(out), "scorer": SCORER_VERSION,
           "outcome": outcome(status)}
    ext = src.suffix.lower().lstrip(".")
    if engine == "libreoffice" and ext == "pdf" and conv in PDF_IMPORT:
        row["note"] = "pdf-import-frames"
    if conv == "pdf" or conv.startswith("pdfa-"):
        pdf_measures(src, out, row)
    try:
        src_text = None
        if ext == "pdf":
            ref, row["kind"] = src, "direct" if conv.startswith("pdfa-") or conv == "svg" else "text"
        elif ext == "ps":
            ref, row["kind"] = gs_pdf(src, d / "ref.pdf"), "reference-gs"
        else:
            src_text = source_text(src, ext)
            ref, version = office_reference(key[0], src, ext) if conv == "pdf" else (None, None)
            if ref is not None:
                row["kind"] = "reference-office-odf" if ext in ODF else "reference-office"
                row["reference"] = version
            else:
                row["kind"] = "source-text" if src_text is not None else "no-reference"
        if ref is None:
            if conv == "pdf" or conv.startswith("pdfa-"):
                rc, _, _ = sh(["qpdf", "--check", str(out)], timeout=180)
                row["valid"], row["pagesOut"] = rc in (0, 3), pages(out)
                slides, size = declared_pages(src, ext)
                if slides:
                    row["pagesDeclared"] = slides
                    row["pages"] = ratio(min(slides, row["pagesOut"] or 0), max(slides, row["pagesOut"] or 0))
                if size:
                    row["pageSize"] = sizes_match(size, first_page_size(out))
            if src_text is not None:
                row["recall"], row["precision"], row["order"] = text_scores(src_text, output_text(out, conv, out if conv == "pdf" else None))
            return row
        out_pdf = out if conv == "pdf" or conv.startswith("pdfa-") else None
        if conv in ("docx", "pptx", "xlsx", "epub"):
            with zipfile.ZipFile(out) as z:
                row["valid"] = z.testzip() is None
                if conv == "pptx":
                    row["pagesOut"] = sum(1 for n in z.namelist() if re.fullmatch(r"ppt/slides/slide\d+\.xml", n))
        elif out_pdf is not None:
            rc, _, _ = sh(["qpdf", "--check", str(out_pdf)], timeout=180)
            row["valid"] = rc in (0, 3)
        row["pagesIn"] = pages(ref)
        if conv == "pptx" and row.get("pagesOut") is not None:
            row["pages"] = ratio(min(row["pagesIn"] or 0, row["pagesOut"]), max(row["pagesIn"] or 0, row["pagesOut"]))
        if conv == "svg":
            keep_root = out.parents[len(Path(key[2]).parts)]
            chromium = chromium_maps(out, keep_root.parent / "svgpng", keep_root)
            maps, row["pagesOut"] = chromium if chromium else (None, len(svg_pages(out)))
            row["pages"] = ratio(min(row["pagesIn"] or 0, row["pagesOut"]), max(row["pagesIn"] or 0, row["pagesOut"]))
            if chromium:
                row["visual"], row["inkRecall"], row["inkPrecision"] = visual(render(ref, d / "a"), maps, row["pagesIn"], row["pagesOut"])
                row["renderer"] = "chromium"
            else:
                row["renderer"] = "none: run svg_chromium.sh first (librsvg mis-renders positioned SVG text)"
        if out_pdf is not None:
            row["pagesOut"] = pages(out_pdf)
            row["pages"] = ratio(min(row["pagesIn"] or 0, row["pagesOut"] or 0), max(row["pagesIn"] or 0, row["pagesOut"] or 0))
            row["pageSize"] = page_size_match(ref, out_pdf)
            if unembedded_fonts(ref):
                row["fontsUnembedded"] = True
            else:
                words_in, words_out = word_boxes(ref, d), word_boxes(out_pdf, d)
                pairs = pair_pages(words_in, words_out)
                row["visual"], row["inkRecall"], row["inkPrecision"] = visual(render(ref, d / "a"), render(out_pdf, d / "b"), row["pagesIn"], row["pagesOut"], pairs)
                row["layout"] = layout(words_in, words_out, row["pagesIn"], row["pagesOut"], pairs=pairs)
        if conv != "svg":
            reference_text = src_text if src_text is not None else pdf_text(ref)
            row["recall"], row["precision"], row["order"] = text_scores(reference_text, output_text(out, conv, out_pdf))
        imgs_in, links_in = pdf_objects(ref, d)
        imgs_out, links_out = output_objects(out, conv, d)
        if conv in ("txt", "csv", "xlsx"):
            imgs_in, links_in = 0, set()
        row.update(imagesIn=imgs_in, imagesOut=imgs_out, images=ratio(imgs_out, imgs_in),
                   linksIn=len(links_in), linksOut=len(links_out), links=ratio(len(links_in & links_out), len(links_in)))
    except Exception as e:
        row["error"] = f"{type(e).__name__}: {str(e)[:200]}"
    finally:
        shutil.rmtree(d, ignore_errors=True)
        row["ms"] = int((time.time() - t0) * 1000)
    return row


def make_pdf(path, pages_, size=(612, 792), rotate=0, catalog=b"", extra=()):
    objs = [b"<< /Type /Catalog /Pages 2 0 R " + catalog + b">>", None, b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"]
    kids = []
    for items in pages_:
        ops = [b"BT /F1 10 Tf"]
        for x, y, text, upright in items:
            m = f"1 0 0 1 {x:.1f} {y:.1f}" if upright else f"0 1 -1 0 {x:.1f} {y:.1f}"
            ops.append(f"{m} Tm ({text}) Tj".encode())
        ops.append(b"ET")
        stream = b"\n".join(ops)
        objs.append(b"<< /Length %d >>\nstream\n" % len(stream) + stream + b"\nendstream")
        objs.append(f"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 {size[0]} {size[1]}] /Rotate {rotate} "
                    f"/Resources << /Font << /F1 3 0 R >> >> /Contents {len(objs)} 0 R >>".encode())
        kids.append(len(objs))
    objs += list(extra)
    objs[1] = f"<< /Type /Pages /Kids [{' '.join(f'{k} 0 R' for k in kids)}] /Count {len(kids)} >>".encode()
    out, offsets = b"%PDF-1.4\n", []
    for i, o in enumerate(objs, 1):
        offsets.append(len(out))
        out += b"%d 0 obj\n" % i + o + b"\nendobj\n"
    xref = len(out)
    out += b"xref\n0 %d\n0000000000 65535 f \n" % (len(objs) + 1) + b"".join(b"%010d 00000 n \n" % o for o in offsets)
    out += b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(objs) + 1, xref)
    Path(path).write_bytes(out)
    return Path(path)


def text_doc(path, seed, per_line, lines, per_page=50):
    text = [" ".join(f"w{seed}x{(i * 7 + j) % 997}" for j in range(per_line)) for i in range(lines)]
    return make_pdf(path, [[(56, 740 - 14 * k, line, True) for k, line in enumerate(text[p:p + per_page])]
                           for p in range(0, len(text), per_page)])


def selftest(workdir):
    d = Path(tempfile.mkdtemp(dir=workdir))
    a = text_doc(d / "a.pdf", 1, 9, 220)
    same_layout = text_doc(d / "b.pdf", 2, 9, 220)
    other_layout = text_doc(d / "c.pdf", 3, 2, 70, per_page=12)
    drop, rev = d / "drop.pdf", d / "rev.pdf"
    sh(["qpdf", str(a), "--pages", str(a), "1,3-z", "--", str(drop)])
    sh(["qpdf", str(a), "--pages", str(a), "z-1", "--", str(rev)])
    n = pages(a)
    blank = make_pdf(d / "blank.pdf", [[] for _ in range(n)])
    inserted = d / "inserted.pdf"
    sh(["qpdf", "--empty", "--pages", str(make_pdf(d / "one.pdf", [[]])), str(a), "--", str(inserted)])
    shifted = d / "shifted.pdf"
    sh(["gs", "-q", "-dSAFER", "-dBATCH", "-dNOPAUSE", "-sDEVICE=pdfwrite", f"-sOutputFile={shifted}",
        "-c", "<</PageOffset [28 -28]>> setpagedevice", "-f", str(a)], timeout=180)
    lines = [" ".join(f"r{i}x{j}" for j in range(8)) for i in range(30)]
    rotated = make_pdf(d / "rot.pdf", [[(80 + 15 * i, 60, t, False) for i, t in enumerate(lines)]], rotate=90)
    upright = make_pdf(d / "up.pdf", [[(60, 612 - 80 - 15 * i, t, True) for i, t in enumerate(lines)]], size=(792, 612))
    cases = {
        "identical": (a, a, {"visual": (0.99, 1), "layout": (0.99, 1), "recall": (0.99, 1), "order": (0.99, 1)}),
        "same layout, other words": (a, same_layout, {"visual": (0.7, 1), "layout": (0, 0.05), "recall": (0, 0.05)}),
        "other layout": (a, other_layout, {"visual": (0, 0.6), "layout": (0, 0.05), "recall": (0, 0.05)}),
        "dropped page": (a, drop, {"visual": (0, 1 - 0.9 / n), "layout": (0, 1 - 0.9 / n), "precision": (0.99, 1)}),
        "blank page inserted first": (a, inserted, {"visual": (0.95, 1), "layout": (0.95, 1), "recall": (0.99, 1)}),
        "reversed pages": (a, rev, {"layout": (0, 0.6), "recall": (0.99, 1), "order": (0, 0.6)}),
        "shifted 28pt": (a, shifted, {"visual": (0, 0.9), "layout": (0.95, 1), "recall": (0.99, 1)}),
        "blank": (a, blank, {"visual": (0, 0.05), "layout": (0, 0.05), "recall": (0, 0.05)}),
        "rotated vs upright landscape": (rotated, upright, {"visual": (0.9, 1), "layout": (0.95, 1), "recall": (0.99, 1)}),
    }
    ok = True
    print(f"reference pages: {n}")
    for i, (name, (ref, other, want)) in enumerate(cases.items()):
        words_in, words_out = word_boxes(ref, d), word_boxes(other, d)
        pairs = pair_pages(words_in, words_out)
        got = {"visual": visual(render(ref, d / f"ra{i}"), render(other, d / f"rb{i}"), pages(ref), pages(other), pairs)[0],
               "layout": layout(words_in, words_out, pages(ref), pages(other), pairs=pairs)}
        got["recall"], got["precision"], got["order"] = text_scores(pdf_text(ref), pdf_text(other))
        bad = [k for k, (lo, hi) in want.items() if got[k] is None or not lo <= got[k] <= hi]
        ok &= not bad
        print(f"{name:30s} " + " ".join(f"{k}={v}" for k, v in got.items()) + ("  PASS" if not bad else f"  FAIL {bad}"))
    ok &= package_selftest(d)
    ok &= image_selftest(d)
    ok &= pdf_measure_selftest(d, a)
    shutil.rmtree(d, ignore_errors=True)
    return ok


def pdf_measure_selftest(d, plain):
    tree = b"/StructTreeRoot << /Type /StructTreeRoot >> "
    direct = make_pdf(d / "tag.pdf", [[]], catalog=tree + b"/MarkInfo << /Marked true >> ")
    indirect = make_pdf(d / "tagi.pdf", [[]], catalog=tree + b"/MarkInfo 6 0 R ", extra=[b"<< /Marked true >>"])
    packed = d / "tagp.pdf"
    sh(["qpdf", "--object-streams=generate", str(indirect), str(packed)])
    unmarked = make_pdf(d / "tagm.pdf", [[]], catalog=tree + b"/MarkInfo << /Marked false >> ")
    marked_only = make_pdf(d / "tagn.pdf", [[]], catalog=b"/MarkInfo << /Marked true >> ")
    row, embedded = {}, d / "embedded.pdf"
    sh(["gs", "-q", "-dSAFER", "-dBATCH", "-dNOPAUSE", "-sDEVICE=pdfwrite", f"-sOutputFile={embedded}",
        "-c", "<</NeverEmbed []>> setdistillerparams", "-f", str(plain)], timeout=180)
    pdf_measures(plain, embedded, row)
    (d / "o.txt").write_text("")
    notes = [score((plain, d / "o.txt", "txt", ("c", "txt", "f"), d, e, "ok")).get("note") for e in ("libreoffice", "office-convert")]
    checks = {
        "pdf import frames noted": (notes, ["pdf-import-frames", None]),
        "tagged direct, indirect, packed": ([tagged(p) for p in (direct, indirect, packed)], [True, True, True]),
        "untagged, unmarked, no tree": ([tagged(p) for p in (plain, unmarked, marked_only)], [False, False, False]),
        "unreadable pdf left untagged": (tagged(d / "o.txt"), None),
        "fonts embedded share": ((fonts_embedded(plain), row.get("fontsEmbedded"), fonts_embedded(d / "images.pdf")), (0.0, 1.0, None)),
        "pdf sizes recorded": (row.get("sourceBytes") == plain.stat().st_size and row.get("outputBytes", 0) > 0, True),
        "outcome from status": ([outcome(s) for s in ("partial", "password", "crash", "stuck", "unvalidated")],
                                ["ok", "refused", "failed", "timeout", None]),
    }
    ok = True
    for name, (got, want) in checks.items():
        ok &= got == want
        print(f"{name:30s} {'PASS' if got == want else f'FAIL got {got!r}'}")
    return ok


def image_selftest(d):
    image = lambda cs, data, extra=b"": (b"<< /Type /XObject /Subtype /Image /Width 1 /Height 1 /ColorSpace /" + cs
                                         + b" /BitsPerComponent 8" + extra + b" /Length %d >>\nstream\n" % len(data)
                                         + data + b"\nendstream")
    content = (b"q 100 0 0 100 50 50 cm /Im1 Do Q q 100 0 0 100 200 50 cm /Im2 Do Q "
               b"q 50 0 0 50 300 300 cm BI /W 1 /H 1 /CS /G /BPC 8 ID \x80 EI Q")
    objs = [b"<< /Type /Catalog /Pages 2 0 R >>", b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /XObject << /Im1 4 0 R /Im2 6 0 R >> >>"
            b" /Contents 8 0 R >>",
            image(b"DeviceRGB", b"\xff\x00\x00", b" /SMask 5 0 R"), image(b"DeviceGray", b"\xff"),
            image(b"DeviceRGB", b"\x00\xff\x00", b" /SMask 7 0 R"), image(b"DeviceGray", b"\x80"),
            b"<< /Length %d >>\nstream\n" % len(content) + content + b"\nendstream"]
    out, offsets = b"%PDF-1.4\n", []
    for i, o in enumerate(objs, 1):
        offsets.append(len(out))
        out += b"%d 0 obj\n" % i + o + b"\nendobj\n"
    xref = len(out)
    out += b"xref\n0 %d\n0000000000 65535 f \n" % (len(objs) + 1) + b"".join(b"%010d 00000 n \n" % o for o in offsets)
    out += b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF\n" % (len(objs) + 1, xref)
    pdf = d / "images.pdf"
    pdf.write_bytes(out)
    got = pdf_objects(pdf, d)[0]
    print(f"{'image count, masks and inline':30s} {'PASS' if got == 3 else f'FAIL got {got}, want 3'}")
    return got == 3


def package_selftest(d):
    doc = ('<w:document><w:body><w:p><w:r><w:t>Hel</w:t></w:r><w:proofErr/><w:r><w:t xml:space="preserve">lo </w:t></w:r>'
           '<w:r><w:t>world</w:t></w:r></w:p><w:p><w:r><w:drawing><wp:posOffset>914400</wp:posOffset></w:drawing></w:r>'
           '<mc:AlternateContent><mc:Choice><w:txbxContent><w:p><w:r><w:t>boxed</w:t></w:r></w:p></w:txbxContent></mc:Choice>'
           '<mc:Fallback><w:p><w:r><w:t>boxed</w:t></w:r></w:p></mc:Fallback></mc:AlternateContent></w:p></w:body></w:document>')
    rels = ('<Relationships><Relationship Id="r1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" '
            'Target="styles.xml"/><Relationship Id="r2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/hyperlink" '
            'Target="mailto:Info@Example.org" TargetMode="External"/><Relationship Id="r3" Type="x" Target="https://example.org/a/" '
            'TargetMode="External"/></Relationships>')
    p = d / "t.docx"
    with zipfile.ZipFile(p, "w") as z:
        z.writestr("word/document.xml", doc)
        z.writestr("word/_rels/document.xml.rels", rels)
        z.writestr("word/media/image1.png", b"x")
    md = d / "t.md"; md.write_text("See [site](https://example.org/a) and <mailto:info@example.org>.\n![pic](i.png)\n")
    htm = d / "t.html"; htm.write_text('<a href="https://example.org/a/">x</a><a href="#top">y</a><img src="i.png">')
    checks = {
        "docx text runs": (words(output_text(p, "docx")), ["hello", "world", "boxed"]),
        "docx links and images": (output_objects(p, "docx", d), (1, {"mailto:info@example.org", "https://example.org/a"})),
        "md links and images": (output_objects(md, "md", d), (1, {"mailto:info@example.org", "https://example.org/a"})),
        "html links and images": (output_objects(htm, "html", d), (1, {"https://example.org/a"})),
        "docx source text": (words(source_text(p, "docx")), ["hello", "world", "boxed"]),
    }
    sized = d / "sized.docx"
    with zipfile.ZipFile(sized, "w") as z:
        z.writestr("word/document.xml", '<w:document><w:body><w:p><w:r><w:t>x</w:t></w:r></w:p><w:sectPr>'
                   '<w:pgSz w:w="12240" w:h="15840"/></w:sectPr></w:body></w:document>')
    deck = d / "deck.pptx"
    with zipfile.ZipFile(deck, "w") as z:
        z.writestr("ppt/presentation.xml", '<p:presentation><p:sldIdLst><p:sldId id="256" r:id="rId1"/>'
                   '<p:sldId id="257" r:id="rId2"/><p:sldId id="258" r:id="rId3"/></p:sldIdLst>'
                   '<p:sldSz cx="9144000" cy="6858000"/></p:presentation>')
        z.writestr("ppt/_rels/presentation.xml.rels", "<Relationships>" + "".join(
            f'<Relationship Id="rId{i}" Target="slides/slide{i}.xml"/>' for i in (1, 2, 3)) + "</Relationships>")
        for i in (1, 2, 3):
            z.writestr(f"ppt/slides/slide{i}.xml", '<p:sld show="0">' if i == 2 else "<p:sld>")
    letter, wide = make_pdf(d / "letter.pdf", [[]]), make_pdf(d / "wide.pdf", [[]], size=(720, 540))
    checks["docx declared page size"] = (declared_pages(sized, "docx"), (None, (612.0, 792.0)))
    checks["pptx visible slides and size"] = (declared_pages(deck, "pptx"), (2, (720.0, 540.0)))
    checks["page size matches and differs"] = ((sizes_match((612.0, 792.0), first_page_size(letter)),
                                                sizes_match((612.0, 792.0), first_page_size(wide))), (1.0, 0.0))
    ok = True
    for name, (got, want) in checks.items():
        good = got == want
        ok &= good
        print(f"{name:30s} {'PASS' if good else f'FAIL got {got!r}'}")
    return ok


def output_digest(path):
    h = hashlib.sha256()
    for f in sorted(path.rglob("*")) if path.is_dir() else [path]:
        if f.is_file():
            h.update(f.name.encode())
            h.update(f.read_bytes())
    return h.hexdigest()[:16]


def reference_files(ref_root, corpora_tsv, only=None):
    rows = [l.split("\t") for l in Path(corpora_tsv).read_text().splitlines()[1:] if l.strip()]
    public = {f[0]: len(f) >= 5 and f[4] == "public" for f in rows}
    keys = set()
    for index in sorted(Path(ref_root).glob("*/index.jsonl")):
        for line in index.read_text().splitlines():
            r = json.loads(line) if line.strip() else {}
            if r.get("status") == "ok" and r.get("corpus") in public and (not only or r["corpus"] in only):
                keys.add((r["corpus"], "pdf", r["file"] if public[r["corpus"]] else r["digest"]))
    return ["corpus\tconversion\tfile"] + ["\t".join(k) for k in sorted(keys)]


def main():
    opts = dict(a[2:].split("=", 1) if "=" in a else (a[2:], "1") for a in sys.argv[1:] if a.startswith("--"))
    workdir = Path(opts.get("tmp", "/tmp"))
    if "reference-files" in opts:
        only = set(opts["only"].split(",")) if "only" in opts else None
        print("\n".join(reference_files(opts["reference-files"], opts["corpora"], only)))
        return
    if "selftest" in opts:
        sys.exit(0 if selftest(workdir) else 1)
    if "svg-jobs" in opts:
        svg_jobs(Path(opts["svg-jobs"]), opts["out"])
        if "cdp-render" in opts:
            cdp_render(opts["out"], opts["cdp-render"], Path(opts["out"]).parent)
        return
    corpora, private = {}, set()
    for line in Path(opts["corpora"]).read_text().splitlines()[1:]:
        f = line.split("\t")
        if len(f) >= 2:
            corpora[f[0]] = Path(opts["corpus-root"]) / f[1]
            if len(f) >= 5 and f[4] != "public":
                private.add(f[0])
    shard, out = Path(opts["shard"]), Path(opts["out"])
    machine = shard / "machine.json"
    engine = json.loads(machine.read_text()).get("engine", "office-convert") if machine.exists() else "office-convert"
    sources = {}
    limit = int(opts.get("limit", "0"))
    done = {}
    drop_torn_tail(out)
    if out.exists():
        for l in out.read_text().splitlines():
            if l.strip():
                r = json.loads(l); done[(r["corpus"], r["conversion"], r["file"])] = (r.get("output"), r.get("scorer"))
    groups = {}
    for l in (shard / "files.jsonl").read_text().splitlines():
        r = json.loads(l)
        if r["status"] not in ("ok", "partial") or r["corpus"] not in corpora:
            continue
        kept = shard / "keep" / r["corpus"] / (r["file"] + "." + r["conversion"])
        if kept.exists():
            groups.setdefault((r["corpus"], r["conversion"]), []).append((r["file"], kept, r["status"]))
    jobs = []
    for (corpus, conv), items in sorted(groups.items()):
        items.sort(key=lambda it: hashlib.sha1(it[0].encode()).hexdigest())
        for f, kept, status in items[:limit] if limit > 0 else items:
            previous = done.get((corpus, conv, f))
            if previous is None or previous[1] != SCORER_VERSION or previous[0] != output_digest(kept):
                if corpus in private and corpus not in sources:
                    sources[corpus] = {hashlib.sha256(str(p).encode()).hexdigest()[:16]: p
                                       for p in corpora[corpus].rglob("*") if p.is_file()}
                src = sources[corpus].get(f) if corpus in private else corpora[corpus] / f
                if src is not None:
                    jobs.append((src, kept, conv, (corpus, conv, f), workdir, engine, status))
    print(f"{len(jobs)} outputs to score, {len(done)} already done", flush=True)
    workers = int(opts.get("workers", "2"))
    with open(out, "a") as fh, concurrent.futures.ProcessPoolExecutor(workers) as pool:
        for i, row in enumerate(pool.map(score, jobs, chunksize=1)):
            fh.write(json.dumps(row) + "\n"); fh.flush()
            if i % 50 == 0:
                print(f"{i + 1}/{len(jobs)}", flush=True)


if __name__ == "__main__":
    main()
