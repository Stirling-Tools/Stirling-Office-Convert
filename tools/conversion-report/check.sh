#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
jdk=$(javac -version 2>&1 | sed -n 's/^javac \([0-9]*\).*/\1/p')
[ "${jdk:-0}" -ge 25 ] || { echo "check.sh needs JDK 25 or newer on the host (javac reports ${jdk:-none})" >&2; exit 1; }
python3 -I "$here/selftest.py"
sh "$here/fidelity.sh" --selftest
jar=${JAR:-$here/../../cli/build/unshrunk/stirling-office-convert-cli-unshrunk.jar}
classes=$(mktemp -d)
javac -nowarn -d "$classes" -cp "$jar" "$here/ConversionReport.java"
java -cp "$jar:$classes" ConversionReport --selftest=measure
