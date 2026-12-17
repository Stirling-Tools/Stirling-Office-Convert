#!/bin/sh
here=$(cd "$(dirname "$0")" && pwd)
label=${1:-m5pro}
printf '%-16s %-10s %8s %-9s %s\n' engine shard rows state "current step"
for d in "$here"/results/"$label"/*/*/; do
  [ -d "$d" ] || continue
  engine=$(basename "$(dirname "$d")")
  shard=$(basename "$d")
  rows=$(wc -l < "$d/files.jsonl" 2>/dev/null | tr -d ' ')
  if grep -q '"finished"' "$d/machine.json" 2>/dev/null; then state=finished
  elif docker ps --format '{{.Names}}' | grep -qx "report-$label-$engine-$shard"; then state=running
  else state=stopped; fi
  step=$(grep -E ' files$' "${d%/}.log" 2>/dev/null | tail -1)
  printf '%-16s %-10s %8s %-9s %s\n' "$engine" "$shard" "${rows:-0}" "$state" "$step"
done
echo
grep -E '^(retry|stalled|gave up|done)' "$here/results/$label-all.log" 2>/dev/null | tail -10
