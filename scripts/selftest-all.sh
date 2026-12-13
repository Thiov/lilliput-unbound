#!/usr/bin/env bash
# The server self-test on many targets, several at a time: one line per phase with its counts, the failures
# under it, and a verdict at the end. A test server mostly waits for its 20 ticks a second, so they share a machine well.
#   scripts/selftest-all.sh [<mc>/<loader> ...]     default: all 21 targets
# GB_JOBS=4 targets at once (each takes about 4 GB). A target may be named only once per call.
set -u
cd "$(dirname "$0")/.."
if [ "${1:-}" = --one ]; then
    mc="${2%/*}"; l="${2#*/}"
    scripts/selftest.sh "$mc" "$l" > "build/selftest/$mc-$l.out" 2>&1; rc=$?
    out=""
    for p in place verify; do
        f="build/selftest/$mc-$l-$p.log"
        out+="$2 $p ok=$(grep -c 'selftest ok' "$f") fail=$(grep -c 'selftest FAIL' "$f")"$'\n'
        out+="$(grep 'selftest FAIL' "$f" | cut -c1-300 | head -8 | sed 's/^/    /')"$'\n'
    done
    [ $rc -eq 0 ] || out+="$2 NOT PASSED: $(grep SELFTEST "build/selftest/$mc-$l.out" | tail -1 | cut -c1-200)"$'\n'
    printf '%s' "$out" | grep -v '^ *$'
    exit $rc
fi
targets=("$@")
if [ ${#targets[@]} -eq 0 ]; then
    for mc in 26.3 26.2 26.1.2 1.21.11 1.21.10 1.21.1 1.20.1; do for l in fabric neoforge forge; do targets+=("$mc/$l"); done; done
fi
mkdir -p build/selftest
if printf '%s\n' "${targets[@]}" | xargs -P "${GB_JOBS:-4}" -n 1 "$0" --one; then echo "SELFTESTS PASS (${#targets[@]} targets)"; else echo "SELFTESTS FAIL"; exit 1; fi
