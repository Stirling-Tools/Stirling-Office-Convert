#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
worklist=$1
out=${2:-$here/results/triage-$(date +%Y%m%d-%H%M%S)}
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
corpus=${CORPUS:-$HOME/corpus}
mkdir -p "$out"
python3 -I - "$worklist" "${PER_CAUSE:-6}" > "$out/sample.tsv" <<'PY'
import sys
from collections import defaultdict
lines = open(sys.argv[1]).read().splitlines()
header, per = lines[0].split("\t"), int(sys.argv[2])
seen = defaultdict(int)
print(lines[0])
for line in lines[1:]:
    e = dict(zip(header, line.split("\t")))
    problem = e.get("problems", "").split(",")[0]
    group = (problem, e.get("signature", "")) if problem.startswith("status:") else (e["conversion"], problem)
    if seen[group] < per:
        seen[group] += 1
        print(line)
PY
conversions=$(cut -f2 "$out/sample.tsv" | tail -n +2 | sort -u | paste -sd, -)
FILES="$out/sample.tsv" OUT="$out/run" LABEL=triage sh "$here/run.sh" --engine="${ENGINE:-office-convert}" --limit=0 \
  --keep="$conversions" > "$out/run.log" 2>&1
docker run --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus="${CPUS:-4}" --memory="${MEM:-4g}" --tmpfs /tmp:rw,size=4g -e HOME=/tmp \
  -v "$here:/score/src:ro" -v "$corpus:/corpus:ro" -v "$out/run/keep:/score/keep:ro" -v "$out:/score/out" \
  --entrypoint python3 "$image" -I /score/src/triage.py --worklist=/score/out/sample.tsv --keep=/score/keep \
  --corpora=/score/src/corpora.tsv --corpus-root=/corpus --out=/score/out > "$out/triage.log" 2>&1
echo "$out/index.html"
