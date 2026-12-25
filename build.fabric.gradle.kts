/*
 * In-Game Account Switcher is a third-party mod for Minecraft Java Edition that
 * allows you to change your logged in account in-game, without restarting it.
 *
 * Copyright (C) 2015-2022 The_Fireplace
 * Copyright (C) 2021-2026 VidTu
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>
 */

// This is the Fabric loader buildscript. It is processed by the
// Stonecutter multiple times, for each version. (compiled once)
// Based on Loom and LoomX, it processes the preparation/complation/building
// of the most of the mod that is not covered by the Stonecutter or Blossom.
// See "build.forge.gradle.kts" for Forge.
// See "build.neoforge.gradle.kts" for NeoForge 1.20.2+.
// See "build.neoforge-old.gradle.kts" for NeoForge 1.20.1.
// See "stonecutter.gradle.kts" for Stonecutter.
// See "settings.gradle.kts" for Gradle.

import com.google.gson.Gson
import com.google.gson.JsonElement
import net.fabricmc.loom.task.RunGameTask

// Plugins.
plugins {
    id("java")
    alias(libs.plugins.blossom)
    id("dev.kikugie.loom-back-compat")
}

// Extract versions.
val mc = sc.current
val mcv = mc.version // Literal version. (toString)
val mcp = mc.parsed // Comparable version. (operator overloading)

// Language.
val javaTarget = when {
    (mcp >= "26.1.2") -> 25
    (mcp >= "1.20.6") -> 21
    (mcp >= "1.18.2") -> 17
    (mcp >= "1.17.1") -> 16
    else -> 8
}
val javaVersion = JavaVersion.toVersion(javaTarget)
java {
    sourceCompatibility = javaVersion
    targetCompatibility = javaVersion
    // Don't require Java 16 on the system. (we will still compile for it, see below for the "-release" target)
    val javaToolchain = if (javaTarget == 16) 17 else javaTarget
    toolchain.languageVersion = JavaLanguageVersion.of(javaToolchain)
}

// Metadata.
group = "ru.vidtu.ias"
base.archivesName = "IAS"
version = "${version}+${name}"
description = "Allows you to change which account you are signed in to in-game without restarting Minecraft."

sc {
    // Stonecutter constants.
    constants["fabric"] = true
    constants["forge"] = false
    constants["hacky_neoforge"] = false
    constants["neoforge"] = false

    // Stonecutter property path.
    properties.tags(mcv, "fabric")

    // Stonecutter swaps.
    swaps["set_screen"] = if (mcp >= "26.2") "$1.gui.setScreen($2);" else "$1.setScreen($2);"
}

// Migration helper start.
sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/_shared"))
if (mcp <= "1.21.5") {
    sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/${mcv}/root"))
    sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/${mcv}/fabric"))
    sourceSets["main"].java.setSrcDirs(sourceSets["main"].java.srcDirs.filter { !"${it}".contains("stonecutter") })
    // Gross hack.
    afterEvaluate {
        sourceSets["main"].java.setSrcDirs(sourceSets["main"].java.srcDirs.filter { !"${it}".contains("stonecutter") })
    }
}
// Migration helper end.

loom {
    // Use debug logging config.
    log4jConfigs.setFrom(rootDir.resolve("dev/log4j2.xml"))

    // Set up runs.
    runs {
        // Customize the client run.
        named("client") {
            // Set up debug VM args.
            if (javaVersion.isJava9Compatible) {
                jvmArguments.add("@../dev/args.vm.txt")
            } else {
                jvmArguments.addAll(rootDir.resolve("dev/args.vm.txt").readLines()
                    .filter { it.isNotEmpty() && !it.startsWith('#') && ("line.separator" !in it) })
            }

            // Set the run dir.
            runDirectory = rootDir.resolve("run")
        }

        // Remove server run, the mod is client-only.
        remove(findByName("server"))
    }
}

// Make the game run with the compatible Java. (e.g., Java 17 for 1.20.1)
tasks.withType<RunGameTask> {
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
}

