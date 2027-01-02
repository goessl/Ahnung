#!/bin/sh
# Use the local JDK for both NetBeans projects, also outside the IDE.
set -eu
cd "$(dirname "$0")"

if [ ! -f ../BetterSwing/build.xml ]; then
    echo "Clone https://github.com/goessl/BetterSwing.git into ../BetterSwing first." >&2
    exit 1
fi
if [ -z "${JAVA_HOME:-}" ] && command -v javac >/dev/null 2>&1; then
    compiler=$(readlink -f "$(command -v javac)")
    JAVA_HOME=${compiler%/bin/javac}
fi
if [ -z "${JAVA_HOME:-}" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
    echo "Install a JDK or set JAVA_HOME to its directory." >&2
    exit 1
fi
export JAVA_HOME
if [ "$#" -eq 0 ]; then
    set -- fatjar
fi
if command -v ant >/dev/null 2>&1; then
    exec ant -Dplatform.home="$JAVA_HOME" "$@"
fi

# Eclipse also ships a complete Ant distribution.
for dir in "${ANT_HOME:-}" /opt/eclipse/plugins/org.apache.ant_*; do
    if [ -n "$dir" ] && [ -f "$dir/lib/ant.jar" ]; then
        exec "$JAVA_HOME/bin/java" -cp "$dir/lib/*" org.apache.tools.ant.Main -Dplatform.home="$JAVA_HOME" "$@"
    fi
done
echo "Install Apache Ant or set ANT_HOME to its directory." >&2
exit 1
