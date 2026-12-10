#!/usr/bin/env bash
# Собирает Lumen Visuals под все загрузчики и складывает jar в dist/:
#   Lumen_Visuals_Fabric_<ver>.jar, _Quilt_, _NeoForge_, _Forge_
# Версия берётся из gradle.properties (version=1.0B: A — альфа, B — бета, PR — пре-релиз, R — релиз).
set -euo pipefail
cd "$(dirname "$0")/.."

version=$(grep -E '^version=' gradle.properties | cut -d= -f2)
mkdir -p dist

./gradlew remapJar
./gradlew -p quilt remapJar
./gradlew -p neoforge jar
./gradlew -p forge jar

for f in \
	"build/libs/Lumen_Visuals_Fabric_${version}.jar" \
	"quilt/build/libs/Lumen_Visuals_Quilt_${version}.jar" \
	"neoforge/build/libs/Lumen_Visuals_NeoForge_${version}.jar" \
	"forge/build/libs/Lumen_Visuals_Forge_${version}.jar"; do
	cp "$f" dist/
	echo "dist/$(basename "$f")"
done
