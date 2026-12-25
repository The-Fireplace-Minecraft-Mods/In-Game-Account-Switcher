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

// This is the NeoForge (1.20.1) loader buildscript. It is processed
// by the Stonecutter multiple times, for each version. (compiled once)
// Based on Legacy ModDevGradle, it processes the preparation/complation/building
// of the most of the mod that is not covered by the Stonecutter or Blossom.
// See "build.fabric.gradle.kts" for Fabric.
// See "build.forge.gradle.kts" for Forge.
// See "build.neoforge.gradle.kts" for NeoForge 1.20.2+.
// See "stonecutter.gradle.kts" for Stonecutter.
// See "settings.gradle.kts" for Gradle.

// NeoForge 1.20.1 is a piece of hacky mess that's basically Forge 1.20.1 with
// a "95% OFF" discount. It is loosely Forge, but not Forge. It uses Forge
// packages, but diverges from (can't keep up with) the (Lex) MCForge 1.20.1.
// I don't know why support this edge case for approximately 6 or 7 users total.

import com.google.gson.Gson
import com.google.gson.JsonElement

// Plugins.
plugins {
    id("java")
    alias(libs.plugins.blossom)
    alias(libs.plugins.moddevgradle.legacy)
}

// Language.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    toolchain.languageVersion = JavaLanguageVersion.of(17)
}

// Metadata.
group = "ru.vidtu.ias"
base.archivesName = "IAS"
version = "${version}+${name}"
description = "Allows you to change which account you are signed in to in-game without restarting Minecraft."

sc {
    // Stonecutter constants.
    constants["fabric"] = false
    constants["forge"] = true // Yes, that's correct for NeoForge 1.20.1.
    constants["hacky_neoforge"] = true // And that's extremely correct.
    constants["neoforge"] = false // Yes, that's also correct.

    // Stonecutter property path.
    properties.tags("1.20.1", "neoforge")

    // Stonecutter swaps.
    swaps["set_screen"] = "$1.setScreen($2);"
}

// Migration helper.
sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/_shared"))
sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/1.20.1/root"))
sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/1.20.1/neoforge"))
sourceSets["main"].java.setSrcDirs(sourceSets["main"].java.srcDirs.filter { !"${it}".contains("stonecutter") })
// Gross hack.
afterEvaluate {
    sourceSets["main"].java.setSrcDirs(sourceSets["main"].java.srcDirs.filter { !"${it}".contains("stonecutter") })
}

legacyForge {
    // Minecraft and NeoForge.
    val neoforge = "${property("loader")}"
    require(neoforge.isNotBlank() && neoforge != "null") { "Old NeoForge version is not provided via 'loader' in ${project}." }
    val extractedMinecraft = neoforge.substringBefore('-')
    require(extractedMinecraft == "1.20.1") { "Old NeoForge version '${neoforge}' provides Minecraft ${extractedMinecraft} in ${project}, but we want 1.20.1." }
    enable {
        // Set the version.
        neoForgeVersion = neoforge

        // Enable recompilation for CI.
        // TODO(VidTu): Check if needed
        setDisableRecompilation(false)
    }

    // Set up runs.
    runs {
        // Customize the client run.
        register("client") {
            // Make client.
            client()

            // Set up debug VM args.
            jvmArguments.addAll(rootDir.resolve("dev/args.vm.txt").readLines()
                    .filter { it.isNotEmpty() && !it.startsWith('#') && ("line.separator" !in it) })
            loggingConfigFile = rootDir.resolve("dev/log4j2.xml")

            // Set the run dir.
            gameDirectory = rootDir.resolve("run")
        }
    }

    // Register source sets for debugging.
    mods {
        register("ias") {
            sourceSet(sourceSets["main"])
        }
    }
}

mixin {
    add(sourceSets["main"], "ias.mixins.refmap.json")
    config("ias.mixins.json")
}

// Repositories for dependencies.
repositories {
    // By default, Legacy ModDevGradle adds:
    // 1. Local repos. (we don't care much them, they are local, useful)
    // 2. "Mojang Meta" repo pointing to "maven.neoforged.net/minecraft-dependencies". (we reconfigure it to use only some artifacts)
    // 3. "Mojang Minecraft Libraries" repo pointing to "libraries.minecraft.net". (we reconfigure it to use only some artifacts)
    // 4. "NeoForged Releases" repo pointing to "maven.neoforged.net/releases". (we reconfigure it to use only some artifacts)
    // 5. "MinecraftForge" repo pointing to "maven.minecraftforge.net". (we remove it to use NeoForge)
    named("Mojang Meta") { // RECONFIGURE: NeoForge Minecraft Meta.
        content {
            includeGroupAndSubgroups("net.neoforged.minecraft-dependencies")
        }
    }
    named("Mojang Minecraft Libraries") { // RECONFIGURE: Mojang.
        content {
            includeGroupAndSubgroups("com.mojang")
        }
    }
    named("NeoForged Releases") { // RECONFIGURE: NeoForged. (aka NeoForge)
        content {
            includeGroupAndSubgroups("net.neoforged")
            includeGroupAndSubgroups("cpw.mods") // FML. (by cpw)
            includeGroupAndSubgroups("de.oceanlabs.mcp") // MCP.
            includeGroupAndSubgroups("net.minecraftforge") // Minecraft Forge. (aka Forge)
            includeGroupAndSubgroups("org.spongepowered") // Mixin.
        }
    }
    remove(getByName("MinecraftForge")) // REMOVE: Minecraft Forge. (aka Forge)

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

    // Mixin.
    annotationProcessor("${libs.mixin.get()}:processor")

    // Force non-vulnerable Log4J, so that vulnerability scanners don't scream loud.
    // It's also cool for our logging config. (see the "dev/log4j2.xml" file)
    implementation(libs.log4j) {
        exclude("biz.aQute.bnd")
        exclude("com.github.spotbugs")
        exclude("org.osgi")
    }
}

tasks.withType<JavaCompile> {
    // Migration helper start.
    source(rootDir.resolve("src/_legacy/_shared"))
    source(rootDir.resolve("src/_legacy/1.20.1/root"))
    source(rootDir.resolve("src/_legacy/1.20.1/neoforge"))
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

    // Set the Java 17 target.
    options.release = 17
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
        property("minecraft", "1.20.1")
    }
}

tasks.withType<ProcessResources> {
    // Filter with UTF-8.
    filteringCharset = "UTF-8"

    // Exclude not needed loader entrypoint files.
    exclude("fabric.mod.json", "META-INF/neoforge.mods.toml")

    // Determine and replace the loader version constraints.
    val constraints = "${project.property("constraints")}"
    require(constraints.isNotBlank() && constraints != "null") { "Constraints are not provided via 'constraints' in ${project}." }
    inputs.property("constraints", constraints)

    // Expand the updater URL.
    inputs.property("forgeUpdaterUrl", "https://raw.githubusercontent.com/The-Fireplace-Minecraft-Mods/In-Game-Account-Switcher/main/updater-neoforge.json")

    // Expand Mixin Java target, Minecraft version constraints, version, and platform.
    inputs.property("mixinJava", 17)
    inputs.property("minecraft", "1.20.1")
    inputs.property("version", version)
    inputs.property("platform", "forge") // Yes, that's correct for NeoForge 1.20.1.

    // Expand contributors.
    val contributors = "${findProperty("contributors")}"
        .split(',')
        .map { it.trim() }
        .joinToString(", ")
    inputs.property("contributors", contributors)

    // Replace properties.
    filesMatching(listOf("ias.mixins.json", "META-INF/mods.toml")) {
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
