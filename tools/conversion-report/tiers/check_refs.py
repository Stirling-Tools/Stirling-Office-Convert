"""Fail when a tier file that fidelity scores against Office has no reference PDF."""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from score_fidelity import REFERENCE_APPS  # noqa: E402


def missing(tier, refs):
    refs, found = Path(refs), {}
    for index in refs.glob("*/index.jsonl"):
        for line in index.read_text().splitlines():
            r = json.loads(line)
            if r.get("status") == "ok":
                found[(index.parent.name, r["corpus"], r["file"])] = r["digest"]
    out = []
    for line in Path(tier).read_text().splitlines()[1:]:
        f = line.split("\t")
        if len(f) < 3 or f[1] != "pdf":
            continue
        app = REFERENCE_APPS.get(f[2].rsplit(".", 1)[-1].lower())
        if app is None:
            continue
        digest = found.get((app, f[0], f[2]))
        if digest is None or not (refs / app / "pdf" / f[0] / f"{digest}.pdf").is_file():
            out.append(f"{f[0]}/{f[2]}")
    return out


if __name__ == "__main__":
    gaps = missing(sys.argv[1], sys.argv[2])
    for g in gaps[:20]:
        print(f"no Office reference for {g}", file=sys.stderr)
    if gaps:
        print(f"{len(gaps)} tier files lack an Office reference; fidelity would score them text-only", file=sys.stderr)
        sys.exit(1)
