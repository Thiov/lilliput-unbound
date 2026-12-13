#!/usr/bin/env bash
# Unattended client check for one target: starts a game client with
# -Dlilliput_unbound.golden=true (gradle -Pgolden), which creates/loads the
# singleplayer world "golden", photographs the reference scene at every
# lattice, runs the client self-checks, logs
# "LILLIPUT UNBOUND GOLDEN IMAGES PASS|FAIL" and quits.
#   scripts/golden.sh <mc-version> <loader> [keep]
# Opens a game window. The world is recreated every run unless "keep" is
# given. Screenshots: versions/<mc>/<loader>/run/screenshots/golden_[<stage>_]<k>.png.
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; LOADER="$2"; KEEP="${3:-}"
DIR="versions/$MC/$LOADER"
RUN="$DIR/run"
LOG_DIR="build/golden"
mkdir -p "$RUN" "$LOG_DIR"
[ "$KEEP" = keep ] || rm -rf "$RUN/saves/golden"
rm -f "$RUN"/screenshots/golden_*.png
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
./gradlew -p "$DIR" runClient -Pgolden ${GB_COMPAT:+-Pcompat="$GB_COMPAT"} --console=plain > "$out" 2>&1 &
pid=$!; waited=0; limit="${GB_GOLDEN_TIMEOUT:-600}"
tag="LILLIPUT UNBOUND GOLDEN IMAGES"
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
grep -E "golden |client check |Mixin apply failed|InvalidInjectionException|InvalidMixinException|Critical injection failure|lattice drawing" "$out" | head -150
result=$(grep -o "$tag \(PASS\|FAIL\)" "$out" | tail -1)
[ -z "$result" ] && result="$tag NO RESULT (see $out)"
echo "[$MC/$LOADER] $result"
case "$result" in *PASS*) exit 0 ;; *) exit 1 ;; esac
