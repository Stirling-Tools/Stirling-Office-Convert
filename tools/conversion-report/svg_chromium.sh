#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
chrome=${CHROME:-chromedp/headless-shell@sha256:61b560cea3966a0a935563cc1c4a17b92541bde7b75901301aef75576644d496}
fonts=${FONTS:-$HOME/.cache/oc-fonts}
shard=$(cd "$1" && pwd)
[ -d "$shard/keep" ] || { echo "no keep/ in $shard"; exit 1; }
if [ ! -d "$fonts" ]; then
  mkdir -p "$(dirname "$fonts")"
  tmp=$(mktemp -d "$fonts.XXXX")
  if ! docker run --rm --network=none --entrypoint tar "$image" -chf - -C /usr/share/fonts truetype opentype > "$tmp.tar" \
      || ! tar -xf "$tmp.tar" -C "$tmp" || [ -z "$(ls -A "$tmp")" ]; then
    echo "no fonts extracted from $image" >&2; rm -rf "$tmp" "$tmp.tar"; exit 1
  fi
  rm -f "$tmp.tar"
  mv "$tmp" "$fonts"
fi
mkdir -p "$shard/svgpng"
cid=$(docker run -d --rm --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --user "$(id -u):$(id -g)" \
  --tmpfs /tmp:rw,size=1g -e HOME=/tmp --cpus="${CPUS:-4}" --memory="${MEM:-3g}" -v "$shard/keep:/k:ro" -v "$fonts:/usr/share/fonts:ro" \
  --entrypoint /headless-shell/headless-shell "$chrome" --no-sandbox --use-gl=angle --use-angle=swiftshader \
  --remote-debugging-address=127.0.0.1 --remote-debugging-port=9222 --user-data-dir=/tmp/chrome --hide-scrollbars about:blank)
trap 'docker kill "$cid" >/dev/null 2>&1 || true' EXIT
docker run --rm --network "container:$cid" --read-only --cap-drop=ALL --security-opt no-new-privileges --user "$(id -u):$(id -g)" \
  --tmpfs /tmp:rw,size=256m -e HOME=/tmp --cpus=1 --memory=1g -v "$here:/score/src:ro" -v "$shard/keep:/k:ro" -v "$shard/svgpng:/out" \
  --entrypoint python3 "$image" -I /score/src/score_fidelity.py --svg-jobs=/k --out=/out/jobs.tsv --cdp-render=file:///k
