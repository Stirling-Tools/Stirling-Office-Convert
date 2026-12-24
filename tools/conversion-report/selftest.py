import argparse
import contextlib
import io
import json
import os
import pathlib
import shutil
import stat
import subprocess
import sys
import tempfile
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import analysis
import compare
import features
import photos
import fetch
import report
import score_fidelity as fidelity
import score_icdar as icdar
import score_olmocr as olm
import triage

HERE = pathlib.Path(__file__).resolve().parent

TABLE_MD = "| Name | Score |\n| --- | --- |\n| Ann | 3 |\n| Bob | 5 |\n"
TABLE_HTML = "<table><tr><th>Name</th><th>Score</th></tr><tr><td>Ann</td><td>3</td></tr></table>"
IMAGE_ONLY = "![](data:image/png;base64," + "QUJD" * 5000 + ")"


def olmocr_cases():
    return [
        ("present exact", {"type": "present", "text": "quick brown fox"}, "The quick brown fox.", True),
        ("present missing", {"type": "present", "text": "quick brown fox"}, "The slow dog.", False),
        ("present fuzzy", {"type": "present", "text": "quick brown fox", "max_diffs": 1}, "The quick brwn fox", True),
        ("absent header kept", {"type": "absent", "text": "Page 92"}, "Body text\n\nPage 92", False),
        ("absent header gone", {"type": "absent", "text": "Page 92"}, "Body text", True),
        ("present typographic reference", {"type": "present", "text": "the \u201cquick\u201d fox \u2013 jumps"},
         "So the \u201cquick\u201d fox \u2013 jumps.", True),
        ("absent typographic reference", {"type": "absent", "text": "Page\u00a0 \u201c92\u201d"},
         "Body text\n\nPage \u201c92\u201d", False),
        ("order right", {"type": "order", "before": "first part", "after": "second part"},
         "first part then second part", True),
        ("order wrong", {"type": "order", "before": "first part", "after": "second part"},
         "second part then first part", False),
        ("table markdown right", {"type": "table", "cell": "3", "left": "Ann"}, TABLE_MD, True),
        ("table markdown heading", {"type": "table", "cell": "5", "top_heading": "Score"}, TABLE_MD, True),
        ("table markdown wrong", {"type": "table", "cell": "3", "left": "Bob"}, TABLE_MD, False),
        ("table html right", {"type": "table", "cell": "3", "up": "Score"}, TABLE_HTML, True),
        ("table collapsed row", {"type": "table", "cell": "3", "left": "Ann"},
         "| Names | Scores |\n| --- | --- |\n| Ann Bob | 3 5 |\n", False),
        ("baseline text", {"type": "baseline"}, "Some words here.", True),
        ("baseline empty", {"type": "baseline"}, "", False),
        ("baseline image only", {"type": "baseline"}, olm.without_embedded_data(IMAGE_ONLY), False),
        ("baseline repeats", {"type": "baseline"}, "word " + "ab" * 200, False),
    ]


def analysis_cases():
    results = []
    rows = [{"engine": "e", "corpus": "c", "conversion": "pdf", "file": "f1", "status": "ok", "quality": 0.5},
            {"engine": "e", "corpus": "c", "conversion": "pdf", "file": "f2", "status": "refused",
             "note": "IOException: The PDF could not be opened: bad xref at 1234 in '/x/y.pdf'"},
            {"engine": "e", "corpus": "c", "conversion": "pdf", "file": "f3", "status": "password"},
            {"engine": "e", "corpus": "c", "conversion": "csv", "file": "f4", "status": "ok", "quality": 0.1}]
    found = {e["file"]: e for e in analysis.problem_list("e", rows, [], {})}
    results.append(("low text flagged", found.get("f1", {}).get("problems") == ["text"]))
    results.append(("table-only text ignored", "f4" not in found))
    results.append(("signature strips numbers and paths",
                    found["f2"]["signature"] == "IOException: The PDF could not be opened: bad xref at N in '…'"))
    waivers = [{"engine": "*", "corpus": "*", "conversion": "*", "match": "*", "problem": "status:password",
                "reason": "needs a password"},
               {"engine": "*", "corpus": "*", "conversion": "*", "match": "tag:scanned", "problem": "text",
                "reason": "no OCR"}]
    open_, waived = analysis.apply_expectations(list(found.values()), waivers, {("c", "f1"): {"scanned"}})
    results.append(("waiver by status", any(w["file"] == "f3" for w in waived)
                    and all(o["file"] != "f3" for o in open_)))
    results.append(("waiver by tag", any(w["file"] == "f1" for w in waived)))
    results.append(("unwaived stays open", any(o["file"] == "f2" for o in open_)))
    before = [{"engine": "e", "corpus": "c", "conversion": "pdf", "file": f, "status": "ok", "quality": q, "ms": 100}
              for f, q in (("a", 0.9), ("b", 0.9), ("c", 0.9), ("d", 0.9))]
    after = [dict(r) for r in before]
    after[0]["quality"] = 0.5
    after[1]["quality"] = 0.91
    after[2]["status"] = "crash"
    after[3]["ms"] = 1000
    changes = {(c["key"][2], c["change"], c["measure"]) for c in
               analysis.compare("e", (after, [], {}), (before, [], {}))}
    results.append(("regression found", ("a", "regression", "text") in changes))
    results.append(("change under threshold ignored", not any(c[0] == "b" for c in changes)))
    results.append(("status regression", ("c", "regression", "status") in changes))
    results.append(("slower flagged", ("d", "slower", "time") in changes))
    unchecked = [{"engine": "e", "corpus": "c", "conversion": "pdfa-2b", "file": "u", "status": "unvalidated"}]
    results.append(("unvalidated is not a problem", analysis.problem_list("e", unchecked, [], {}) == []))
    fid = [{"engine": "e", "corpus": "c", "conversion": "docx", "file": f"p{i}", "kind": "text", "order": 0.95}
           for i in range(6)]
    fid += [{"engine": "e", "corpus": "c", "conversion": "docx", "file": "low", "kind": "text", "order": 0.5,
             "valid": False},
            {"engine": "e", "corpus": "c", "conversion": "svg", "file": "s", "kind": "direct", "visual": 0.1},
            {"engine": "e", "corpus": "c", "conversion": "pdf", "file": "v", "kind": "direct", "visual": 0.1},
            {"engine": "e", "corpus": "c", "conversion": "pdf", "file": "o", "kind": "reference-office-odf",
             "visual": 0.1},
            {"engine": "e", "corpus": "c", "conversion": "pdf", "file": "x.xls", "kind": "reference-office",
             "visual": 0.1, "pageSize": 0},
            {"engine": "e", "corpus": "c", "conversion": "pdf", "file": "y.xls", "kind": "reference-office",
             "visual": 0.1, "pageSize": 1}]
    flagged = {e["file"]: e for e in analysis.problem_list("e", [], fid, {})}
    results.append(("below peers alone is not a problem", "low" not in flagged))
    results.append(("svg visual is not a problem", "s" not in flagged))
    results.append(("pdf visual is a problem", flagged.get("v", {}).get("problems") == ["visual"]))
    results.append(("odf visual against office is not a problem", "o" not in flagged))
    results.append(("excel on other paper is not a problem", "x.xls" not in flagged))
    results.append(("excel on the same paper is a problem", flagged.get("y.xls", {}).get("problems") == ["visual"]))
    step = [dict(r, quality=0.80) for r in before[:1]]
    stepped = analysis.compare("e", ([dict(r, quality=0.82) for r in step], [], {}), (step, [], {}))
    results.append(("change of exactly 0.02 found", [c["measure"] for c in stepped] == ["text"]))
    olm_scores = lambda failed: {"olmocr": {"e": {"files": {"s/x.pdf": {"passed": 1, "scored": 2, "failed": failed}}}}}
    peer_table = analysis.per_file_measures("e", [], [], olm_scores(["table: t1"]))
    peer_order = analysis.per_file_measures("e", [], [], olm_scores(["order: o1"]))
    key = ("olmocr-bench", "md", "s/x.pdf")
    results.append(("peer failing the same olmocr check",
                    analysis.failing_elsewhere("olmocr:table:s", key, [peer_table]) is True))
    results.append(("peer failing another olmocr check",
                    analysis.failing_elsewhere("olmocr:table:s", key, [peer_order]) is False))
    with tempfile.TemporaryDirectory() as folder:
        path = pathlib.Path(folder) / "expectations.tsv"
        path.write_text("engine\tcorpus\tconversion\tmatch\tproblem\treason\n*\t*\t*\t*\tstatus:password\t \n")
        try:
            analysis.load_expectations(path)
            blank_refused = False
        except ValueError:
            blank_refused = True
    results.append(("waiver without reason refused", blank_refused))
    return results


