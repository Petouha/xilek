#!/usr/bin/env bash
# Shows the real app in a window of the computer, with Robolectric: no emulator, no GitHub build.
# Run it again after a change: the new window replaces the old one.
# The data stays in preview-data: delete that folder to start again from the first screen.
# "scripts/preview.sh payments" opens a month apart, with made-up Revolut payments to sort.
set -euo pipefail
cd "$(dirname "$0")/.."
data=${XILEK_DATA:-$PWD/preview-data}
payments=()
if [ "${1:-}" = payments ]; then
    data=$data/payments
    payments=(-Dxilek.payments=yes)
fi
[ -f local.properties ] || export ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}

# Gradle works in a single process that stops soon after: this computer has little memory.
./gradlew :app:simulatorArguments --quiet --configuration-cache -Psimulator \
    -Pkotlin.compiler.execution.strategy=in-process \
    -Dorg.gradle.jvmargs="-Xmx1200m -XX:+UseSerialGC -Dfile.encoding=UTF-8" \
    -Dorg.gradle.daemon.idletimeout=60000 -Dorg.gradle.workers.max=4

pkill -f -- "-Dxilek.data=$data " || true
exec java -Xmx600m -XX:+UseSerialGC "-Dxilek.data=$data" "${payments[@]}" @app/build/simulator.args
