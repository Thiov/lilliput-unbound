#!/usr/bin/env bash
# Client check of frame prediction (R5 frames, docs/status/R5-frames.md):
# starts a game client with -Dlilliput_unbound.framecheck=true (gradle
# -Pframecheck) and Gulliver on the classpath. The client creates the
# singleplayer world "framecheck", drives a real player at Gulliver sizes
# 1/8, 1/2, 1, 2 and 8 through scenes of its size (client/FramePredictionCheck),
# compares the client's position with the integrated server's every tick,
# counts the server's position corrections, logs
# "LILLIPUT UNBOUND FRAME CHECK PASS|FAIL" and quits.
#   scripts/framecheck.sh <mc-version> <loader> <gulliver.jar> [sizes] [off]
# sizes: comma-separated Gulliver sizes (default 0.125,0.5,1,2,8).
# off: run without frame prediction (the D240 behaviour), for comparison.
# Opens a game window (one client at a time: scripts/client-lock.sh).
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; LOADER="$2"; GULLIVER="$3"; SIZES="${4:-}"; OFF="${5:-}"
[ -f "$GULLIVER" ] || { echo "Gulliver jar not found: $GULLIVER"; exit 1; }
DIR="versions/$MC/$LOADER"
RUN="$DIR/run"
LOG_DIR="build/framecheck"
mkdir -p "$RUN" "$LOG_DIR"
rm -rf "$RUN/saves/framecheck"
{
    echo "onboardAccessibility:false"
    echo "pauseOnLostFocus:false"
    echo "tutorialStep:none"
    echo "skipMultiplayerWarning:true"
    echo "narrator:0"
    echo "soundCategory_master:0.0"
    echo "renderDistance:8"
    echo "simulationDistance:8"
    echo "autoJump:false"
    echo "fullscreen:false"
    echo "overrideWidth:854"
    echo "overrideHeight:480"
    echo "guiScale:2"
} > "$RUN/options.txt"
mkdir -p "$RUN/config"
printf '{\n  "minLattice": -3,\n  "maxLattice": 3,\n  "splitsPerTick": 4096,\n  "framePlayers": true\n}\n' > "$RUN/config/lilliput_unbound.json"

out="$LOG_DIR/$MC-$LOADER${OFF:+-off}.log"
. scripts/client-lock.sh
gb_client_lock || exit 1
before=" $(pgrep -f java | tr '\n' ' ') "
./gradlew -p "$DIR" runClient -Pframecheck -PgulliverJar="$GULLIVER" ${SIZES:+-PframecheckSizes="$SIZES"} ${OFF:+-PclientFrames=false} \
    --console=plain > "$out" 2>&1 &
pid=$!; waited=0; limit="${GB_FRAMECHECK_TIMEOUT:-900}"
tag="LILLIPUT UNBOUND FRAME CHECK"
while kill -0 $pid 2>/dev/null; do
    if grep -q "$tag \(PASS\|FAIL\)" "$out"; then break; fi
    sleep 2; waited=$((waited + 2))
    if [ $waited -ge "$limit" ]; then echo "[$MC/$LOADER] TIMEOUT after ${limit}s"; break; fi
done
settle=0
while kill -0 $pid 2>/dev/null && [ $settle -lt 40 ]; do sleep 2; settle=$((settle + 2)); done
# Close only the game this run started in this checkout (never a Gradle daemon, never another worktree's JVM).
for p in $(pgrep -f java); do
    case "$before" in *" $p "*) continue ;; esac
    cmd=$(ps -o command= -p "$p")
    echo "$cmd" | grep -q "GradleDaemon" && continue
    echo "$cmd" | grep -qF "$ROOT/versions/" || continue
    kill "$p" >/dev/null 2>&1
done
kill $pid >/dev/null 2>&1; wait $pid 2>/dev/null
grep -E "framecheck |moved wrongly|moved too quickly|Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure" "$out" \
    | sed 's/^.*\(framecheck \)/\1/' | awk '!seen[$0]++' | head -120
result=$(grep -o "$tag \(PASS\|FAIL\)" "$out" | tail -1)
[ -z "$result" ] && result="$tag NO RESULT (see $out)"
echo "[$MC/$LOADER] $result"
case "$result" in *PASS*) exit 0 ;; *) exit 1 ;; esac
