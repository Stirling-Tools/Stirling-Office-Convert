#!/bin/sh
set -u
here=$(cd "$(dirname "$0")" && pwd)
label=$1; engine=$2; shift 2
keep=docx,pptx,html,md,txt,epub,xlsx,csv,svg,pdf,pdfa-1b,pdfa-2b,pdfa-2u,pdfa-3b,pdfa-4
for shard in "$@"; do
  EXTRA="--limit=${LIMIT:-30} --keep=$keep" sh "$here/run-shard.sh" "$label" "$engine" "$shard"
  dir="$here/results/$label/$engine/$shard"
  sh "$here/svg_chromium.sh" "$dir" >> "$dir.fidelity.log" 2>&1 || echo "svg render failed for $shard; SVG rows stay unscored"
  for attempt in 1 2 3; do
    sh "$here/fidelity.sh" "$dir" "$dir/fidelity.jsonl" --workers="${WORKERS:-4}" >> "$dir.fidelity.log" 2>&1 && break
    echo "retry fidelity $label $engine $shard: attempt $attempt failed"
  done
  echo "scored $label $engine $shard: $(wc -l < "$dir/fidelity.jsonl") fidelity rows"
done
