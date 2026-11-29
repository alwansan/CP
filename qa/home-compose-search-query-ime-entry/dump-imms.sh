#!/system/bin/sh
# Fixed read-only IMMS evidence collector for a fresh isolated QA emulator.
# No changes to focus, keyboard, packages, network, app state or permissions.
set -eu
[ "$#" -eq 1 ] || exit 2
name="$1"
if [ "$name" = bootstrap ]; then
    file=/data/local/tmp/cp-home-query-ime-bootstrap.txt
else
    printf '%s\n' "$name" | grep -Eq '^(legacy|compose)-(sample|pre-tap)-([0-9]|[1-5][0-9]|6[0-4])\.txt$' || exit 2
    case "$name" in
        *-sample-0.txt) exit 2 ;;
        *-pre-tap-0.txt) ;;
        *-pre-tap-*) exit 2 ;;
    esac
    file="/data/local/tmp/cp-home-query-ime-entry/$name"
fi
# Never overwrite an earlier raw observation.
[ ! -e "$file" ] || exit 3
rc=0
dumpsys -t 8 input_method > "$file" 2>&1 || rc=$?
printf 'CP_IME_DUMP_EXIT=%s\n' "$rc"
grep -E '^[[:space:]]*(mInputShown=|mLiveEntries:)|DUMP TIMEOUT' "$file" || true
exit "$rc"
