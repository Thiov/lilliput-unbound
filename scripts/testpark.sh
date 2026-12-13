#!/usr/bin/env bash
# Builds the owner's survival test park (debug/TestPark) on a dedicated Fabric server and leaves the world in
# versions/<mc>/fabric/run/testpark. Usage: GB_GULLIVER_JAR=/abs/gulliver.jar scripts/testpark.sh 26.3 [seed]
set -u
cd "$(dirname "$0")/.."
ROOT="$(pwd -P)"
export JAVA_HOME="${JAVA_HOME:-$HOME/.gradle/jdks/eclipse_adoptium-25-aarch64-os_x.2/jdk-25.0.3+9/Contents/Home}"
MC="$1"; SEED="${2:-lilliput}"
DIR="versions/$MC/fabric"; RUN="$DIR/run"; OUT="build/testpark-$MC.log"
mkdir -p "$RUN/config" build
echo "eula=true" > "$RUN/eula.txt"
{
    echo "online-mode=false"; echo "spawn-protection=0"; echo "server-port=$((20000 + RANDOM % 20000))"
    echo "level-name=testpark"; echo "level-seed=$SEED"; echo "gamemode=survival"; echo "difficulty=normal"
    echo "max-tick-time=-1"
} > "$RUN/server.properties"
printf '{\n  "minLattice": -3,\n  "maxLattice": 3\n}\n' > "$RUN/config/lilliput_unbound.json"
rm -rf "$RUN/testpark"
before=" $(pgrep -f java | tr '\n' ' ') "
./gradlew -p "$DIR" runServer -Ptestpark ${GB_GULLIVER_JAR:+"-PgulliverJar=$GB_GULLIVER_JAR"} --console=plain > "$OUT" 2>&1 &
pid=$!; waited=0
while kill -0 $pid 2>/dev/null; do
    grep -q "LILLIPUT UNBOUND TESTPARK \(DONE\|FAIL\)" "$OUT" && break
    sleep 2; waited=$((waited + 2)); [ $waited -ge 900 ] && { echo "TIMEOUT"; break; }
done
settle=0; while kill -0 $pid 2>/dev/null && [ $settle -lt 90 ]; do sleep 2; settle=$((settle + 2)); done
for p in $(pgrep -f java); do
    case "$before" in *" $p "*) continue ;; esac
    cmd=$(ps -o command= -p "$p"); echo "$cmd" | grep -q "GradleDaemon" && continue
    echo "$cmd" | grep -qF "$ROOT/versions/" || continue
    kill "$p" >/dev/null 2>&1
done
kill $pid >/dev/null 2>&1; wait $pid 2>/dev/null
grep -E "test park|TESTPARK" "$OUT" | sed 's/.*(Lilliput Unbound) //' | head -50
[ -f "$RUN/testpark/level.dat" ] && echo "world: $RUN/testpark" || { echo "no world written"; exit 1; }
