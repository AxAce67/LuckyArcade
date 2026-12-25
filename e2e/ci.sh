#!/usr/bin/env bash
# Runs every bot test on a fresh Paper server, as CI does:
#
#   ./gradlew build && e2e/ci.sh /path/to/BallastEconomy-Paper.jar
#   SERVER_VERSION=26.1.2 BOT_VERSION=26.1 e2e/ci.sh ...      another Paper; "purpur-26.3" for Purpur
#   SERVER_VERSION=26.4 E2E_TESTS= e2e/ci.sh ...               no bots: start, check the log, stop
#
# Downloads the server, Vault and PlaceholderAPI (checksums verified) into run/e2e/<version>/, starts it with Lucky
# Arcade, Ballast Economy (the bots give themselves money with `ballast set`) and the test settings (English), and
# English), runs each test, and fails if one does or if the server log shows an error.
# Requires: java 21+, node 20+, curl, python3.
set -uo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
ECONOMY_JAR="${1:?usage: e2e/ci.sh /path/to/BallastEconomy-Paper.jar}"
[ -f "$ECONOMY_JAR" ] || { echo "no such file: $ECONOMY_JAR"; exit 2; }
ECONOMY_JAR="$(cd "$(dirname "$ECONOMY_JAR")" && pwd)/$(basename "$ECONOMY_JAR")" # the script changes folder below
PLUGIN_JAR="$(ls -t "$ROOT"/paper/build/libs/LuckyArcade-*.jar 2>/dev/null | head -1)"
[ -n "$PLUGIN_JAR" ] || { echo "Build first: ./gradlew build"; exit 2; }
SERVER_VERSION="${SERVER_VERSION:-1.21.1}"
DIR="$ROOT/run/e2e/$SERVER_VERSION"
UA="LuckyArcade-e2e"
JAVA="${JAVA:-java}"
export PORT="${PORT:-25670}" # another one for each server running at the same time
# E2E_TESTS="arcade retro" runs only those; E2E_TESTS= (empty) none.
read -ra TESTS <<<"${E2E_TESTS-arcade machines retro}"

sha() { # sha <bits> <file>
  if command -v "sha${1}sum" >/dev/null; then "sha${1}sum" "$2" | cut -d' ' -f1; else shasum -a "$1" "$2" | cut -d' ' -f1; fi
}
fetch() { # fetch <url> <target> <bits> <sum>
  [ -f "$2" ] && return 0
  curl -fsSL -A "$UA" -o "$2.part" "$1" || { echo "download failed: $1"; exit 1; }
  [ "$(sha "$3" "$2.part")" = "$4" ] || { echo "checksum mismatch: $1"; rm -f "$2.part"; exit 1; }
  mv "$2.part" "$2"
}
wait_for() { # wait_for <pattern> <seconds>
  local i
  for ((i = 0; i < $2; i++)); do
    grep -qE "$1" "$DIR/console.log" 2>/dev/null && return 0
    sleep 1
  done
  return 1
}

mkdir -p "$DIR/plugins"
cd "$DIR" || exit 1

if [[ "$SERVER_VERSION" == purpur-* ]]; then
  v="${SERVER_VERSION#purpur-}"
  meta="$(curl -fsSL -A "$UA" "https://api.purpurmc.org/v2/purpur/$v/latest")" || { echo "unknown Purpur $v"; exit 1; }
  build="$(python3 -c 'import json,sys;print(json.load(sys.stdin)["build"])' <<<"$meta")"
  sum="$(python3 -c 'import json,sys;print(json.load(sys.stdin)["md5"])' <<<"$meta")"
  if [ ! -f paper.jar ]; then
    curl -fsSL -A "$UA" -o paper.jar.part "https://api.purpurmc.org/v2/purpur/$v/$build/download" || exit 1
    actual="$(if command -v md5sum >/dev/null; then md5sum paper.jar.part | cut -d' ' -f1; else md5 -q paper.jar.part; fi)"
    [ "$actual" = "$sum" ] || { echo "checksum mismatch: Purpur $v"; exit 1; }
    mv paper.jar.part paper.jar
  fi
else
  meta="$(curl -fsSL -A "$UA" "https://fill.papermc.io/v3/projects/paper/versions/$SERVER_VERSION/builds/latest")" || {
    echo "unknown Paper $SERVER_VERSION"; exit 1; }
  fetch "$(python3 -c 'import json,sys;print(json.load(sys.stdin)["downloads"]["server:default"]["url"])' <<<"$meta")" paper.jar 256 \
    "$(python3 -c 'import json,sys;print(json.load(sys.stdin)["downloads"]["server:default"]["checksums"]["sha256"])' <<<"$meta")"
fi
fetch https://github.com/MilkBowl/Vault/releases/download/1.7.3/Vault.jar plugins/Vault.jar 256 \
  a6b5ed97f43a5cf5bbaf00a7c8cd23c5afc9bd003f849875af8b36e6cf77d01d
fetch https://cdn.modrinth.com/data/lKEzGugV/versions/pIvQcXW8/PlaceholderAPI-2.12.3.jar plugins/PlaceholderAPI.jar 512 \
  f048d55b633fd816c08e2e4472bd54a75fc4d13534682e6e7745408253d2f393706efdc389d12ca2cf28d4dc035a9afdda3eed9ecde51c7e332831391d9b6479
cp "$PLUGIN_JAR" plugins/LuckyArcade.jar || exit 1
cp "$ECONOMY_JAR" plugins/BallastEconomy.jar || exit 1

echo "eula=true" >eula.txt
cat >server.properties <<PROPS
online-mode=false
server-port=$PORT
level-type=minecraft\\:flat
generate-structures=false
difficulty=peaceful
spawn-monsters=false
spawn-protection=0
view-distance=4
simulation-distance=4
PROPS

# The tests read English. Each server hands out its pack on a port of its own.
mkdir -p plugins/LuckyArcade
sed -E "s/^language: .*/language: en/; s/^  port: .*/  port: $((PORT - 10000))/" \
  "$ROOT/paper/src/main/resources/config.yml" >plugins/LuckyArcade/config.yml

# Console commands come from a file the tests append to.
: >cmds
rm -f in && mkfifo in
tail -n0 -f cmds >in &
TAIL_PID=$!
"$JAVA" -Xmx2G -jar paper.jar --nogui <in >console.log 2>&1 &
SERVER_PID=$!
stop() {
  echo stop >>"$DIR/cmds"
  for _ in $(seq 60); do kill -0 "$SERVER_PID" 2>/dev/null || break; sleep 1; done
  kill "$SERVER_PID" 2>/dev/null
  kill "$TAIL_PID" 2>/dev/null
}
trap stop EXIT
wait_for 'Done \(' 240 || { echo "server did not start"; tail -50 console.log; exit 1; }

cd "$ROOT/e2e" || exit 1
failed=()
LIMIT="$(command -v timeout >/dev/null && echo "timeout 600")"
for t in ${TESTS[@]+"${TESTS[@]}"}; do
  echo "::group::$t"
  if CMDS="$DIR/cmds" SERVER="$DIR" $LIMIT node "$t.mjs"; then
    echo "::endgroup::"
  else
    echo "::endgroup::"
    echo "::error::$t failed"
    failed+=("$t")
  fi
done

if grep -nE "Exception|SEVERE" "$DIR/console.log"; then
  echo "::error::errors in the server log"
  failed+=("server log")
fi
[ ${#failed[@]} -eq 0 ] && { echo "all ${#TESTS[@]} tests passed"; exit 0; }
echo "failed: ${failed[*]}"
exit 1
