#!/usr/bin/env bash
# test.sh [--ci] [--record]                           checks, xcodegen, build and test of the scheme without UITests
# test.sh [--ci] [--record] --only <Target>/<Class>   the same, one test class (xcodebuild -only-testing)
# test.sh [--ci] build                                checks, xcodegen and build-for-testing only (no simulator boot)
# test.sh [--ci] ui [<Class>...]                      the XCUITest target UITests, or only the listed classes
# test.sh [--ci] kn [<module>...]                     iosSimulatorArm64Test of shared modules (`core` or `:shared:core`),
#                                                     or of every module with an iOS target
# test.sh sim                                         print this worktree's simulator UDID, creating it if needed
# test.sh --cleanup                                   delete this worktree's simulator
#
# The iOS build and test entry point, locally and in CI (docs/ios.md, Build and test).
#
# - Sources scripts/ios/env.sh first: a different Xcode or XcodeGen than the tested one warns.
# - Runs every scripts/ios/check-*.sh before building (add a check as a new file).
# - xcodegen generates iosApp/ITMOWidgets.xcodeproj (ignored); xcodebuild runs build-for-testing, then
#   test-without-building, with DerivedData in iosApp/build/DerivedData and the result bundle in
#   iosApp/build/test-results/. The app target's Run Script builds the Kotlin framework with Gradle.
# - Every build here is a `custom` one (ITMO_BUILD_CHANNEL=custom on the xcodebuild line), whatever the owner's
#   Signing.local.xcconfig sets: the about page's version row reads the build identity, and its snapshot must look
#   the same in a worktree, in CI and in the owner's checkout.
# - One simulator per worktree, `itmo-<worktree directory>` (`itmo-ci` with --ci), created from the pinned device
#   type and runtime on first use; --cleanup (and the end of a --ci run) deletes it. No other simulator is touched.
# - The default run and --only skip the UITests target; `ui` runs only it (XCUITest launches the app, so it is slower).
#   `build` stops after build-for-testing: the compile check of a PR (ci.yml), without booting the simulator.
#   It first waits for SpringBoard's notification server, then deletes the app, so iOS asks for notifications again.
# - Snapshots (swift-snapshot-testing): the test process gets SNAPSHOT_TESTING_RECORD (all with --record, never
#   with --ci, else unset: the library records a missing reference and fails the test) and SNAPSHOT_ARTIFACTS =
#   iosApp/build/snapshot-artifacts (failure images, emptied before each run) through xcodebuild's TEST_RUNNER_ prefix.
# - Every test has an execution time allowance (xcodebuild -test-timeouts-enabled): 2 minutes in the default run and
#   --only (the slowest unit or snapshot test takes about 15 s on the CI runner), 10 minutes in `ui` (the slowest UI
#   test about 2.5 minutes). A test that runs longer fails as timed out, so a hang never stalls the run.
# - kn: Gradle on the same simulator, with --continue: a failing module does not hide the rest.
# - sim: the simulator scripts/ios/screenshots.sh drives between runs; prints only the UDID on stdout.
# - --ci: CI=true; deletes the simulator at the end; links the Kotlin framework with Gradle before xcodebuild and
#   stops the daemon (the runner has 7 GB); limits Xcode to two build jobs and reports load, swap and the heaviest
#   processes every 5 minutes; boots the simulator and runs the built xctestrun file. When the tests print nothing
#   for 5 minutes, prints the same plus a call graph of the host app.
# - The last line of a finished run is `test.sh: ios[-only|-ui|-kn|-build] PASS|FAIL <secs>s <sha7>[+dirty]`.
# - Exit code: 0 pass, 1 fail, 2 refused (usage).

set -u

me=test.sh

refuse() { printf '%s: %s\n' "$me" "$*" >&2; exit 2; }
note() { printf '%s: %s\n' "$me" "$*" >&2; }

script_dir=$(cd "$(dirname "$0")" 2> /dev/null && pwd -P) || refuse "cannot resolve the script directory"
self="$script_dir/$(basename "$0")"
root=$(cd "$script_dir/../.." && pwd -P) || refuse "cannot resolve the repository root"
cd "$root" || refuse "cannot enter $root"

usage() {
  sed -n '2,9p' "$self" | sed 's/^# //' >&2
  exit 2
}

# ---- arguments -----------------------------------------------------------------------------------------------

