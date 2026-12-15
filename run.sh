#!/usr/bin/env bash
# Usage: ./run.sh echo-server
#        ./run.sh run scenarios/smoke.json
set -e
mvn -q compile exec:java -Dexec.args="$*"
