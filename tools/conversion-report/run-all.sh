#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
label=$1
shift
for engine in "$@"; do
  cut -d'|' -f1 "$here/shards.txt" | while read -r shard; do
    [ -n "$shard" ] && echo "$label $engine $shard"
  done
done | xargs -n3 -P "${PARALLEL:-4}" sh "$here/run-shard.sh"