def package(folder, name, parts):
    path = pathlib.Path(folder) / name
    with zipfile.ZipFile(path, "w") as z:
        for part, xml in parts.items():
            z.writestr(part, xml)
    return path


def source_words(folder, name, parts):
    path = package(folder, name, parts)
    return set(fidelity.words(fidelity.source_text(path, path.suffix.lstrip("."))))


def printed_text_cases():
    header = "<w:hdr><w:p><w:r><w:t>{}</w:t></w:r></w:p></w:hdr>"
    body = ('<w:document><w:body><w:p><w:pPr><w:rPr><w:vanish/></w:rPr></w:pPr><w:r><w:t>shownword </w:t></w:r>'
            '<w:r><w:rPr><w:b/><w:vanish/></w:rPr><w:t>hiddenword </w:t></w:r><w:r><w:rPr><w:vanish w:val="0"/></w:rPr>'
            '<w:t>unhiddenword </w:t></w:r><w:r><w:rPr><w:vanish w:val="true"/></w:rPr><w:t>hiddentoo </w:t></w:r>'
            '<w:r><w:t>afterword</w:t></w:r></w:p><w:sectPr><w:headerReference w:type="default" r:id="rId1"/>'
            '<w:headerReference w:type="first" r:id="rId2"/><w:headerReference w:type="even" r:id="rId3"/>{}'
            '</w:sectPr></w:body></w:document>')
    word = {"word/_rels/document.xml.rels": '<Relationships><Relationship Id="rId1" Target="header1.xml"/>'
                                            '<Relationship Id="rId2" Target="header2.xml"/>'
                                            '<Relationship Id="rId3" Target="/word/header3.xml"/></Relationships>',
            "word/header1.xml": header.format("defaulthead"), "word/header2.xml": header.format("firsthead"),
            "word/header3.xml": header.format("evenhead"), "word/header4.xml": header.format("orphanhead")}
    sheet = ('<worksheet><cols><col min="3" max="4" hidden="1"/></cols><sheetData><row r="1"><c r="A1" t="s"><v>{}</v></c>'
             '<c r="B1" s="2"/><c r="C1" t="s"><v>5</v></c></row><row r="2" hidden="1"><c r="A2" t="s"><v>2</v></c></row>'
             '<row r="3"/></sheetData></worksheet>')
    excel = {"xl/workbook.xml": '<workbook><sheets><sheet name="a" sheetId="1" r:id="rId1"/><sheet name="b" sheetId="2" '
                                'state="hidden" r:id="rId2"/><sheet name="c" sheetId="3" state="veryHidden" r:id="rId3"/>'
                                '</sheets></workbook>',
             "xl/_rels/workbook.xml.rels": '<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/>'
                                           '<Relationship Id="rId2" Target="worksheets/sheet2.xml"/>'
                                           '<Relationship Id="rId3" Target="worksheets/sheet3.xml"/></Relationships>',
             "xl/sharedStrings.xml": '<sst><si/><si><t>shownvalue</t><rPh><t>phoneticvalue</t></rPh></si>'
                                     '<si><t>hiddenrowvalue</t></si><si><t>hiddensheetvalue</t></si>'
                                     '<si><t>veryhiddenvalue</t></si><si><t>hiddencolumnvalue</t></si>'
                                     '<si><t>unusedvalue</t></si></sst>',
             "xl/worksheets/sheet1.xml": sheet.format(1), "xl/worksheets/sheet2.xml": sheet.format(3),
             "xl/worksheets/sheet3.xml": sheet.format(4)}
    slide = "<p:sld{}><a:p><a:r><a:t>{}</a:t></a:r></a:p></p:sld>"
    with tempfile.TemporaryDirectory() as folder:
        plain = source_words(folder, "plain.docx", {
            **word, "word/document.xml": body.format(""),
            "word/settings.xml": '<w:settings><w:evenAndOddHeaders w:val="false"/></w:settings>'})
        both = source_words(folder, "both.docx", {
            **word, "word/document.xml": body.format("<w:titlePg/>"),
            "word/settings.xml": "<w:settings><w:evenAndOddHeaders/></w:settings>"})
        sheets = source_words(folder, "hidden.xlsx", excel)
        slides = source_words(folder, "hidden.pptx", {"ppt/slides/slide1.xml": slide.format("", "shownslide"),
                                                      "ppt/slides/slide2.xml": slide.format(' show="0"', "hiddenslide")})
    body_words = {"shownword", "unhiddenword", "afterword"}
    wrapped = fidelity.words("第一章 概要\nこの文書は変換の\n試験です ภาษาไทย")
    return [
        ("word hidden text left out", plain == body_words | {"defaulthead"}),
        ("word unused headers left out", not plain & {"firsthead", "evenhead", "orphanhead"}),
        ("word first and even headers used", both == body_words | {"defaulthead", "firsthead", "evenhead"}),
        ("excel hidden cells left out", sheets == {"shownvalue"}),
        ("powerpoint hidden slide left out", slides == {"shownslide"}),
        ("unspaced scripts per character", wrapped == fidelity.words("第一章 概要 この文書は変換の試験です ภาษาไทย")
         and wrapped.count("第") == 1),
        ("soft hyphen joined", fidelity.words("con\u00adversion") == ["conversion"]),
    ]


