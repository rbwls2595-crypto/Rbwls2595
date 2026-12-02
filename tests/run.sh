#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")/.."
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
javac -d "$TMP" app/src/main/java/com/vanta/geometry/Geometry.java tests/GeometryTest.java
java -cp "$TMP" GeometryTest

javac -d "$TMP" app/src/main/java/com/vanta/camera/ProGuide.java tests/ProGuideTest.java
java -cp "$TMP" ProGuideTest

javac -d "$TMP" app/src/main/java/com/vanta/camera/Composition.java tests/CompositionTest.java
java -cp "$TMP" CompositionTest

javac -d "$TMP" app/src/main/java/com/vanta/camera/SceneGeometry.java tests/SceneGeometryTest.java
java -cp "$TMP" com.vanta.camera.SceneGeometryTest

javac -d "$TMP" app/src/main/java/com/vanta/camera/AdaptiveVideo.java tests/AdaptiveVideoTest.java
java -cp "$TMP" com.vanta.camera.AdaptiveVideoTest
