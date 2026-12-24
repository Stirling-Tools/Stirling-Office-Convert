import json
import pathlib
import re
import sys
import unicodedata
from collections import Counter, defaultdict
from html.parser import HTMLParser

REPLACEMENTS = {"‘": "'", "’": "'", "‚": "'", "“": '"', "”": '"', "„": '"', "＿": "_", "–": "-", "—": "-",
                "‑": "-", "‒": "-", "−": "-", "µ": "μ"}
DISALLOWED = re.compile("[一-鿿぀-ゟ゠-ヿ\U0001F600-\U0001F64F\U0001F300-\U0001F5FF"
                        "\U0001F680-\U0001F6FF\U0001F1E0-\U0001F1FF]")


def normalize_text(s):
    if s is None:
        return None
    s = re.sub(r"<br/?>", " ", s)
    s = re.sub(r"\*\*(.*?)\*\*", r"\1", s)
    s = re.sub(r"__(.*?)__", r"\1", s)
    s = re.sub(r"</?b>", "", s)
    s = re.sub(r"</?i>", "", s)
    s = re.sub(r"(\*\*|__)(.*?)\1", r"\2", s)
    s = re.sub(r"(\*|_)(.*?)\1", r"\2", s)
    s = re.sub(r"\s+", " ", s)
    s = unicodedata.normalize("NFC", s)
    for a, b in REPLACEMENTS.items():
        s = s.replace(a, b)
    return s


def lcs_masks(pattern):
    masks = defaultdict(int)
    for i, ch in enumerate(pattern):
        masks[ch] |= 1 << i
    return masks


def lcs_len(pattern, masks, text):
    m = len(pattern)
    full = (1 << m) - 1
    s = full
    for ch in text:
        u = s & masks.get(ch, 0)
        s = ((s + u) | (s - u)) & full
    return m - bin(s).count("1")


def ratio(a, b):
    if not a and not b:
        return 1.0
    return 2 * lcs_len(a, lcs_masks(a), b) / (len(a) + len(b))


def partial_ratio(a, b, threshold=None):
    short, long = (a, b) if len(a) <= len(b) else (b, a)
    if not short:
        return 1.0 if not long else 0.0
    if short in long:
        return 1.0
    m = len(short)
    masks = lcs_masks(short)
    need = Counter(short)
    have = Counter()
    overlap = 0
    best = 0.0
    n = len(long)
    for end in range(1, n + m):
        if end <= n:
            ch = long[end - 1]
            if have[ch] < need[ch]:
                overlap += 1
            have[ch] += 1
        start = end - m
        if start > 0:
            ch = long[start - 1]
            have[ch] -= 1
            if have[ch] < need[ch]:
                overlap -= 1
        lo, hi = max(0, start), min(n, end)
        size = hi - lo
        if size <= 0:
            continue
        bound = 2 * overlap / (m + size)
        if bound <= best or (threshold is not None and bound < threshold):
            continue
        r = 2 * lcs_len(short, masks, long[lo:hi]) / (m + size)
        if r > best:
            best = r
            if threshold is not None and best >= threshold:
                return best
    return best


def near_match_ends(pattern, text, k):
    m = len(pattern)
    prev = list(range(m + 1))
    ends = []
    for j, ch in enumerate(text):
        cur = [0] * (m + 1)
        for i in range(1, m + 1):
            cost = 0 if pattern[i - 1] == ch else 1
            cur[i] = min(prev[i - 1] + cost, prev[i] + 1, cur[i - 1] + 1)
        if cur[m] <= k:
            ends.append(j + 1)
        prev = cur
    return ends


def near_match_starts(pattern, text, k):
    if k == 0:
        starts, i = [], text.find(pattern)
        while i >= 0:
            starts.append(i)
            i = text.find(pattern, i + 1)
        return starts
    n = len(text)
    return [n - e for e in near_match_ends(pattern[::-1], text[::-1], k)]


