#!/usr/bin/env python3
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tarfile
import urllib.parse
import urllib.request
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
COLUMNS = ["source", "corpora", "kind", "url", "rev", "sha256", "dest", "select", "exclude", "options", "files",
           "tree_sha256", "licence", "note"]
KINDS = ("git", "archive", "hf", "none")
HEX40 = re.compile(r"^[0-9a-f]{40}$")
HEX64 = re.compile(r"^[0-9a-f]{64}$")
ARCHIVE_EXT = (".tar.gz", ".tgz", ".tar.bz2", ".zip")


class ManifestError(ValueError):
    pass


def parse_options(text):
    opts = {}
    for part in filter(None, (p.strip() for p in (text or "").split(","))):
        key, _, value = part.partition("=")
        if key == "flat":
            opts["flat"] = True
        elif key in ("strip", "every") and value.isdigit() and int(value) > 0:
            opts[key] = int(value)
        elif key == "suffix" and value and "/" not in value:
            opts["suffix"] = value
        else:
            raise ManifestError(f"bad option {part!r}")
    return opts


def safe_rel(path):
    return bool(path) and not path.startswith("/") and "\\" not in path and ".." not in path.split("/")


def parse_sources(text):
    lines = [l for l in text.splitlines() if l.strip() and not l.startswith("#")]
    if not lines or lines[0].split("\t") != COLUMNS:
        raise ManifestError("header must be: " + "\t".join(COLUMNS))
    rows, seen, dests = [], set(), set()
    for n, line in enumerate(lines[1:], 2):
        cells = line.split("\t")
        if len(cells) != len(COLUMNS):
            raise ManifestError(f"line {n}: {len(cells)} fields, want {len(COLUMNS)}")
        r = dict(zip(COLUMNS, cells))
        where = f"line {n} ({r['source']})"
        if not re.match(r"^[A-Za-z0-9][A-Za-z0-9_.-]*$", r["source"]) or r["source"] in seen:
            raise ManifestError(f"{where}: bad or duplicate source")
        seen.add(r["source"])
        if r["kind"] not in KINDS:
            raise ManifestError(f"{where}: kind must be one of {KINDS}")
        r["corpora"] = [c for c in r["corpora"].split(",") if c]
        if not r["corpora"] or not safe_rel(r["dest"]):
            raise ManifestError(f"{where}: needs corpora and a relative dest")
        if r["kind"] != "none":
            if r["dest"] in dests:
                raise ManifestError(f"{where}: dest {r['dest']} used twice")
            dests.add(r["dest"])
            if not r["url"].startswith("https://"):
                raise ManifestError(f"{where}: url must be https")
            if r["kind"] in ("git", "hf") and not HEX40.match(r["rev"]):
                raise ManifestError(f"{where}: rev must be a full commit id")
            if r["kind"] == "archive" and not (HEX64.match(r["sha256"]) or r["sha256"] == "unverified"):
                raise ManifestError(f"{where}: sha256 must be 64 hex or unverified")
            if r["kind"] == "archive" and not r["url"].endswith(ARCHIVE_EXT):
                raise ManifestError(f"{where}: unknown archive type")
            if r["tree_sha256"] and not HEX64.match(r["tree_sha256"]):
                raise ManifestError(f"{where}: bad tree_sha256")
            if r["files"] and not r["files"].isdigit():
                raise ManifestError(f"{where}: files must be a count")
            for key in ("select", "exclude"):
                try:
                    re.compile(r[key])
                except re.error as e:
                    raise ManifestError(f"{where}: bad {key} regex: {e}")
        r["options"] = parse_options(r["options"])
        rows.append(r)
    return rows


def load_sources(path):
    with open(path, encoding="utf-8") as f:
        return parse_sources(f.read())


def corpus_ids(path):
    with open(path, encoding="utf-8") as f:
        lines = [l.rstrip("\n").split("\t") for l in f if l.strip()]
    col = lines[0].index("id")
    return [l[col] for l in lines[1:]]


def uncovered(rows, ids):
    have = {c for r in rows for c in r["corpora"]}
    return [i for i in ids if i not in have]


def targets(names, row):
    sel, exc, opts = re.compile(row["select"]), re.compile(row["exclude"]) if row["exclude"] else None, row["options"]
    for name in names:
        if not safe_rel(name):
            raise ManifestError(f"{row['source']}: unsafe member {name!r}")
    picked = sorted(n for n in set(names) if sel.search(n) and not (exc and exc.search(n)))
    if "every" in opts:
        picked = picked[::opts["every"]]
    out, used = [], set()
    for name in picked:
        parts = name.split("/")
        if opts.get("flat"):
            parts = parts[-1:]
        elif "strip" in opts:
            if len(parts) <= opts["strip"]:
                continue
            parts = parts[opts["strip"]:]
        target = "/".join(parts) + opts.get("suffix", "")
        if target in used:
            raise ManifestError(f"{row['source']}: two members map to {target}")
        used.add(target)
        out.append((name, target))
    return out


def file_sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while chunk := f.read(1 << 20):
            h.update(chunk)
    return h.hexdigest()


