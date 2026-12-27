#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
worklist=$1
out=${2:-$here/results/triage-$(date +%Y%m%d-%H%M%S)}
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
corpus=${CORPUS:-$HOME/corpus}
mkdir -p "$out"
out=$(cd "$out" && pwd)
python3 -I "$here/triage.py" --sample="$worklist" --per="${PER_CAUSE:-6}" > "$out/sample.tsv"
set --
if [ -n "${OFFICE_REF:-}" ]; then
  set -- -v "$(cd "$OFFICE_REF" && pwd):/score/office-ref:ro" -e OFFICE_REF=/score/office-ref
fi
conversions=$(cut -f2 "$out/sample.tsv" | tail -n +2 | sort -u | paste -sd, -)
FILES="$out/sample.tsv" OUT="$out/run" LABEL=triage sh "$here/run.sh" --engine="${ENGINE:-office-convert}" --limit=0 \
  --keep="$conversions" > "$out/run.log" 2>&1
docker run --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus="${CPUS:-4}" --memory="${MEM:-4g}" --tmpfs /tmp:rw,size=4g -e HOME=/tmp \
  -v "$here:/score/src:ro" -v "$corpus:/corpus:ro" -v "$out/run/keep:/score/keep:ro" -v "$out:/score/out" "$@" \
  --entrypoint python3 "$image" -I /score/src/triage.py --worklist=/score/out/sample.tsv --keep=/score/keep \
  --corpora=/score/src/corpora.tsv --corpus-root=/corpus --out=/score/out > "$out/triage.log" 2>&1
echo "$out/index.html"
