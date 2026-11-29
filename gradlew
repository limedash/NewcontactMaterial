#!/bin/sh

# Gradle wrapper start script (POSIX).
APP_HOME=$(cd "$(dirname "$0")" && pwd)
CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"

if [ -n "$JAVA_HOME" ]; then
    JAVACMD="$JAVA_HOME/bin/java"
else
    JAVACMD=java
fi

if [ ! -f "$CLASSPATH" ]; then
    echo "Gradle wrapper jar missing: $CLASSPATH" >&2
    exit 1
fi

exec "$JAVACMD" $JAVA_OPTS -classpath "$CLASSPATH" \
    -Dorg.gradle.appname=gradlew \
    org.gradle.wrapper.GradleWrapperMain "$@"
