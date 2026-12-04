#!/bin/sh
# LibreOffice on the same files as one of our shards: lo_bench.sh <our-shard-dir> <lo-shard-dir>
# Same sandbox and caps as run.sh (no network, read-only, no capabilities, non-root, CPUS/MEM).
set -eu
here=$(cd "$(dirname "$0")" && pwd)
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
corpus=${CORPUS:-$HOME/corpus}
ours=$(cd "$1" && pwd)
mkdir -p "$2"; out=$(cd "$2" && pwd)
docker run --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus="${CPUS:-4}" --memory="${MEM:-2500m}" --tmpfs /tmp:rw,size=2g -e HOME=/tmp \
  -v "$here:/score/src:ro" -v "$corpus:/corpus:ro" -v "$ours:/ours:ro" -v "$out:/out" \
  --entrypoint python3 "$image" -I /score/src/lo_bench.py --corpora=/score/src/corpora.tsv --corpus-root=/corpus \
  --ours=/ours --out=/out "$@"
