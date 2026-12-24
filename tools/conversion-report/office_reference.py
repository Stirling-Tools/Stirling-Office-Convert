import argparse
import fcntl
import hashlib
import json
import os
import pathlib
import plistlib
import queue
import re
import shutil
import subprocess
import sys
import tempfile
import threading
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

WINDOWS_APPS = {
    "word": {"exe": "WINWORD", "progid": "Word.Application",
             "extensions": {"doc", "docx", "docm", "dot", "dotx", "dotm", "rtf", "odt"}},
    "excel": {"exe": "EXCEL", "progid": "Excel.Application",
              "extensions": {"xls", "xlsx", "xlsm", "xlsb", "xlt", "xltx", "ods"}},
    "powerpoint": {"exe": "POWERPNT", "progid": "PowerPoint.Application",
                   "extensions": {"ppt", "pptx", "pptm", "pps", "ppsx", "pot", "potx", "odp"}},
}

POWERSHELL = "/mnt/c/WINDOWS/System32/WindowsPowerShell/v1.0/powershell.exe"
WINDOWS_WORK = pathlib.Path("/mnt/c/oc-ref")

WORKER_PS1 = r"""
param([string]$App, [string]$ProgId, [string]$Exe)
$ErrorActionPreference = 'Stop'
$before = @(Get-Process -Name $Exe -ErrorAction SilentlyContinue | ForEach-Object { $_.Id })
$office = New-Object -ComObject $ProgId
$own = Get-Process -Name $Exe -ErrorAction SilentlyContinue | Where-Object { $before -notcontains $_.Id } |
  Sort-Object StartTime -Descending | Select-Object -First 1
$appPid = if ($own) { $own.Id } else { 0 }
$missing = [System.Reflection.Missing]::Value
if ($App -eq 'word') {
  $office.Visible = $false; $office.DisplayAlerts = 0; $office.AutomationSecurity = 3
  $build = [string]$office.Build
} elseif ($App -eq 'excel') {
  $office.Visible = $false; $office.DisplayAlerts = $false; $office.AutomationSecurity = 3; $office.AskToUpdateLinks = $false
  $build = [string]$office.Version + '.' + [string]$office.Build
} else {
  $office.DisplayAlerts = 1; $office.AutomationSecurity = 3
  $build = [string]$office.Version + '.' + [string]$office.Build
}
[Console]::Out.WriteLine("ready`t$appPid`t$build"); [Console]::Out.Flush()
while ($null -ne ($line = [Console]::In.ReadLine())) {
  if ($line -eq 'quit') { break }
  $parts = $line -split "`t"
  $src = $parts[0]; $out = $parts[1]
  try {
    if ($App -eq 'word') {
      $doc = $office.Documents.Open($src, $false, $true, $false, 'x', 'x', $false, 'x', 'x', 0, $missing, $false, $false, 0, $true)
      try { $doc.ExportAsFixedFormat($out, 17) } finally { $doc.Close(0) }
    } elseif ($App -eq 'excel') {
      $wb = $office.Workbooks.Open($src, 0, $true, $missing, 'x', 'x', $true)
      try { $wb.ExportAsFixedFormat(0, $out) } finally { $wb.Close($false) }
    } else {
      $deck = $office.Presentations.Open($src, -1, 0, 0)
      try { $deck.SaveAs($out, 32) } finally { $deck.Close() }
    }
    [Console]::Out.WriteLine("ok`t")
  } catch {
    $msg = ($_.Exception.Message -replace "[`t`r`n]", ' ')
    $code = if ($_.Exception.HResult) { '{0:X8}' -f $_.Exception.HResult } else { '' }
    [Console]::Out.WriteLine("failed`t($code) $msg")
  }
  [Console]::Out.Flush()
}
try { $office.Quit() } catch {}
[void][Runtime.InteropServices.Marshal]::ReleaseComObject($office)
"""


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