def manifest(*rows):
    return "\t".join(fetch.COLUMNS) + "\n" + "".join("\t".join(r) + "\n" for r in rows)


def manifest_refused(*rows):
    try:
        fetch.parse_sources(manifest(*rows))
    except fetch.ManifestError:
        return True
    return False


def fetch_cases():
    rev, sha = "a" * 40, "b" * 64
    git = ["g", "c1,c2", "git", "https://example.org/r.git", rev, "", "x/g", r"\.pdf$", "", "", "2", "", "MIT", ""]
    arc = ["a", "c3", "archive", "https://example.org/a.zip", "", sha, "x/a", r"^t/", "/cmds$", "strip=1,suffix=.eml",
           "", sha, "", ""]
    none = ["n", "c4", "none", "", "", "", "-", "", "", "", "", "", "", "internal"]
    rows = fetch.parse_sources(manifest(git, arc, none))
    names = ["t/b", "t/a", "t/cmds", "u/c", "t/d/e"]
    every = dict(rows[1], options=fetch.parse_options("flat,every=2"), exclude="")
    with tempfile.TemporaryDirectory() as d:
        for rel, data in (("p/q.txt", b"1"), ("r.txt", b"2")):
            os.makedirs(os.path.dirname(os.path.join(d, rel)) or d, exist_ok=True)
            open(os.path.join(d, rel), "wb").write(data)
        first = fetch.tree_digest(d)
        open(os.path.join(d, "r.txt"), "wb").write(b"3")
        changed = fetch.tree_digest(d)[0] != first[0]
    with tempfile.TemporaryDirectory() as d:
        open(os.path.join(d, "corpora.tsv"), "w").write("id\tpath\ttuning\nc1\tp\theld-out\nc5\tq\theld-out\n")
        gaps = fetch.uncovered(rows, fetch.corpus_ids(os.path.join(d, "corpora.tsv")))
    unsafe = False
    try:
        fetch.targets(["ok", "../evil"], rows[1])
    except fetch.ManifestError:
        unsafe = True
    return [
        ("manifest parses", [r["source"] for r in rows] == ["g", "a", "n"] and rows[0]["corpora"] == ["c1", "c2"]),
        ("options parsed", rows[1]["options"] == {"strip": 1, "suffix": ".eml"}),
        ("strip, suffix and exclude", fetch.targets(names, rows[1]) == [("t/a", "a.eml"), ("t/b", "b.eml"),
                                                                       ("t/d/e", "d/e.eml")]),
        ("every nth sorted member", [t for _, t in fetch.targets(["t/3", "t/1", "t/2", "t/4"], every)] == ["1", "3"]),
        ("unsafe member refused", unsafe),
        ("flat collision refused", _collides(rows[1])),
        ("tree digest counts and changes", first[1] == 2 and changed),
        ("corpora.tsv read by header", gaps == ["c5"]),
        ("bad header refused", _bad_header(git)),
        ("unknown kind refused", manifest_refused(git[:2] + ["svn"] + git[3:])),
        ("short git rev refused", manifest_refused(git[:4] + ["abc123"] + git[5:])),
        ("bad archive sha refused", manifest_refused(arc[:5] + ["xyz"] + arc[6:])),
        ("unverified archive sha allowed", not manifest_refused(arc[:5] + ["unverified"] + arc[6:])),
        ("duplicate source refused", manifest_refused(git, git)),
        ("shared dest refused", manifest_refused(git, ["h"] + git[1:])),
        ("http url refused", manifest_refused(git[:3] + ["http://example.org/r.git"] + git[4:])),
        ("absolute dest refused", manifest_refused(git[:6] + ["/etc"] + git[7:])),
        ("bad option refused", manifest_refused(arc[:9] + ["strip=x"] + arc[10:])),
        ("wrong field count refused", manifest_refused(git[:-1])),
        ("repo manifest parses", _repo_manifest()),
    ]


def _collides(row):
    try:
        fetch.targets(["t/a/x", "t/b/x"], dict(row, options={"flat": True}, exclude=""))
    except fetch.ManifestError:
        return True
    return False


def _bad_header(row):
    try:
        fetch.parse_sources("source\tkind\n" + "\t".join(row) + "\n")
    except fetch.ManifestError:
        return True
    return False


def _repo_manifest():
    here = os.path.dirname(os.path.abspath(__file__))
    rows = fetch.load_sources(os.path.join(here, "corpora-sources.tsv"))
    return not fetch.uncovered(rows, fetch.corpus_ids(os.path.join(here, "corpora.tsv")))


def version_cases():
    row = {"engine": "e", "measure": "1"}
    return [
        ("one measure version accepted", report.mixed_versions([row, dict(row)], []) == []),
        ("mixed measure versions refused", len(report.mixed_versions([row, {"engine": "e", "measure": "2"}], [])) == 1),
        ("unversioned rows refused", len(report.mixed_versions([row, {"engine": "e"}], [])) == 1),
        ("mixed scorer versions refused",
         len(report.mixed_versions([], [{"engine": "e", "scorer": "1"}, {"engine": "f", "scorer": "2"}])) == 1),
    ]


