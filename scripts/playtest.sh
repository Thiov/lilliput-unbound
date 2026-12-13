#!/usr/bin/env bash
# Round 5 player scenario for one target: starts a game client with
# -Dlilliput_unbound.playtest=true (gradle -Pplaytest), which creates the
# singleplayer world "playtest" and drives a real local player through
# walking, jumping, swimming and mining stations in scaled content
# (client/LatticePlayerScenario), logs "playtest check ..." lines and
# "LILLIPUT UNBOUND PLAYER SCENARIO PASS|FAIL", and quits.
#   scripts/playtest.sh <mc-version> <loader>
# GB_GULLIVER_JAR=/abs/gulliver.jar puts Gulliver on the run classpath.
# Opens a game window (one client at a time: scripts/client-lock.sh).
# Screenshots: versions/<mc>/<loader>/run/screenshots/playtest_<station>.png.
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; LOADER="$2"
DIR="versions/$MC/$LOADER"
RUN="$DIR/run"
LOG_DIR="build/playtest"
mkdir -p "$RUN" "$LOG_DIR"
rm -rf "$RUN/saves/playtest"
rm -f "$RUN"/screenshots/playtest_*.png
# Fixed client options: the pictures must not depend on the machine's last session.
{
    echo "onboardAccessibility:false"
    echo "pauseOnLostFocus:false"
    echo "tutorialStep:none"
    echo "skipMultiplayerWarning:true"
    echo "narrator:0"
    echo "soundCategory_master:0.0"
    echo "renderDistance:32"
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
# GB_COMPAT=sodium,iris,... puts those compat mods on the run classpath (gradle/gulliverblocks.gradle, docs/status/R4-compat.md).
./gradlew -p "$DIR" runClient -Pplaytest ${GB_GULLIVER_JAR:+-PgulliverJar="$GB_GULLIVER_JAR"} ${GB_COMPAT:+-Pcompat="$GB_COMPAT"} --console=plain > "$out" 2>&1 &
pid=$!; waited=0; limit="${GB_GOLDEN_TIMEOUT:-600}"
tag="LILLIPUT UNBOUND PLAYER SCENARIO"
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
grep -E "playtest |moved wrongly|standing on air|Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure|lattice drawing|Exception" "$out" | head -150
result=$(grep -o "$tag \(PASS\|FAIL\)" "$out" | tail -1)
[ -z "$result" ] && result="$tag NO RESULT (see $out)"
echo "[$MC/$LOADER] $result"
case "$result" in *PASS*) exit 0 ;; *) exit 1 ;; esac