ci=0 record=0 mode=all only="" modules=() classes=()
while [ $# -gt 0 ]; do
  case "$1" in
    -h | --help) usage ;;
    --ci) ci=1; shift ;;
    --record) record=1; shift ;;
    --only)
      [ $# -ge 2 ] || refuse "--only needs <Target>/<Class>"
      [[ $2 =~ ^[A-Za-z_][A-Za-z0-9_]*/[A-Za-z_][A-Za-z0-9_]*(/[A-Za-z_][A-Za-z0-9_]*)?$ ]] ||
        refuse "--only: '$2' is not <Target>/<Class>[/<method>]"
      mode=only only=$2
      shift 2
      ;;
    --cleanup) mode=cleanup; shift ;;
    sim) mode=sim; shift ;;
    build) mode=build; shift ;;
    ui)
      mode=ui
      shift
      while [ $# -gt 0 ]; do
        case "$1" in --*) break ;; esac
        [[ $1 =~ ^[A-Za-z_][A-Za-z0-9_]*(/[A-Za-z_][A-Za-z0-9_]*)?$ ]] || refuse "ui: '$1' is not <Class>[/<method>]"
        classes+=("$1")
        shift
      done
      ;;
    kn)
      mode=kn
      shift
      while [ $# -gt 0 ]; do
        case "$1" in --*) break ;; esac
        name=${1#:shared:}
        [[ $name =~ ^[a-z0-9]+(-[a-z0-9]+)*$ ]] || refuse "kn: '$1' is not a shared module"
        [ -f "shared/$name/build.gradle.kts" ] || refuse "kn: no module shared/$name"
        modules+=("$name")
        shift
      done
      ;;
    *) note "unknown argument '$1'"; usage ;;
  esac
done

[ "$ci" -eq 1 ] && export CI=true
case "$mode" in all | only) ;; *) [ "$record" -eq 0 ] || refuse "--record applies to the default run and --only" ;; esac

# shellcheck source=scripts/ios/env.sh
source "$script_dir/env.sh"

started=$(date +%s)
sha=$(git rev-parse --short=7 HEAD 2> /dev/null || printf 'nogit')
[ -n "$(git status --porcelain 2> /dev/null)" ] && sha="$sha+dirty"

finish() { # label rc
  local verdict=PASS
  [ "$2" -eq 0 ] || verdict=FAIL
  printf '%s: %s %s %ss %s\n' "$me" "$1" "$verdict" "$(($(date +%s) - started))" "$sha"
  [ "$2" -eq 0 ] && exit 0
  exit 1
}

# ---- simulator -----------------------------------------------------------------------------------------------

if [ "$ci" -eq 1 ]; then
  sim_name=itmo-ci
else
  sim_name="itmo-$(basename "$root")"
fi

sim_udid() { # -> the UDID of $sim_name, empty when it does not exist
  xcrun simctl list devices -j 2> /dev/null | /usr/bin/python3 -c '
import json, sys
name = sys.argv[1]
for devices in json.load(sys.stdin)["devices"].values():
    for d in devices:
        if d["name"] == name and d.get("isAvailable", True):
            print(d["udid"]); sys.exit(0)
' "$sim_name"
}

ensure_sim() {
  udid=$(sim_udid)
  if [ -z "$udid" ]; then
    note "creating simulator $sim_name ($ITMO_SIM_DEVICE_TYPE, $ITMO_SIM_RUNTIME)"
    udid=$(xcrun simctl create "$sim_name" "$ITMO_SIM_DEVICE_TYPE" "$ITMO_SIM_RUNTIME") ||
      refuse "cannot create simulator $sim_name; is runtime $ITMO_SIM_RUNTIME installed?"
  fi
}

delete_sim() {
  local id
  id=$(sim_udid)
  [ -n "$id" ] || return 0
  xcrun simctl shutdown "$id" > /dev/null 2>&1
  xcrun simctl delete "$id" && note "deleted simulator $sim_name"
}

if [ "$mode" = cleanup ]; then
  delete_sim
  exit 0
fi

if [ "$mode" = sim ]; then
  ensure_sim
  printf '%s\n' "$udid"
  exit 0
fi

# ---- checks --------------------------------------------------------------------------------------------------

run_checks() {
  local check
  for check in "$script_dir"/check-*.sh; do
    [ -e "$check" ] || continue
    note "check: ${check#"$root"/}"
    "$check" || return 1
  done
}

# ---- runs ----------------------------------------------------------------------------------------------------

