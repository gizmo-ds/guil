#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ $# -gt 1 || ( $# -eq 1 && $1 != --verify-only ) ]]; then
    echo 'Usage: bash benchmarks/run.sh [--verify-only]' >&2
    exit 2
fi

mkdir -p build/downloads
work=$(mktemp -d build/run.XXXXXXXX)
trap 'rm -rf "$work"' EXIT
mkdir "$work/classes"
classpath="$work/classes"
while read -r sha name url; do
    file="build/downloads/$name"
    if [[ ! -f $file ]]; then
        curl --fail --silent --show-error --location --retry 3 --retry-all-errors "$url" -o "$work/$name"
        printf '%s  %s\n' "$sha" "$work/$name" | sha256sum -c -
        mv "$work/$name" "$file"
    else
        printf '%s  %s\n' "$sha" "$file" | sha256sum -c -
    fi
    if [[ $name == *.jar ]]; then
        classpath+=":$file"
    else
        tar -xzf "$file" -C "$work" --wildcards '*/src/main/java/*.java'
    fi
done < downloads.lock

java -version
find ../guil-layout/src/main/java "$work"/*/src/main/java -name '*.java' > "$work/sources"
javac --release 17 -encoding UTF-8 -proc:none -cp "$classpath" -d "$work/classes" @"$work/sources"
javac --release 17 -encoding UTF-8 -cp "$classpath" -d "$work/classes" src/cmp/*.java
java -cp "$classpath" cmp.Verify
if [[ ${1:-} == --verify-only ]]; then exit 0; fi

java -cp "$classpath" org.openjdk.jmh.Main 'cmp.Compare.*' \
    -bm avgt -tu ns -t 1 -f 2 -wi 5 -w 600ms -i 6 -r 500ms \
    -jvmArgs '-Xms512m -Xmx512m' -prof gc -foe true -rf json -rff "$work/results.json"
mv "$work/results.json" build/results.json
python3 report.py build/results.json
