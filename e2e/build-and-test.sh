#!/usr/bin/env bash
# Type-checks, rebuilds the bundle, then runs the named test files (or everything when none are named).
set -u
cd "$(dirname "$0")/.."
bash scripts/check.sh | tail -15 | cut -c1-220
JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ./gradlew.bat jsBrowserDevelopmentWebpack --offline -q -Dorg.gradle.jvmargs="-Djavax.net.ssl.trustStoreType=Windows-ROOT" >/dev/null 2>&1 || { echo "webpack build failed"; exit 1; }
cd e2e
if [ $# -eq 0 ]; then node run-all.mjs; else node --test --test-concurrency=1 "$@"; fi
