#!/usr/bin/env sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p .core-test
javac -encoding UTF-8 --release 17 -d .core-test app/src/main/java/app/holdtap/core/*.java tools/CoreTests.java
java -cp .core-test CoreTests
