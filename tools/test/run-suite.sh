#!/bin/bash
# MapHorizons headless test suite. See TESTING.md.
# run-suite.sh [--mc 1.21.1] [--loader neoforge|fabric|both] [--jar PATH] [--baseline PATH]
#              [--cases build,selfcheck,ab,repro,smoke] [--expect-baseline-crash auto|yes|no] [--out DIR] [--deps DIR] [--fresh-world]
# PATH may contain {loader}. Default --jar: this checkout's built jar. Dependencies: <--deps, default ~/mcdev/deps/<mc>>/<loader>/.
set -u -o pipefail
HERE=$(cd "$(dirname "$0")" && pwd); REPO=$(cd "$HERE/../.." && pwd)
ALL_CASES=build,selfcheck,ab,repro,smoke
MC=1.21.1; LOADERS=both; JAR=""; BASE=""; CASES=""; OUT=""; FRESH=0; EXPECT_CRASH=auto; DEPSROOT=""
while [ $# -gt 0 ]; do
  case $1 in
    --mc) MC=$2; shift ;; --loader) LOADERS=$2; shift ;; --jar) JAR=$2; shift ;; --baseline) BASE=$2; shift ;;
    --cases) CASES=$2; shift ;; --out) OUT=$2; shift ;; --deps) DEPSROOT=$2; shift ;; --fresh-world) FRESH=1 ;;
    --expect-baseline-crash) EXPECT_CRASH=$2; shift ;;
    -h|--help) sed -n '2,5p' "$0"; exit 0 ;; *) echo "unknown arg $1"; exit 2 ;;
  esac; shift
