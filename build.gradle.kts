import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import java.time.Instant
import java.time.format.DateTimeFormatter

plugins {
    java
    `maven-publish`
    signing
    idea
    id("net.minecraftforge.gradle") version "6.+"
    id("org.spongepowered.mixin") version "0.7-SNAPSHOT"
    id("com.github.johnrengelman.shadow") version "7.1.2"
}

group = "io.github.opencubicchunks"
base.archivesName.set("CubicChunks")

val minecraftVersion: String by project
val forgeVersion: String by project

java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))

sourceSets {
    create("optifine_dummy")
    create("api") {
        java.srcDir("CubicChunksAPI/src/main/java")
        resources.srcDir("CubicChunksAPI/src/main/resources")
        compileClasspath += sourceSets.main.get().compileClasspath
        runtimeClasspath += sourceSets.main.get().runtimeClasspath
    }
}

val embed: Configuration by configurations.creating
val coreShadow: Configuration by configurations.creating

configurations {
    implementation { extendsFrom(embed, coreShadow) }
}

repositories {
    mavenCentral()
    maven("https://maven.minecraftforge.net")
    maven("https://repo.spongepowered.org/maven")
    maven("https://oss.sonatype.org/content/repositories/public/")
}

dependencies {
    minecraft("net.minecraftforge:forge:$minecraftVersion-$forgeVersion")
    implementation(sourceSets["api"].output)
}

minecraft {
    mappings("official", minecraftVersion)

    val commonJvmArgs = listOf(
        "-Dmixin.env.compatLevel=JAVA_17",
        "-Dmixin.debug.verbose=true",
        "-Dmixin.debug.export=true",
        "-XX:-OmitStackTraceInFastThrow",
        "-ea"
    )

    runs {
        create("client") {
            workingDirectory(project.file("run"))
            property("forge.logging.console.level", "debug")
            jvmArgs(commonJvmArgs)
            mods {
                create("cubicchunks") {
                    source(sourceSets["main"])
                    source(sourceSets["api"])
                }
            }
        }
        create("server") {
            workingDirectory(project.file("run_server"))
            property("forge.logging.console.level", "debug")
            jvmArgs(commonJvmArgs)
            mods {
                create("cubicchunks") {
                    source(sourceSets["main"])
                    source(sourceSets["api"])
                }
            }
        }
    }
}

fun manifestAttrs() = mapOf(
    "Specification-Title" to project.name,
    "Specification-Version" to project.version,
    "Implementation-Title" to "${project.group}.${project.name.lowercase()}",
    "Implementation-Version" to project.version,
    "Implementation-Timestamp" to DateTimeFormatter.ISO_INSTANT.format(Instant.now())
)

tasks.jar {
    from(sourceSets["main"].output)
    from(sourceSets["api"].output)
    archiveClassifier.set("dev")
    manifest.attributes(manifestAttrs())
}

tasks.named<ShadowJar>("shadowJar") {
    configurations = listOf(coreShadow)
    from(sourceSets["main"].output)
    from(sourceSets["api"].output)
    archiveClassifier.set("all")
    manifest.attributes(manifestAttrs())
}

reobf {
    create("shadowJar")
}

tasks.named("shadowJar") {
    finalizedBy("reobfShadowJar")
}

val deobfSourcesJar by tasks.creating(Jar::class) {
    archiveClassifier.set("sources")
    from(sourceSets.main.get().java.srcDirs)
    from(sourceSets["api"].java.srcDirs)
}

val javadocJar by tasks.creating(Jar::class) {
    archiveClassifier.set("javadoc")
    from(tasks.javadoc)
}

publishing {
    publications {
        create("mod", MavenPublication::class) {
            artifact(tasks["shadowJar"]) { classifier = "" }
            artifact(tasks["jar"]) { classifier = "dev" }
            artifact(deobfSourcesJar)
            artifact(javadocJar)
        }
    }
}