# SpringBoard's notification server takes in the installed apps two minutes after SpringBoard starts. An app installed
# before that never gets the notification dialog (its request is dropped) nor its scheduled notifications ("local
# client does not exist") while it stays installed, so a UI run installs the app only after that load: it waits up to
# ten minutes for the load's log line from the SpringBoard running now (a first boot can restart it).
wait_for_notification_server() {
  local pid started deadline=$((SECONDS + 600))
  while [ "$SECONDS" -lt "$deadline" ]; do
    pid=$(xcrun simctl spawn "$udid" launchctl list 2> /dev/null | awk '$3 == "com.apple.SpringBoard" { print $1 }')
    if started=$(LC_ALL=C date -j -f '%a %b %e %T %Y' "$(LC_ALL=C ps -o lstart= -p "$pid" 2> /dev/null | xargs)" \
      '+%Y-%m-%d %H:%M:%S' 2> /dev/null) &&
      xcrun simctl spawn "$udid" log show --style compact --start "$started" \
        --predicate "process == 'SpringBoard' AND eventMessage CONTAINS 'initialLoad=1'" 2> /dev/null |
      grep -q initialLoad; then
      note "SpringBoard (pid $pid, up since $started) has loaded its notification sources"
      return 0
    fi
    sleep 5
  done
  note "SpringBoard (pid ${pid:-none}, up since ${started:-?}) has not loaded its notification sources; the" \
    "notification tests may fail. Its notification log since boot:"
  xcrun simctl spawn "$udid" log show --style compact --last 20m \
    --predicate "process == 'SpringBoard' AND (eventMessage CONTAINS 'BBServer startup' OR eventMessage CONTAINS 'notificationSourcesDidInstall')" \
    2>&1 | tail -n 20 >&2
}

# Xcode buffers build phase output. During tests, a host that never starts a test can stay silent for over
# half an hour (#737). Report every 5 minutes while building, only on silence while testing.
ci_heartbeat() { # optional test log
  local napper="" size last=0 pid message="still building"
  trap '[ -n "$napper" ] && kill "$napper" 2> /dev/null; exit 0' TERM
  while :; do
    sleep 300 &
    napper=$!
    wait "$napper"
    if [ "$#" -gt 0 ]; then
      size=$(stat -f %z "$1") || return
      if [ "$size" != "$last" ]; then
        last=$size
        continue
      fi
      message="no test output for 5 minutes"
    fi
    note "$message: load $(sysctl -n vm.loadavg | tr -d '{}' | xargs), swap $(sysctl -n vm.swapusage | xargs)"
    ps -Ao pcpu,pmem,rss,etime,ucomm -r | head -n 6 >&2
    [ "$#" -gt 0 ] || continue
    for pid in $(ps -axo pid=,comm= | awk -v id="/$udid/" 'index($0, id) && /\/ITMOWidgets.app\/ITMOWidgets$/ {print $1}'); do
      note "call graph of ITMOWidgets (pid $pid):"
      sample "$pid" 1 -file /dev/stdout 2> /dev/null | sed -n '/^Call graph:/,/^Total number in stack/p' | head -n 80 | cut -c 1-200 >&2
    done
  done
}

