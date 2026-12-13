#!/usr/bin/env bash
# The owner's showcase world (debug/ShowcaseWorld, docs/SHOWCASE-WORLD.md), 26.3 Fabric.
#   GB_GULLIVER_JAR=/abs/gulliver.jar scripts/showcase-world.sh [seed]
#       builds the world on a dedicated server and copies it to build/showcase-world/world
#       (default seed 12 at -256,-224; another seed: the site search picks the spot, or GB_SHOWWORLD_AT=x,z)
#   scripts/showcase-world.sh probe <from>,<to>
#       logs the best site of each numeric seed in the range by the generator's noise (picks the seed)
#   GB_GULLIVER_JAR=/abs/gulliver.jar scripts/showcase-world.sh shots [name,name...]
#       opens a copy in a game client (one at a time, scripts/client-lock.sh), saves a screenshot of every
#       viewpoint the builder wrote (or only the named ones) to build/showcase-world/shots
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC=26.3; DIR="versions/$MC/fabric"; RUN="$DIR/run"; OUT="build/showcase-world"
mkdir -p "$RUN/config" "$OUT"
printf '{\n  "minLattice": -3,\n  "maxLattice": 3\n}\n' > "$RUN/config/lilliput_unbound.json"
before=" $(pgrep -f java | tr '\n' ' ') "
sweep() { # this checkout's game JVMs started by this script (never Gradle daemons, never other checkouts')
    for p in $(pgrep -f java); do
        case "$before" in *" $p "*) continue ;; esac
        cmd=$(ps -o command= -p "$p"); echo "$cmd" | grep -q "GradleDaemon" && continue
        echo "$cmd" | grep -qF "$ROOT/versions/" || continue
        kill "$p" >/dev/null 2>&1
    done
}
await() { # pid, log, pattern, seconds
    local waited=0
    while kill -0 "$1" 2>/dev/null; do
        grep -q "$3" "$2" && break
        sleep 2; waited=$((waited + 2)); [ $waited -ge "$4" ] && { echo "TIMEOUT"; break; }
    done
    local settle=0; while kill -0 "$1" 2>/dev/null && [ $settle -lt 90 ]; do sleep 2; settle=$((settle + 2)); done
    sweep; kill "$1" >/dev/null 2>&1; wait "$1" 2>/dev/null
}

if [ "${1:-}" = shots ]; then
    [ -f "$OUT/world/level.dat" ] || { echo "no world in $OUT/world: build it first"; exit 1; }
    . scripts/client-lock.sh
    gb_client_lock || exit 1
    rm -rf "$RUN/saves/showcase-world-shots"; mkdir -p "$RUN/saves" "$RUN/screenshots"
    cp -R "$OUT/world" "$RUN/saves/showcase-world-shots"
    rm -f "$RUN/screenshots/showworld_"*.png
    { # fixed client options: no first-start screens, no sound, a window of a known size
        echo "onboardAccessibility:false"; echo "pauseOnLostFocus:false"; echo "tutorialStep:none"
        echo "skipMultiplayerWarning:true"; echo "narrator:0"; echo "soundCategory_master:0.0"; echo "renderDistance:16"
        echo "simulationDistance:8"; echo "bobView:false"; echo "fullscreen:false"; echo "overrideWidth:1600"
        echo "overrideHeight:900"; echo "guiScale:2"
    } > "$RUN/options.txt"
    ./gradlew -p "$DIR" runClient -PshowworldShots ${2:+"-PshowworldOnly=$2"} ${GB_GULLIVER_JAR:+"-PgulliverJar=$GB_GULLIVER_JAR"} \
        --console=plain > "$OUT/shots.log" 2>&1 &
    await $! "$OUT/shots.log" "LILLIPUT UNBOUND SHOWWORLD SHOTS DONE" 2400
    grep -E "SHOWWORLD SHOTS|showcase world shot" "$OUT/shots.log" | sed 's/.*(Lilliput Unbound) //' | tail -5
    mkdir -p "$OUT/shots"
    [ -n "${2:-}" ] || rm -f "$OUT/shots/"*.png
    cp "$RUN/screenshots/showworld_"*.png "$OUT/shots/" 2>/dev/null
    ls "$OUT/shots" | wc -l | xargs echo "screenshots in $OUT/shots:"
    exit 0
fi

PROBE=""
LEVEL=showcase-world
if [ "${1:-}" = probe ]; then PROBE="$2"; LEVEL=showcase-probe; set -- 0; fi
# the seed picked by "probe 1,30" and the site its search found (plains by the sea, woods and a hill around)
SEED="${1:-12}"
[ "$SEED" = 12 ] && [ -z "$PROBE" ] && GB_SHOWWORLD_AT="${GB_SHOWWORLD_AT:--256,-224}"
echo "eula=true" > "$RUN/eula.txt"
{
    echo "online-mode=false"; echo "spawn-protection=0"; echo "server-port=$((20000 + RANDOM % 20000))"
    echo "level-name=$LEVEL"; echo "level-seed=$SEED"; echo "gamemode=survival"; echo "difficulty=normal"
    echo "max-tick-time=-1"; echo "view-distance=10"
} > "$RUN/server.properties"
rm -rf "$RUN/showcase-world" "$RUN/showcase-probe"
start=$(date +%s)
./gradlew -p "$DIR" runServer -Pshowworld ${PROBE:+"-PshowworldProbe=$PROBE"} ${GB_SHOWWORLD_AT:+"-PshowworldAt=$GB_SHOWWORLD_AT"} ${GB_GULLIVER_JAR:+"-PgulliverJar=$GB_GULLIVER_JAR"} \
    --console=plain > "$OUT/build.log" 2>&1 &
await $! "$OUT/build.log" "LILLIPUT UNBOUND SHOWWORLD \(DONE\|FAIL\)" 1800
echo "server run: $(( $(date +%s) - start )) s"
grep -E "showcase world|SHOWWORLD" "$OUT/build.log" | sed 's/.*(Lilliput Unbound) //' | head -80
[ -n "$PROBE" ] && { rm -rf "$RUN/showcase-probe"; exit 0; }
[ -f "$RUN/showcase-world/level.dat" ] || { echo "no world written"; exit 1; }
grep -q "LILLIPUT UNBOUND SHOWWORLD DONE" "$OUT/build.log" || { echo "the builder did not finish"; exit 1; }
rm -rf "$OUT/world"; cp -R "$RUN/showcase-world" "$OUT/world"
echo "world: $OUT/world (seed $SEED)"
