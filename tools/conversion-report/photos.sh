#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
target=$1
lanes=$2
results=$(cd "${RESULTS:-$here/results}" && pwd -P)
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
corpus=${CORPUS:-$HOME/corpus}
rm -rf "$target/examples.new"
mkdir -p "$target/examples.new"
# The images show pages of third-party files, so they stay on this machine.
printf '*\n' > "$target/examples.new/.gitignore"
examples=$(cd "$target/examples.new" && pwd -P)
picks=$(mktemp)
python3 -I "$here/photos.py" select --results="$results" --lanes="$lanes" > "$picks"
set --
if [ -d "$results/office-ref" ]; then
  set -- "$@" -v "$(cd "$results/office-ref" && pwd -P):/results/office-ref:ro" -e OFFICE_REF=/results/office-ref
fi
for lane in $(echo "$lanes" | tr ',' ' '); do
  if [ -d "$results/$lane" ]; then
    set -- "$@" -v "$(cd "$results/$lane" && pwd -P):/results/$lane:ro"
  fi
done
docker run --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus="${CPUS:-2}" --memory="${MEM:-3g}" --tmpfs /tmp:rw,size=2g -e HOME=/tmp \
  -v "$here:/photos/src:ro" -v "$corpus:/corpus:ro" "$@" \
  -v "$picks:/photos/picks.jsonl:ro" -v "$examples:/photos/out" --entrypoint python3 "$image" -I /photos/src/photos.py \
  render --picks=/photos/picks.jsonl --corpora=/photos/src/corpora.tsv --corpus-root=/corpus --results=/results \
  --out=/photos/out
rm -f "$picks"
rm -rf "$target/examples"
mv "$target/examples.new" "$target/examples"
