# Sourced by the scripts that open a game window (golden.sh, playtest.sh):
# one game client at a time on this machine, across checkouts and worktrees
# (owner rule). The lock is a directory holding the owning script's pid; a
# lock whose script is gone is taken over.
gb_client_lock() {
    local dir="$HOME/.cache/gulliver_blocks" waited=0 holder
    mkdir -p "$dir"
    GB_CLIENT_LOCK="$dir/client.lock"
    while ! mkdir "$GB_CLIENT_LOCK" 2>/dev/null; do
        holder=$(cat "$GB_CLIENT_LOCK/pid" 2>/dev/null)
        if [ -n "$holder" ] && ! kill -0 "$holder" 2>/dev/null; then rm -rf "$GB_CLIENT_LOCK"; continue; fi
        [ $waited -eq 0 ] && echo "Waiting for another game client to close (script pid ${holder:-?})"
        sleep 5; waited=$((waited + 5))
        if [ $waited -ge "${GB_CLIENT_LOCK_WAIT:-5400}" ]; then echo "Client lock: gave up after ${waited}s"; return 1; fi
    done
    echo $$ > "$GB_CLIENT_LOCK/pid"
    trap 'rm -rf "$GB_CLIENT_LOCK"' EXIT
}
