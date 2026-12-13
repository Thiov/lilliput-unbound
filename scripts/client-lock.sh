# Sourced by the scripts that open a game window (golden.sh, playtest.sh):
# one game client at a time on this machine, across checkouts and worktrees
# (owner rule), or GB_CLIENT_WINDOWS of them where the owner allowed more for a
# session. Each window is a lock directory holding the owning script's pid; a
# lock whose script is gone is taken over.
gb_client_lock() {
    local dir="$HOME/.cache/gulliver_blocks" waited=0 holder n slot
    mkdir -p "$dir"
    while :; do
        for n in $(seq 1 "${GB_CLIENT_WINDOWS:-1}"); do
            slot="$dir/client.lock"; [ "$n" -gt 1 ] && slot="$dir/client$n.lock"
            holder=$(cat "$slot/pid" 2>/dev/null)
            if [ -n "$holder" ] && ! kill -0 "$holder" 2>/dev/null; then rm -rf "$slot"; fi
            if mkdir "$slot" 2>/dev/null; then
                GB_CLIENT_LOCK="$slot"
                echo $$ > "$GB_CLIENT_LOCK/pid"
                trap 'rm -rf "$GB_CLIENT_LOCK"' EXIT
                return 0
            fi
        done
        [ $waited -eq 0 ] && echo "Waiting for another game client to close (script pid ${holder:-?})"
        sleep 5; waited=$((waited + 5))
        if [ $waited -ge "${GB_CLIENT_LOCK_WAIT:-5400}" ]; then echo "Client lock: gave up after ${waited}s"; return 1; fi
    done
}
