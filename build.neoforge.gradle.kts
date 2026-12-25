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

// This is the NeoForge (1.20.2+) loader buildscript. It is processed
// by the Stonecutter multiple times, for each version. (compiled once)
// Based on NeoGradle, it processes the preparation/complation/building
// of the most of the mod that is not covered by the Stonecutter or Blossom.
// See "build.fabric.gradle.kts" for Fabric.
// See "build.forge.gradle.kts" for Forge.
// See "build.neoforge-old.gradle.kts" for NeoForge 1.20.1.
// See "stonecutter.gradle.kts" for Stonecutter.
// See "settings.gradle.kts" for Gradle.

import com.google.gson.Gson
import com.google.gson.JsonElement

// Plugins.
plugins {
    id("java")
    alias(libs.plugins.blossom)
    alias(libs.plugins.neogradle)
}

// Extract versions.
val mc = sc.current
val mcv = mc.version // Literal version. (toString)
val mcp = mc.parsed // Comparable version. (operator overloading)

// Language.
val javaTarget = when {
    (mcp >= "26.1.2") -> 25
    (mcp >= "1.20.6") -> 21
    else -> 17
}
val javaVersion = JavaVersion.toVersion(javaTarget)
java {
    sourceCompatibility = javaVersion
    targetCompatibility = javaVersion
    toolchain.languageVersion = JavaLanguageVersion.of(javaTarget)
}

// Metadata.
group = "ru.vidtu.ias"
base.archivesName = "IAS"
version = "${version}+${name}"
description = "Allows you to change which account you are signed in to in-game without restarting Minecraft."

sc {
    // Stonecutter constants.
    constants["fabric"] = false
    constants["forge"] = false
    constants["hacky_neoforge"] = false
    constants["neoforge"] = true

    // Stonecutter property path.
    properties.tags(mcv, "neoforge")

    // Stonecutter swaps.
    swaps["set_screen"] = if (mcp >= "26.2") "$1.gui.setScreen($2);" else "$1.setScreen($2);"
}

// Migration helper start.
sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/_shared"))
if (mcp <= "1.21.5") {
    sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/${mcv}/root"))
    sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/${mcv}/neoforge"))
    sourceSets["main"].java.setSrcDirs(sourceSets["main"].java.srcDirs.filter { !"${it}".contains("stonecutter") })
    // Gross hack.
    afterEvaluate {
        sourceSets["main"].java.setSrcDirs(sourceSets["main"].java.srcDirs.filter { !"${it}".contains("stonecutter") })
    }
}
// Migration helper end.

// Set up runs.
runs {
    // Customize the client run.
    register("client") {
        // Set up debug VM args.
        jvmArguments("@../dev/args.vm.txt")

        // Set the run dir.
        workingDirectory = rootDir.resolve("run")
    }
}

// Repositories for dependencies.
repositories {
    // By default, NeoGradle adds:
    // 1. Local repos. (we don't touch them)
    // 2. "MavenRepo" repo pointing to Maven central, we remove it to add it in the end later.
    // 3. "maven" (unnamed) repo pointing to "libraries.minecraft.net". (we reconfigure it to use only some artifacts)
    // 4. "Mojang LWJGL Free Type" repo pointing to "libraries.minecraft.net" only for lwjgl-freetype. (we don't touch it)
    // 5. "NeoForm Maven" repo pointing to "maven.neoforged.net/releases".
    named("maven") { // RECONFIGURE: Mojang.
        content {
            includeGroupAndSubgroups("com.mojang")
            includeGroupAndSubgroups("at.yawk.lz4") // Mojang-patched builds probably to fix some vulnerability.
            includeGroupAndSubgroups("net.java.dev.jna") // Mojang-patched builds probably to fix some vulnerability.
            includeGroupAndSubgroups("org.lwjgl") // Mojang-patched builds for the "minecraft2shell" vulnerability.
        }
    }
    named("NeoForm Maven") { // RECONFIGURE: NeoForged. (aka NeoForge)
        content {
            includeGroupAndSubgroups("net.neoforged")
            includeGroupAndSubgroups("cpw.mods") // FML. (by cpw)
            includeGroupAndSubgroups("net.minecraftforge") // Minecraft Forge. (aka Forge)
            includeGroupAndSubgroups("org.spongepowered") // Mixin.
        }
    }
    remove(getByName("MavenRepo")) // REMOVE: Maven Central. (Main)

    // Declare actual repositories.
    maven("https://maven-central.storage-download.googleapis.com/maven2/") // Maven Central. (Mirror)
    mavenCentral() // Maven Central. (Main)
}