def compare_cases():
    def side(*specs, scorer="1", reference="16.1"):
        rows = []
        for f, status, visual, pages, ref in specs:
            rows.append({"engine": "office-convert", "corpus": "c", "conversion": "pdf", "file": f, "status": status,
                         "pages": pages})
            if visual is not None:
                rows.append({"corpus": "c", "conversion": "pdf", "file": f, "scorer": scorer, "reference": reference,
                             "kind": "reference-office", "visual": visual, "pagesIn": ref, "pagesOut": pages})
        return compare.index(rows)

    def run(base, cand, allow=(), files=None):
        lines, items, code = compare.compare(base, cand, 0.02, [dict(a, used=0) for a in allow], files)
        return code, {(it["key"][2], it["change"]) for it in items}

    base = side(("a", "ok", 0.90, 2, 2), ("b", "ok", 0.50, 3, 3), ("c", "partial", None, 1, None))
    same = run(base, side(("a", "ok", 0.90, 2, 2), ("b", "ok", 0.50, 3, 3), ("c", "partial", None, 1, None)))
    down = run(base, side(("a", "ok", 0.88, 2, 2)))
    under = run(base, side(("a", "ok", 0.8801, 2, 2)))
    up = run(base, side(("a", "ok", 0.92, 2, 2), ("c", "ok", 0.70, 1, 1)))
    flip = run(base, side(("b", "timeout", None, None, None)))
    away = run(base, side(("a", "ok", 0.90, 3, 2)))
    toward = run(side(("a", "ok", 0.90, 4, 2)), side(("a", "ok", 0.90, 3, 2)))
    allowed = run(base, side(("a", "ok", 0.80, 2, 2)), [{"key": ("c", "pdf", "a"), "change": "down", "reason": "known"}])
    other_change = run(base, side(("a", "timeout", None, None, None)),
                       [{"key": ("c", "pdf", "a"), "change": "down", "reason": "known"}])
    any_change = run(base, side(("a", "timeout", None, None, None)),
                     [{"key": ("c", "pdf", "*"), "change": "*", "reason": "known"}])
    missing = run(base, side(("a", "ok", 0.90, 2, 2)), files=[("c", "pdf", "a"), ("c", "pdf", "b")])
    absent_both = run(base, side(("a", "ok", 0.90, 2, 2)), files=[("c", "pdf", "a"), ("c", "pdf", "z")])
    empty_base = compare.compare({}, side(("a", "ok", 0.90, 2, 2)), 0.02, [], [("c", "pdf", "a")])[2]
    empty_files = compare.compare(base, side(("a", "ok", 0.90, 2, 2)), 0.02, [], [])[2]
    mixed = compare.compare(base, side(("a", "ok", 0.90, 2, 2), scorer="2"))[2]
    moved_ref = compare.compare(base, side(("a", "ok", 0.90, 2, 2), reference="16.2"))[2]
    moved_allowed = compare.compare(base, side(("a", "ok", 0.90, 2, 2), reference="16.2"), mixed=True)[2]
    folder = pathlib.Path(tempfile.mkdtemp())
    (folder / "allow.tsv").write_text("c\tpdf\ta\tdown\t\n")
    (folder / "old.tsv").write_text("c\tpdf\ta\tknown\n")
    (folder / "good.tsv").write_text("corpus\tconversion\tfile\tchange\treason\nc\tpdf\t*\tpages away\tnew layout\n")
    refused = all(_allow_refused(folder / n) for n in ("allow.tsv", "old.tsv"))
    good = compare.read_allow(folder / "good.tsv")
    write_jsonl(folder / "lo" / "fidelity.jsonl", [{"corpus": "c", "conversion": "pdf", "file": "a", "scorer": "1",
                                                   "visual": 0.5}])
    write_jsonl(folder / "lo" / "files.jsonl", [{"corpus": "c", "conversion": "pdf", "file": "a", "status": "ok"}])
    (folder / "lo" / "machine.json").write_text(json.dumps({"engine": "libreoffice"}))
    other_engine = compare.read_rows([folder / "lo" / "fidelity.jsonl"], "office-convert")
    shutil.rmtree(folder)
    return [
        ("unchanged run passes", same == (0, set())),
        ("drop of exactly 0.02 fails", down == (1, {("a", "down")})),
        ("drop under 0.02 passes", under == (0, set())),
        ("ups and gains pass", up[0] == 0 and {("a", "up"), ("c", "non-ok->ok")} <= up[1]),
        ("ok to timeout fails", flip[0] == 1 and {("b", "ok->non-ok"), ("b", "new timeout")} <= flip[1]),
        ("pages away from reference fail", away == (1, {("a", "pages away")})),
        ("pages toward reference pass", toward == (0, {("a", "pages")})),
        ("accepted exception passes", allowed == (0, {("a", "down")})),
        ("exception covers only its change", other_change[0] == 1),
        ("exception for any change", any_change[0] == 0),
        ("missing expected file fails", missing == (1, {("b", "missing")})),
        ("expected file absent from both fails", absent_both == (1, {("z", "missing")})),
        ("baseline without expected files refused", empty_base == 2),
        ("empty expected file list refused", empty_files == 2),
        ("mixed scorer versions refused", mixed == 2),
        ("different office references refused", moved_ref == 2 and moved_allowed == 0),
        ("exception without reason or change refused", refused),
        ("exception change column read", [(a["key"], a["change"]) for a in good] == [(("c", "pdf", "*"), "pages away")]),
        ("other engine's fidelity file skipped", other_engine == []),
    ]


def _allow_refused(path):
    try:
        compare.read_allow(path)
    except ValueError:
        return True
    return False


def reference_list_cases():
    with tempfile.TemporaryDirectory() as folder:
        root = pathlib.Path(folder)
        (root / "word").mkdir()
        (root / "word" / "index.jsonl").write_text("\n".join(json.dumps(r) for r in [
            {"corpus": "pub", "file": "b.doc", "digest": "d1", "status": "ok"},
            {"corpus": "pub", "file": "a.doc", "digest": "d2", "status": "ok"},
            {"corpus": "pub", "file": "c.doc", "digest": "d3", "status": "timeout"},
            {"corpus": "priv", "file": "secret/x.doc", "digest": "d4", "status": "ok"},
            {"corpus": "gone", "file": "y.doc", "digest": "d5", "status": "ok"}]) + "\n")
        (root / "corpora.tsv").write_text("id\tpath\text\tconv\tvisibility\npub\tp\tdoc\tpdf\tpublic\n"
                                          "priv\tq\tdoc\tpdf\tinternal\n")
        got = fidelity.reference_files(root, root / "corpora.tsv")
        only = fidelity.reference_files(root, root / "corpora.tsv", {"priv"})
        (root / "word" / "pdf" / "pub").mkdir(parents=True)
        (root / "word" / "pdf" / "pub" / "d1.pdf").write_bytes(b"%PDF")
        (root / "tier.tsv").write_text("corpus\tconversion\tfile\twhy\npub\tpdf\tb.doc\tx\npub\tpdf\ta.doc\tx\n"
                                       "pub\tpdf\tc.doc\tx\npub\tpdf\tz.pdf\tx\n")
        sys.path.insert(0, str(HERE / "tiers"))
        import check_refs
        gaps = check_refs.missing(root / "tier.tsv", root)
    return [
        ("tier files without an Office reference listed", gaps == ["pub/a.doc", "pub/c.doc"]),
        ("office references listed", got == ["corpus\tconversion\tfile", "priv\tpdf\td4", "pub\tpdf\ta.doc",
                                             "pub\tpdf\tb.doc"]),
        ("private references by digest", only == ["corpus\tconversion\tfile", "priv\tpdf\td4"]),
        ("outcomes from status", [fidelity.outcome(s) for s in ("ok", "unsupported", "invalid", "timeout", "x")]
         == ["ok", "refused", "failed", "timeout", None]),
    ]


