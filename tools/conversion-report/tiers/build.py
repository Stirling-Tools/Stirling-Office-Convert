import argparse
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
QUICK_SIZE = 300


def corpora():
    out = {}
    for line in (HERE.parent / "corpora.tsv").read_text().splitlines()[1:]:
        f = line.split("\t")
        if len(f) >= 5:
            out[f[0]] = {"ext": set(f[2].split(",")), "conversions": f[3].split(","), "public": f[4] == "public"}
    return out


def referenced(refs, public_only):
    cs, keys = corpora(), {}
    for index in sorted(Path(refs).glob("*/index.jsonl")):
        for line in index.read_text().splitlines():
            r = json.loads(line)
            c = cs.get(r["corpus"])
            ext = r["file"].rsplit(".", 1)[-1].lower()
            if r.get("status") == "ok" and c and "pdf" in c["conversions"] and ext in c["ext"] \
                    and (c["public"] or not public_only):
                keys[(r["corpus"], "pdf", r["file"])] = ext
    return keys


def names(body):
    body = re.sub(r"`[^`]*`", " ", body.split("<!-- This is an auto-generated")[0])
    return {t.strip(".-_") for t in re.split(r"[^\w.\-]+", body) if t.strip(".-_")}


def named(tokens, keys):
    found = {}
    for key in keys:
        base = key[2].rsplit("/", 1)[-1]
        stem = base.rsplit(".", 1)[0]
        if base in tokens or stem in tokens and len(stem) >= 5 and re.search(r"[\d_\-]|[a-z][A-Z]", stem):
            found[key] = base if base in tokens else stem
    return found


def pinned(prs, keys):
    rows = {}
    for n in prs:
        body = json.loads(subprocess.run(["gh", "pr", "view", str(n), "-R", "Stirling-Tools/Stirling-Office-Convert",
                                          "--json", "body"], capture_output=True, text=True, check=True).stdout)["body"]
        for key in sorted(named(names(body), keys)):
            rows.setdefault(key, f"pr{n}")
    return rows


def rank(key):
    return hashlib.sha256("\t".join(key).encode()).hexdigest()


def quick(keys, pins, size=QUICK_SIZE):
    chosen = {k: why for k, why in pins.items() if k in keys}
    groups = {}
    for k in sorted(set(keys) - set(chosen), key=rank):
        groups.setdefault((k[0], keys[k]), []).append(k)
    i = 0
    while len(chosen) < size and any(len(g) > i for g in groups.values()):
        for g in sorted(groups):
            if len(groups[g]) > i and len(chosen) < size:
                chosen[groups[g][i]] = "sample"
        i += 1
    return chosen


def write(rows, out):
    lines = ["corpus\tconversion\tfile\twhy"] + ["\t".join([*k, why]) for k, why in sorted(rows.items())]
    out.write("\n".join(lines) + "\n")


def main():
    ap = argparse.ArgumentParser(description="Build regression gate tiers from the Office reference index")
    ap.add_argument("tier", choices=["quick", "full", "pinned"])
    ap.add_argument("--refs", default=str(HERE.parent / "results" / "office-ref"))
    ap.add_argument("--prs", default="212-229")
    a = ap.parse_args()
    if a.tier == "full":
        write({k: "reference" for k in referenced(a.refs, False)}, sys.stdout)
        return
    keys = referenced(a.refs, True)
    if a.tier == "pinned":
        lo, hi = map(int, a.prs.split("-"))
        write(pinned(range(lo, hi + 1), keys), sys.stdout)
        return
    pins = {}
    for line in (HERE / "pinned.tsv").read_text().splitlines()[1:]:
        f = line.split("\t")
        pins[tuple(f[:3])] = f[3]
    write(quick(keys, pins), sys.stdout)


if __name__ == "__main__":
    main()
