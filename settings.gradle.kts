rootProject.name = "BirdAddon"

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
        maven("https://jitpack.io")
    }
}

// One subproject per supported Minecraft version. Each one builds the shared code in
// src/ with the versions from its own versions/<mc>/gradle.properties.
val minecraftVersions = listOf("26.3", "26.4.1")

for (mc in minecraftVersions) {
    include(mc)
    project(":$mc").projectDir = file("versions/$mc")
}
