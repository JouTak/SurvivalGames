val group: String by project
val version: String by project
val repo: String by project

project.group = group
project.version = version

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.shadow)
    alias(libs.plugins.paperweight)
    alias(libs.plugins.kotlinSerialization)
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") {
        name = "papermc-repo"
    }
    maven("https://maven.joutak.ru/releases") {
        name = "joutak"
    }
}

dependencies {
    // Kotlin stdlib загружает сам сервер через `libraries` в plugin.yml,
    // поэтому в jar её не кладём (см. kotlin.stdlib.default.dependency в gradle.properties).
    compileOnly(libs.kotlin)

    // Dev bundle уже содержит paper-api той же сборки, отдельная зависимость не нужна.
    paperweight.paperDevBundle(libs.versions.paper.get())

    implementation(libs.minigamesapi)
    implementation(libs.mariadb)
    implementation(libs.kotlinx.serialization.json)
}

kotlin {
    jvmToolchain(
        libs.versions.jdk
            .get()
            .toInt(),
    )

    compilerOptions {
        jvmTarget.set(
            org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25,
        )
    }
}

tasks.build {
    dependsOn(tasks.shadowJar)
}

tasks.jar {
    enabled = false
}

tasks.processResources {
    val paperVersion = libs.versions.paper.get()

    val minecraftVersion =
        if (".build." in paperVersion) {
            paperVersion.substringBefore(".build")
        } else {
            paperVersion.substringBefore("-")
        }

    val commitHash = project.findProperty("commitHash") as String?

    val website =
        if (repo.isBlank()) {
            "https://joutak.ru"
        } else {
            if (commitHash.isNullOrBlank()) repo else "$repo/tree/$commitHash"
        }

    val props =
        mapOf(
            "NAME" to project.name,
            "VERSION" to project.version,
            "MINECRAFT_VERSION" to minecraftVersion,
            "KOTLIN_VERSION" to libs.versions.kotlin.get(),
            "WEBSITE" to website,
        )

    inputs.properties(props)
    filteringCharset = "UTF-8"
    filesMatching("plugin.yml") {
        expand(props)
    }
}

tasks.shadowJar {
    archiveFileName.set("${project.name}-${project.version}.jar")

    dependencies {
        // stdlib приходит на сервер через `libraries` в plugin.yml; транзитивная копия
        // (например, из minigamesapi) только раздувает jar и может конфликтовать по версии.
        exclude(dependency("org.jetbrains.kotlin:kotlin-stdlib.*:.*"))
        // Аннотации нужны только при компиляции.
        exclude(dependency("org.jetbrains:annotations:.*"))
    }

    if (System.getenv("TEST_PLUGIN_BUILD") != null) {
        val serverPath = System.getenv("SERVER_PATH")
        if (serverPath != null) {
            // file(...).resolve(...) работает и на Windows, и на Linux/macOS.
            destinationDirectory.set(file(serverPath).resolve("plugins"))
        } else {
            logger.warn("SERVER_PATH property is not set!")
        }
    }
}