def exporter_cases():
    import office_reference
    with tempfile.TemporaryDirectory() as folder:
        root = pathlib.Path(folder)
        pdf, target = root / "out.pdf", root / "kept" / "d.pdf"
        target.parent.mkdir()
        pdf.write_bytes(b"%PDF")
        real = shutil.copyfile

        def stopped(src, dst):
            pathlib.Path(dst).write_bytes(b"%P")
            raise OSError("disk full")

        shutil.copyfile = stopped
        try:
            office_reference.publish(pdf, target)
            partial = True
        except OSError:
            partial = target.exists()
        finally:
            shutil.copyfile = real
        office_reference.publish(pdf, target)
        whole = target.read_bytes() == b"%PDF" and not pdf.exists() and len(list(target.parent.iterdir())) == 1
    return [("stopped copy leaves no reference PDF", not partial), ("reference PDF published whole", whole)]


def write_jsonl(path, rows):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text("".join(json.dumps(r) + "\n" for r in rows))


def public_report_cases():
    digest = "0123456789abcdef"
    machine = {"started": "2026-01-01T00:00:00Z", "finished": "2026-01-01T01:00:00Z", "engineVersion": "x"}
    rows, fid = [], []
    for engine in ("office-convert", "libreoffice"):
        rows += [{"engine": engine, "corpus": "pdfjs", "conversion": "txt", "file": f"p{i}.pdf", "status": "ok",
                  "quality": 0.9 if engine == "office-convert" else 0.0, "ms": 10, "measure": "1"} for i in range(3)]
        rows += [{"engine": engine, "corpus": "office", "conversion": "pdf", "file": digest, "status": "crash",
                  "note": f"Boom in /corpus/office/{digest}", "ms": 10, "measure": "1"},
                 {"engine": engine, "corpus": "unlisted-corpus", "conversion": "pdf", "file": "secret.doc",
                  "status": "ok", "quality": 0.1, "ms": 10, "measure": "1"}]
    fid = [{"corpus": "office", "conversion": "pdf", "file": digest, "kind": "direct", "visual": 0.1, "scorer": "1"}]
    with tempfile.TemporaryDirectory() as folder:
        res, target = pathlib.Path(folder) / "results", pathlib.Path(folder) / "out"
        for engine in ("office-convert", "libreoffice"):
            write_jsonl(res / "t" / engine / "s" / "files.jsonl", [r for r in rows if r["engine"] == engine])
            (res / "t" / engine / "s" / "machine.json").write_text(json.dumps(machine))
        write_jsonl(res / "t-fid" / "office-convert" / "s" / "fidelity.jsonl", fid)
        write_jsonl(res / "features.jsonl", [{"corpus": "office", "file": digest, "tags": ["ext-doc"]}])
        (target / "issues").mkdir(parents=True)
        (target / "office.md").write_text(digest)
        (target / "issues" / "office.tsv").write_text(digest)
        (target / "dropped-corpus.md").write_text(digest)
        (target / "issues" / "dropped-corpus.tsv").write_text(digest)
        (target / report.MANIFEST).write_text("dropped-corpus.md\nissues/dropped-corpus.tsv\n")
        (target / "notes.md").write_text("hand-written")
        (target / "issues" / "triage.tsv").write_text("hand-written")
        args = argparse.Namespace(label="t", target=target, fidelity=None, baseline=None, baseline_fidelity=None,
                                  overlay=[], allow_mixed_versions=False, public=True, results=res)
        report.write(args)
        text = "\n".join(p.read_text() for p in target.rglob("*") if p.is_file())
        readme = (target / "README.md").read_text()
        kept = all((target / n).read_text() == "hand-written" for n in ("notes.md", "issues/triage.tsv"))
        internal = pathlib.Path(folder) / "internal"
        (internal / "issues").mkdir(parents=True)
        (internal / "README.md").write_text("published")
        for engine in ("office-convert", "libreoffice"):
            write_jsonl(res / "i" / engine / "s" / "files.jsonl",
                        [r for r in rows if r["engine"] == engine and r["corpus"] == "office"])
        try:
            report.write(argparse.Namespace(**{**vars(args), "label": "i", "target": internal}))
            refused = False
        except SystemExit:
            refused = True
        untouched = (internal / "README.md").read_text() == "published"
        for engine in ("office-convert", "libreoffice"):
            (res / "i" / engine / "s" / "machine.json").write_text(json.dumps(machine))
        page = internal / "unlisted-corpus.md"
        report.write(argparse.Namespace(**{**vars(args), "target": internal, "public": False}))
        written = page.exists()
        report.write(argparse.Namespace(**{**vars(args), "label": "i", "target": internal, "public": False}))
        report.write(argparse.Namespace(**{**vars(args), "target": internal}))
        cleared = written and not page.exists()
    leaks = [s for s in (digest, "(office.md)", "issues/office.tsv", "| office |", "unlisted-corpus", "secret.doc")
             if s in text]
    return [("public report leaks nothing private", not leaks),
            ("public run without public rows refused", refused and untouched),
            ("public cleanup keeps hand-written files", kept),
            ("public cleanup clears pages of older runs", cleared),
            ("public report keeps public rows", "(pdfjs.md)" in readme),
            ("frames rows explained", "writer_pdf_import" in readme and "0.0% ¹" in readme)]


def overlay_cases():
    def fid(f, visual):
        return {"corpus": "c", "conversion": "pdf", "file": f, "visual": visual, "scorer": "1"}

    def run(f):
        return {"engine": "office-convert", "corpus": "c", "conversion": "pdf", "file": f, "status": "ok"}

    with tempfile.TemporaryDirectory() as folder:
        res = pathlib.Path(folder)
        write_jsonl(res / "t-fid" / "office-convert" / "s" / "fidelity.jsonl",
                    [fid("rescored", 0.1), fid("unscored", 0.2), fid("untouched", 0.3)])
        write_jsonl(res / "fix1" / "office-convert" / "x" / "files.jsonl", [run("rescored")])
        write_jsonl(res / "fix1" / "office-convert" / "x" / "fidelity.jsonl", [fid("rescored", 0.9)])
        write_jsonl(res / "fix2" / "office-convert" / "x" / "files.jsonl", [run("unscored")])
        got = {f["file"]: f["visual"] for f in
               report.overlay_fidelity(res, ["fix1", "fix2"], report.load_fidelity(res / "t-fid"))}
    return [("overlay replaces fidelity of rerun files", got == {"rescored": 0.9, "untouched": 0.3})]


