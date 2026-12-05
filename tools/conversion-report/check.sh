#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
python3 "$here/selftest.py"
sh "$here/fidelity.sh" --selftest
jar=${JAR:-$here/../../cli/build/unshrunk/stirling-office-convert-cli-unshrunk.jar}
classes=$(mktemp -d)
javac -nowarn -d "$classes" -cp "$jar" "$here/ConversionReport.java"
java -cp "$jar:$classes" ConversionReport --selftest=measure
