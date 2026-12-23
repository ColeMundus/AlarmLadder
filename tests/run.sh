#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p build/tests
javac -d build/tests app/src/main/java/dev/risesteps/Plan.java tests/PlanTest.java
java -ea -cp build/tests dev.risesteps.PlanTest