class Table:
    def __init__(self, cell_text, headings, up, down, left, right):
        self.cell_text = cell_text
        self.headings = headings
        self.up = up
        self.down = down
        self.left = left
        self.right = right

    def walk(self, start, relation):
        found, ends, seen, todo = set(), set(), set(), {start}
        while todo:
            cur = todo.pop()
            seen.add(cur)
            if cur in self.headings:
                found.add(cur)
            if not relation.get(cur):
                ends.add(cur)
            else:
                todo |= relation[cur] - seen
        found.discard(start)
        ends.discard(start)
        return found or ends


def build_table(row_specs):
    if not row_specs:
        return None
    cell_text, headings, meta, occupancy, active = {}, set(), {}, [], []
    for r, cells in enumerate(row_specs):
        entries, col, idx = [], 0, 0
        while idx < len(cells) or col < len(active):
            if col < len(active) and active[col] is not None:
                cid, remaining = active[col]
                entries.append(cid)
                active[col] = (cid, remaining - 1) if remaining > 1 else None
                col += 1
                continue
            if idx >= len(cells):
                if col < len(active):
                    entries.append(None)
                    col += 1
                    continue
                break
            text, rowspan, colspan, heading = cells[idx]
            idx += 1
            cid = (r, col)
            cell_text[cid] = text
            if heading:
                headings.add(cid)
            meta[cid] = (r, col, rowspan, colspan)
            if len(active) < col + colspan:
                active.extend([None] * (col + colspan - len(active)))
            for off in range(colspan):
                entries.append(cid)
                active[col + off] = (cid, rowspan - 1) if rowspan > 1 else None
            col += colspan
        occupancy.append(entries)
    while any(e is not None for e in active):
        entries = []
        for c, e in enumerate(active):
            if e is None:
                entries.append(None)
                continue
            cid, remaining = e
            entries.append(cid)
            active[c] = (cid, remaining - 1) if remaining > 1 else None
        occupancy.append(entries)
    if not cell_text:
        return None
    cols = {i for row in occupancy for i, v in enumerate(row) if v is not None}
    if not cols:
        return None
    width = max(cols) + 1
    for row in occupancy:
        row.extend([None] * (width - len(row)))
        del row[width:]
    height = len(occupancy)
    up, down, left, right = (defaultdict(set) for _ in range(4))
    for cid, (r0, c0, rs, cs) in meta.items():
        r1, c1 = r0 + rs - 1, c0 + cs - 1
        for r in range(r0, r1 + 1):
            for c in range(c1 + 1, width):
                n = occupancy[r][c]
                if n is not None and n != cid:
                    right[cid].add(n)
                    break
            for c in range(c0 - 1, -1, -1):
                n = occupancy[r][c]
                if n is not None and n != cid:
                    left[cid].add(n)
                    break
        for c in range(c0, c1 + 1):
            for r in range(r1 + 1, height):
                n = occupancy[r][c]
                if n is not None and n != cid:
                    down[cid].add(n)
                    break
            for r in range(r0 - 1, -1, -1):
                n = occupancy[r][c]
                if n is not None and n != cid:
                    up[cid].add(n)
                    break
    return Table(cell_text, headings, *({k: set(rel[k]) for k in cell_text} for rel in (up, down, left, right)))


def markdown_rows(lines):
    sep = None
    for i, line in enumerate(lines):
        body = line.replace("|", "").strip()
        if body and all(c in "- :" for c in body):
            sep = i
            break
    rows = []
    for i, line in enumerate(lines):
        if i == sep or (line.strip() and all(c in "- :|" for c in line)):
            continue
        cells = [c.strip() for c in line.split("|")]
        if cells and cells[0] == "":
            cells = cells[1:]
        if cells and cells[-1] == "":
            cells = cells[:-1]
        if cells:
            rows.append(cells)
    return rows