def tree_digest(folder):
    entries = []
    for base, dirs, files in os.walk(folder):
        for name in files + [d for d in dirs if os.path.islink(os.path.join(base, d))]:
            path = os.path.join(base, name)
            if os.path.islink(path) or not os.path.isfile(path):
                raise ManifestError(f"not a regular file: {path}")
            entries.append((os.path.relpath(path, folder).replace(os.sep, "/"), path))
    lines = sorted(f"{rel}\t{file_sha256(path)}\n".encode() for rel, path in entries)
    return hashlib.sha256(b"".join(lines)).hexdigest(), len(lines)


def log(*a):
    print(*a, flush=True)


def git(cache, *args, **kw):
    return subprocess.run(["git", "-C", cache, *args], check=True, stdout=subprocess.PIPE, **kw).stdout


def git_members(row, root):
    cache = os.path.join(root, "_git", row["source"])
    if not os.path.isdir(os.path.join(cache, ".git")):
        os.makedirs(cache, exist_ok=True)
        git(cache, "init", "-q")
        git(cache, "remote", "add", "origin", row["url"])
    have = subprocess.run(["git", "-C", cache, "cat-file", "-e", row["rev"] + "^{commit}"],
                          stderr=subprocess.DEVNULL).returncode == 0
    if not have:
        git(cache, "fetch", "-q", "--depth", "1", "--filter=blob:none", "origin", row["rev"])
    tree = git(cache, "ls-tree", "-r", "-z", row["rev"]).split(b"\0")
    names = []
    for entry in filter(None, tree):
        meta, path = entry.split(b"\t", 1)
        mode, kind, _ = meta.split(b" ")
        if kind == b"blob" and mode in (b"100644", b"100755"):
            names.append(path.decode())
    return cache, names


def fetch_git(row, root, stage):
    cache, names = git_members(row, root)
    pairs = targets(names, row)
    spec = "".join(name + "\0" for name, _ in pairs).encode()
    env = dict(os.environ, GIT_LITERAL_PATHSPECS="1")
    git(cache, "-c", "core.sparseCheckout=false", "checkout", "-q", row["rev"], "--pathspec-from-file=-",
        "--pathspec-file-nul", input=spec, env=env)
    for name, target in pairs:
        dst = os.path.join(stage, target)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copyfile(os.path.join(cache, name), dst)


def download(url, path, want=None):
    if os.path.exists(path) and (not want or want == "unverified" or file_sha256(path) == want):
        return
    part = path + ".part"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    done = os.path.getsize(part) if os.path.exists(part) else 0
    req = urllib.request.Request(url, headers={"Range": f"bytes={done}-"} if done else {})
    with urllib.request.urlopen(req, timeout=120) as r, open(part, "ab" if done and r.status == 206 else "wb") as f:
        while chunk := r.read(1 << 20):
            f.write(chunk)
    got = file_sha256(part)
    if want and want != "unverified" and got != want:
        os.remove(part)
        raise ManifestError(f"sha256 mismatch for {url}: got {got}")
    if want == "unverified":
        log(f"  WARNING {url} has no pinned sha256; downloaded {got}")
    os.replace(part, path)


def archive_path(row, root):
    ext = next(e for e in ARCHIVE_EXT if row["url"].endswith(e))
    return os.path.join(root, "_dl", row["source"] + ext)


class Archive:
    def __init__(self, path):
        self.zip = path.endswith(".zip")
        self.a = zipfile.ZipFile(path) if self.zip else tarfile.open(path)
        if self.zip:
            self.members = {i.filename: i for i in self.a.infolist()
                            if not i.is_dir() and (i.external_attr >> 28) != 0o12}
        else:
            self.members = {m.name: m for m in self.a.getmembers() if m.isfile()}

    def names(self):
        return list(self.members)

    def copy(self, name, dst):
        src = self.a.open(self.members[name]) if self.zip else self.a.extractfile(self.members[name])
        with src, open(dst, "wb") as out:
            shutil.copyfileobj(src, out, 1 << 20)

    def close(self):
        self.a.close()


def fetch_archive(row, root, stage):
    path = archive_path(row, root)
    download(row["url"], path, row["sha256"])
    a = Archive(path)
    try:
        for name, target in targets(a.names(), row):
            dst = os.path.join(stage, target)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            a.copy(name, dst)
    finally:
        a.close()


def hf_parts(row):
    m = re.match(r"^https://huggingface\.co/datasets/([^/]+/[^/]+)$", row["url"])
    if not m:
        raise ManifestError(f"{row['source']}: hf url must be https://huggingface.co/datasets/<owner>/<name>")
    return m.group(1)


def hf_tree(repo, rev):
    url = f"https://huggingface.co/api/datasets/{repo}/tree/{rev}?recursive=true"
    out = []
    while url:
        with urllib.request.urlopen(url, timeout=60) as r:
            out += json.load(r)
            m = re.search(r'<([^>]+)>;\s*rel="next"', r.headers.get("Link", "") or "")
            url = m.group(1) if m else None
    return [x for x in out if x["type"] == "file"]


