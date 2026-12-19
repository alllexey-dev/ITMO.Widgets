#!/usr/bin/env bash
# sync-backend-contract.sh <backend-sha> [--allow-older]  vendor Backend's contract at <backend-sha>
# sync-backend-contract.sh --check                        re-extract the recorded commit and diff
# sync-backend-contract.sh --self-test                    fixture cases in a throwaway git repository
#
# Backend owns the wire contract; :shared:backend-client reads a copy of it (option A of analysis 92). The copy,
# shared/backend-client/src/commonTest/resources/contract/, is generated: only this script writes it, and a rebase
# conflict there is solved by rerunning it with the newer commit, never by hand.
#
# The copy is replaced wholesale with
# - Backend's contract/** byte for byte (http/<area>/, requests/, fcm/, errors/, index.json, README.md);
# - Backend's docs/openapi.json as openapi.json, when that commit has it;
# - BACKEND_COMMIT: the full commit SHA on line 1, then `version <Backend version>` and `date <commit date>`.
#
# Backend's layout depends on the commit, and both layouts are read:
# - since the Go port the fixtures are in contract/ at the root, and the version is the nearest release tag (v*)
#   the commit descends from, without the v: the release the commit builds on, not the one that will ship it;
# - a commit of the Kotlin Backend has them in src/test/resources/contract/, and the version is the version line
#   of its build.gradle.kts (a tag on such a commit is not read, so its record does not change).
#
# Backend is ${ITMO_BACKEND_REPO:-$HOME/proj/itmo-widgets-backend}, read only through git rev-parse, merge-base,
# ls-tree, cat-file, show and describe: no checkout, stash, fetch or write there. <backend-sha> must be merged work
# (an ancestor of origin/dev, or of ITMO_BACKEND_REF) and must not go back behind the recorded commit unless
# --allow-older is given. A commit or a release tag Backend's clone does not have exits 2 with the fetch command
# to run.
#
# ITMO_CONTRACT_DIR overrides the destination (the self-test uses it).
# Portable: macOS /bin/bash 3.2 with BSD tools and Ubuntu with GNU tools.
# Exit code: 0 pass, 1 refused or drift, 2 usage or environment error.

set -u

me=sync-backend-contract.sh
BACKEND_REF=${ITMO_BACKEND_REF:-origin/dev}
SOURCE_DIR=contract
KOTLIN_SOURCE_DIR=src/test/resources/contract
OPENAPI=docs/openapi.json
KOTLIN_VERSION_FILE=build.gradle.kts
RELEASE_TAGS='v[0-9]*'
RELATIVE_DEST=shared/backend-client/src/commonTest/resources/contract

die() { printf '%s: %s\n' "$me" "$*" >&2; exit 2; }
usage() { die "usage: $me <backend-sha> [--allow-older] | --check | --self-test"; }

script_dir=$(cd "$(dirname "$0")" 2>/dev/null && pwd -P) || die "cannot resolve the script directory"
self="$script_dir/$(basename "$0")"

backend=${ITMO_BACKEND_REPO:-$HOME/proj/itmo-widgets-backend}

tmp=$(mktemp -d "${TMPDIR:-/tmp}/sync-backend-contract.XXXXXX") || die "cannot create a temporary directory"
trap 'rm -rf "$tmp"' EXIT

destination() {
  if [ -n "${ITMO_CONTRACT_DIR:-}" ]; then
    printf '%s\n' "$ITMO_CONTRACT_DIR"
  else
    local root
    root=$(git -C "$script_dir/.." rev-parse --show-toplevel 2>/dev/null) || die "not inside a git repository"
    printf '%s\n' "$root/$RELATIVE_DEST"
  fi
}

bgit() { git -C "$backend" "$@"; }

check_backend() {
  bgit rev-parse --git-dir > /dev/null 2>&1 || die "no Backend git repository at $backend (set ITMO_BACKEND_REPO)"
}

# Prints the full SHA of commit $1, or exits 2 with the fetch command when Backend's clone lacks it.
resolve() {
  local sha
  if sha=$(bgit rev-parse --verify --quiet "$1^{commit}"); then
    printf '%s\n' "$sha"
  else
    printf '%s: Backend has no commit %s; run\n  git -C %s fetch origin\nand retry\n' "$me" "$1" "$backend" >&2
    exit 2
  fi
}

