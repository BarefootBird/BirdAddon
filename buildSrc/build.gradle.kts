import java.util.Properties

plugins {
    `kotlin-dsl`
}

repositories {
    mavenCentral()
    gradlePluginPortal()
    maven("https://maven.fabricmc.net/")
}

// Plugin versions live in the root gradle.properties, which buildSrc can't see on its own
val rootProps = Properties().apply {
    rootDir.resolve("../gradle.properties").reader().use { load(it) }
}

dependencies {
    implementation("net.fabricmc:fabric-loom:${rootProps["loom_version"]}")
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:${rootProps["kotlin_version"]}")
}
