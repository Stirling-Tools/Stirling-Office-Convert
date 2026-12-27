#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
[ $# -ge 4 ] || { echo "usage: sh score.sh <script> <bench> <result> <outputs dir>..." >&2; exit 2; }
script=$1
[ -d "$2" ] || { echo "no benchmark folder $2" >&2; exit 2; }
bench=$(cd "$2" && pwd)
result=$3
shift 3
n=0
paths=""
for dir in "$@"; do
  [ -d "$dir" ] || { echo "no outputs folder $dir" >&2; exit 2; }
  set -- "$@" -v "$(cd "$dir" && pwd):/score/outputs/$n:ro"
  shift
  paths="$paths /score/outputs/$n"
  n=$((n + 1))
done
mkdir -p "$(dirname "$result")"
touch "$result"
docker run --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus=4 --memory=2g --tmpfs /tmp:rw,size=256m \
  -v "$here:/score/src:ro" -v "$bench:/score/bench:ro" "$@" \
  -v "$(cd "$(dirname "$result")" && pwd)/$(basename "$result"):/score/result.json" \
  --entrypoint python3 "$image" -I "/score/src/$script" /score/bench /score/result.json $paths