# The recorded SHA of BACKEND_COMMIT in directory $1, or nothing.
recorded_sha() {
  [ -f "$1/BACKEND_COMMIT" ] || return 0
  head -n 1 "$1/BACKEND_COMMIT"
}

# Prints the directory of commit $1 that holds the fixtures; fails when the commit has neither layout.
source_dir() {
  local dir
  for dir in "$SOURCE_DIR" "$KOTLIN_SOURCE_DIR"; do
    if [ "$(bgit cat-file -t "$1:$dir" 2> /dev/null)" = tree ]; then
      printf '%s\n' "$dir"
      return 0
    fi
  done
  return 1
}

# Prints Backend's version at commit $1, or exits 2 when the commit's layout gives none.
backend_version() {
  local sha=$1 version tag
  if bgit cat-file -e "$sha:$KOTLIN_VERSION_FILE" 2> /dev/null; then
    version=$(bgit cat-file blob "$sha:$KOTLIN_VERSION_FILE" |
      sed -n 's/^version[[:space:]]*=[[:space:]]*"\([^"]*\)".*$/\1/p' | head -n 1)
    [ -n "$version" ] || die "no version line in $KOTLIN_VERSION_FILE at $sha"
  elif tag=$(bgit describe --tags --match "$RELEASE_TAGS" --abbrev=0 "$sha" 2> /dev/null); then
    version=${tag#v}
  else
    printf '%s: Backend has no release tag (%s) behind %s; run\n  git -C %s fetch origin --tags\nand retry\n' \
      "$me" "$RELEASE_TAGS" "$sha" "$backend" >&2
    exit 2
  fi
  printf '%s\n' "$version"
}

# Writes the contract of commit $1 into the new directory $2.
extract() {
  local sha=$1 out=$2 source mode type object mode_type_object path relative version date
  mkdir -p "$out" || die "cannot create $out"
  source=$(source_dir "$sha") || die "Backend commit $sha has no $SOURCE_DIR and no $KOTLIN_SOURCE_DIR"
  bgit ls-tree -r "$sha" -- "$source/" > "$tmp/tree" || die "cannot list $source at $sha"
  while IFS="$(printf '\t')" read -r mode_type_object path; do
    set -- $mode_type_object
    mode=$1 type=$2 object=$3
    [ "$type" = blob ] || die "unexpected $type at $path"
    case "$mode" in 100644 | 100755) ;; *) die "unexpected mode $mode at $path" ;; esac
    relative=${path#"$source"/}
    mkdir -p "$out/$(dirname "$relative")" || die "cannot create a directory for $relative"
    bgit cat-file blob "$object" > "$out/$relative" || die "cannot read $path at $sha"
  done < "$tmp/tree"
  if bgit cat-file -e "$sha:$OPENAPI" 2> /dev/null; then
    [ ! -e "$out/openapi.json" ] || die "$source/openapi.json at $sha clashes with $OPENAPI"
    bgit cat-file blob "$sha:$OPENAPI" > "$out/openapi.json" || die "cannot read $OPENAPI at $sha"
  fi
  [ ! -e "$out/BACKEND_COMMIT" ] || die "$source/BACKEND_COMMIT at $sha clashes with the record"
  version=$(backend_version "$sha") || exit 2
  date=$(bgit show -s --format=%cI "$sha") || die "cannot read the date of $sha"
  printf '%s\nversion %s\ndate %s\n' "$sha" "$version" "$date" > "$out/BACKEND_COMMIT"
}

