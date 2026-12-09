#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
jar=${JAR:-$here/../../cli/build/unshrunk/stirling-office-convert-cli-unshrunk.jar}
corpus=${CORPUS:-$HOME/corpus}
label=${LABEL:-$(hostname -s)}
out=${OUT:-$here/results/$label-$(date +%Y%m%d-%H%M%S)}
cpus=${CPUS:-4}
mem=${MEM:-4g}
image=${IMAGE:-stirlingtools/stirling-pdf:3.5.0}
jdk=$(javac -version 2>&1 | sed -n 's/^javac \([0-9]*\).*/\1/p')
[ "${jdk:-0}" -ge 25 ] || { echo "run.sh needs JDK 25 or newer on the host (javac reports ${jdk:-none})" >&2; exit 1; }
mkdir -p "$out"
out=$(cd "$out" && pwd)
classes=$(mktemp -d)
javac -nowarn -d "$classes" -cp "$jar" "$here/ConversionReport.java"
case "$(uname)" in
  Darwin) cpu=$(sysctl -n machdep.cpu.brand_string); cores=$(sysctl -n hw.ncpu); ram=$(( $(sysctl -n hw.memsize) / 1073741824 ));;
  *) cpu=$(grep -m1 'model name' /proc/cpuinfo | cut -d: -f2- | sed 's/^ //'); cores=$(nproc); ram=$(awk '/MemTotal/{print int($2/1048576)}' /proc/meminfo);;
esac
commit=$(git -C "$here" rev-parse --short HEAD 2>/dev/null || echo "")
docker run --rm ${CONTAINER_NAME:+--name "$CONTAINER_NAME"} --network=none --read-only --cap-drop=ALL --security-opt no-new-privileges --hostname localhost \
  --user "$(id -u):$(id -g)" --cpus="$cpus" --memory="$mem" --tmpfs /tmp:rw,size=3g \
  -e HOST_CPU="$cpu" -e HOST_CORES="$cores" -e HOST_RAM_GB="$ram" -e REPORT_COMMIT="$commit" -e REPORT_LABEL="$label" \
  -e REPORT_CONTAINER="docker --cpus=$cpus --memory=$mem" -e CHILD_RAM="${CHILD_RAM:-55}" \
  ${FILES:+-v "$(cd "$(dirname "$FILES")" && pwd)/$(basename "$FILES"):/report/files.tsv:ro"} -v "$jar:/report/oc.jar:ro" -v "$here:/report/src:ro" -v "$classes:/report/classes:ro" -v "$corpus:/corpus:ro" -v "$out:/out" \
  --entrypoint java "$image" -XX:MaxRAMPercentage=${PARENT_RAM:-20} -Djava.awt.headless=true -Djava.io.tmpdir=/tmp \
  -cp /report/oc.jar:/report/classes ConversionReport --corpora=/report/src/corpora.tsv --corpus-root=/corpus --out=/out ${FILES:+--files=/report/files.tsv} "$@"
echo "$out"
