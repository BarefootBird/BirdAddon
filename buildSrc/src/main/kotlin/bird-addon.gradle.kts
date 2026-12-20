import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Shared build logic for every Minecraft version subproject (versions/<mc>).
// The code lives in the root src/; a subproject's own src/ holds only the files
// that differ for that Minecraft version.

plugins {
    id("fabric-loom")
    kotlin("jvm")
    `maven-publish`
}

group = property("maven_group")!!
version = property("mod_version")!!

val minecraftVersion = property("minecraft_version") as String
val sharedSrc = rootProject.file("src")

sourceSets {
    main {
        java.srcDir(sharedSrc.resolve("main/java"))
        kotlin.srcDir(sharedSrc.resolve("main/kotlin"))
        resources.srcDir(sharedSrc.resolve("main/resources"))
    }
    test {
        kotlin.srcDir(sharedSrc.resolve("test/kotlin"))
    }
}

repositories {
    mavenCentral()
    google()
    maven("https://jitpack.io")
    maven("https://pkgs.dev.azure.com/djtheredstoner/DevAuth/_packaging/public/maven/v1")
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.layered {
        mappings(rootProject.file("mappings/identity.tiny"))
    })
    modImplementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    modImplementation("net.fabricmc:fabric-language-kotlin:${property("fabric_kotlin_version")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")

    modRuntimeOnly("me.djtheredstoner:DevAuth-fabric:${property("devauth_version")}")
    // Bundled inside the mod jar, since nothing else provides it at runtime
    include(modImplementation("com.github.stivais:Commodore:${property("commodore_version")}")!!)

    testImplementation("org.junit.jupiter:junit-jupiter-api:5.10.1")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.1")
}

loom {
    noIntermediateMappings()

    runConfigs.named("client") {
        isIdeConfigGenerated = true
        configName = "Minecraft Client $minecraftVersion"
    }

    runConfigs.named("server") {
        isIdeConfigGenerated = false
    }
}

afterEvaluate {
    loom.runs.named("client") {
        vmArg("-javaagent:${configurations.compileClasspath.get().find { it.name.contains("sponge-mixin") }}")
    }
}

tasks {
    test {
        useJUnitPlatform()
    }

    remapJar {
        // Every version's jar goes in the root build/libs, so they all end up in one place
        destinationDirectory.set(rootProject.layout.buildDirectory.dir("libs"))
        archiveFileName.set("${rootProject.name}-${version}-$minecraftVersion.jar")
    }

    remapSourcesJar {
        enabled = false
    }

    jar {
        from(rootProject.file("LICENSE.txt"), rootProject.file("THIRD_PARTY_LICENSES.txt"))
    }

    processResources {
        // Without these, changing a version wouldn't regenerate fabric.mod.json
        for (name in listOf("version", "loader_version", "fabric_api_version", "minecraft_version", "fabric_kotlin_version")) {
            inputs.property(name, project.property(name).toString())
        }
        filesMatching("fabric.mod.json") {
            expand(project.properties)
        }
    }

    compileKotlin {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_25
            freeCompilerArgs.add("-Xlambdas=class") //Commodore
        }
    }

    compileJava {
        sourceCompatibility = "25"
        targetCompatibility = "25"
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
    }
}

base {
    archivesName.set(property("archives_base_name") as String)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(26)
}

fabricApi {
    configureDataGeneration {
        client = true
    }
}
