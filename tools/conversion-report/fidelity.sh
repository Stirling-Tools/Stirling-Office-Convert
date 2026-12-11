#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
corpus=${CORPUS:-$HOME/corpus}
flags="--rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost --user $(id -u):$(id -g) --cpus=${CPUS:-4} --memory=${MEM:-4g} --tmpfs /tmp:rw,size=${TMPSIZE:-6g} -e HOME=/tmp"
if [ "${1:-}" = "--selftest" ]; then
  exec docker run $flags -v "$here:/score/src:ro" --entrypoint python3 "$image" -I /score/src/score_fidelity.py --selftest
fi
shard=$(cd "$1" && pwd); result=$2; shift 2
touch "$result"
refs=""
[ -n "${OFFICE_REF:-}" ] && refs="-v $(cd "$OFFICE_REF" && pwd):/score/office-ref:ro -e OFFICE_REF=/score/office-ref"
docker run $flags $refs -v "$here:/score/src:ro" -v "$corpus:/corpus:ro" -v "$shard:/score/shard:ro" \
  -v "$(cd "$(dirname "$result")" && pwd)/$(basename "$result"):/score/result.jsonl" \
  --entrypoint python3 "$image" -I /score/src/score_fidelity.py --corpora=/score/src/corpora.tsv --corpus-root=/corpus \
  --shard=/score/shard --out=/score/result.jsonl "$@"
