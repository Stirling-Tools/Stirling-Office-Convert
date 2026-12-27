#!/bin/sh
set -u
here=$(cd "$(dirname "$0")" && pwd)
[ $# -ge 3 ] || { echo "usage: sh gate.sh <jar> <quick|full|tier.tsv> <out dir> [baseline run or fidelity.jsonl]..." >&2; exit 3; }
jar=$1; tier=$2; out=$3; shift 3
refs=${OFFICE_REF:-$here/results/office-ref}
[ -d "$refs" ] || { echo "no Office references in $refs; fidelity would score without them" >&2; exit 3; }
refs=$(cd "$refs" && pwd)
mkdir -p "$out"; out=$(cd "$out" && pwd)
# The runner and the scorer both resume, so an old run here would be graded in place of the new jar.
if [ -e "$out/files.jsonl" ] || [ -e "$out/fidelity.jsonl" ]; then
  echo "$out already holds a run; pass a new folder" >&2; exit 3
fi
case "$tier" in
  quick) cp "$here/tiers/quick.tsv" "$out/tier.tsv" || exit 3 ;;
  full) python3 "$here/tiers/build.py" full --refs "$refs" > "$out/tier.tsv" || exit 3 ;;
  *) cp "$tier" "$out/tier.tsv" || exit 3 ;;
esac
python3 "$here/tiers/check_refs.py" "$out/tier.tsv" "$refs" || exit 3
echo "gate: $(($(wc -l < "$out/tier.tsv") - 1)) files into $out"
FILES="$out/tier.tsv" JAR="$jar" LABEL=${LABEL:-gate} OUT="$out" sh "$here/run.sh" --engine=office-convert --conversions=pdf --keep=pdf \
  > "$out/run.log" 2>&1 || { echo "run failed, see $out/run.log" >&2; exit 3; }
OFFICE_REF="$refs" sh "$here/fidelity.sh" "$out" "$out/fidelity.jsonl" --workers="${WORKERS:-3}" > "$out/fidelity.log" 2>&1 \
  || { echo "scoring failed, see $out/fidelity.log" >&2; exit 3; }
if [ $# -eq 0 ]; then
  # Compared with itself, a run fails only on tier files it has no rows for.
  python3 "$here/compare.py" --baseline "$out" --candidate "$out" --files "$out/tier.tsv" > "$out/coverage.log" 2>&1 \
    || { echo "the run does not cover the tier, see $out/coverage.log" >&2; exit 3; }
  echo "no baseline given: $out is ready to serve as one"; exit 0
fi
python3 "$here/compare.py" --baseline "$@" --candidate "$out" --files "$out/tier.tsv" --threshold "${THRESHOLD:-0.02}" \
  --tsv "$out/gate.tsv" ${ALLOW:+--allow "$ALLOW"}