def parse_markdown_tables(content):
    tables, block = [], []
    for line in content.strip().split("\n") + [""]:
        if "|" in line:
            block.append(line)
            continue
        if len(block) >= 2:
            rows = markdown_rows(block)
            if rows:
                t = build_table([[(c, 1, 1, r == 0 or i == 0) for i, c in enumerate(row)] for r, row in enumerate(rows)])
                if t:
                    tables.append(t)
        block = []
    return tables


def span(value):
    try:
        v = int(value)
    except (TypeError, ValueError):
        return 1
    return v if v > 0 else 1


class HtmlTables(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.tables = []
        self.stack = []

    def handle_starttag(self, tag, attrs):
        a = dict(attrs)
        if tag == "table":
            self.stack.append({"rows": [], "row": None, "cell": None, "thead": False})
        elif not self.stack:
            return
        t = self.stack[-1] if self.stack else None
        if tag == "thead":
            t["thead"] = True
        elif tag == "tr":
            t["row"] = []
            t["rows"].append((t["row"], t["thead"]))
        elif tag in ("td", "th") and t["row"] is not None:
            t["cell"] = {"text": [], "rowspan": a.get("rowspan"), "colspan": a.get("colspan"), "th": tag == "th"}
            t["row"].append(t["cell"])
        elif tag == "br" and t["cell"] is not None:
            t["cell"]["text"].append("\n")

    def handle_endtag(self, tag):
        if not self.stack:
            return
        t = self.stack[-1]
        if tag == "thead":
            t["thead"] = False
        elif tag in ("td", "th"):
            t["cell"] = None
        elif tag == "table":
            self.stack.pop()
            total = len(t["rows"])
            specs = []
            for r, (cells, thead) in enumerate(t["rows"]):
                spec = []
                for c in cells:
                    rs = span(c["rowspan"])
                    if isinstance(c["rowspan"], str) and c["rowspan"].strip() == "0":
                        rs = max(1, total - r)
                    spec.append(("".join(c["text"]).strip(), rs, span(c["colspan"]), c["th"] or thead))
                specs.append(spec)
            if specs:
                table = build_table(specs)
                if table:
                    self.tables.append(table)

    def handle_data(self, data):
        if self.stack and self.stack[-1]["cell"] is not None:
            self.stack[-1]["cell"]["text"].append(data)


def parse_html_tables(content):
    p = HtmlTables()
    p.feed(content)
    return p.tables


def run_presence(t, md):
    ref = normalize_text(t["text"])
    md = normalize_text(md)
    if not t.get("case_sensitive", True):
        ref, md = ref.lower(), md.lower()
    first, last = t.get("first_n"), t.get("last_n")
    if first and last:
        md = md[:first] + md[-last:]
    elif first:
        md = md[:first]
    elif last:
        md = md[-last:]
    k = t.get("max_diffs", 0)
    threshold = 1.0 - k / (len(ref) or 1)
    found = ref in md if k == 0 else partial_ratio(ref, md, threshold) >= threshold
    return found if t["type"] == "present" else not found


def run_order(t, md):
    md = normalize_text(md)
    k = t.get("max_diffs", 0)
    before = near_match_starts(normalize_text(t["before"]), md, k)
    after = near_match_starts(normalize_text(t["after"]), md, k)
    return bool(before and after and min(before) < max(after))


def similar(expected, text, k):
    return ratio(expected, normalize_text(text)) >= max(0.5, 1.0 - k / (len(expected) or 1))


def run_table(t, md):
    k = t.get("max_diffs", 0)
    cell = normalize_text(t["cell"])
    tables = ([] if t.get("ignore_markdown_tables") else parse_markdown_tables(md)) + parse_html_tables(md)
    checks = [(normalize_text(t.get(name) or ""), name) for name in
              ("up", "down", "left", "right", "left_heading", "top_heading")]
    checks = [(v, n) for v, n in checks if v]
    for table in tables:
        for rc, text in table.cell_text.items():
            if not similar(cell, text, k):
                continue
            ok = True
            for expected, name in checks:
                if name == "left_heading":
                    others = table.walk(rc, table.left)
                elif name == "top_heading":
                    others = table.walk(rc, table.up)
                else:
                    others = getattr(table, name)[rc]
                if not any(similar(expected, table.cell_text[o], k) for o in others):
                    ok = False
                    break
            if ok:
                return True
    return False


def trailing_repeats(content, size):
    text = re.sub(r"\s+", " ", content)
    if len(text) < size:
        return 0
    target, count, pos = text[-size:], 0, len(text) - size
    while pos >= 0 and text[pos:pos + size] == target:
        count += 1
        pos -= size
    return count


def run_baseline(t, md):
    base = len("".join(c for c in md if c.isalnum()).strip())
    if t.get("max_length") is not None:
        if t.get("max_length_skips_image_alt_tags"):
            base = len("".join(c for c in re.sub(r"!\[.*?\]\(.*?\)", "", md) if c.isalnum()).strip())
        return base <= t["max_length"]
    if base == 0:
        return False
    if any(trailing_repeats(md, n) > t.get("max_repeats", 30) for n in range(1, 6)):
        return False
    return not (t.get("check_disallowed_characters", True) and DISALLOWED.search(md))


EMBEDDED_DATA = re.compile(r"\(data:[^)]*\)")


def without_embedded_data(md):
    return EMBEDDED_DATA.sub("()", md)


RUNNERS = {"present": run_presence, "absent": run_presence, "order": run_order, "table": run_table,
           "baseline": run_baseline}


def first_output(outputs, name):
    return next((d / name for d in outputs if (d / name).exists()), None)


def main(argv=None):
    argv = sys.argv[1:] if argv is None else argv
    bench = pathlib.Path(argv[0])
    target = pathlib.Path(argv[1])
    outputs = [pathlib.Path(a) for a in argv[2:]]
    suites = {}
    for jsonl in sorted(bench.glob("*.jsonl")):
        suites[jsonl.stem] = [json.loads(line) for line in jsonl.read_text().splitlines() if line.strip()]
    pdfs = sorted(p.relative_to(bench / "pdfs").as_posix() for p in (bench / "pdfs").rglob("*.pdf"))
    suites["baseline"] = [{"pdf": p, "page": 1, "id": f"{p}_baseline", "type": "baseline"} for p in pdfs]
    result = {"suites": {}, "types": {}}
    by_type = defaultdict(lambda: [0, 0])
    missing = 0
    per_file = defaultdict(lambda: {"passed": 0, "scored": 0, "failed": []})
    for name, tests in suites.items():
        passed = scored = unscored = 0
        for t in tests:
            runner = RUNNERS.get(t["type"])
            if runner is None:
                unscored += 1
                continue
            md_file = first_output(outputs, t["pdf"] + ".md")
            md = without_embedded_data(md_file.read_text(encoding="utf-8", errors="replace")) if md_file else None
            if md is None:
                missing += 1
            ok = md is not None and runner(t, md)
            entry = per_file[t["pdf"]]
            entry["passed"] += ok
            entry["scored"] += 1
            if not ok:
                entry["failed"].append(t["type"] + ": " + t["id"])
            passed += ok
            scored += 1
            by_type[t["type"]][0] += ok
            by_type[t["type"]][1] += 1
        result["suites"][name] = {"passed": passed, "scored": scored, "unscored": unscored}
        print(name, passed, scored, file=sys.stderr, flush=True)
    for k, (p, n) in by_type.items():
        result["types"][k] = {"passed": p, "scored": n}
    rates = [s["passed"] / s["scored"] for s in result["suites"].values() if s["scored"]]
    result["score"] = sum(rates) / len(rates) if rates else 0.0
    result["missingOutputs"] = missing
    result["files"] = {k: per_file[k] for k in sorted(per_file)}
    target.write_text(json.dumps(result, indent=2) + "\n")
    print(json.dumps({k: v for k, v in result.items() if k != "files"}, indent=2))


if __name__ == "__main__":
    main()