sync() {
  local requested=$1 allow_older=$2 dest sha next recorded parent staging
  check_backend
  dest=$(destination) || exit 2
  sha=$(resolve "$requested") || exit 2
  next=$(bgit rev-parse --verify --quiet "$BACKEND_REF^{commit}") ||
    die "Backend has no $BACKEND_REF; run git -C $backend fetch origin"
  if ! bgit merge-base --is-ancestor "$sha" "$next"; then
    printf '%s: %s is not merged into Backend %s; vendor merged work only\n' "$me" "$sha" "$BACKEND_REF" >&2
    exit 1
  fi
  recorded=$(recorded_sha "$dest")
  if [ -n "$recorded" ] && [ "$allow_older" -eq 0 ]; then
    recorded=$(resolve "$recorded") || exit 2
    if ! bgit merge-base --is-ancestor "$recorded" "$sha"; then
      printf '%s: %s is not a descendant of the recorded %s; pass --allow-older to go back\n' \
        "$me" "$sha" "$recorded" >&2
      exit 1
    fi
  fi
  parent=$(dirname "$dest")
  mkdir -p "$parent" || die "cannot create $parent"
  staging=$(mktemp -d "$parent/.contract.XXXXXX") || die "cannot create a staging directory in $parent"
  ( extract "$sha" "$staging/contract" ) || { rm -rf "$staging"; exit 2; }
  rm -rf "$dest" && mv "$staging/contract" "$dest" && rm -rf "$staging" || die "cannot replace $dest"
  printf '%s: vendored Backend %s into %s\n' "$me" "$sha" "$dest"
}

check() {
  local dest recorded sha
  check_backend
  dest=$(destination) || exit 2
  recorded=$(recorded_sha "$dest")
  [ -n "$recorded" ] || { printf '%s: no %s/BACKEND_COMMIT; run %s <backend-sha>\n' "$me" "$dest" "$me" >&2; exit 1; }
  sha=$(resolve "$recorded") || exit 2
  ( extract "$sha" "$tmp/expected" ) || exit 2
  if diff -r "$tmp/expected" "$dest" > "$tmp/diff"; then
    printf '%s: %s matches Backend %s\n' "$me" "$dest" "$sha"
  else
    cat "$tmp/diff" >&2
    printf '%s: %s drifted from Backend %s; rerun %s <backend-sha>, never edit by hand\n' \
      "$me" "$dest" "$sha" "$me" >&2
    exit 1
  fi
}

# ---- self-test ------------------------------------------------------------------------------------------------

st_failures=0
st_report() { # ok(1|0) description
  if [ "$1" = 1 ]; then printf 'ok   %s\n' "$2"; else printf 'FAIL %s\n' "$2"; st_failures=$((st_failures + 1)); fi
}
st_run() { # expected-exit description args...
  local expected=$1 description=$2 status
  shift 2
  ITMO_BACKEND_REPO="$st_backend" ITMO_CONTRACT_DIR="$st_dest" "$self" "$@" > "$tmp/out" 2>&1
  status=$?
  if [ "$status" = "$expected" ]; then st_report 1 "$description"; else
    st_report 0 "$description (exit $status, expected $expected)"; sed 's/^/     /' "$tmp/out"
  fi
}
st_git() {
  git -C "$st_backend" -c user.name=Synthetic -c user.email=synthetic@example.invalid -c commit.gpgsign=false \
    -c core.hooksPath=/dev/null "$@" > /dev/null 2>&1
}
st_commit() { # message; prints the new SHA
  st_git add -A && st_git commit -q -m "$1" && git -C "$st_backend" rev-parse HEAD
}
st_has() { [ -f "$st_dest/$1" ] && echo 1 || echo 0; }
st_lacks() { [ -e "$st_dest/$1" ] && echo 0 || echo 1; }
st_same() { # commit directory: the vendored http/users/a.json is the one of that directory at that commit
  cmp -s "$st_dest/http/users/a.json" <(git -C "$st_backend" show "$1:$2/http/users/a.json") && echo 1 || echo 0
}

