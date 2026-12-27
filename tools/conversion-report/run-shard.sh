#!/bin/sh
set -u
here=$(cd "$(dirname "$0")" && pwd)
label=$1
engine=$2
shard=$3
line=$(grep "^$shard|" "$here/shards.txt")
corpora=$(echo "$line" | cut -d'|' -f2)
extra=$(echo "$line" | cut -d'|' -f3)
out="$here/results/$label/$engine/$shard"
name="report-$label-$engine-$shard"
max=${MAX_ATTEMPTS:-25}
stall=$(( ${STALL_MINUTES:-20} * 60 ))
mkdir -p "$out"
attempt=0
while :; do
  attempt=$((attempt + 1))
  docker rm -f "$name" >/dev/null 2>&1
  # Its "finished" mark must come from this attempt, not one that ran here before.
  rm -f "$out/machine.json"
  started=$(date +%s)
  LABEL="$label" OUT="$out" CONTAINER_NAME="$name" sh "$here/run.sh" --engine="$engine" --limit=0 --only="$corpora" $extra ${EXTRA:-} >> "$out.log" 2>&1 &
  pid=$!
  while kill -0 "$pid" 2>/dev/null; do
    sleep 60
    last=$started
    if [ -f "$out/files.jsonl" ]; then
      m=$(date -r "$out/files.jsonl" +%s)
      [ "$m" -gt "$last" ] && last=$m
    fi
    if [ $(( $(date +%s) - last )) -gt "$stall" ]; then
      echo "stalled $label $engine $shard attempt $attempt: no new row for $((stall / 60)) min, killing"
      docker kill "$name" >/dev/null 2>&1
    fi
  done
  wait "$pid"
  if grep -q '"finished"' "$out/machine.json" 2>/dev/null; then
    echo "done $label $engine $shard after $attempt attempt(s)"
    exit 0
  fi
  echo "retry $label $engine $shard: attempt $attempt ended early at $(wc -l < "$out/files.jsonl" 2>/dev/null) rows"
  if [ "$attempt" -ge "$max" ]; then
    echo "gave up $label $engine $shard after $attempt attempts"
    exit 1
  fi
  sleep 30
done
