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

// This is the Forge loader buildscript. It is processed by the
// Stonecutter multiple times, for each version. (compiled once)
// Based on ForgeGradle, it processes the preparation/complation/building
// of the most of the mod that is not covered by the Stonecutter or Blossom.
// See "build.fabric.gradle.kts" for Fabric.
// See "build.neoforge.gradle.kts" for NeoForge 1.20.2+.
// See "build.neoforge-old.gradle.kts" for NeoForge 1.20.1.
// See "stonecutter.gradle.kts" for Stonecutter.
// See "settings.gradle.kts" for Gradle.

import com.google.gson.Gson
import com.google.gson.JsonElement
import net.minecraftforge.renamer.gradle.RenameJar

// Plugins.
plugins {
    id("java")
    alias(libs.plugins.blossom)
    alias(libs.plugins.forgegradle)
    alias(libs.plugins.forgerenamer)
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

// Add GSON to buildscript classpath, we use it for minifying JSON files.
buildscript {
    dependencies {
        classpath(libs.gson)
    }
}

sc {
    // Stonecutter constants.
    constants["fabric"] = false
    constants["forge"] = true
    constants["hacky_neoforge"] = false
    constants["neoforge"] = false

    // Stonecutter property path.
    properties.tags(mcv, "forge")

    // Stonecutter swaps.
    swaps["set_screen"] = if (mcp >= "26.2") "$1.gui.setScreen($2);" else "$1.setScreen($2);"
}

// Migration helper start.
sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/_shared"))
if (mcp <= "1.21.5") {
    sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/${mcv}/root"))
    sourceSets["main"].java.srcDir(rootDir.resolve("src/_legacy/${mcv}/forge"))
    sourceSets["main"].java.setSrcDirs(sourceSets["main"].java.srcDirs.filter { !"${it}".contains("stonecutter") })
    // Gross hack.
    afterEvaluate {
        sourceSets["main"].java.setSrcDirs(sourceSets["main"].java.srcDirs.filter { !"${it}".contains("stonecutter") })
    }
}
// Migration helper end.

minecraft {
    // Mappings.
    if (mcp <= "26.1.2") {
        mappings("official", mcv)
    }

    // Set up runs.
    runs {
        // Customize the client run.
        register("client") {
            // Set up debug VM args.
            if (javaVersion.isJava9Compatible) {
                jvmArgs("@../dev/args.vm.txt")
            } else {
                jvmArgs(rootDir.resolve("dev/args.vm.txt").readLines()
                    .filter { it.isNotEmpty() && !it.startsWith('#') && ("line.separator" !in it) })
            }

            // Set the run dir.
            workingDir = rootDir.resolve("run")

            // Register source sets for debugging.
            mods {
                register("ias") {
                    source(sourceSets["main"])
                }
            }
        }
    }
}

// Repositories for dependencies.
repositories {
    // This comes first and does some ForgeGradle hacks.
    minecraft.mavenizer(this) // Minecraft Mavenizer.

    // Declare actual repositories.
    maven("https://maven.minecraftforge.net/") { // Minecraft Forge. (aka Forge)
        content {
            includeGroupAndSubgroups("net.minecraftforge")
            includeGroupAndSubgroups("cpw.mods") // FML. (by cpw)
            includeGroupAndSubgroups("net.jodah") // TypeTools. (by jhalterman, forked)
            includeGroupAndSubgroups("org.spongepowered") // Mixin.
        }
    }
    maven("https://libraries.minecraft.net/") { // Mojang.
        content {
            includeGroupAndSubgroups("com.mojang")
            includeGroupAndSubgroups("oshi-project") // Mojang-only artifact.
            includeGroupAndSubgroups("at.yawk.lz4") // Mojang-patched builds probably to fix some vulnerability.
            includeGroupAndSubgroups("net.java.dev.jna") // Mojang-patched builds probably to fix some vulnerability.
            includeGroupAndSubgroups("org.lwjgl") // Mojang-patched builds for the "minecraft2shell" vulnerability.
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

    // TODO(VidTu): https://github.com/MinecraftForge/MinecraftMavenizer/issues/30
    if (mcp eq "1.18.2") {
        compileOnly("org.lwjgl:lwjgl-glfw:3.2.1")
    }

    // Mixin.
    if (mcp < "1.20.6") {
        annotationProcessor("${libs.mixin.get()}:processor")
    }

    // Force non-vulnerable Log4J, so that vulnerability scanners don't scream loud.
    // It's also cool for our logging config. (see the "dev/log4j2.xml" file)
    implementation(libs.log4j) {
        exclude("biz.aQute.bnd")
        exclude("com.github.spotbugs")
        exclude("org.osgi")
    }

    // Minecraft and Forge.
    val forge = "${property("loader")}"
    require(forge.isNotBlank() && forge != "null") { "Forge version is not provided via 'loader' in ${project}." }
    val extractedMinecraft = forge.substringBefore('-')
    require(mcp eq extractedMinecraft) { "Forge version '${forge}' provides Minecraft ${extractedMinecraft} in ${project}, but we want ${mcv}." }
    implementation(minecraft.dependency("net.minecraftforge:forge:${forge}"))
}

tasks.withType<JavaCompile> {
    // Migration helper start.
    source(rootDir.resolve("src/_legacy/_shared"))
    if (mcp <= "1.21.5") {
        source(rootDir.resolve("src/_legacy/${mcv}/root"))
        source(rootDir.resolve("src/_legacy/${mcv}/forge"))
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
    exclude("fabric.mod.json", "META-INF/neoforge.mods.toml")

    // Determine and expand the loader version constraints.
    val constraints = "${project.property("constraints")}"
    require(constraints.isNotBlank() && constraints != "null") { "Constraints are not provided via 'constraints' in ${project}." }
    inputs.property("constraints", constraints)

    // Expand the updater URL.
    inputs.property("forgeUpdaterUrl", "https://raw.githubusercontent.com/The-Fireplace-Minecraft-Mods/In-Game-Account-Switcher/main/updater-forge.json")

    // Expand Mixin Java target. Forge is full of edge-cases covered here.
    val mixinJava = when {
        (mcp >= "26.1.2") -> 21 // Non-Fabric Mixin 0.8.7 included in Forge doesn't have JAVA_25 as its target.
        (mcp eq "1.20.6") -> 18 // Non-Fabric Mixin 0.8.5 included in Forge 1.20.6 doesn't have JAVA_21 as its target.
        else -> javaTarget
    }
    inputs.property("mixinJava", mixinJava)

    // Expand Minecraft version constraints, version, and platform.
    inputs.property("minecraft", mcv)
    inputs.property("version", version)
    inputs.property("platform", "forge")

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

if (mcp >= "1.20.6") {
    // Output into "build/libs" instead of "versions/<version>/build/libs".
    tasks.withType<Jar> {
        destinationDirectory = rootProject.layout.buildDirectory.file("libs").get().asFile
    }
} else {
    // Rename. (remap)
    renamer {
        // Specify mappings.
        mappings(minecraft.dependency.toSrg)

        // Remap mixins.
        enableMixinRefmaps {
            config("ias.mixins.json")
            source(sourceSets["main"]) {
                refMap = "ias.mixins.refmap.json"
            }
            jar(tasks.named<Jar>("jar"))
        }

        // Use Mixin mappings for field remapping.
        classes(tasks.named<Jar>("jar")) {
            mappings(renamer.mixin.generatedMappings)
            archiveClassifier = "srg"
        }
    }

    // Output remapped JAR into "build/libs" instead of "versions/<version>/build/libs".
    tasks.withType<RenameJar> {
        output = rootProject.layout.buildDirectory.file("libs").get().asFile.resolve("IAS-${version}.jar")
    }
}