# The fixture history: c0 has no contract, c1 and c2 have the Kotlin layout, c3 and c4 the layout since the Go port.
# c2 is tagged v1.9.0 while its build.gradle.kts says 1.8.0, c3 carries a tag that is not a release, c4 is v2.0.0.
self_test() {
  local c0 c1 c2 c3 c4 side missing line old
  st_backend="$tmp/backend"
  st_dest="$tmp/app/resources/contract"
  old="$st_backend/$KOTLIN_SOURCE_DIR"
  mkdir -p "$st_backend/docs" || die "cannot create the fixture repository"
  git init -q "$st_backend" || die "git init failed"
  printf 'Not part of the contract.\n' > "$st_backend/docs/other.md"
  c0=$(st_commit c0) || die "commit c0 failed"
  mkdir -p "$old/http/users" "$old/requests" || die "cannot create the fixture repository"
  printf 'version = "1.7.0"\n' > "$st_backend/$KOTLIN_VERSION_FILE"
  printf '{"success":true}\n' > "$old/http/users/a.json"
  printf '{"idToken":"synthetic"}\n' > "$old/requests/R.json"
  printf '[]\n' > "$old/index.json"
  c1=$(st_commit c1) || die "commit c1 failed"
  printf 'version = "1.8.0"\n' > "$st_backend/$KOTLIN_VERSION_FILE"
  printf '{"success":false}\n' > "$old/http/users/a.json"
  rm "$old/requests/R.json"
  printf '{"openapi":"3.1.0"}\n' > "$st_backend/$OPENAPI"
  c2=$(st_commit c2) || die "commit c2 failed"
  st_git tag v1.9.0 "$c2" || die "tag v1.9.0 failed"
  mv "$old" "$st_backend/$SOURCE_DIR" && rm "$st_backend/$KOTLIN_VERSION_FILE" && mkdir -p "$old" ||
    die "cannot move the fixtures"
  printf '{"leftover":true}\n' > "$old/leftover.json"
  printf '# Golden contract fixtures\n' > "$st_backend/$SOURCE_DIR/README.md"
  c3=$(st_commit c3) || die "commit c3 failed"
  st_git tag vendor-drop "$c3" || die "tag vendor-drop failed"
  rm "$old/leftover.json"
  printf '{"success":null}\n' > "$st_backend/$SOURCE_DIR/http/users/a.json"
  c4=$(st_commit c4) || die "commit c4 failed"
  st_git tag v2.0.0 "$c4" || die "tag v2.0.0 failed"
  git -C "$st_backend" update-ref "refs/remotes/$BACKEND_REF" "$c4" || die "update-ref failed"
  st_git checkout -q -b side
  printf '{"unmerged":true}\n' > "$st_backend/$SOURCE_DIR/index.json"
  side=$(st_commit side) || die "commit side failed"

  mkdir -p "$st_dest" && printf 'stale\n' > "$st_dest/stale.json"
  st_run 0 "the first sync passes" "$c1"
  st_report "$(st_lacks stale.json)" "replace removes files Backend does not have"
  st_report "$(st_same "$c1" "$KOTLIN_SOURCE_DIR")" "replace copies fixtures byte for byte"
  st_report "$(st_has requests/R.json)" "replace keeps the directory layout"
  st_report "$(st_lacks openapi.json)" "no openapi.json while Backend has none"
  st_report "$(st_lacks other.md)" "only the contract directory is copied"
  line=$(head -n 1 "$st_dest/BACKEND_COMMIT")
  st_report "$([ "$line" = "$c1" ] && echo 1 || echo 0)" "BACKEND_COMMIT records the full SHA"
  st_report "$(grep -qx 'version 1.7.0' "$st_dest/BACKEND_COMMIT" && grep -q '^date ' "$st_dest/BACKEND_COMMIT" &&
    echo 1 || echo 0)" "BACKEND_COMMIT records the version and the date"
  st_run 0 "check passes right after a sync" --check

  st_run 0 "a newer commit syncs" "$(printf '%s' "$c2" | cut -c1-10)"
  st_report "$(st_has openapi.json)" "openapi.json is vendored once Backend has it"
  st_report "$(st_lacks requests/R.json)" "a fixture Backend removed disappears"
  st_report "$(grep -qx 'version 1.8.0' "$st_dest/BACKEND_COMMIT" && echo 1 || echo 0)" "the version follows"
  st_run 0 "the same commit syncs again" "$c2"

  st_run 1 "an older commit is refused" "$c1"
  st_report "$([ "$(head -n 1 "$st_dest/BACKEND_COMMIT")" = "$c2" ] && echo 1 || echo 0)" \
    "a refused sync leaves the copy alone"
  st_run 0 "--allow-older goes back" "$c1" --allow-older
  st_run 0 "a newer commit syncs after going back" "$c2"

  st_run 0 "a commit after the move to $SOURCE_DIR/ syncs" "$c3"
  st_report "$(st_same "$c3" "$SOURCE_DIR")" "the fixtures come from $SOURCE_DIR/ byte for byte"
  st_report "$(st_has README.md)" "a file added to $SOURCE_DIR/ is vendored"
  st_report "$(st_lacks leftover.json)" "$SOURCE_DIR/ wins over a leftover $KOTLIN_SOURCE_DIR/"
  st_report "$(st_has openapi.json)" "openapi.json stays vendored after the move"
  st_report "$(grep -qx 'version 1.9.0' "$st_dest/BACKEND_COMMIT" && echo 1 || echo 0)" \
    "without $KOTLIN_VERSION_FILE the version is the nearest release tag behind the commit"
  st_run 0 "check passes after the move" --check
  st_run 0 "a tagged release syncs" "$c4"
  st_report "$(grep -qx 'version 2.0.0' "$st_dest/BACKEND_COMMIT" && echo 1 || echo 0)" \
    "a tagged release records its own tag"
  st_run 0 "--allow-older goes back across the move" "$c2" --allow-older
  st_report "$(st_same "$c2" "$KOTLIN_SOURCE_DIR")" "a commit before the move still reads $KOTLIN_SOURCE_DIR/"
  st_report "$(grep -qx 'version 1.8.0' "$st_dest/BACKEND_COMMIT" && echo 1 || echo 0)" \
    "$KOTLIN_VERSION_FILE wins over a tag on the same commit"
  st_run 0 "check passes before the move" --check

  st_run 1 "an unmerged commit is refused" "$side"
  st_run 2 "a commit with no contract directory exits 2" "$c0" --allow-older
  st_report "$([ "$(head -n 1 "$st_dest/BACKEND_COMMIT")" = "$c2" ] && echo 1 || echo 0)" \
    "a failed sync leaves the copy alone"
  missing=0123456789abcdef0123456789abcdef01234567
  st_run 2 "a missing commit exits 2" "$missing"
  st_report "$(grep -q 'fetch origin' "$tmp/out" && echo 1 || echo 0)" "a missing commit prints the fetch command"
  ITMO_BACKEND_REPO="$tmp/missing" ITMO_CONTRACT_DIR="$st_dest" "$self" --check > "$tmp/out" 2>&1
  st_report "$([ $? -eq 2 ] && echo 1 || echo 0)" "a missing Backend repository exits 2"

  printf '{"edited":true}\n' > "$st_dest/http/users/a.json"
  st_run 1 "check finds an edited fixture" --check
  st_run 0 "a sync repairs the drift" "$c2"
  printf '{}\n' > "$st_dest/http/users/extra.json"
  st_run 1 "check finds an added file" --check
  st_run 0 "a sync removes the added file" "$c2"
  rm "$st_dest/openapi.json"
  st_run 1 "check finds a removed file" --check
  st_run 0 "a sync restores the removed file" "$c2"
  printf '%s\n' "$missing" > "$st_dest/BACKEND_COMMIT"
  st_run 2 "check of an unknown recorded commit exits 2" --check

  st_git tag -d v1.9.0 v2.0.0 || die "cannot delete the release tags"
  st_run 2 "a commit with no $KOTLIN_VERSION_FILE and no release tag exits 2" "$c3" --allow-older
  st_report "$(grep -q 'fetch origin --tags' "$tmp/out" && echo 1 || echo 0)" \
    "a missing release tag prints the fetch command"
  st_run 0 "a commit with $KOTLIN_VERSION_FILE needs no tag" "$c2" --allow-older

  if [ "$st_failures" -gt 0 ]; then
    printf 'sync-backend-contract self-test: FAIL (%d case(s))\n' "$st_failures"
    exit 1
  fi
  printf 'sync-backend-contract self-test: PASS\n'
}

case "${1:-}" in
  "") usage ;;
  --self-test) [ $# -eq 1 ] || usage; self_test ;;
  --check) [ $# -eq 1 ] || usage; check ;;
  --allow-older) usage ;;
  -*) usage ;;
  *)
    case "$#:${2:-}" in
      1:) sync "$1" 0 ;;
      2:--allow-older) sync "$1" 1 ;;
      *) usage ;;
    esac
    ;;
esac
