#!/usr/bin/env bash
# Round 5 item check for one target (docs/status/R5-items.md): starts a game
# client with -Dlilliput_unbound.itemcheck=true (gradle -Pitemcheck), which
# creates the void world "itemcheck", photographs scaled items (drops side by
# side, held in first and third person, a hotbar with badges, a 1/2 block
# mined in survival), checks the numbers the drawing applies, logs
# "LILLIPUT UNBOUND ITEM CHECK PASS|FAIL" and quits.
#   scripts/itemcheck.sh <mc-version> <loader>
# With Gulliver on the run classpath the size-1/8 steps run too: the jar is
# GB_GULLIVER_JAR, else the loader's build in _built-jars/lilliput-unbound
# beside this repository when it exists (GB_GULLIVER_JAR=none: without).
# Opens a game window (one client at a time, scripts/client-lock.sh).
# Screenshots: versions/<mc>/<loader>/run/screenshots/itemcheck_<step>.png.
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; LOADER="$2"
DIR="versions/$MC/$LOADER"
RUN="$DIR/run"
LOG_DIR="build/itemcheck"
mkdir -p "$RUN" "$LOG_DIR"
rm -rf "$RUN/saves/itemcheck"
rm -f "$RUN"/screenshots/itemcheck_*.png
JAR="${GB_GULLIVER_JAR:-}"
if [ -z "$JAR" ]; then
    for c in "$ROOT"/../../../../_built-jars/lilliput-unbound/gulliver-*+"$LOADER"-"$MC".jar "$ROOT"/../_built-jars/lilliput-unbound/gulliver-*+"$LOADER"-"$MC".jar; do
        [ -f "$c" ] && JAR="$c" && break
    done
fi
[ "$JAR" = none ] && JAR=""
[ -n "$JAR" ] && echo "[$MC/$LOADER] with Gulliver: $JAR"
# Fixed client options, as for the golden pictures (scripts/golden.sh).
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
    echo "mainHand:\"right\""
} > "$RUN/options.txt"
mkdir -p "$RUN/config"
printf '{\n  "minLattice": -3,\n  "maxLattice": 3,\n  "splitsPerTick": 4096\n}\n' > "$RUN/config/lilliput_unbound.json"

out="$LOG_DIR/$MC-$LOADER.log"
. scripts/client-lock.sh
gb_client_lock || exit 1
before=" $(pgrep -f java | tr '\n' ' ') "
./gradlew -p "$DIR" runClient -Pitemcheck ${JAR:+"-PgulliverJar=$JAR"} --console=plain > "$out" 2>&1 &
pid=$!; waited=0; limit="${GB_ITEMCHECK_TIMEOUT:-600}"
tag="LILLIPUT UNBOUND ITEM CHECK"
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
grep -E "item check|Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure" "$out" | head -80
result=$(grep -o "$tag \(PASS\|FAIL\)" "$out" | tail -1)
[ -z "$result" ] && result="$tag NO RESULT (see $out)"
echo "[$MC/$LOADER] $result"
case "$result" in *PASS*) exit 0 ;; *) exit 1 ;; esac