def scenario_cases():
    rows, features = [], {}
    for i in range(40):
        tag = "tables" if i < 25 else "plain"
        features[("c", f"f{i}")] = {tag}
        rows.append({"engine": "office-convert", "corpus": "c", "conversion": "docx", "file": f"f{i}", "status": "ok",
                     "quality": 0.95 if tag == "tables" else 0.7})
        rows.append({"engine": "libreoffice", "corpus": "c", "conversion": "docx", "file": f"f{i}", "status": "ok",
                     "quality": 0.7 if tag == "tables" else 0.95})
    items = analysis.strengths(rows, [], features, ["office-convert", "libreoffice"])
    section = "\n".join(report.scenarios_section(items, True))
    frames = [{"engine": "libreoffice", "corpus": "c", "conversion": "md", "file": "x", "status": "ok", "quality": 0.0},
              {"engine": "libreoffice", "corpus": "c", "conversion": "docx", "file": "x", "status": "ok",
               "note": "pdf-import-frames"}]
    info = {"poi-office": {"tuning": "in-sample"}, "pdfjs": {"tuning": "held-out"}}
    props = "\n".join(report.output_properties(
        [{"engine": "e", "corpus": "c", "conversion": "pdf", "file": "f", "status": "ok", "inputBytes": 10,
          "outputBytes": 20}, {"engine": "e", "corpus": "c", "conversion": "pdf", "file": "g", "status": "crash"}],
        [{"engine": "e", "corpus": "c", "conversion": "pdf", "file": "f", "fontsEmbedded": 0.5, "tagged": True}], ["e"]))
    return [("scenario lists ahead feature", "| Ahead | `tables` | Text kept | 25 |" in section),
            ("scenario empty without features", "No source files have been described" in
             "\n".join(report.scenarios_section(items, False))),
            ("output properties shown", "| To PDF | e | 2.00x | 50% of 1 | 100% of 1 | 0 | 1 | 0 |" in props
             and "Missing glyphs" not in props),
            ("frames detected by engine or note", all(analysis.frames(r) for r in frames)),
            ("frames text not counted elsewhere",
             "text" not in analysis.per_file_measures("libreoffice", frames[:1], [], {})[("c", "md", "x")]),
            ("tuning read", report.in_sample(info, "poi-office") and not report.in_sample(info, "pdfjs")
             and report.corpora()["poi-office"]["tuning"] == "in-sample")]


def pgm_cases():
    good = b"P5\n3 2\n255\n" + bytes(range(6))
    results = [("pgm read", triage.pgm_pixels(good) == (3, 2, bytes(range(6))))]
    for name, data in (("empty pgm refused", b""), ("truncated pgm header refused", b"P5\n3 2"),
                       ("truncated pgm pixels refused", good[:-1])):
        try:
            triage.pgm_pixels(data)
            results.append((name, False))
        except ValueError:
            results.append((name, True))
    with tempfile.TemporaryDirectory() as folder:
        work = pathlib.Path(folder)
        (work / "w-1.pgm").write_bytes(b"")
        original, triage.render_first = triage.render_first, lambda *a: None
        try:
            skipped = photos.render_panel(work / "x.pdf", 100, work, "w") is None
        finally:
            triage.render_first = original
    results.append(("photos skip a truncated render", skipped))
    return results


def triage_cases():
    rows = ["corpus\tconversion\tfile\tproblems\tsignature"]
    rows += [f"c\tpdf\tv{i}\tvisual\t" for i in range(3)]
    rows += ["c\tpdf\tboth\tvisual,layout\t", "c\tpdf\tcrash\tstatus:crash\tBoom"]
    picked = [r.split("\t")[2] for r in triage.sample(rows, 2)[1:]]
    groups = triage.groups_of({"conversion": "pdf", "problems": "visual,status:crash", "signature": "Boom"})
    return [("triage samples later problems", picked == ["v0", "v1", "both", "crash"]),
            ("triage groups every problem", groups == [("pdf", "visual"), ("crash", "Boom")])]


def features_cases():
    with tempfile.TemporaryDirectory() as folder:
        doc = package(folder, "split.docx", {"word/document.xml": "<w:document><w:tbl></w:tbl></w:document>",
                                             "word/footnotes.xml": "<w:footnoteReference/>",
                                             "word/media/x.png": "png"})
        found = features.office_features(doc, "docx")
        budget, features.MAX_SCANNED = features.MAX_SCANNED, 10
        try:
            capped = features.office_features(doc, "docx")
        finally:
            features.MAX_SCANNED = budget
    return [("office markers found across parts", {"tables", "footnotes", "images"} <= set(found)),
            ("office scan stops at its budget", "tables" in capped and "footnotes" not in capped)]


def resume_cases():
    with tempfile.TemporaryDirectory() as folder:
        out = pathlib.Path(folder) / "fidelity.jsonl"
        out.write_text('{"file": "a"}\n{"file": "b", "sc')
        fidelity.drop_torn_tail(out)
        torn = out.read_text()
        out.write_text('{"file": "a"}\n')
        fidelity.drop_torn_tail(out)
        whole = out.read_text()
        out.write_text('{"file": "a"')
        fidelity.drop_torn_tail(out)
        only = out.read_text()
    url = fidelity.page_url("file:///k", "c/a #1 100%?.svg/page-1.svg")
    return [("torn fidelity row dropped", torn == '{"file": "a"}\n' and whole == torn and only == ""),
            ("svg page url escaped", url == "file:///k/c/a%20%231%20100%25%3F.svg/page-1.svg")]


def workbook(folder, name, cells, shared):
    return package(folder, name, {
        "xl/workbook.xml": '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r='
                           '"http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>'
                           '<sheet name="a" sheetId="1" r:id="rId1"/></sheets></workbook>',
        "xl/_rels/workbook.xml.rels": '<Relationships><Relationship Id="rId1" Target="worksheets/sheet1.xml"/>'
                                      '</Relationships>',
        "xl/sharedStrings.xml": '<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
                                + "".join(f"<si><t>{t}</t></si>" for t in shared) + "</sst>",
        "xl/worksheets/sheet1.xml": '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">'
                                    f"<sheetData><row>{cells}</row></sheetData></worksheet>"})