done
for c in ${CASES//,/ }; do [[ ,$ALL_CASES, == *,$c,* ]] || { echo "unknown case '$c' (known: $ALL_CASES)"; exit 2; }; done
[[ $EXPECT_CRASH =~ ^(auto|yes|no)$ ]] || { echo "--expect-baseline-crash must be auto, yes or no"; exit 2; }
DEPSROOT=${DEPSROOT:-$HOME/mcdev/deps/$MC}
NOTE=""
if [ -z "$CASES" ]; then   # default list: A/B needs a baseline jar
  CASES=$ALL_CASES; [ -z "$BASE" ] && { CASES=build,selfcheck,repro,smoke; NOTE="ab not run: no --baseline given"; }
fi
[ "$LOADERS" = both ] && LOADERS="neoforge fabric"
OUT=${OUT:-$HOME/mcdev/results/maphorizons/$MC-$(date +%Y%m%d-%H%M%S)}
# Results never land in a git work tree, so nothing generated can be committed.
probe=$OUT; while [ ! -d "$probe" ]; do probe=$(dirname "$probe"); done
if top=$(git -C "$probe" rev-parse --show-toplevel 2>/dev/null); then
  echo "--out $OUT is inside the git work tree $top; pick a folder outside it (default ~/mcdev/results/...)"; exit 2
fi
mkdir -p "$OUT"; OUT=$(cd "$OUT" && pwd)
VERS=$HERE/versions/$MC.properties; [ -f "$VERS" ] || { echo "no $VERS"; exit 2; }
prop() { grep -E "^$1=" "$VERS" | cut -d= -f2-; }
# JDK: the versions file's java_home if set, else ~/.local/jdks/jdk-<java>*, else JAVA_HOME.
JV=$(prop java); JH=$(prop java_home); JH=${JH/#\~/$HOME}
[ -n "$JH" ] && [ -d "$JH" ] || JH=$(ls -d "$HOME"/.local/jdks/jdk-"$JV"* 2>/dev/null | head -1)
export JAVA_HOME=${JH:-${JAVA_HOME:-}}
JAR_TOOL=$JAVA_HOME/bin/jar; [ -x "$JAR_TOOL" ] || { echo "no jar tool at $JAR_TOOL (set JAVA_HOME)"; exit 2; }
MOD_VERSION=$(grep '^mod_version=' "$REPO/gradle.properties" | cut -d= -f2)
CACHE=$HOME/mcdev/cache/maphorizons-test
PIX_TOLERANCE=${PIX_TOLERANCE:-0.1}            # % of pixels allowed to differ by more than 8/255
MEAN_LIMIT=${MEAN_LIMIT:-0.5}                  # mean per-channel difference (0-255) allowed; catches uniform tints
MINIMAP_CROP=${MINIMAP_CROP:-"12 12 126 126"}  # x y w h inside Xaero's minimap frame in an 854x480 screenshot
# Environment-only log lines (offline Mojang auth, no audio/narrator in Xvfb, Xaero's update and Patreon checks without network,
# NeoForge's notice that the cached world was saved with another mod version, e.g. the last release),
# ignored by the log comparison and the smoke case.
NOISE=${NOISE:-'yggdrasil|chat session|publickeys|narrator|openal|soundsystem|sound engine|while checking (versions|patreon)|mods have version differences that were not resolved'}
SUMMARY=$OUT/summary.md
echo "# MapHorizons test suite: MC $MC, $(date '+%F %T')" > "$SUMMARY"
[ -n "$NOTE" ] && { echo "" >> "$SUMMARY"; echo "_${NOTE}_" >> "$SUMMARY"; echo "$NOTE"; }
echo "" >> "$SUMMARY"; echo "| Loader | Case | Result | Detail |" >> "$SUMMARY"; echo "|---|---|---|---|" >> "$SUMMARY"
FAILS=0
result() { echo "| $1 | $2 | $3 | $4 |" >> "$SUMMARY"; echo "[$1] $2: $3 - $4"; if [ "$3" = FAIL ]; then FAILS=$((FAILS + 1)); fi; }
jarfor() { echo "${1//\{loader\}/$2}"; }
has() { [[ ,$CASES, == *,$1,* ]]; }

# This run's client processes, by process tree only (no path matching, so a tail/viewer/shell on the game
# dir is never touched): our setsid session (xvfb-run, Xvfb, Gradle wrapper); each java whose parent is in that session
# (the single-use Gradle daemon this run's wrapper forked, which starts its own session); and the java processes in
# that daemon's session (the Minecraft JVM). Long-lived daemons other builds use have no parent in our session.
CUR_SID=""; CUR_DAEMONS=""
sidof() { ps -o sid= -p "$1" 2>/dev/null | tr -d ' '; }
# javadaemons: session-leading java processes whose parent is in our session (this run's single-use Gradle daemons).
javadaemons() {
  local p pid ppid
  for p in /proc/[0-9]*; do
    pid=${p#/proc/}; [ "$(cat "$p/comm" 2>/dev/null)" = java ] || continue
    ppid=$(awk '{print $4}' "$p/stat" 2>/dev/null) || continue
    [ "$(sidof "$pid")" = "$pid" ] && [ "$(sidof "$ppid")" = "$CUR_SID" ] && echo "$pid"
  done
}
trackclient() { [ -n "$CUR_SID" ] && CUR_DAEMONS=$(printf '%s\n' $CUR_DAEMONS $(javadaemons) | sort -u); }
killclient() {
  [ -n "$CUR_SID" ] || return 0
  local sig d p
  trackclient
  for sig in TERM KILL; do
    pkill -$sig -s "$CUR_SID" 2>/dev/null
    for d in $CUR_DAEMONS; do   # the daemon and the Minecraft JVM it started share the daemon's session
      for p in /proc/[0-9]*; do
        [ "$(cat "$p/comm" 2>/dev/null)" = java ] && [ "$(sidof "${p#/proc/}")" = "$d" ] && kill -$sig "${p#/proc/}" 2>/dev/null
      done
    done
    [ $sig = TERM ] && sleep 5
  done
  CUR_SID=""; CUR_DAEMONS=""
}
trap 'killclient; exit 130' INT TERM
trap 'killclient' EXIT

# launch <loader> <jar> <statedir|-> <script> <outdir> <timeoutSec>: one scripted headless client run.
launch() {
  local ld=$1 jar=$2 st=$3 sc=$4 dir=$5 to=$6 game=$OUT/work/$1/game
  if [ "$st" != - ]; then rm -rf "$game"; mkdir -p "$game"; cp -a "$st"/. "$game"/; fi
  mkdir -p "$game/mods" "$dir"; rm -rf "$game"/{logs,screenshots,crash-reports} "$game"/mods/*.jar
  # Production jars go in mods/: NeoForge loads them as is, Fabric Loader remaps them (and their nested jars) at startup.
  for g in $(prop deps); do cp "$DEPSROOT/$ld"/$g "$game/mods/"; done; cp "$jar" "$game/mods/"
  cp "$HERE/scripts/$sc" "$game/devscript.txt"
  # NeoForge 26.x: its early loading window can't start under Xvfb (versions file: neo_early_window=false).
  if [ "$ld" = neoforge ] && [ "$(prop neo_early_window)" = false ]; then
    mkdir -p "$game/config"
    grep -q '^earlyWindowControl' "$game/config/fml.toml" 2>/dev/null \
      && sed -i 's/^earlyWindowControl.*/earlyWindowControl = false/' "$game/config/fml.toml" \
      || echo 'earlyWindowControl = false' >> "$game/config/fml.toml"
  fi
  # Silent: no sound device in Xvfb, and nothing should reach the desktop's audio server.
  grep -q '^soundCategory_master:' "$game/options.txt" 2>/dev/null && sed -i 's/^soundCategory_master:.*/soundCategory_master:0.0/' "$game/options.txt" \
    || echo 'soundCategory_master:0.0' >> "$game/options.txt"
  setsid env -u WAYLAND_DISPLAY -u PULSE_SERVER xvfb-run -a -s "-screen 0 1600x900x24" "$REPO/gradlew" --no-daemon \
    --no-configuration-cache -p "$HERE/runner" -Pmc="$MC" -Ploader="$ld" -PdepsDir="$DEPSROOT/$ld" \
    -PgameDir="$game" ":$ld:runClient" > "$dir/gradle.log" 2>&1 < /dev/null &
  CUR_SID=$!
  local end=$((SECONDS + to))
  while [ $SECONDS -lt $end ] && kill -0 "$CUR_SID" 2>/dev/null; do
    trackclient
    grep -q 'TESTDRIVER quit' "$game/logs/latest.log" 2>/dev/null && { sleep 20; break; }
    grep -qE 'Incompatible mods found|Mod resolution failed|Exception in thread "main"' "$dir/gradle.log" && { echo "client failed to start" >> "$dir/gradle.log"; break; }
    sleep 3
  done
  [ $SECONDS -ge $end ] && echo "timeout after ${to}s" >> "$dir/gradle.log"
  killclient
  cp "$game/logs/latest.log" "$dir/latest.log" 2>/dev/null
  cp -r "$game/screenshots" "$dir/" 2>/dev/null; cp -r "$game/crash-reports" "$dir/" 2>/dev/null
  true
}
crashed() { grep -qE "has crashed|Unreported exception thrown|FATAL" "$1/latest.log" 2>/dev/null || [ -d "$1/crash-reports" ]; }
drivererr() { grep -cE 'TESTDRIVER (error|unknown command)' "$1/latest.log" 2>/dev/null || true; }
quitok() { grep -q 'TESTDRIVER quit' "$1/latest.log" 2>/dev/null && ! crashed "$1" && [ "$(drivererr "$1")" = 0 ]; }

# setkey <file> <sed-expr> <grep-check>: edit a config and verify the edit took.
setkey() { sed -i -E "$2" "$1" && grep -qE "$3" "$1"; }

# world <loader> <jar>: cached test world with Distant Horizons data for both dimensions, in $WORLD. Runs in this shell
# (not a subshell) so the INT/TERM trap can stop its clients.
world() {
  local ld=$1 jar=$2 w=$CACHE/$MC-$1 game=$OUT/work/$1/game lk tmp
  mkdir -p "$CACHE"; exec {lk}>"$CACHE/$MC-$ld.lock"; flock "$lk"   # one world build per MC version and loader at a time
  if [ $FRESH = 1 ] || [ ! -f "$w/.complete" ]; then
    rm -rf "$game"; mkdir -p "$game"
    printf 'onboardAccessibility:false\nrenderDistance:2\nsimulationDistance:5\nmaxFps:60\npauseOnLostFocus:false\ntutorialStep:none\njoinedFirstServer:true\nskipMultiplayerWarning:true\nnarrator:0\nsoundCategory_master:0.0\n' > "$game/options.txt"
    launch "$ld" "$jar" - init.txt "$OUT/$ld/world-init" 600
    quitok "$OUT/$ld/world-init" || { echo "world init run failed" >&2; exec {lk}>&-; return 1; }
    local dh=$game/config/DistantHorizons.toml mh=$game/config/maphorizons-client.toml
    setkey "$dh" 's/(generationMaxChunkRadius = ).*/\132/' 'generationMaxChunkRadius = 32$' \
      && setkey "$dh" 's/(enableAutoUpdater = ).*/\1false/' 'enableAutoUpdater = false$' \
      && setkey "$mh" 's/(debugLogging = ).*/\1true/' 'debugLogging = true$' || { echo "config edit failed" >&2; exec {lk}>&-; return 1; }
    launch "$ld" "$jar" - pregen.txt "$OUT/$ld/world-pregen" 900
    quitok "$OUT/$ld/world-pregen" || { echo "pregen run failed, world not cached" >&2; exec {lk}>&-; return 1; }
    setkey "$dh" 's/(generationMaxChunkRadius = ).*/\11/' 'generationMaxChunkRadius = 1$' || { exec {lk}>&-; return 1; }  # no new DH generation in tests
    tmp=$(mktemp -d "$w.tmp.XXXX"); cp -a "$game"/. "$tmp"/
    rm -rf "$tmp"/{logs,screenshots,crash-reports,devscript.txt,mods} "$tmp"/saves/mhtest/session.lock
    date > "$tmp/.complete"; rm -rf "$w"; mv "$tmp" "$w"
  fi
  exec {lk}>&-
  WORLD=$w
}

normlog() { # normalised WARN/ERROR lines of a latest.log (no timestamps or numbers)
  grep -E '/(WARN|ERROR)\]' "$1" 2>/dev/null | grep -viE "$NOISE" | sed -E 's/^\[[^]]*\] //; s/[0-9]+/#/g' | sort -u
}
mhlines() { grep -E 'MapHorizons: (attached|detached|index built)' "$1" | sed -E 's/^\[[^]]*\] \[[^]]*\] //' | sort; }
# within <ImgDiff line>: >8/255 pixel share and mean difference both inside the tolerances.
within() {
  python3 -c 'import re,sys; m=re.search(r"(\d+)x(\d+) px.*>8=(\d+).*mean=([\d.]+)",sys.argv[1]); sys.exit(0 if m and int(m.group(3))*100<=float(sys.argv[2])*int(m.group(1))*int(m.group(2)) and float(m.group(4))<=float(sys.argv[3]) else 1)' "$1" "$PIX_TOLERANCE" "$MEAN_LIMIT"
}
imgdiff() { java "$HERE/ImgDiff.java" "$@" 2>&1; }
# hasguard <jar>: true if the jar carries the 1.3.1 colorBuffer guard.
hasguard() { python3 -c 'import sys,zipfile; z=zipfile.ZipFile(sys.argv[1]); sys.exit(0 if any(b"nullSafeColorBuffer" in z.read(n) for n in z.namelist() if n.endswith("LeafTextureMixin.class")) else 1)' "$1"; }
# defjar <loader>: this checkout's built jar: maphorizons-<loader>-<mc>-<ver>.jar, else the older maphorizons-<loader>-<ver>.jar.
defjar() {
  local f
  for f in "$REPO/$1/build/libs/maphorizons-$1-$MC-$MOD_VERSION.jar" "$REPO/$1/build/libs/maphorizons-$1-$MOD_VERSION.jar"; do
    [ -f "$f" ] && { echo "$f"; return 0; }
  done
  return 1
}

for LD in $LOADERS; do
  DEPS=$DEPSROOT/$LD
  [ -d "$DEPS" ] && ls "$DEPS"/*.jar >/dev/null 2>&1 || { result "$LD" deps FAIL "missing $DEPS (tools/test/fetch-deps.py $MC $LD)"; continue; }
  dupe=""; for g in $(prop deps); do [ "$(ls "$DEPS"/$g 2>/dev/null | wc -l)" = 1 ] || dupe="$dupe $g"; done
  [ -z "$dupe" ] || { result "$LD" deps FAIL "need exactly one jar per pattern in $DEPS:$dupe"; continue; }
  BJAR=$( [ -n "$BASE" ] && jarfor "$BASE" "$LD" )
  mkdir -p "$OUT/$LD"

  if has build; then
    t=$SECONDS
    (cd "$REPO" && ./gradlew --no-configuration-cache ":$LD:build") > "$OUT/$LD/build.log" 2>&1; rc=$?
    CJAR=$( [ -n "$JAR" ] && jarfor "$JAR" "$LD" || defjar "$LD" )
    if [ $rc = 0 ] && [ -f "$CJAR" ]; then result "$LD" build PASS "$(basename "$CJAR") sha256 $(sha256sum "$CJAR" | cut -c1-16)… ($((SECONDS - t))s)"
    else result "$LD" build FAIL "see $LD/build.log"; fi
    if listing=$("$JAR_TOOL" tf "$CJAR" 2>/dev/null); then
      grep -qi testdriver <<< "$listing" && result "$LD" jar-clean FAIL "test driver classes inside $(basename "$CJAR")" \
        || result "$LD" jar-clean PASS "no test driver classes in the mod jar"
    else result "$LD" jar-clean FAIL "could not list ${CJAR:-the jar}"; fi
  fi
  CJAR=$( [ -n "$JAR" ] && jarfor "$JAR" "$LD" || defjar "$LD" )
  if has selfcheck; then
    (cd "$REPO" && ./gradlew --no-configuration-cache :common:selfCheck) > "$OUT/$LD/selfcheck.log" 2>&1
    grep -q 'self-check passed' "$OUT/$LD/selfcheck.log" && result "$LD" selfcheck PASS "MapHorizons self-check passed" \
      || result "$LD" selfcheck FAIL "see $LD/selfcheck.log"
  fi
  if ! has ab && ! has repro && ! has smoke; then continue; fi
  [ -n "$CJAR" ] && [ -f "$CJAR" ] || { result "$LD" runs FAIL "no jar under test (${CJAR:-none found}); build first or pass --jar"; continue; }
  world "$LD" "$CJAR" || { result "$LD" world FAIL "world setup failed, see $LD/world-*"; continue; }

  if has ab; then
    if [ -z "$BJAR" ] || [ ! -f "$BJAR" ]; then result "$LD" ab FAIL "ab requested but no --baseline jar (${BJAR:-none})"
    else
      A=$OUT/$LD/ab/baseline; B=$OUT/$LD/ab/candidate; D=$OUT/$LD/ab; mkdir -p "$D/diff"
      launch "$LD" "$BJAR" "$WORLD" ab.txt "$A" 700
      launch "$LD" "$CJAR" "$WORLD" ab.txt "$B" 700
      : > "$D/pixels.txt"; bad=0; n=0
      # Nether minimap: Xaero's auto cave mode can settle on a different layer between identical runs (surface roof
      # vs cave). If both runs logged a numeric layer and they differ, the shot is retaken once in both; only if the
      # layers still differ is it info only. A missing or non-numeric layer ("none") means a strict comparison.
      cav() { grep -h "TESTDRIVER shot ne_minimap " "$1/latest.log" 2>/dev/null | grep -oE 'minimapCaving=[^ ]+' | tail -1 | cut -d= -f2; }
      isnum() { [[ $1 =~ ^-?[0-9]+$ ]]; }
      layersdiffer() { isnum "$1" && isnum "$2" && [ "$1" != "$2" ]; }
      NEA=$A/screenshots/ne_minimap.png; NEB=$B/screenshots/ne_minimap.png; neinfo=""
      cava=$(cav "$A"); cavb=$(cav "$B")
      if layersdiffer "$cava" "$cavb"; then
        echo "Nether minimap layers differ (baseline $cava, candidate $cavb): retaking once" >> "$D/pixels.txt"
        launch "$LD" "$BJAR" "$WORLD" ne_minimap.txt "$D/retry/baseline" 400
        launch "$LD" "$CJAR" "$WORLD" ne_minimap.txt "$D/retry/candidate" 400
        cava=$(cav "$D/retry/baseline"); cavb=$(cav "$D/retry/candidate")
        NEA=$D/retry/baseline/screenshots/ne_minimap.png; NEB=$D/retry/candidate/screenshots/ne_minimap.png
        layersdiffer "$cava" "$cavb" && neinfo=" [info only: minimap cave layer baseline $cava vs candidate $cavb, also on retry]"
      fi
      for f in $(ls "$A/screenshots" 2>/dev/null); do
        crop=""; [[ $f == *minimap* ]] && crop=$MINIMAP_CROP
        fa=$A/screenshots/$f; fb=$B/screenshots/$f; [ "$f" = ne_minimap.png ] && { fa=$NEA; fb=$NEB; }
        line=$(imgdiff "$fa" "$fb" "$D/diff/$f" $crop)
        info=""; [[ $f == ne_minimap* ]] && info=$neinfo
        echo "$line${crop:+ (minimap crop $crop)}$info" >> "$D/pixels.txt"; n=$((n + 1))
        [ -n "$info" ] && continue
        within "$line" || bad=$((bad + 1))
      done
      quitok "$A" && quitok "$B" && [ $n -ge 8 ] && [ $bad = 0 ] \
        && result "$LD" ab-pixels PASS "$n screenshots within ${PIX_TOLERANCE}% / mean ${MEAN_LIMIT}${neinfo:+; Nether minimap info only (different cave layers)} (see $LD/ab/pixels.txt)" \
        || result "$LD" ab-pixels FAIL "$n screenshots, $bad over tolerance, or a run crashed/had driver errors (see $LD/ab/pixels.txt)"
      { echo "## MapHorizons attach/index/detach lines (baseline | candidate)"; diff <(mhlines "$A/latest.log") <(mhlines "$B/latest.log") && echo "identical";
        echo; echo "## Counters"; grep -h 'TESTDRIVER stats' "$A/latest.log" | sed 's/^.*stats/baseline  /'; grep -h 'TESTDRIVER stats' "$B/latest.log" | sed 's/^.*stats/candidate /';
        echo; echo "## WARN/ERROR lines only in the candidate"; comm -13 <(normlog "$A/latest.log") <(normlog "$B/latest.log");
        echo; echo "## WARN/ERROR lines only in the baseline"; comm -23 <(normlog "$A/latest.log") <(normlog "$B/latest.log"); } > "$D/logcompare.txt"
      newerr=$(comm -13 <(normlog "$A/latest.log") <(normlog "$B/latest.log") | wc -l)
      diff -q <(mhlines "$A/latest.log") <(mhlines "$B/latest.log") >/dev/null && [ "$newerr" = 0 ] \
        && result "$LD" ab-logs PASS "same MapHorizons index lines, no new WARN/ERROR (see $LD/ab/logcompare.txt)" \
        || result "$LD" ab-logs FAIL "$newerr new WARN/ERROR or index lines differ (see $LD/ab/logcompare.txt)"
    fi
  fi

  if has repro; then
    R=$OUT/$LD/repro; mkdir -p "$R/diff"; : > "$R/pixels.txt"
    if [ -n "$BJAR" ] && [ -f "$BJAR" ]; then
      expect=$EXPECT_CRASH; [ "$expect" = auto ] && { hasguard "$BJAR" && expect=no || expect=yes; }
      launch "$LD" "$BJAR" "$WORLD" repro.txt "$R/baseline" 400
      if grep -q '"this.colorBuffer" is null' "$R/baseline/latest.log" 2>/dev/null; then
        [ $expect = no ] && result "$LD" repro-baseline INFO "baseline crashed with the colorBuffer NPE" \
          || result "$LD" repro-baseline PASS "baseline (no guard) crashed with the colorBuffer NPE: the trigger still reaches the bug"
      else
        [ $expect = yes ] && result "$LD" repro-baseline FAIL "baseline has no guard but did not crash: the trigger no longer reaches the bug" \
          || result "$LD" repro-baseline INFO "baseline did not crash (it has the guard)"
      fi
    fi
    C=$R/candidate; launch "$LD" "$CJAR" "$WORLD" repro.txt "$C" 400
    armed_hl=$(grep -c 'TESTDRIVER armed tile .*highlight-only.*colorBuffer=false format=-1 toUpload=true' "$C/latest.log" 2>/dev/null || true)
    armed_ex=$(grep -c 'TESTDRIVER armed tile .*(explored.*colorBuffer=false format=-1 toUpload=true' "$C/latest.log" 2>/dev/null || true)
    uploaded=$(grep -c 'TESTDRIVER all armed tiles uploaded, no crash' "$C/latest.log" 2>/dev/null || true)
    hl=$(imgdiff "$C/screenshots/repro_before_z2.png" "$C/screenshots/repro_highlight_after_z2.png" "$R/diff/before_after_highlight_z2.png")
    echo "highlight-only phase: $hl" >> "$R/pixels.txt"
    for z in z2 z8; do echo "explored phase: $(imgdiff "$C/screenshots/repro_before_$z.png" "$C/screenshots/repro_after_$z.png" "$R/diff/before_after_$z.png")" >> "$R/pixels.txt"; done
    if quitok "$C" && [ "$armed_hl" -ge 1 ] && [ "$armed_ex" -ge 1 ] && [ "$uploaded" -ge 2 ] && within "$hl"; then
      result "$LD" repro PASS "$armed_hl highlight-only + $armed_ex explored tiles armed, all uploaded, no crash; highlight-only tiles unchanged (see $LD/repro/diff)"
    else result "$LD" repro FAIL "armed=$armed_hl+$armed_ex uploaded-phases=$uploaded, crash/driver error, or highlight-only tiles changed; see $LD/repro/"; fi
  fi

  if has smoke; then
    S=$OUT/$LD/smoke; launch "$LD" "$CJAR" "$WORLD" smoke.txt "$S" 700
    painted=$(grep -h 'TESTDRIVER stats \[ne-smoke\]' "$S/latest.log" | grep -oE 'regions computed=[0-9]+' | grep -oE '[0-9]+' | tail -1)
    mherr=$(grep -E '/ERROR\]' "$S/latest.log" | grep -viE "$NOISE" | grep -ciE 'maphorizons|xaero' || true)
    mhwarn=$(grep -cE 'WARN\].*MapHorizons:' "$S/latest.log" || true)
    if quitok "$S" && [ "$mherr" = 0 ] && [ "$mhwarn" = 0 ] && [ "${painted:-0}" -gt 0 ]; then
      result "$LD" smoke PASS "Overworld + Nether moves, no crash, no MapHorizons warnings or MapHorizons/Xaero errors, regions computed=$painted"
    else result "$LD" smoke FAIL "regions computed=${painted:-none}, ERROR lines=$mherr, MapHorizons WARN lines=$mhwarn, crash or driver error; see $LD/smoke/latest.log"; fi
  fi
done
echo "" >> "$SUMMARY"; [ $FAILS = 0 ] && echo "**Overall: PASS**" >> "$SUMMARY" || echo "**Overall: FAIL ($FAILS)**" >> "$SUMMARY"
echo "results: $OUT"; tail -1 "$SUMMARY"; [ $FAILS = 0 ]
