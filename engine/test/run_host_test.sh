#!/bin/sh
# Builds the engine for this PC and runs it on TrophyNX's synthetic saves (one per supported reader).
# Usage: engine/test/run_host_test.sh   (from the repo root; needs cmake, a C++ compiler and python3)
set -eu
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
WORK=${TMPDIR:-/tmp}/tnx-host-test
rm -rf "$WORK" && mkdir -p "$WORK/gen"
cmake -S "$ROOT/engine" -B "$WORK/build" -DCMAKE_BUILD_TYPE=Release >/dev/null
cmake --build "$WORK/build" -j4 >/dev/null
"$WORK/build/test_folder_names"
python3 -I "$ROOT/external/TrophyNX/host/test/gen_saves.py" "$WORK/gen" "$ROOT/external/TrophyNX/romfs/games"
LISTS="$ROOT/external/TrophyNX/romfs/games"
"$WORK/build/tnx_cli" "$LISTS" "$WORK/data" "$WORK/gen/saves" | tee "$WORK/first.txt" | grep -v "    NEW"
# A second scan must unlock nothing new: unlocks are remembered in unlocks.json.
"$WORK/build/tnx_cli" "$LISTS" "$WORK/data" "$WORK/gen/saves" > "$WORK/second.txt"
grep -q "    NEW" "$WORK/first.txt" || { echo "FAIL: first scan unlocked nothing"; exit 1; }
if grep -q "    NEW" "$WORK/second.txt"; then echo "FAIL: second scan unlocked again"; exit 1; fi
ok=$(grep -c " ok " "$WORK/first.txt")
[ "$ok" -ge 10 ] || { echo "FAIL: only $ok saves read"; exit 1; }
echo "PASS: $ok saves read, unlocks persisted"
