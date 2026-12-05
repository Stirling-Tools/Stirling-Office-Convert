import argparse
import hashlib
import json
import os
import pathlib
import plistlib
import re
import shutil
import subprocess
import time

APPS = {
    "powerpoint": {
        "name": "Microsoft PowerPoint",
        "bundle": "/Applications/Microsoft PowerPoint.app",
        "container": "com.microsoft.Powerpoint",
        "extensions": {"ppt", "pptx", "pps", "ppsx", "pot", "potx", "odp"},
        "script": """
tell application "Microsoft PowerPoint"
  open (POSIX file "{src}")
  set waited to 0
  repeat while (count of presentations) = 0 and waited < 600
    delay 0.1
    set waited to waited + 1
  end repeat
  if (count of presentations) = 0 then return "not-opened"
  save active presentation in (POSIX file "{pdf}") as save as PDF
  close active presentation saving no
  return "ok"
end tell
""",
        "close": 'tell application "Microsoft PowerPoint" to close every presentation saving no',
    },
}


def app_version(app):
    with open(pathlib.Path(app["bundle"]) / "Contents" / "Info.plist", "rb") as f:
        info = plistlib.load(f)
    return f'{info.get("CFBundleShortVersionString")} ({info.get("CFBundleVersion")})'


def corpora(path, root, wanted):
    found = []
    for line in path.read_text().splitlines()[1:]:
        cols = line.split("\t")
        if len(cols) < 5 or (wanted and cols[0] not in wanted):
            continue
        found.append((cols[0], root / cols[1], cols[4] == "public"))
    return found


def kill(app):
    subprocess.run(["pkill", "-9", "-x", app["name"]], capture_output=True)
    time.sleep(3)


def page_count(pdf):
    out = subprocess.run(["pdfinfo", str(pdf)], capture_output=True, text=True, timeout=60).stdout
    for line in out.splitlines():
        if line.startswith("Pages:"):
            return int(line.split()[1])
    return None


def render(app, src, work, timeout):
    for old in work.iterdir():
        old.unlink()
    local = work / ("in." + src.suffix.lower().lstrip("."))
    pdf = work / "out.pdf"
    shutil.copyfile(src, local)
    script = app["script"].format(src=local, pdf=pdf)
    start = time.monotonic()
    try:
        r = subprocess.run(["osascript", "-"], input=script, capture_output=True, text=True, timeout=timeout)
        answer = (r.stdout.strip() or r.stderr.strip())[:200]
    except subprocess.TimeoutExpired:
        kill(app)
        return "timeout", None, int((time.monotonic() - start) * 1000), f"no answer after {timeout} s"
    ms = int((time.monotonic() - start) * 1000)
    if answer != "ok" or not pdf.exists() or pdf.stat().st_size == 0:
        subprocess.run(["osascript", "-e", app["close"]], capture_output=True, timeout=60)
        return ("refused" if answer == "not-opened" else "failed"), None, ms, answer
    return "ok", pdf, ms, ""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("app", choices=sorted(APPS))
    ap.add_argument("--corpora", default=str(pathlib.Path(__file__).with_name("corpora.tsv")))
    ap.add_argument("--corpus-root", default=str(pathlib.Path.home() / "corpus"))
    ap.add_argument("--out", default=str(pathlib.Path(__file__).with_name("results") / "office-ref"))
    ap.add_argument("--only", default="")
    ap.add_argument("--limit", type=int, default=0)
    ap.add_argument("--timeout", type=int, default=180)
    args = ap.parse_args()
    app = APPS[args.app]
    version = app_version(app)
    out = pathlib.Path(args.out) / args.app
    (out / "pdf").mkdir(parents=True, exist_ok=True)
    index = out / "index.jsonl"
    done = set()
    if index.exists():
        for line in index.read_text().splitlines():
            row = json.loads(line)
            if row["status"] != "failed":
                done.add((row["corpus"], row["digest"], row["version"]))
    work = pathlib.Path.home() / "Library" / "Containers" / app["container"] / "Data" / "oc-ref"
    work.mkdir(parents=True, exist_ok=True)
    wanted = {c for c in args.only.split(",") if c}
    jobs = []
    for corpus, folder, public in corpora(pathlib.Path(args.corpora), pathlib.Path(args.corpus_root), wanted):
        if not folder.is_dir():
            continue
        files = sorted(p for p in folder.rglob("*") if p.is_file() and p.suffix.lower().lstrip(".") in app["extensions"])
        if args.limit:
            files = files[:args.limit]
        jobs += [(corpus, public, folder, p) for p in files]
    with index.open("a") as log:
        for n, (corpus, public, folder, src) in enumerate(jobs, 1):
            digest = hashlib.sha256(str(pathlib.Path("/corpus") / src.relative_to(pathlib.Path(args.corpus_root))).encode()).hexdigest()[:16]
            if (corpus, digest, version) in done:
                continue
            status, pdf, ms, note = render(app, src, work, args.timeout)
            first = None
            if status in ("failed", "timeout"):
                first = status
                kill(app)
                status, pdf, ms, note = render(app, src, work, args.timeout)
            row = {"corpus": corpus, "file": str(src.relative_to(folder)) if public else digest, "digest": digest,
                   "app": args.app, "version": version, "status": status, "ms": ms}
            if pdf is not None:
                target = out / "pdf" / corpus / f"{digest}.pdf"
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.move(str(pdf), target)
                row["pages"] = page_count(target)
                row["bytes"] = target.stat().st_size
            if first:
                row["firstStatus"] = first
            if note:
                code = re.search(r"\((-?\d+)\)\s*$", note)
                row["note"] = note if public else (f"error {code.group(1)}" if code else "no detail recorded")
            log.write(json.dumps(row) + "\n")
            log.flush()
            print(f"{n}/{len(jobs)} {status}", flush=True)
    for old in work.iterdir():
        old.unlink()


if __name__ == "__main__":
    main()
