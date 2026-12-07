#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
target=$1
lanes=$2
results=$(cd "${RESULTS:-$here/results}" && pwd -P)
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
corpus=${CORPUS:-$HOME/corpus}
mkdir -p "$target"
target=$(cd "$target" && pwd -P)
python3 -I "$here/photos.py" select --results="$results" --lanes="$lanes" > "$target/picks.jsonl"
mounts="-v $(cd "$results/office-ref" && pwd -P):/results/office-ref:ro"
for lane in $(echo "$lanes" | tr ',' ' '); do
  [ -d "$results/$lane" ] && mounts="$mounts -v $(cd "$results/$lane" && pwd -P):/results/$lane:ro"
done
rm -rf "$target/examples"
docker run --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus="${CPUS:-2}" --memory="${MEM:-3g}" --tmpfs /tmp:rw,size=2g -e HOME=/tmp \
  -e OFFICE_REF=/results/office-ref -v "$here:/photos/src:ro" -v "$corpus:/corpus:ro" $mounts \
  -v "$target:/photos/out" --entrypoint python3 "$image" -I /photos/src/photos.py render \
  --picks=/photos/out/picks.jsonl --corpora=/photos/src/corpora.tsv --corpus-root=/corpus --results=/results \
  --out=/photos/out
