import json
import pathlib
import re
import sys
import zipfile
from collections import Counter
from xml.etree import ElementTree

NS = {"m": "http://schemas.openxmlformats.org/spreadsheetml/2006/main"}
REL = "{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id"


def norm(text):
    return re.sub(r"[^0-9a-z]", "", (text or "").lower())


def relations(cells):
    grid = {}
    for (r0, c0, r1, c1, text) in cells:
        if not norm(text):
            continue
        for r in range(r0, r1 + 1):
            for c in range(c0, c1 + 1):
                grid[(r, c)] = (r0, c0, norm(text))
    if not grid:
        return Counter()
    max_r = max(r for r, _ in grid)
    max_c = max(c for _, c in grid)
    out = Counter()
    for (r0, c0, r1, c1, text) in cells:
        me = norm(text)
        if not me:
            continue
        right, down = set(), set()
        for r in range(r0, r1 + 1):
            for c in range(c1 + 1, max_c + 1):
                hit = grid.get((r, c))
                if hit and hit[:2] != (r0, c0):
                    right.add(hit)
                    break
        for c in range(c0, c1 + 1):
            for r in range(r1 + 1, max_r + 1):
                hit = grid.get((r, c))
                if hit and hit[:2] != (r0, c0):
                    down.add(hit)
                    break
        for h in right:
            out[(me, h[2], "h")] += 1
        for h in down:
            out[(me, h[2], "v")] += 1
    return out


def truth(xml_file):
    tables = []
    root = ElementTree.parse(xml_file).getroot()
    for table in root.iter("table"):
        cells = []
        for region in table.iter("region"):
            for cell in region.iter("cell"):
                r0 = int(cell.get("start-row"))
                c0 = int(cell.get("start-col"))
                r1 = int(cell.get("end-row", r0))
                c1 = int(cell.get("end-col", c0))
                content = cell.findtext("content") or ""
                cells.append((r0, c0, r1, c1, content))
        tables.append(cells)
    return tables


def ref(cell_ref):
    m = re.match(r"([A-Z]+)(\d+)", cell_ref)
    col = 0
    for ch in m.group(1):
        col = col * 26 + ord(ch) - 64
    return int(m.group(2)) - 1, col - 1


def workbook(path):
    sheets = []
    with zipfile.ZipFile(path) as z:
        names = set(z.namelist())
        shared = []
        if "xl/sharedStrings.xml" in names:
            for si in ElementTree.fromstring(z.read("xl/sharedStrings.xml")).findall("m:si", NS):
                shared.append("".join(t.text or "" for t in si.iter("{%s}t" % NS["m"])))
        rels = {}
        if "xl/_rels/workbook.xml.rels" in names:
            for r in ElementTree.fromstring(z.read("xl/_rels/workbook.xml.rels")):
                rels[r.get("Id")] = r.get("Target").lstrip("/").removeprefix("xl/")
        book = ElementTree.fromstring(z.read("xl/workbook.xml"))
        for sheet in book.iter("{%s}sheet" % NS["m"]):
            target = "xl/" + rels.get(sheet.get(REL), "")
            if target not in names:
                continue
            root = ElementTree.fromstring(z.read(target))
            values = {}
            for c in root.iter("{%s}c" % NS["m"]):
                kind = c.get("t")
                if kind == "inlineStr":
                    text = "".join(t.text or "" for t in c.iter("{%s}t" % NS["m"]))
                else:
                    v = c.findtext("m:v", default="", namespaces=NS)
                    text = shared[int(v)] if kind == "s" and v else v
                values[ref(c.get("r"))] = text
            merged = {}
            for mc in root.iter("{%s}mergeCell" % NS["m"]):
                a, b = mc.get("ref").split(":")
                (r0, c0), (r1, c1) = ref(a), ref(b)
                merged[(r0, c0)] = (r1, c1)
            cells = []
            for (r, c), text in values.items():
                r1, c1 = merged.get((r, c), (r, c))
                cells.append((r, c, r1, c1, text))
            sheets.append(cells)
    return sheets


def first_output(outputs, name):
    return next((d / name for d in outputs if (d / name).exists()), None)


def main(argv=None):
    argv = sys.argv[1:] if argv is None else argv
    corpus = pathlib.Path(argv[0])
    target = pathlib.Path(argv[1])
    outputs = [pathlib.Path(a) for a in argv[2:]]
    docs = []
    tp = fp = fn = 0
    for pdf in sorted(corpus.rglob("*.pdf")):
        rel = pdf.relative_to(corpus).as_posix()
        gt_file = pdf.with_name(pdf.stem + "-str.xml")
        if not gt_file.exists():
            continue
        expected = Counter()
        for t in truth(gt_file):
            expected += relations(t)
        found = Counter()
        out = first_output(outputs, rel + ".xlsx")
        if out:
            try:
                for sheet in workbook(out):
                    found += relations(sheet)
            except (zipfile.BadZipFile, KeyError, ElementTree.ParseError, IndexError, ValueError, TypeError,
                    AttributeError):
                pass
        hit = sum((expected & found).values())
        e, f = sum(expected.values()), sum(found.values())
        tp += hit
        fp += f - hit
        fn += e - hit
        docs.append({"file": rel, "expected": e, "found": f, "correct": hit,
                     "precision": hit / f if f else 0.0, "recall": hit / e if e else 0.0})
    p = tp / (tp + fp) if tp + fp else 0.0
    r = tp / (tp + fn) if tp + fn else 0.0
    mp = sum(d["precision"] for d in docs) / len(docs) if docs else 0.0
    mr = sum(d["recall"] for d in docs) / len(docs) if docs else 0.0
    result = {
        "documents": len(docs),
        "withOutput": sum(d["found"] > 0 for d in docs),
        "precision": p, "recall": r, "f1": 2 * p * r / (p + r) if p + r else 0.0,
        "docPrecision": mp, "docRecall": mr, "docF1": 2 * mp * mr / (mp + mr) if mp + mr else 0.0,
        "files": docs,
    }
    target.write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps({k: v for k, v in result.items() if k != "files"}, indent=2))


if __name__ == "__main__":
    main()
