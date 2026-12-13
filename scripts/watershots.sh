#!/usr/bin/env bash
# Round 12 water (docs/status/R12-water.md): the owner's case of play-test 8 on a client. Starts a game client with
# -Dlilliput_unbound.watershots=true (gradle -PwaterShots), which creates the superflat grass world "watershots",
# digs a normal pond, a 1/8 channel through its bank and a 1/8 bucket of water at the channel's far end
# (client/WaterShots), photographs where the 1/8 water meets the pond from three viewpoints, checks what the client
# holds there, logs "LILLIPUT UNBOUND WATER SHOTS PASS|FAIL" and quits.
#   scripts/watershots.sh <mc-version> <loader>
# Opens a game window (one client at a time: scripts/client-lock.sh).
# Pictures: versions/<mc>/<loader>/run/screenshots/watershots_<i>.png.
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; LOADER="$2"
DIR="versions/$MC/$LOADER"
RUN="$DIR/run"
LOG_DIR="build/watershots"
mkdir -p "$RUN" "$LOG_DIR"
rm -rf "$RUN/saves/watershots"
rm -f "$RUN"/screenshots/watershots_*.png
{
    echo "onboardAccessibility:false"
    echo "pauseOnLostFocus:false"
    echo "tutorialStep:none"
    echo "skipMultiplayerWarning:true"
    echo "narrator:0"
    echo "soundCategory_master:0.0"
    echo "renderDistance:8"
    echo "simulationDistance:8"
    echo "fov:0.0"
    echo "bobView:false"
    echo "renderClouds:\"false\""
    echo "fullscreen:false"
    echo "overrideWidth:854"
    echo "overrideHeight:480"
    echo "guiScale:2"
} > "$RUN/options.txt"
mkdir -p "$RUN/config"
printf '{\n  "minLattice": -3,\n  "maxLattice": 3,\n  "splitsPerTick": 4096\n}\n' > "$RUN/config/lilliput_unbound.json"

out="$LOG_DIR/$MC-$LOADER.log"
. scripts/client-lock.sh
gb_client_lock || exit 1
before=" $(pgrep -f java | tr '\n' ' ') "
./gradlew -p "$DIR" runClient -PwaterShots --console=plain > "$out" 2>&1 &
pid=$!; waited=0; limit="${GB_WATERSHOTS_TIMEOUT:-600}"
tag="LILLIPUT UNBOUND WATER SHOTS"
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
grep -E "water shots|Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure" "$out" | sed 's/.*(Lilliput Unbound) //' | head -40
result=$(grep -o "$tag \(PASS\|FAIL\).*" "$out" | tail -1)
[ -z "$result" ] && result="$tag NO RESULT (see $out)"
echo "[$MC/$LOADER] $result"
ls "$RUN"/screenshots/watershots_*.png 2>/dev/null
case "$result" in *PASS*) exit 0 ;; *) exit 1 ;; esac