// Dependencies.
dependencies {
    // Annotations.
    compileOnly(libs.jspecify)
    compileOnly(libs.jetbrains.annotations)
    compileOnly(libs.error.prone.annotations)

    // Force non-vulnerable Log4J, so that vulnerability scanners don't scream loud.
    // It's also cool for our logging config. (see the "dev/log4j2.xml" file)
    implementation(libs.log4j) {
        exclude("biz.aQute.bnd")
        exclude("com.github.spotbugs")
        exclude("org.osgi")
    }

    // Minecraft and NeoForge.
    val neoforge = "${property("loader")}"
    require(neoforge.isNotBlank() && neoforge != "null") { "NeoForge version is not provided via 'loader' in ${project}." }
    val extractedMinecraft = if (mcp >= "26.1.2") neoforge.substringBeforeLast('.') else "1.${neoforge.substringBeforeLast('.')}"
    require(mcp eq extractedMinecraft) { "NeoForge version '${neoforge}' provides Minecraft ${extractedMinecraft} in ${project}, but we want ${mcv}." }
    implementation("net.neoforged:neoforge:${neoforge}")
}

tasks.withType<JavaCompile> {
    // Don't process NeoForge internal tasks. (which are exposed?)
    if (name != "neoFormRecompile") {
        // Migration helper start.
        source(rootDir.resolve("src/_legacy/_shared"))
        if (mcp <= "1.21.5") {
            source(rootDir.resolve("src/_legacy/${mcv}/root"))
            source(rootDir.resolve("src/_legacy/${mcv}/neoforge"))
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
    if (mcp >= "1.20.6") {
        exclude("fabric.mod.json", "META-INF/mods.toml")
    } else {
        exclude("fabric.mod.json", "META-INF/neoforge.mods.toml")
    }

    // Determine and expand the loader version constraints.
    val constraints = "${project.property("constraints")}"
    require(constraints.isNotBlank() && constraints != "null") { "Constraints are not provided via 'constraints' in ${project}." }
    inputs.property("constraints", constraints)

    // Expand the updater URL.
    inputs.property("forgeUpdaterUrl", "https://raw.githubusercontent.com/The-Fireplace-Minecraft-Mods/In-Game-Account-Switcher/main/updater-neoforge.json")

    // Expand Mixin Java target, Minecraft version constraints, version, and platform.
    inputs.property("mixinJava", javaTarget)
    inputs.property("minecraft", mcv)
    inputs.property("version", version)
    inputs.property("platform", "neoforge")

    // Expand contributors.
    val contributors = "${findProperty("contributors")}"
        .split(',')
        .map { it.trim() }
        .joinToString(", ")
    inputs.property("contributors", contributors)

    // Replace properties.
    filesMatching(listOf("ias.mixins.json", "META-INF/mods.toml", "META-INF/neoforge.mods.toml")) {
        expand(inputs.properties)
    }

    // Minify JSON-alike (including ".mcmeta") and TOML files.
    if (!"${findProperty("ru.vidtu.ias.debug.resources") ?: findProperty("ru.vidtu.ias.debug")}".toBoolean()) {
        val files = fileTree(outputs.files.asPath)
        doLast {
            val jsonAlike = Regex("^.*\\.(?:json|mcmeta)$", RegexOption.IGNORE_CASE)
            files.forEach {
                if (it.name.matches(jsonAlike)) {
                    it.writeText(Gson().fromJson(it.readText(), JsonElement::class.java).toString())
                } else if (it.name.endsWith(".toml", ignoreCase = true)) {
                    it.writeText(it.readLines()
                        .filter { it.isNotEmpty() && !it.startsWith('#') }
                        .joinToString("\n")
                        .replace(" = ", "="))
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

    // Add manifest.
    manifest {
        attributes("MixinConfigs" to "ias.mixins.json")
    }
}

// Output into "build/libs" instead of "versions/<version>/build/libs".
tasks.withType<Jar> {
    destinationDirectory = rootProject.layout.buildDirectory.file("libs").get().asFile
}
