import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # runs under python3 -I, which drops the script folder
import analysis
import score_olmocr as olm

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
    return results


def main():
    ok = True
    for name, test, md, want in olmocr_cases():
        got = bool(olm.RUNNERS[test["type"]](test, md))
        ok &= got == want
        print(f"olmocr   {name:32s} {'PASS' if got == want else 'FAIL'}")
    for name, passed in analysis_cases():
        ok &= passed
        print(f"analysis {name:32s} {'PASS' if passed else 'FAIL'}")
    sys.exit(0 if ok else 1)


if __name__ == "__main__":
    main()