run_xcode() { # label
  local results="iosApp/build/test-results" artifacts="$root/iosApp/build/snapshot-artifacts" bundle label=$1 class
  local allowance=120
  [ "$mode" = ui ] && allowance=600
  local -a test_args=()
  case "$mode" in
    all) test_args=("-skip-testing:UITests") ;;
    only) test_args=("-only-testing:$only") ;;
    ui)
      test_args=("-only-testing:UITests")
      if [ ${#classes[@]} -gt 0 ]; then
        test_args=()
        for class in "${classes[@]}"; do test_args+=("-only-testing:UITests/$class"); done
      fi
      ;;
  esac
  if [ "$record" -eq 1 ]; then
    export TEST_RUNNER_SNAPSHOT_TESTING_RECORD=all
  elif [ "$ci" -eq 1 ]; then
    export TEST_RUNNER_SNAPSHOT_TESTING_RECORD=never
  fi
  rm -rf "$artifacts"
  mkdir -p "$artifacts"
  export TEST_RUNNER_SNAPSHOT_ARTIFACTS="$artifacts"
  run_checks || return 1
  note "xcodegen generate"
  xcodegen generate --quiet --spec iosApp/project.yml || return 1
  ensure_sim
  mkdir -p "$results"
  bundle="$results/$label.xcresult"
  rm -rf "$bundle"
  local destination="platform=iOS Simulator,id=$udid"
  local -a xcode_args=(
    -project iosApp/ITMOWidgets.xcodeproj
    -scheme ITMOWidgets
    -configuration Debug
    -destination "$destination"
    -derivedDataPath iosApp/build/DerivedData
    ITMO_BUILD_CHANNEL=custom
  )
  # The CI runner has 7 GB and no swap. Inside xcodebuild the Gradle build of the Kotlin framework runs next to the
  # compilation of the Swift packages, and the runner has frozen there until the job's time limit (#737). With --ci
  # the framework is linked first and the Gradle daemon stopped, so the two take turns; the script phase of the
  # Xcode build then finds it up to date. It also puts Gradle's output into the log as it goes.
  if [ "$ci" -eq 1 ]; then
    note "./gradlew :shared:ios:linkDebugFrameworkIosSimulatorArm64"
    ./gradlew :shared:ios:linkDebugFrameworkIosSimulatorArm64 || return 1
    ./gradlew --stop > /dev/null
    xcode_args+=(-jobs 2)
  fi
  note "xcodebuild build-for-testing for $sim_name"
  local heartbeat="" build_rc
  if [ "$ci" -eq 1 ]; then
    ci_heartbeat &
    heartbeat=$!
  fi
  xcodebuild "${xcode_args[@]}" build-for-testing
  build_rc=$?
  [ -z "$heartbeat" ] || kill "$heartbeat" 2> /dev/null
  [ "$build_rc" -eq 0 ] || return 1
  if [ "$ci" -eq 1 ]; then
    # Xcode's embed phase can restart Gradle even when the Kotlin framework is up to date.
    ./gradlew --stop > /dev/null || return 1
    # Do not resolve the project and its packages a second time on a cold simulator boot.
    # A clean CI build must produce exactly one run file, including on build-only PRs.
    local -a runs=(iosApp/build/DerivedData/Build/Products/ITMOWidgets_iphonesimulator*.xctestrun)
    if [ "${#runs[@]}" -ne 1 ] || [ ! -f "${runs[0]}" ]; then
      note "expected one ITMOWidgets simulator xctestrun after build-for-testing"
      return 1
    fi
    note "test run: ${runs[0]}"
    xcode_args=(-xctestrun "${runs[0]}" -destination "$destination")
  fi
  [ "$mode" != build ] || return 0
  if [ "$mode" = ui ] || [ "$ci" -eq 1 ]; then
    note "xcrun simctl bootstatus $sim_name -b"
    xcrun simctl bootstatus "$udid" -b >&2 || return 1
  fi
  if [ "$mode" = ui ]; then
    wait_for_notification_server
    # iOS keeps a notification answer until the app is deleted: every UI run starts unasked.
    xcrun simctl uninstall "$udid" dev.alllexey.itmowidgets 2> /dev/null
  fi
  # A hung test fails after the allowance instead of stalling the run (docs/testing.md, iOS test timeouts).
  test_args+=(
    -test-timeouts-enabled YES
    -default-test-execution-time-allowance "$allowance"
    -maximum-test-execution-time-allowance "$allowance"
  )
  note "xcodebuild test-without-building on $sim_name ${test_args[*]}"
  if [ "$ci" -ne 1 ]; then
    xcodebuild "${xcode_args[@]}" -resultBundlePath "$bundle" "${test_args[@]}" test-without-building
    return
  fi
  local out="$results/$label.log" test_rc
  : > "$out"
  ci_heartbeat "$out" &
  heartbeat=$!
  xcodebuild "${xcode_args[@]}" -resultBundlePath "$bundle" "${test_args[@]}" test-without-building 2>&1 | tee "$out"
  test_rc=${PIPESTATUS[0]}
  kill "$heartbeat" 2> /dev/null
  return "$test_rc"
}

run_kn() {
  local init
  # Without modules, the unqualified task name: Gradle runs it in every project that has an iOS target.
  local -a tasks=(iosSimulatorArm64Test)
  if [ ${#modules[@]} -gt 0 ]; then
    tasks=()
    for name in "${modules[@]}"; do tasks+=(":shared:$name:iosSimulatorArm64Test"); done
  fi
  ensure_sim
  # Points every K/N simulator test task at this worktree's simulator instead of KGP's shared default device.
  mkdir -p iosApp/build
  init="iosApp/build/kn-simulator.init.gradle"
  cat > "$init" <<EOF
allprojects {
    tasks.matching { it.class.name.startsWith('org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest') }
        .configureEach { it.device.set('$udid') }
}
EOF
  # A full local run otherwise links many native test binaries in one Gradle heap at once.
  # Match ios-setup: serialize those links without changing normal Android builds.
  note "./gradlew --max-workers=1 ${tasks[*]}"
  ./gradlew --max-workers=1 --continue --init-script "$init" "${tasks[@]}"
}

case "$mode" in
  all | only | ui | build)
    label=ios
    [ "$mode" = all ] || label="ios-$mode"
    run_xcode "$label"
    rc=$?
    [ "$ci" -eq 1 ] && delete_sim
    finish "$label" "$rc"
    ;;
  kn)
    run_kn
    rc=$?
    [ "$ci" -eq 1 ] && delete_sim
    finish ios-kn "$rc"
    ;;
esac
