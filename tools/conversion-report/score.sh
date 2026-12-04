#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
script=$1
bench=$2
outputs=$3
result=$4
mkdir -p "$(dirname "$result")"
touch "$result"
docker run --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus=4 --memory=2g --tmpfs /tmp:rw,size=256m \
  -v "$here:/score/src:ro" -v "$bench:/score/bench:ro" -v "$outputs:/score/outputs:ro" \
  -v "$(cd "$(dirname "$result")" && pwd)/$(basename "$result"):/score/result.json" \
  --entrypoint python3 "$image" -I "/score/src/$script" /score/bench /score/outputs /score/result.json
