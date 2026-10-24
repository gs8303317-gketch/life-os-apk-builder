#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
TEST_DIR="$PROJECT_DIR/build/tests"
rm -rf "$TEST_DIR"
mkdir -p "$TEST_DIR/classes"
find "$PROJECT_DIR/app/src/main/java/com/govind/smartcalc/math" "$PROJECT_DIR/app/src/test" -name '*.java' -type f | sort > "$TEST_DIR/sources.list"
javac --release 8 -Xlint:all,-options -d "$TEST_DIR/classes" @"$TEST_DIR/sources.list"
java -cp "$TEST_DIR/classes" com.govind.smartcalc.math.CalculatorMathTest