def benchmark_cases():
    truth = ('<document><table><region><cell start-row="0" start-col="0"><content>Name</content></cell>'
             '<cell start-row="0" start-col="1"><content>Score</content></cell></region></table></document>')
    good = '<c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c>'
    with tempfile.TemporaryDirectory() as folder:
        root = pathlib.Path(folder)
        bench, first, second = root / "bench", root / "out0", root / "out1"
        for d in (bench, first, second):
            d.mkdir()
        for name in ("a", "b", "c", "d"):
            (bench / f"{name}.pdf").write_bytes(b"%PDF")
            (bench / f"{name}-str.xml").write_text(truth)
        os.replace(workbook(folder, "a.xlsx", good, ["Name", "Score"]), first / "a.pdf.xlsx")
        os.replace(workbook(folder, "b.xlsx", good, ["Name", "Score"]), second / "b.pdf.xlsx")
        os.replace(workbook(folder, "c.xlsx", '<c r="A1" t="s"><v>7</v></c>', ["Name"]), first / "c.pdf.xlsx")
        os.replace(workbook(folder, "d.xlsx", '<c t="s"><v>0</v></c>', ["Name"]), first / "d.pdf.xlsx")
        with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            icdar.main([str(bench), str(root / "icdar.json"), str(first), str(second)])
        docs = {d["file"]: d["found"] for d in json.loads((root / "icdar.json").read_text())["files"]}
        (root / "olm" / "pdfs" / "s").mkdir(parents=True)
        for name in ("x", "y"):
            (root / "olm" / "pdfs" / "s" / f"{name}.pdf").write_bytes(b"%PDF")
        (root / "olm" / "s.jsonl").write_text("".join(json.dumps(
            {"pdf": f"s/{n}.pdf", "page": 1, "id": n, "type": "present", "text": "kept words"}) + "\n" for n in "xy"))
        (first / "s").mkdir()
        (second / "s").mkdir()
        (first / "s" / "x.pdf.md").write_text("Some kept words.")
        (second / "s" / "y.pdf.md").write_text("More kept words.")
        with contextlib.redirect_stdout(io.StringIO()), contextlib.redirect_stderr(io.StringIO()):
            olm.main([str(root / "olm"), str(root / "olm.json"), str(first), str(second)])
        olm_result = json.loads((root / "olm.json").read_text())
    return [("icdar reads every outputs folder", docs.get("a.pdf") == 1 and docs.get("b.pdf") == 1),
            ("icdar survives bad shared index and missing r", docs.get("c.pdf") == 0 and docs.get("d.pdf") == 0),
            ("olmocr reads every outputs folder", olm_result["missingOutputs"] == 0
             and olm_result["suites"]["s"]["passed"] == 2)]


STUBS = {
    "docker": '#!/bin/sh\nfor a in "$@"; do printf "%s\\n" "$a"; done >> "$STUB_LOG"\necho "--end--" >> "$STUB_LOG"\n'
              # STUB_KEEP=<container path> copies that mount's host file to STUB_KEPT, since scripts delete temp mounts.
              '[ -z "${STUB_KEEP:-}" ] || for a in "$@"; do case "$a" in *":${STUB_KEEP:-}:ro") cp "${a%%:*}" "$STUB_KEPT" ;; esac; done\n'
              'exit "${STUB_DOCKER_RC:-0}"\n',
    "javac": '#!/bin/sh\n[ "$1" = -version ] && echo "javac 25"\nexit 0\n',
    "run-shard.sh": '#!/bin/sh\nmkdir -p "$(dirname "$0")/results/$1/$2/$3"\nexit "${SHARD_RC:-0}"\n',
    "fidelity.sh": '#!/bin/sh\ntouch "$2"\nexit "${FID_RC:-0}"\n',
    "svg_chromium.sh": "#!/bin/sh\nexit 0\n",
}


class Scripts:
    """Runs the shell scripts with docker and javac stubbed out, recording every docker call."""

    def __init__(self, root):
        self.root, self.bin, self.log = root, root / "bin", root / "docker.log"
        self.bin.mkdir()
        for name in ("docker", "javac"):
            (self.bin / name).write_text(STUBS[name])
            (self.bin / name).chmod(0o755)

    def run(self, script, *args, cwd=None, here=HERE, **env):
        self.log.write_text("")
        full = {**os.environ, "PATH": f"{self.bin}:{os.environ['PATH']}", "STUB_LOG": str(self.log), **env}
        p = subprocess.run(["sh", str(here / script), *map(str, args)], cwd=cwd or self.root, env=full,
                           capture_output=True, text=True, timeout=120)
        calls = [c.strip("\n").split("\n") for c in self.log.read_text().split("--end--\n") if c.strip()]
        return p.returncode, p.stdout + p.stderr, calls

    def copy(self, *names):
        here = self.root / "tool"
        here.mkdir()
        for n in names:
            shutil.copy(HERE / n, here / n)
        for n in ("run-shard.sh", "fidelity.sh", "svg_chromium.sh"):
            (here / n).write_text(STUBS[n])
        return here


def mounted(call, host, target):
    return any(a == f"{host}:{target}" or a == f"{host}:{target}:ro" for a in call)


