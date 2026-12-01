#!/usr/bin/env bash
# CP325: offline source staging only. No Gradle, checkout, fetch or ref changes.
set -euo pipefail
export LC_ALL=C
fail(){ printf 'CP325 REFUSED: %s\n' "$*" >&2; exit 1; }
hex(){ [[ "$1" =~ ^[0-9a-f]{40}$ ]]; }
hash(){ git hash-object --no-filters "$1"; }
[[ $# == 2 && ${CP325_DISPOSABLE_SOURCE:-} == 1 ]] || fail 'two existing disposable checkouts and explicit CP325_DISPOSABLE_SOURCE=1 required'
S=$(realpath -e -- "$1")
Q=$(realpath -e -- "$2")
M=$(cd -- "$(dirname -- "$0")" && pwd -P)/inputs.txt
D=patches/compose-lab/app/src/main/java/com/alwansan/cinemana/composelab
A=patches/compose-lab/app/src/androidTest/java/com/alwansan/cinemana/composelab
F=$D/OwnerReadPanel.kt
[[ "$S" != "$Q" && "$S/" != "$Q/"* && "$Q/" != "$S/"* ]] || fail 'checkouts overlap'
for root in "$S" "$Q"; do
    [[ $(git -C "$root" rev-parse --show-toplevel) == "$root" ]] || fail 'not checkout root'
    [[ -z $(git -C "$root" status --porcelain=v1 --untracked-files=all) ]] || fail 'dirty checkout'
    if git -C "$root" symbolic-ref -q HEAD >/dev/null; then fail 'detached checkout required'; fi
done
[[ ! -e "$S/signing/checkpoint145-debug.keystore" && ! -e "$S/patches/compose-lab/app/build" ]] || fail 'signing key or prior build present'
[[ -f "$M" && ! -L "$M" ]] || fail 'missing manifest'
mapfile -t lines < "$M"
[[ ${#lines[@]} == 30 ]] || fail 'manifest record count'
read -r tag base x y extra <<< "${lines[0]}"
[[ "$tag $x $y" == 'BASE - -' && -z "$extra" ]] && hex "$base" || fail 'base record'
read -r tag qa x y extra <<< "${lines[1]}"
[[ "$tag $x $y" == 'QA - -' && -z "$extra" ]] && hex "$qa" || fail 'QA record'
read -r tag panel x y extra <<< "${lines[2]}"
[[ "$tag $x $y" == 'PANEL - -' && -z "$extra" ]] && hex "$panel" || fail 'panel record'
[[ $(git -C "$S" rev-parse HEAD) == "$base" && $(git -C "$Q" rev-parse HEAD) == "$qa" ]] || fail 'pinned checkout mismatch'
[[ -f "$S/$F" && ! -L "$S/$F" && $(hash "$S/$F") == "$panel" ]] || fail 'base panel mismatch'
declare -a patch_paths patch_results copy_paths copy_dest copy_hash
for ((i=3;i<30;i++)); do
    read -r kind sha result path extra <<< "${lines[i]}"
    hex "$sha" && [[ -z "$extra" && "$path" =~ ^qa/cp[0-9]{3}-[a-z0-9-]+/[A-Za-z0-9]+\.(kt|patch)$ ]] || fail "bad record $i"
    [[ -f "$Q/$path" && ! -L "$Q/$path" && $(git -C "$Q" rev-parse "HEAD:$path") == "$sha" && $(hash "$Q/$path") == "$sha" ]] || fail "input hash $path"
    if (( i<24 )); then
        [[ "$kind" == PATCH && "$path" == qa/cp$((301+i))-*/OwnerReadPanel.patch ]] && hex "$result" || fail 'patch order'
        patch_paths+=("$path"); patch_results+=("$result")
    else
        [[ "$result" == - && "$path" == *.kt ]] || fail 'copy record'
        if (( i<27 )); then [[ "$kind" == MAIN ]] || fail 'helper order'; dest=$D/${path##*/}
        else [[ "$kind" == TEST ]] || fail 'test order'; dest=$A/${path##*/}; fi
        [[ -d "$S/${dest%/*}" && ! -e "$S/$dest" && ! -L "$S/$dest" ]] || fail "destination collision $dest"
        for seen in "${copy_dest[@]:-}"; do [[ "$seen" != "$dest" ]] || fail "duplicate $dest"; done
        copy_paths+=("$path"); copy_dest+=("$dest"); copy_hash+=("$sha")
    fi
done
printf 'CP325 inputs verified: 21 patches, 3 helpers, 3 tests; no build.\n'
# From here a failure may leave partial changes. Discard only this disposable checkout.
trap 'printf "CP325 staging did not complete; discard disposable source checkout.\n" >&2' EXIT
for i in "${!patch_paths[@]}"; do
    patch=$Q/${patch_paths[i]}
    # Only the one panel may be touched; refuse a multi-file patch before apply.
    [[ $(git -C "$S" apply --numstat "$patch" | cut -f3) == "$F" ]] || fail "patch scope ${patch_paths[i]}"
    git -C "$S" apply --check "$patch"
    git -C "$S" apply "$patch"
    [[ $(hash "$S/$F") == "${patch_results[i]}" ]] || fail "cumulative hash ${patch_paths[i]}"
    printf 'PATCH %s %s\n' "${patch_paths[i]}" "${patch_results[i]}"
done
for i in "${!copy_paths[@]}"; do
    cp -- "$Q/${copy_paths[i]}" "$S/${copy_dest[i]}"
    [[ $(hash "$S/${copy_dest[i]}") == "${copy_hash[i]}" ]] || fail "staged hash ${copy_dest[i]}"
    printf 'COPY %s %s\n' "${copy_dest[i]}" "${copy_hash[i]}"
done
[[ $(git -C "$S" diff --name-only) == "$F" ]] || fail 'tracked diff scope'
[[ -z $(git -C "$S" diff --cached --name-only) ]] || fail 'index modified'
[[ $(git -C "$S" ls-files --others --exclude-standard | sort) == "$(printf '%s\n' "${copy_dest[@]}" | sort)" ]] || fail 'untracked scope'
[[ $(git -C "$S" rev-parse HEAD) == "$base" && $(git -C "$Q" rev-parse HEAD) == "$qa" && -z $(git -C "$Q" status --porcelain=v1 --untracked-files=all) ]] || fail 'checkout changed unexpectedly'
[[ ! -e "$S/patches/compose-lab/app/build" && ! -e "$S/signing/checkpoint145-debug.keystore" ]] || fail 'build/signing output present'
trap - EXIT
printf 'CP325_SOURCE_STAGING_PASS source_only=true compiled=false android_runtime=false\n'
