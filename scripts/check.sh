#!/usr/bin/env bash
# Type-checks the Kotlin/JS sources. Serialized with a lock directory so several people (or agents) working in the
# same tree never run Gradle at the same time.
#
# Usage: scripts/check.sh [path-filter]
#   path-filter  only print errors whose file path contains this text, e.g. "features/orders" (others are counted)
set -u
cd "$(dirname "$0")/.."
LOCK=".gradle-check.lock"
waited=0
until mkdir "$LOCK" 2>/dev/null; do
  # A lock older than 15 minutes belongs to a crashed run.
  if [ -n "$(find "$LOCK" -maxdepth 0 -mmin +15 2>/dev/null)" ]; then rmdir "$LOCK" 2>/dev/null; continue; fi
  if [ $waited -eq 0 ]; then echo "waiting for another check to finish..."; fi
  waited=1
  read -t 5 < /dev/zero 2>/dev/null || true
done
trap 'rmdir "$LOCK" 2>/dev/null' EXIT
export JAVA_HOME="C:/Program Files/Android/Android Studio/jbr"
out=$(./gradlew.bat compileKotlinJs --offline -q -Dorg.gradle.jvmargs="-Djavax.net.ssl.trustStoreType=Windows-ROOT" 2>&1)
errors=$(printf '%s\n' "$out" | grep -E "^e: " | sed -E 's#^e: file:///[^ ]*/src/jsMain/kotlin/com/wadii/#e: #')
total=$(printf '%s\n' "$errors" | grep -c "^e: " || true)
if [ -n "${1:-}" ]; then
  mine=$(printf '%s\n' "$errors" | grep -F "$1" || true)
  printf '%s\n' "$mine" | head -80
  echo "---- $(printf '%s\n' "$mine" | grep -c "^e: " || true) error(s) matching '$1', $total total"
else
  printf '%s\n' "$errors" | head -120
  echo "---- $total error(s)"
fi
if printf '%s\n' "$out" | grep -q "BUILD FAILED" && [ "$total" = "0" ]; then printf '%s\n' "$out" | tail -30; fi
