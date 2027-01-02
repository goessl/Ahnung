#!/bin/sh
set -eu
# Resolve a database path before changing to the directory containing schemas/.
case "${1:-}" in
    ""|/*) ;;
    *) set -- "$PWD/$1" ;;
esac
cd "$(dirname "$0")"
if [ ! -f dist/Ahnung-all.jar ]; then
    ./build.sh
fi
cd dist
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar Ahnung-all.jar "$@"
