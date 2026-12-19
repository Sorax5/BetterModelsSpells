import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    id("java-library")
    alias(libs.plugins.run.paper)
    alias(libs.plugins.resource.factory.bukkit)
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://jitpack.io") {
        content { includeGroupByRegex("com\\.github\\.TheComputerGeek2.*") }
    }
    maven("https://api.modrinth.com/maven") {
        content { includeGroup("maven.modrinth") }
    }
}

dependencies {
    compileOnly(libs.paper.api)
    compileOnly(libs.bettermodel.api)
    compileOnly(libs.magicspells) { isTransitive = false }

    testImplementation(libs.paper.api)
    testImplementation(libs.bettermodel.api)
    testImplementation(libs.magicspells.bundled)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockito.core)
    testRuntimeOnly(libs.junit.platform.launcher)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("-Dnet.bytebuddy.experimental=true", "-XX:+EnableDynamicAgentLoading")
    testLogging {
        events("failed", "skipped")
        exceptionFormat = TestExceptionFormat.FULL
    }
}

bukkitPluginYaml {
    main = "fr.phylisium.betterModelsSpells.BetterModelsSpells"
    apiVersion = libs.versions.minecraft.get()
    depend.addAll("MagicSpells", "BetterModel")
    authors.add("soraxdubbing")
    website = "https://github.com/Sorax5/BetterModelsSpells"
}

val localMagicSpells = fileTree("libs") { include("MagicSpells-*.jar") }

val installExamples = tasks.register<Copy>("installExamples") {
    from("examples")
    into(layout.projectDirectory.dir("run/plugins"))
}

tasks.runServer {
    dependsOn(installExamples)
    minecraftVersion(libs.versions.minecraft.get())
    jvmArgs("-Xms2G", "-Xmx2G", "-Dcom.mojang.eula.agree=true")
    if (localMagicSpells.isEmpty) {
        downloadPlugins { modrinth("magicspells", libs.versions.magicspells.modrinth.get()) }
    } else {
        pluginJars(localMagicSpells)
    }
    downloadPlugins {
        modrinth("bettermodel", libs.versions.bettermodel.modrinth.get())
        modrinth("roseresourcepack", libs.versions.roseresourcepack.modrinth.get())
    }
}