def blob_sha1(path):
    h = hashlib.sha1(b"blob %d\0" % os.path.getsize(path))
    with open(path, "rb") as f:
        while chunk := f.read(1 << 20):
            h.update(chunk)
    return h.hexdigest()


def hf_ok(path, entry):
    if not os.path.isfile(path) or os.path.getsize(path) != entry["size"]:
        return False
    lfs = entry.get("lfs")
    return file_sha256(path) == lfs["oid"] if lfs else blob_sha1(path) == entry["oid"]


def fetch_hf(row, root, stage):
    repo = hf_parts(row)
    files = {x["path"]: x for x in hf_tree(repo, row["rev"])}
    for name, target in targets(list(files), row):
        dst = os.path.join(stage, target)
        if hf_ok(dst, files[name]):
            continue
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        url = f"https://huggingface.co/datasets/{repo}/resolve/{row['rev']}/{urllib.parse.quote(name)}"
        with urllib.request.urlopen(url, timeout=120) as r, open(dst + ".part", "wb") as f:
            shutil.copyfileobj(r, f, 1 << 20)
        os.replace(dst + ".part", dst)
        if not hf_ok(dst, files[name]):
            raise ManifestError(f"{row['source']}: hash mismatch for {name}")


FETCHERS = {"git": fetch_git, "archive": fetch_archive, "hf": fetch_hf}


def check(row, folder):
    digest, n = tree_digest(folder)
    bad = []
    if row["tree_sha256"] and digest != row["tree_sha256"]:
        bad.append(f"tree {digest} != {row['tree_sha256']}")
    if row["files"] and n != int(row["files"]):
        bad.append(f"{n} files != {row['files']}")
    return digest, n, bad


def fetch(row, root, force=False):
    dest = os.path.join(root, row["dest"])
    if os.path.isdir(dest) and not force:
        digest, n, bad = check(row, dest)
        if not bad and row["tree_sha256"]:
            return "ok", f"{n} files"
        return "differs" if bad else "unpinned", "; ".join(bad) or f"{n} files, tree {digest}"
    stage = os.path.join(root, "_x", row["source"] + ".part")
    if row["kind"] != "hf":
        shutil.rmtree(stage, ignore_errors=True)
    os.makedirs(stage, exist_ok=True)
    FETCHERS[row["kind"]](row, root, stage)
    digest, n, bad = check(row, stage)
    if bad:
        return "failed", "; ".join(bad) + f" (left in {stage})"
    if os.path.isdir(dest):
        shutil.rmtree(dest)
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    os.replace(stage, dest)
    return "fetched", f"{n} files, tree {digest}" + ("" if row["tree_sha256"] else " (unpinned)")


def pick(rows, wanted):
    if not wanted:
        return [r for r in rows if r["kind"] != "none"]
    out = [r for r in rows if r["source"] in wanted or set(r["corpora"]) & set(wanted)]
    missing = set(wanted) - {r["source"] for r in out} - {c for r in out for c in r["corpora"]}
    if missing:
        raise ManifestError("unknown source or corpus: " + ", ".join(sorted(missing)))
    return out


def main():
    ap = argparse.ArgumentParser(description="Fetch corpora from their original sources into a corpus root")
    ap.add_argument("ids", nargs="*", help="corpus ids or source names (default: every fetchable source)")
    ap.add_argument("--root", default=os.path.expanduser("~/corpus"))
    ap.add_argument("--sources", default=os.path.join(HERE, "corpora-sources.tsv"))
    ap.add_argument("--corpora", default=os.path.join(HERE, "corpora.tsv"))
    ap.add_argument("--list", action="store_true", help="show sources and exit")
    ap.add_argument("--verify", action="store_true", help="check existing folders only, fetch nothing")
    ap.add_argument("--force", action="store_true", help="refetch folders that already exist")
    a = ap.parse_args()
    try:
        rows = load_sources(a.sources)
        chosen = pick(rows, a.ids)
    except ManifestError as e:
        sys.exit(f"fetch.py: {e}")
    if a.list:
        for r in rows:
            log("\t".join([r["source"], r["kind"], ",".join(r["corpora"]), r["dest"], r["licence"]]))
        gaps = uncovered(rows, corpus_ids(a.corpora)) if os.path.exists(a.corpora) else []
        if gaps:
            log("corpora with no source row: " + ", ".join(gaps))
        return 0
    failed = 0
    for r in chosen:
        if r["kind"] == "none":
            log(f"{r['source']}: not fetchable: {r['note']}")
            continue
        dest = os.path.join(a.root, r["dest"])
        try:
            if a.verify:
                if not os.path.isdir(dest):
                    status, info = "missing", dest
                else:
                    digest, n, bad = check(r, dest)
                    status, info = ("differs", "; ".join(bad)) if bad else ("ok", f"{n} files, tree {digest}")
            else:
                status, info = fetch(r, a.root, a.force)
        except (ManifestError, OSError, subprocess.CalledProcessError, zipfile.BadZipFile, tarfile.TarError) as e:
            status, info = "failed", str(e)
        failed += status in ("failed", "differs", "missing")
        log(f"{r['source']}: {status} {info}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