def script_cases():
    out = []
    with tempfile.TemporaryDirectory() as folder:
        root = pathlib.Path(folder).resolve()
        sh = Scripts(root)
        (root / "bench").mkdir()
        (root / "out 0").mkdir()
        (root / "out1").mkdir()
        rc, _, calls = sh.run("score.sh", "score_icdar.py", "missing", "r.json", "out1")
        out.append(("score refuses a missing benchmark", rc == 2 and not calls))
        rc, _, calls = sh.run("score.sh", "score_icdar.py", "bench", "r.json", "out1", "gone")
        out.append(("score refuses a missing outputs folder", rc == 2 and not calls))
        rc, _, calls = sh.run("score.sh", "score_icdar.py", "bench", "r.json", "out 0", "out1")
        call = calls[0] if calls else []
        out.append(("score mounts every outputs folder", rc == 0 and mounted(call, root / "bench", "/score/bench")
                    and mounted(call, root / "out 0", "/score/outputs/0")
                    and mounted(call, root / "out1", "/score/outputs/1")
                    and call[-4:] == ["/score/bench", "/score/result.json", "/score/outputs/0", "/score/outputs/1"]))

        rc, text, _ = sh.run("status.sh", "no-such-label")
        out.append(("status lists no shards for an empty label", rc == 0 and "*" not in text))

        (root / "results" / "empty" / "e" / "s").mkdir(parents=True)
        (root / "results" / "empty" / "e" / "s" / "files.jsonl").write_text("")
        rc, _, calls = sh.run("features.sh", "missing", RESULTS=root / "results")
        rc2, _, calls2 = sh.run("features.sh", "empty", RESULTS=root / "results", OUT=root / "f.jsonl")
        out.append(("features refuses a run with no keys", rc == 1 and rc2 == 1 and not calls and not calls2))
        (root / "results" / "one" / "e" / "s").mkdir(parents=True)
        (root / "results" / "one" / "e" / "s" / "files.jsonl").write_text('{"corpus": "c", "file": "a.docx"}\n')
        rc, _, calls = sh.run("features.sh", "one", RESULTS=root / "results", OUT=root / "f.jsonl",
                              STUB_KEEP="/report/keys.tsv", STUB_KEPT=root / "keys.tsv")
        kept = (root / "keys.tsv").read_text() if (root / "keys.tsv").exists() else ""
        out.append(("features mounts the run's keys", rc == 0 and len(calls) == 1 and kept == "c\ta.docx\n"))

        (root / "refs").mkdir()
        rc, text, calls = sh.run("gate.sh", "x.jar", "quick", root / "gate", OFFICE_REF=root / "nowhere")
        out.append(("gate checks the OFFICE_REF folder", rc == 3 and str(root / "nowhere") in text))
        (root / "used").mkdir()
        (root / "used" / "files.jsonl").write_text("{}\n")
        rc, text, _ = sh.run("gate.sh", "x.jar", "quick", root / "used", OFFICE_REF=root / "refs")
        out.append(("gate refuses a folder holding a run", rc == 3 and "already holds a run" in text))

        tool = sh.copy("fid-chain.sh", "score_fidelity.py", "corpora.tsv")
        chain = lambda *a, **env: sh.run("fid-chain.sh", "lab", "office-convert", *a, here=tool, **env)[:2]
        missing = chain("s1", REFS="1", OFFICE_REF=root / "nowhere")
        empty = chain("s1", REFS="1", OFFICE_REF=root / "refs")
        (root / "badrefs" / "word").mkdir(parents=True)
        (root / "badrefs" / "word" / "index.jsonl").write_text("{not json\n")
        broken = chain("s1", REFS="1", OFFICE_REF=root / "badrefs")
        out.append(("fid-chain refuses missing, empty or broken references",
                    missing[0] == 1 and empty[0] == 1 and "no office references" in empty[1]
                    and broken[0] == 1 and "reference list failed" in broken[1]))
        out.append(("fid-chain fails when a shard fails", chain("s1", "s2", SHARD_RC="1")[0] == 1))
        failed = chain("s1", FID_RC="1")
        out.append(("fid-chain fails when scoring fails", failed[0] == 1 and "fidelity failed for s1" in failed[1]))
        out.append(("fid-chain passes when all is scored", chain("s1")[0] == 0))

        results = root / "res ults"
        (results / "m").mkdir(parents=True)
        (root / "site" / "examples").mkdir(parents=True)
        (root / "site" / "examples" / "old.png").write_text("x")
        rc, _, calls = sh.run("photos.sh", root / "site", "m", RESULTS=results, STUB_DOCKER_RC="1")
        kept = (root / "site" / "examples" / "old.png").exists()
        out.append(("photos keep examples when rendering fails", rc != 0 and kept))
        rc, _, calls = sh.run("photos.sh", root / "site", "m", RESULTS=results)
        call = calls[0] if calls else []
        out.append(("photos render without office references", rc == 0 and mounted(call, results / "m", "/results/m")
                    and not any("office-ref" in a for a in call)
                    and not (root / "site" / "examples" / "old.png").exists()))
        ignored = root / "site" / "examples" / ".gitignore"
        out.append(("photos keep examples out of git", ignored.is_file() and ignored.read_text() == "*\n"))

        shard = root / "shards"
        done = shard / "results" / "lab" / "office-convert" / "s1"
        done.mkdir(parents=True)
        (done / "machine.json").write_text('{"finished": "2026-01-01T00:00:00Z"}')
        shutil.copy(HERE / "run-shard.sh", shard / "run-shard.sh")
        (shard / "shards.txt").write_text("s1|c|\n")
        (shard / "run.sh").write_text("exit 1\n")
        (sh.bin / "sleep").write_text("#!/bin/sh\nexit 0\n")
        (sh.bin / "sleep").chmod(0o755)
        rc, text, _ = sh.run("run-shard.sh", "lab", "office-convert", "s1", here=shard, MAX_ATTEMPTS="1")
        out.append(("shard ignores an earlier run's finished mark", rc == 1 and "gave up" in text))
        (sh.bin / "sleep").unlink()

        (root / "shard" / "keep").mkdir(parents=True)
        rc, _, _ = sh.run("svg_chromium.sh", root / "shard", FONTS=root / "cache" / "fonts", STUB_DOCKER_RC="1")
        out.append(("failed font extraction is not cached", rc != 0 and not (root / "cache" / "fonts").exists()))

        rc, _, calls = sh.run("run.sh", "--limit=0", OUT="rel/run", JAR=root / "x.jar", CORPUS=root)
        out.append(("run mounts a relative output folder", rc == 0 and bool(calls)
                    and mounted(calls[0], root / "rel" / "run", "/out")))
        (root / "work.tsv").write_text("corpus\tconversion\tfile\tproblems\nc\tpdf\ta\tvisual\n")
        rc, _, calls = sh.run("triage.sh", root / "work.tsv", "rel/tri", OFFICE_REF=root / "refs", JAR=root / "x.jar",
                              CORPUS=root)
        last = calls[-1] if calls else []
        out.append(("triage mounts its output and OFFICE_REF", rc == 0 and len(calls) == 2
                    and mounted(last, root / "rel" / "tri", "/score/out")
                    and mounted(last, root / "refs", "/score/office-ref") and "OFFICE_REF=/score/office-ref" in last))
    return out


def photo_cases():
    cands = [{"conversion": "pdf", "against": "libreoffice", "corpus": "c", "file": f"f{i}", "gap": g}
             for i, g in enumerate((0.3, 0.1, 0.0, -0.01, -0.2, -0.4))]
    picks = photos.pick(cands)
    kinds = [(p["kind"], p["file"]) for p in picks]
    panel = (photos.WIDTHS[0], 700, [b"\x00" * photos.WIDTHS[0]] * 700)
    width, height, rows = photos.compose([panel] * 3, int(photos.WIDTHS[0] * 1.42))
    data = photos.png(width, height, rows)
    return [("photos pick both directions", kinds == [("ahead", "f0"), ("ahead", "f1"), ("behind", "f5"),
                                                      ("behind", "f4"), ("typical", "f2")]),
            ("photos pick is deterministic", photos.pick(list(reversed(cands))) == picks),
            ("photos fit 1600 px", width <= 1600 and data.startswith(b"\x89PNG")),
            ("photos png is deterministic", photos.png(width, height, rows) == data)]


def main():
    ok = True
    for name, test, md, want in olmocr_cases():
        got = bool(olm.RUNNERS[test["type"]](test, md))
        ok &= got == want
        print(f"olmocr   {name:32s} {'PASS' if got == want else 'FAIL'}")
    for group, cases in (("analysis", analysis_cases()), ("measure", printed_text_cases()),
                         ("report", version_cases()), ("compare", compare_cases()),
                         ("fidelity", reference_list_cases()), ("exporter", exporter_cases()),
                         ("report", public_report_cases()), ("report", overlay_cases()),
                         ("report", scenario_cases()), ("photos", photo_cases()),
                         ("fetch", fetch_cases()), ("photos", pgm_cases()), ("triage", triage_cases()),
                         ("features", features_cases()), ("fidelity", resume_cases()),
                         ("bench", benchmark_cases()), ("scripts", script_cases())):
        for name, passed in cases:
            ok &= passed
            print(f"{group:8s} {name:32s} {'PASS' if passed else 'FAIL'}")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
