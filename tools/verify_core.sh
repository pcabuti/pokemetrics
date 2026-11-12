#!/bin/bash
# Compila el núcleo de Pokemetrics (data/ y model/, Kotlin puro) y sus pruebas
# con el Kotlin, kotlinx.serialization y JUnit que trae la instalación de
# Gradle del entorno de Claude (allí no se puede bajar nada de Maven), y las
# pasa. La interfaz (Compose) solo la compila el robot de GitHub.
#   uso: tools/verify_core.sh
set -e
L=${GRADLE_LIB:-/opt/gradle-8.14.3/lib}
APP="$(cd "$(dirname "$0")/.." && pwd)/app"
OUT=${TMPDIR:-/tmp}/pokemetrics-verify
rm -rf "$OUT" && mkdir -p "$OUT/main" "$OUT/test"
KV=$(ls "$L" | sed -n 's/^kotlin-compiler-embeddable-\(.*\)\.jar$/\1/p')
KC="$L/kotlin-compiler-embeddable-$KV.jar:$L/kotlin-stdlib-$KV.jar:$L/kotlin-script-runtime-$KV.jar:$L/kotlin-reflect-$KV.jar:$L/kotlin-daemon-embeddable-$KV.jar:$(ls $L/trove4j-*.jar):$(ls $L/annotations-*.jar | head -1):$(ls $L/kotlinx-coroutines-core-jvm-*.jar)"
LIBS="$L/kotlin-stdlib-$KV.jar:$(ls $L/kotlinx-serialization-core-jvm-*.jar):$(ls $L/kotlinx-serialization-json-jvm-*.jar)"
JUNIT="$(ls $L/junit-4*.jar):$(ls $L/hamcrest-core-*.jar)"
kc() {
  java -Xmx2g -cp "$KC" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 "$@" >"$OUT/log.txt" 2>&1 || true
  grep -v "JAVA_TOOL_OPTIONS\|unable to find kotlin-stdlib" "$OUT/log.txt" | head -40
  if grep -q "error:" "$OUT/log.txt"; then echo "FALLA LA COMPILACIÓN"; exit 1; fi
}
kc -cp "$LIBS" -d "$OUT/main" "$APP"/src/main/java/com/pokemetrics/app/data/*.kt "$APP"/src/main/java/com/pokemetrics/app/model/*.kt
kc -cp "$LIBS:$OUT/main:$JUNIT" -d "$OUT/test" "$APP"/src/test/java/com/pokemetrics/app/model/*.kt
# Todas las clases de prueba (puede haber más de una por fichero).
TESTS=$(grep -ho '^class [A-Za-z]*Test\b' "$APP"/src/test/java/com/pokemetrics/app/model/*.kt | sed 's/^class /com.pokemetrics.app.model./')
java -Dpokedex.json="$APP/src/main/assets/pokedex.json" -cp "$LIBS:$OUT/main:$OUT/test:$JUNIT" \
  org.junit.runner.JUnitCore $TESTS 2>&1 | grep -v JAVA_TOOL
