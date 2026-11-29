#!/system/bin/sh
# Read-only IMMS collector, fresh isolated emulator only. No guest grep.
set -eu
export LC_ALL=C

# Fixed bounded scan of the saved raw dump, using shell read/case/printf.
# All errors are retained separately; the host checks every selected byte
# against the complete raw dump, including byte and line counts.
scan_imms() {
    scan_bytes=0
    scan_lines=0
    scan_read_bytes=0
    projection=
    [ -f "$1" ] || { printf 'IMMS raw file missing\n' >&2; return 4; }
    scan_bytes=$(stat -c %s "$1") || { printf 'IMMS size read failed\n' >&2; return 4; }
    case "$scan_bytes" in ''|*[!0-9]*) printf 'IMMS invalid size\n' >&2; return 4;; esac
    [ "$scan_bytes" -gt 0 ] && [ "$scan_bytes" -le 2097152 ] || {
        printf 'IMMS raw size outside 1..2097152 bytes\n' >&2; return 4;
    }
    while IFS= read -r line; do
        scan_lines=$((scan_lines+1))
        scan_read_bytes=$((scan_read_bytes+${#line}+1))
        [ "$scan_lines" -le 32768 ] || {
            printf 'IMMS scan line count exceeded: line=%s\n' "$scan_lines" >&2; return 4;
        }
        [ "${#line}" -le 524288 ] || {
            printf 'IMMS scan line bytes exceeded: line=%s bytes=%s\n' "$scan_lines" "${#line}" >&2; return 4;
        }
        trimmed=${line#"${line%%[![:blank:]]*}"}
        case "$trimmed" in
            mInputShown=*|mLiveEntries:*|*'DUMP TIMEOUT'*)
                projection="$projection$line
"
                [ "${#projection}" -le 8192 ] || {
                    printf 'IMMS projection limit exceeded\n' >&2; return 4;
                }
                ;;
        esac
    done < "$1" || { printf 'IMMS raw read failed\n' >&2; return 4; }
    [ "$scan_lines" -gt 0 ] && [ "$scan_read_bytes" -eq "$scan_bytes" ] || {
        printf 'IMMS incomplete raw read: read=%s expected=%s\n' "$scan_read_bytes" "$scan_bytes" >&2; return 4;
    }
}

# Entry point: only the fixed bootstrap name or exact bounded mode/stage/index.
[ "$#" -eq 1 ] || exit 2
name="$1"
case "$name" in
    bootstrap) file=/data/local/tmp/cp-home-query-ime-bootstrap.txt ;;
    legacy-pre-tap-0.txt|compose-pre-tap-0.txt)
        file="/data/local/tmp/cp-home-query-ime-entry/$name" ;;
    legacy-sample-*|compose-sample-*)
        index=${name#*-sample-}
        index=${index%.txt}
        case "$index" in [1-9]|[1-5][0-9]|6[0-4]) ;; *) exit 2;; esac
        [ "$name" = "${name%%-*}-sample-$index.txt" ] || exit 2
        file="/data/local/tmp/cp-home-query-ime-entry/$name" ;;
    *) exit 2 ;;
esac
transport="$file.transport"
errors="$file.filter-error"
for path in "$file" "$transport" "$errors"; do
    [ ! -e "$path" ] || exit 3
done
dump_rc=0
dumpsys -t 8 input_method > "$file" 2>&1 || dump_rc=$?
filter_rc=0
scan_imms "$file" 2>"$errors" || filter_rc=$?
output="CP_IME_DUMP_EXIT=$dump_rc
${projection}CP_IME_FILTER_LINES=$scan_lines bytes=$scan_bytes
CP_IME_FILTER_EXIT=$filter_rc
"
printf '%s' "$output" > "$transport" || {
    printf 'IMMS transport record write failed\n' >> "$errors"; exit 5;
}
printf '%s' "$output" || {
    printf 'IMMS transport stdout write failed\n' >> "$errors"; exit 5;
}
[ "$dump_rc" -eq 0 ] || exit "$dump_rc"
exit "$filter_rc"
