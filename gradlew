#!/bin/sh
set -eu

project_dir=$(cd "$(dirname "$0")" && pwd -P)
java_command=java
if [ -n "${JAVA_HOME:-}" ]; then
    java_command="$JAVA_HOME/bin/java"
fi
exec "$java_command" -Dorg.gradle.appname=gradlew -classpath "$project_dir/gradle/wrapper/gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain "$@"