// Repositories for dependencies.
repositories {
    // By default, Loom adds:
    // 1. Local repos. (we don't touch them)
    // 2. "Fabric" repo pointing to "maven.fabricmc.net". (we reconfigure it to use only some artifacts)
    // 3. "Mojang" repo pointing to "libraries.minecraft.net". (we reconfigure it to use only some artifacts)
    // 4. "MavenRepo" repo pointing to Maven central, we remove it to add it in the end later.
    named("Fabric") { // RECONFIGURE: FabricMC. (aka Fabric)
        content {
            includeGroupAndSubgroups("net.fabricmc")
        }
    }
    named("Mojang") { // RECONFIGURE: Mojang.
        content {
            includeGroupAndSubgroups("com.mojang")
            includeGroupAndSubgroups("oshi-project") // Mojang-only artifact.
            includeGroupAndSubgroups("at.yawk.lz4") // Mojang-patched builds probably to fix some vulnerability.
            includeGroupAndSubgroups("net.java.dev.jna") // Mojang-patched builds probably to fix some vulnerability.
            includeGroupAndSubgroups("org.lwjgl") // Mojang-patched builds for the "minecraft2shell" vulnerability.
        }
    }
    remove(getByName("MavenRepo")) // REMOVE: Maven Central. (Main)

    // Declare actual repositories.
    maven("https://maven.terraformersmc.com/releases/") { // ModMenu.
        content {
            includeGroupAndSubgroups("com.terraformersmc")
        }
    }
    maven("https://maven-central.storage-download.googleapis.com/maven2/") // Maven Central. (Mirror)
    mavenCentral() // Maven Central. (Main)
}

// Dependencies.
dependencies {
    // Annotations.
    compileOnly(libs.jspecify)
    compileOnly(libs.jetbrains.annotations)
    compileOnly(libs.error.prone.annotations)

    // Minecraft. The dependency may be manually specified for example for snapshots.
    val minecraftProperty = findProperty("minecraft")
    require(minecraftProperty != mcv) { "Unneeded 'minecraft' property set to ${minecraftProperty} in ${project}, it already uses this version." }
    val minecraft = minecraftProperty ?: mcv
    minecraft("com.mojang:minecraft:${minecraft}")

    // Mappings.
    loomx.applyMojangMappings()

    // Force non-vulnerable Log4J, so that vulnerability scanners don't scream loud.
    // It's also cool for our logging config. (see the "dev/log4j2.xml" file)
    implementation(libs.log4j) {
        exclude("biz.aQute.bnd")
        exclude("com.github.spotbugs")
        exclude("org.osgi")
    }

    // Fabric Loader.
    modImplementation(libs.fabric.loader)

    // Modular Fabric API.
    val fapi = "${property("api")}"
    require(fapi.isNotBlank() && fapi != "null") { "Fabric API version is not provided via 'api' in ${project}." }
    val fabricResourceLoaderRevision = if (mcp >= "1.21.10") "v1" else "v0"
    modImplementation(fabricApi.module("fabric-lifecycle-events-v1", fapi)) // Handles game ticks.
    modImplementation(fabricApi.module("fabric-resource-loader-${fabricResourceLoaderRevision}", fapi)) // Loads textures and languages.
    modImplementation(fabricApi.module("fabric-screen-api-v1", fapi)) // Handles title and multiplayer screen management.

    // ModMenu.
    val modmenu = "${property("modmenu")}"
    require(modmenu.isNotBlank() && modmenu != "null") { "ModMenu version is not provided via 'modmenu' in ${project}." }
    // Sometimes, ModMenu is not yet updated for the version. (it almost never updates to snapshots nowadays)
    // So we should depend on it compile-time (it is really an optional dependency for us) to allow both
    // compilation of an optional ModMenu compatibility class (HModMenu.java) and launching the game.
    // Just prefix the ModMenu version with '$' to make it compile-only.
    if (modmenu.startsWith('$')) {
        modCompileOnly("com.terraformersmc:modmenu:${modmenu.substring(1)}") {
            // ModMenu on 1.20.4 specifically loves to bring TextPlaceholderAPI, which we don't want.
            // On all versions we'd prefer our (newer) Fabric API dependencies, which aren't needed at compile time.
            isTransitive = false
        }
    } else {
        val fabricKeyApiName = if (mcp >= "26.1.2") "mapping" else "binding"
        modImplementation("com.terraformersmc:modmenu:${modmenu}") {
            // ModMenu on 1.20.4 specifically loves to bring TextPlaceholderAPI, which we don't want.
            // On all versions we'd prefer our (newer) Fabric API dependencies, which are provided below. (and above)
            isTransitive = false
        }
        modImplementation(fabricApi.module("fabric-key-${fabricKeyApiName}-api-v1", fapi)) // ModMenu dependency. (NOTE: <=1.21.11 script uses "binding", not "mapping")
        if (mcp eq "1.21.10") {
            modImplementation(fabricApi.module("fabric-resource-loader-v0", fapi)) // ModMenu dependency.
        }
    }

}

