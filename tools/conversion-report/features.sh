#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
run=$1
corpus=${CORPUS:-$HOME/corpus}
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
results=${RESULTS:-$here/results}
target=${OUT:-$results/features.jsonl}
ls "$results/$run"/*/*/files.jsonl >/dev/null 2>&1 || { echo "no files.jsonl under $results/$run" >&2; exit 1; }
keys=$(mktemp)
cat "$results/$run"/*/*/files.jsonl | python3 -I -c '
import json, sys
for line in sys.stdin:
    if line.strip():
        r = json.loads(line)
        print(r["corpus"] + "\t" + r["file"])' | sort -u | awk -F '\t' -v n="${LIMIT:-0}" -v only="${ONLY:-}" \
  '(only == "" || index("," only ",", "," $1 ",")) && (n == 0 || c[$1]++ < n)' > "$keys"
[ -s "$keys" ] || { echo "no keys" >&2; rm -f "$keys"; exit 1; }
touch "$target"
docker run --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus="${CPUS:-8}" --memory="${MEM:-8g}" --tmpfs /tmp:rw,size=1g \
  -v "$here:/report/src:ro" -v "$corpus:/corpus:ro" -v "$keys:/report/keys.tsv:ro" -v "$target:/report/features.jsonl" \
  --entrypoint python3 "$image" -I /report/src/features.py /report/src/corpora.tsv /corpus /report/keys.tsv \
  /report/features.jsonl
rm -f "$keys"