def windows_exec(args):
    try:
        return subprocess.Popen(args, stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
    except OSError:
        return subprocess.Popen(["/init"] + args, stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                                stderr=subprocess.DEVNULL, text=True)


def windows_run(args, timeout=60):
    try:
        return subprocess.run(args, capture_output=True, text=True, timeout=timeout)
    except OSError:
        return subprocess.run(["/init"] + args, capture_output=True, text=True, timeout=timeout)


class WindowsOffice:
    def __init__(self, name, restart_every):
        self.name, self.app, self.restart_every = name, WINDOWS_APPS[name], restart_every
        self.proc, self.pid, self.build, self.lines, self.used = None, 0, None, None, 0
        self.work, self.win = WINDOWS_WORK / name, f"C:\\oc-ref\\{name}"
        self.work.mkdir(parents=True, exist_ok=True)
        (WINDOWS_WORK / "worker.ps1").write_text(WORKER_PS1.replace("\n", "\r\n"))

    def start(self):
        self.stop()
        self.proc = windows_exec([POWERSHELL, "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                                  "-File", r"C:\oc-ref\worker.ps1", self.name, self.app["progid"], self.app["exe"]])
        self.lines = queue.Queue()
        threading.Thread(target=self._read, args=(self.proc, self.lines), daemon=True).start()
        first = self._next(120)
        if not first or not first.startswith("ready\t"):
            self.stop()
            raise RuntimeError(f"{self.name} did not start: {first!r}")
        _, pid, build = first.split("\t", 2)
        self.pid, self.build, self.used = int(pid or 0), build.strip(), 0

    @staticmethod
    def _read(proc, lines):
        for line in proc.stdout:
            lines.put(line.rstrip("\r\n"))
        lines.put(None)

    def _next(self, timeout):
        try:
            return self.lines.get(timeout=timeout)
        except queue.Empty:
            return None

    def stop(self, force=False):
        if self.proc and self.proc.poll() is None and not force:
            try:
                self.proc.stdin.write("quit\n")
                self.proc.stdin.flush()
                self.proc.wait(timeout=60)
            except (OSError, subprocess.TimeoutExpired):
                force = True
        if self.proc and (force or self.proc.poll() is None):
            self.proc.kill()
        if self.pid:
            windows_run([POWERSHELL, "-NoProfile", "-NonInteractive", "-Command",
                         f"Stop-Process -Id {self.pid} -Force -ErrorAction SilentlyContinue"])
        if force:
            time.sleep(2)
        self.proc, self.pid = None, 0

    def version(self):
        if not self.build:
            self.start()
        return f"Microsoft {self.name.capitalize()} {self.build}"

    def render(self, src, timeout):
        if self.proc is None or self.proc.poll() is not None or self.used >= self.restart_every:
            self.start()
        for old in list(self.work.glob("in.*")) + [self.work / "out.pdf"]:
            try:
                old.unlink(missing_ok=True)
            except OSError:
                pass
        ext = src.suffix.lower().lstrip(".")
        shutil.copyfile(src, self.work / f"in.{ext}")
        start = time.monotonic()
        self.proc.stdin.write(f"{self.win}\\in.{ext}\t{self.win}\\out.pdf\n")
        self.proc.stdin.flush()
        self.used += 1
        answer = self._next(timeout)
        ms = int((time.monotonic() - start) * 1000)
        if answer is None:
            self.stop(force=True)
            return "timeout", None, ms, f"no answer after {timeout} s"
        status, _, note = answer.partition("\t")
        pdf = self.work / "out.pdf"
        if status != "ok" or not pdf.exists() or pdf.stat().st_size == 0:
            self.stop(force=True)
            return "failed", None, ms, note or "no PDF written"
        return "ok", pdf, ms, ""


def windows_backend():
    return sys.platform.startswith("linux") and pathlib.Path(POWERSHELL).exists()


def only_run(app):
    """One export per application at a time: they all share its work folder, so two could swap results."""
    lock = open(pathlib.Path(tempfile.gettempdir()) / f"oc-ref-{app}.lock", "w")
    try:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
    except OSError:
        raise SystemExit(f"another {app} export is running")
    return lock


def publish(pdf, target):
    """Move a PDF into place whole: the work folder can be on another disk, where a stopped move leaves half a file."""
    part = target.with_suffix(".part")
    shutil.copyfile(pdf, part)
    os.replace(part, target)
    pdf.unlink()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("app", choices=sorted(set(APPS) | set(WINDOWS_APPS)))
    ap.add_argument("--corpora", default=str(pathlib.Path(__file__).with_name("corpora.tsv")))
    ap.add_argument("--corpus-root", default=str(pathlib.Path.home() / "corpus"))
    ap.add_argument("--out", default=str(pathlib.Path(__file__).with_name("results") / "office-ref"))
    ap.add_argument("--only", default="")
    ap.add_argument("--limit", type=int, default=0)
    ap.add_argument("--timeout", type=int, default=180)
    ap.add_argument("--restart-every", type=int, default=50)
    args = ap.parse_args()
    lock = only_run(args.app)
    if windows_backend():
        office = WindowsOffice(args.app, args.restart_every)
        version, extensions = office.version(), WINDOWS_APPS[args.app]["extensions"]
        work = office.work
        do_render, do_kill = (lambda src: office.render(src, args.timeout)), (lambda: office.stop(force=True))
    else:
        app = APPS[args.app]
        version, extensions = app_version(app), app["extensions"]
        work = pathlib.Path.home() / "Library" / "Containers" / app["container"] / "Data" / "oc-ref"
        work.mkdir(parents=True, exist_ok=True)
        do_render, do_kill = (lambda src: render(app, src, work, args.timeout)), (lambda: kill(app))
    out = pathlib.Path(args.out) / args.app
    (out / "pdf").mkdir(parents=True, exist_ok=True)
    index = out / "index.jsonl"
    done = set()
    if index.exists():
        for line in index.read_text().splitlines():
            row = json.loads(line)
            kept = out / "pdf" / row["corpus"] / f"{row['digest']}.pdf"
            if row["status"] != "failed" and (row["status"] != "ok" or kept.is_file()):
                done.add((row["corpus"], row["digest"], row["version"]))
    wanted = {c for c in args.only.split(",") if c}
    jobs = []
    for corpus, folder, public in corpora(pathlib.Path(args.corpora), pathlib.Path(args.corpus_root), wanted):
        if not folder.is_dir():
            continue
        files = sorted(p for p in folder.rglob("*") if p.is_file() and p.suffix.lower().lstrip(".") in extensions)
        if args.limit:
            files = files[:args.limit]
        jobs += [(corpus, public, folder, p) for p in files]
    try:
        with index.open("a") as log:
            for n, (corpus, public, folder, src) in enumerate(jobs, 1):
                digest = hashlib.sha256(str(pathlib.Path("/corpus") / src.relative_to(pathlib.Path(args.corpus_root))).encode()).hexdigest()[:16]
                if (corpus, digest, version) in done:
                    continue
                status, pdf, ms, note = do_render(src)
                first = None
                if status in ("failed", "timeout"):
                    first = status
                    do_kill()
                    status, pdf, ms, note = do_render(src)
                row = {"corpus": corpus, "file": str(src.relative_to(folder)) if public else digest, "digest": digest,
                       "app": args.app, "version": version, "status": status, "ms": ms}
                target = out / "pdf" / corpus / f"{digest}.pdf"
                if pdf is not None:
                    row["pages"] = page_count(pdf)
                    row["bytes"] = pdf.stat().st_size
                    # Gone before its row changes: a stop here leaves no PDF, which the next run exports again.
                    target.parent.mkdir(parents=True, exist_ok=True)
                    target.unlink(missing_ok=True)
                if first:
                    row["firstStatus"] = first
                if note:
                    code = re.search(r"\((-?[0-9A-Fa-f]+)\)", note)
                    row["note"] = note[:200] if public else (f"error {code.group(1)}" if code else "no detail recorded")
                log.write(json.dumps(row) + "\n")
                log.flush()
                if pdf is not None:
                    publish(pdf, target)
                print(f"{n}/{len(jobs)} {status}", flush=True)
    finally:
        if windows_backend():
            office.stop()
        try:
            for old in work.iterdir():
                if old.name != "worker.ps1":
                    try:
                        old.unlink()
                    except OSError:
                        pass
        finally:
            lock.close()


if __name__ == "__main__":
    main()
