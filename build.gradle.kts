// The mod itself is built by the subprojects in versions/<mc>, one per Minecraft version,
// using the shared logic in buildSrc/src/main/kotlin/bird-addon.gradle.kts.
//
//   ./gradlew build          builds every version
//   ./gradlew :26.3:build    builds only 26.3 (likewise :26.4.1:build)
//
// All jars end up in build/libs.

plugins {
    base
}
