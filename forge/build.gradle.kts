import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import java.util.jar.Manifest
import java.util.Properties

plugins {
    id("net.neoforged.moddev.legacyforge")
    id("com.gradleup.shadow")
}

val localRuntime = configurations.create("localRuntime")

val shadowBundle = configurations.create("shadowBundle") {
    isCanBeConsumed = false
    isCanBeResolved = true
    extendsFrom(
        configurations.getByName("shadowImplementation"),
        configurations.getByName("shadowRuntimeOnly")
    )
}

configurations {
    named("runtimeClasspath") {
        extendsFrom(localRuntime)
    }
    configureEach {
        resolutionStrategy {
            force(
                "net.java.dev.jna:jna:${providers.gradleProperty("jna_version").get()}",
                "net.java.dev.jna:jna-platform:${providers.gradleProperty("jna_version").get()}"
            )
        }
    }
}

dependencies {
    modImplementation("dev.isxander:yet-another-config-lib:${providers.gradleProperty("yacl_version").get()}-forge")

    annotationProcessor("org.spongepowered:mixin:${providers.gradleProperty("mixin_version").get()}:processor")

    val tinyfdVersion = providers.gradleProperty("tinyfd_version").get()

    compileOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion:natives-windows")

    runtimeOnly("net.java.dev.jna:jna:${providers.gradleProperty("jna_version").get()}")
    runtimeOnly("net.java.dev.jna:jna-platform:${providers.gradleProperty("jna_version").get()}")

    compileOnly(project(":common"))
}

tasks.named<JavaCompile>("compileJava") {
    dependsOn("createMinecraftArtifacts")
    source(project(":common").sourceSets.main.get().allSource)
}

tasks.named<ProcessResources>("processResources") {
    from(project(":common").sourceSets.main.get().resources)
}

legacyForge {
    version = "${providers.gradleProperty("minecraft_version").get()}-${providers.gradleProperty("forge_version").get()}"

    mixin {
        config("clientchatplus.mixins.json")
        add(sourceSets.main.get(), "clientchatplus.refmap.json")
    }

    runs {
        create("clientForge") {
            client()
            gameDirectory.set(rootProject.file("run_forge"))
            systemProperty("forge.enabledGameTestNamespaces", "clientchatplus")
        }

        create("serverForge") {
            server()
            gameDirectory.set(rootProject.file("run_forge"))
            programArgument("--nogui")
            systemProperty("forge.enabledGameTestNamespaces", "clientchatplus")
        }

        create("gameTestServerForge") {
            type = "gameTestServer"
            gameDirectory.set(rootProject.file("run_forge"))
            systemProperty("forge.enabledGameTestNamespaces", "clientchatplus")
        }

        configureEach {
            systemProperty("forge.logging.markers", "REGISTRIES")
            logLevel = org.slf4j.event.Level.DEBUG
            additionalRuntimeClasspathConfiguration.extendsFrom(
                configurations.getByName("shadowImplementation"),
                configurations.getByName("shadowRuntimeOnly"),
                localRuntime
            )
        }
    }

    mods {
        create("clientchatplus") {
            sourceSet(sourceSets.main.get())
        }
    }
}

tasks.named<Jar>("jar") {
    manifest {
        attributes("MixinConfigs" to "clientchatplus.mixins.json")
    }
}

tasks.named<ShadowJar>("shadowJar") {
    dependsOn("jar")
    from(zipTree(tasks.named<Jar>("jar").flatMap { it.archiveFile })) {
        exclude("META-INF/MANIFEST.MF")
    }

    destinationDirectory.set(layout.buildDirectory.dir("devlibs"))
    archiveFileName.set("ClientChatPlus-forge-${project.version}-${providers.gradleProperty("minecraft_version").get()}-dev.jar")

    configurations = listOf(shadowBundle)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    isZip64 = true

    transformers.set(transformers.get().filterNot { it.javaClass.name.contains("Manifest") })

    manifest {
        attributes(
            "MixinConfigs" to "clientchatplus.mixins.json"
        )
    }

    doFirst {
        manifest.attributes.remove("Multi-Release")
    }

    mergeServiceFiles()
    exclude("META-INF/MANIFEST.MF")
    exclude("META-INF/services/uk.co.caprica.*")
    exclude("META-INF/versions/**")

    relocate("org.commonmark", "com.kyfstore.ClientChatPlus.libs.commonmark")
    relocate("net.kyori", "com.kyfstore.ClientChatPlus.libs.kyori")
    relocate("uk.co.caprica.vlcj", "com.kyfstore.ClientChatPlus.libs.vlcj")

    doLast {
        val jarFile = archiveFile.get().asFile
        val tempJar = File(jarFile.parentFile, "${jarFile.name}.tmp")
        JarFile(jarFile).use { input ->
            val cleanManifest = Manifest(input.manifest)
            cleanManifest.mainAttributes.remove(Attributes.Name("Multi-Release"))
            JarOutputStream(tempJar.outputStream(), cleanManifest).use { out ->
                input.entries().asSequence()
                    .filter { it.name != "META-INF/MANIFEST.MF" }
                    .forEach { entry ->
                        out.putNextEntry(JarEntry(entry.name))
                        input.getInputStream(entry).use { it.copyTo(out) }
                        out.closeEntry()
                    }
            }
        }
        jarFile.delete()
        tempJar.renameTo(jarFile)
    }
}

val reobfShadowJar = obfuscation.reobfuscate(
    tasks.named<ShadowJar>("shadowJar"),
    sourceSets.main.get()
) {
    archiveBaseName.set("ClientChatPlus-forge")
    archiveClassifier.set(providers.gradleProperty("minecraft_version").get())
}

tasks.named("assemble") {
    dependsOn(reobfShadowJar)
}
