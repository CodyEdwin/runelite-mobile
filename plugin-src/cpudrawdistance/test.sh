#!/usr/bin/env bash
# Builds the plugin and runs the standalone JVM self-test.
set -euo pipefail
cd "$(dirname "$0")"
./build.sh

JDK="${JAVA_HOME:-}"
if [ -z "$JDK" ] || [ ! -x "$JDK/bin/javac" ]; then
    for candidate in "$HOME/tools/jdk-17.0.21+9" "/home/reich/tools/jdk-17.0.21+9"; do
        if [ -x "$candidate/bin/javac" ]; then JDK="$candidate"; break; fi
    done
fi
JAVA="$JDK/bin/java"
JAVAC="$JDK/bin/javac"

RL_JAR="${RUNELITE_JAR:-}"
if [ -z "$RL_JAR" ]; then
    for candidate in \
        "$HOME/runelite-mobile/runelite/src/main/assets/components/runelite/runelite.jar" \
        "/home/reich/runelite-mobile/runelite/src/main/assets/components/runelite/runelite.jar"; do
        if [ -f "$candidate" ]; then RL_JAR="$candidate"; break; fi
    done
fi

OUT="$(pwd)/build"
rm -rf "$OUT/test-classes"
mkdir -p "$OUT/test-classes"
find src/test/java -name '*.java' | sort > "$OUT/test-sources.txt"
"$JAVAC" --release 17 -encoding UTF-8 -cp "$OUT/classes:$RL_JAR" -d "$OUT/test-classes" @"$OUT/test-sources.txt"
"$JAVA" -cp "$OUT/test-classes:$OUT/classes:$RL_JAR" net.runelite.cpudrawdistance.PluginSelfTest "$@"
