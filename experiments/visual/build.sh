#!/usr/bin/env bash
set -euo pipefail
root=$(git rev-parse --show-toplevel)
cd "$root"
out=$root/build/rc21/visual/project
main=$out/src/main
mkdir -p "$main/java" "$main/jniLibs/x86_64"
cp experiments/visual/{Native.kt,ProbeActivity.kt} "$main/java/"
src=app/src/main/java/dev/folio/notes
cp "$src/core/model/MarkdownModels.kt" "$src/core/contracts/MarkdownEngine.kt" "$src/feature/editor/domain/DefaultMarkdownEngine.kt" "$main/java/"
cp build/rc21/editor/target/x86_64-linux-android/release/libfolio_editor_probe.so "$main/jniLibs/x86_64/"
cp experiments/visual/AndroidManifest.xml "$main/"
cp experiments/visual/build.gradle.kts "$out/"
cp gradle.properties "$out/"
mkdir -p "$out/gradle"
cp gradle/{libs.versions.toml,verification-metadata.xml} "$out/gradle/"
cat > "$out/settings.gradle.kts" <<'SETTINGS'
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "FolioVisualBenchmark"
SETTINGS
./gradlew -p "$out" --offline --max-workers=2 assembleRelease