tasks.withType<JavaCompile> {
    // Migration helper start.
    source(rootDir.resolve("src/_legacy/_shared"))
    if (mcp <= "1.21.5") {
        source(rootDir.resolve("src/_legacy/${mcv}/root"))
        source(rootDir.resolve("src/_legacy/${mcv}/fabric"))
    }
    // Migration helper end.

    // Compile with UTF-8.
    options.encoding = "UTF-8"

    // Set the compiler debug options.
    if ("${findProperty("ru.vidtu.ias.debug.javac") ?: findProperty("ru.vidtu.ias.debug")}".toBoolean()) {
        // Enable local variable names, source file names, line numbers, method parameters, and all compiler warnings.
        options.compilerArgs.addAll(listOf("-g", "-parameters", "-Xlint:all"))
    } else if ("${findProperty("ru.vidtu.ias.slim")}".toBoolean()) {
        // Enable all compiler warnings.
        options.compilerArgs.addAll(listOf("-g:none", "-Xlint:all"))
    } else {
        // Enable local variable names, source file names, line numbers, and all compiler warnings.
        options.compilerArgs.addAll(listOf("-g", "-Xlint:all"))
    }

    // Set the compatible Java target.
    // JDK 8 (used by 1.16.x) doesn't support the "-release" flag and
    // uses "-source" and "-target" ones (see the top of the file),
    // so we must NOT specify it, or the "javac" will fail.
    // JDK 9+ does listen to this option.
    if (javaVersion.isJava9Compatible) {
        options.release = javaTarget
    }
}

sourceSets.main {
    // Add compile-time stub classes.
    java.srcDir("src/main/java-compile")

    blossom.javaSources {
        // Point to root directory.
        templates(rootDir.resolve("src/main/java-templates"))

        // Expand compile-time variables.
        val fallbackProvider = providers.gradleProperty("ru.vidtu.ias.debug")
            .orElse(provider { "${gradle.taskGraph.allTasks.any { it.name == "runClient" }}" })
        property("debugAsserts", providers.gradleProperty("ru.vidtu.ias.debug.asserts").orElse(fallbackProvider))
        property("debugLogs", providers.gradleProperty("ru.vidtu.ias.debug.logs").orElse(fallbackProvider))
        property("version", "${version}")
        property("minecraft", "${mcv}")
    }
}

tasks.withType<ProcessResources> {
    // Filter with UTF-8.
    filteringCharset = "UTF-8"

    // Exclude not needed loader entrypoint files.
    exclude("META-INF/mods.toml", "META-INF/neoforge.mods.toml", "pack.mcmeta")

    // Determine and expand the Fabric Resource Loader version.
    val fabricResourceLoaderRevision = if (mcp >= "1.21.10") "v1" else "v0"
    inputs.property("fabricResourceLoaderRevision", fabricResourceLoaderRevision)

    // Determine and expand the Fabric API module name.
    val fabricApiName = if (mcp >= "1.18.2") "fabric-api" else "fabric"
    inputs.property("fabricApiName", fabricApiName)

    // Expand Minecraft version constraints that can be manually overridden for reasons. (e.g., snapshots)
    val constraintsProperty = findProperty("constraints")
    require(constraintsProperty != mcv) { "Unneeded 'constraints' property set to ${constraintsProperty} in ${project}, it already uses this version." }
    val constraints = constraintsProperty ?: mcv
    inputs.property("minecraft", constraints)

    // Expand Mixin Java target and version.
    inputs.property("mixinJava", javaTarget)
    inputs.property("version", version)

    // Expand contributors.
    val contributors = "${findProperty("contributors")}"
        .split(',')
        .map { it.trim() }
        .joinToString("\", \"")
    inputs.property("contributors", contributors)

    // Replace properties.
    filesMatching(listOf("fabric.mod.json", "ias.mixins.json")) {
        expand(inputs.properties)
    }

    // Minify JSON files.
    if (!"${findProperty("ru.vidtu.ias.debug.resources") ?: findProperty("ru.vidtu.ias.debug")}".toBoolean()) {
        val files = fileTree(outputs.files.asPath)
        doLast {
            files.forEach {
                if (it.name.endsWith(".json", ignoreCase = true)) {
                    it.writeText(Gson().fromJson(it.readText(), JsonElement::class.java).toString())
                }
            }
        }
    }
}

tasks.withType<Jar> {
    // Add LICENSE and NOTICE.
    from(rootDir.resolve("LICENSE"))
    from(rootDir.resolve("NOTICE"))

    // Exclude compile-only code.
    exclude("ru/vidtu/ias/platform/ICompile.class")

    // Remove package-info.class, unless package debug is on. (to save space)
    if (!"${findProperty("ru.vidtu.ias.debug.package") ?: findProperty("ru.vidtu.ias.debug")}".toBoolean()) {
        exclude("**/package-info.class")
    }
}

// Output into "build/libs" instead of "versions/<version>/build/libs".
loomx.modJar {
    destinationDirectory = rootProject.layout.buildDirectory.file("libs").get().asFile
}
