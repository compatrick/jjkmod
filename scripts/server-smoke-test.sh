#!/usr/bin/env bash
# Phase 10 release check: install a real NeoForge dedicated server with the official installer, add the built
# jjkmod jar (and nothing else), boot a fresh world, run a mod admin command from the console, and stop cleanly.
# Fails if the server doesn't start, the mod doesn't load, or the log shows errors from the mod.
# Usage (from the repo root, after ./gradlew build): scripts/server-smoke-test.sh
set -euo pipefail

NEO=$(grep '^neo_version=' gradle.properties | cut -d= -f2 | tr -d '\r')
JAR=$(ls build/libs/jjkmod-*.jar | grep -v sources | head -n 1)
DIR=build/server-smoke
rm -rf "$DIR"
mkdir -p "$DIR/mods"
echo "NeoForge $NEO, mod jar $JAR"

curl -fsSL -o "$DIR/installer.jar" \
  "https://maven.neoforged.net/releases/net/neoforged/neoforge/$NEO/neoforge-$NEO-installer.jar"
(cd "$DIR" && java -jar installer.jar --installServer . > install.log 2>&1) || { tail -50 "$DIR/install.log"; exit 1; }
cp "$JAR" "$DIR/mods/"

cd "$DIR"
echo "eula=true" > eula.txt
printf 'online-mode=false\nspawn-protection=0\nlevel-type=minecraft\\:flat\nmax-tick-time=-1\n' > server.properties
echo "-Xmx2G" > user_jvm_args.txt
chmod +x run.sh
touch console.txt

# The server reads console commands from a file we append to.
( tail -f console.txt | ./run.sh nogui > server.log 2>&1 ) &
SERVER=$!

started=0
for _ in $(seq 1 420); do
  if grep -q 'Done (' server.log 2>/dev/null; then started=1; break; fi
  if ! kill -0 "$SERVER" 2>/dev/null; then break; fi
  sleep 1
done
if [ "$started" != 1 ]; then
  echo "Server did not start:"
  tail -120 server.log
  exit 1
fi
echo "Server started."

# A mod admin command from the console: proves the mod loaded and its commands work on a dedicated server.
echo "jujutsu purple millis_per_tick 10" >> console.txt
for _ in $(seq 1 30); do
  if grep -q '\[AUDIT\]' server.log; then break; fi
  sleep 1
done
echo "stop" >> console.txt

for _ in $(seq 1 120); do
  if ! kill -0 "$SERVER" 2>/dev/null; then break; fi
  sleep 1
done
pkill -f "tail -f console.txt" || true

fail=0
if ! grep -q '\[AUDIT\]' server.log; then echo "The mod's console command didn't run (mod not loaded?)"; fail=1; fi
if ! grep -q 'jjkmod_server.json\|jjkmod' server.log; then echo "No sign of the mod in the log"; fail=1; fi
# Errors attributed to the mod (stack frames or log lines) fail the check.
if grep -E '(ERROR|Exception)' server.log | grep -qi 'jjkmod'; then
  echo "Errors from the mod:"
  grep -n -E '(ERROR|Exception)' server.log | grep -i 'jjkmod' | head -40
  fail=1
fi
if grep -q 'Stopping server' server.log; then echo "Server stopped cleanly."; else echo "Server did not stop cleanly"; fail=1; fi
if [ "$fail" != 0 ]; then
  tail -150 server.log
  exit 1
fi
echo "Dedicated server smoke test passed."
