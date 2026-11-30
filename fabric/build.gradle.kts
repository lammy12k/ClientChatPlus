import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import net.fabricmc.loom.task.RemapJarTask

plugins {
    id("net.fabricmc.fabric-loom-remap")
    id("com.gradleup.shadow")
}

repositories {
    maven {
        name = "Terraformers"
        url = uri("https://maven.terraformersmc.com/")
    }
}

val shadowBundle = configurations.create("shadowBundle") {
    isCanBeConsumed = false
    isCanBeResolved = true
    extendsFrom(
        configurations.getByName("shadowImplementation"),
        configurations.getByName("shadowRuntimeOnly")
    )
}

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")

    mappings(loom.officialMojangMappings())

    modImplementation("net.fabricmc:fabric-loader:${providers.gradleProperty("fabric_loader_version").get()}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")

    modImplementation("dev.isxander:yet-another-config-lib:${providers.gradleProperty("yacl_version").get()}-fabric")
    modImplementation("com.terraformersmc:modmenu:${providers.gradleProperty("modmenu_version").get()}")

    // For runClient to launch
    val tinyfdVersion = providers.gradleProperty("tinyfd_version").get()

    compileOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion")
    runtimeOnly("org.lwjgl:lwjgl-tinyfd:$tinyfdVersion:natives-windows")

    runtimeOnly("net.java.dev.jna:jna:${providers.gradleProperty("jna_version").get()}")
    runtimeOnly("net.java.dev.jna:jna-platform:${providers.gradleProperty("jna_version").get()}")

    compileOnly(project(":common"))
}

tasks.named<JavaCompile>("compileJava") {
    source(project(":common").sourceSets.main.get().allSource)
}

tasks.named<ProcessResources>("processResources") {
    from(project(":common").sourceSets.main.get().resources)
}

loom {
    runs {
        named("client") {
            runDirectory.set(rootProject.file("run_fabric"))
        }
    }
}

tasks.named<ShadowJar>("shadowJar") {
    from(sourceSets.main.get().output)
    configurations = listOf(shadowBundle)
    archiveClassifier.set("dev-shadow")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    isZip64 = true

    mergeServiceFiles()
    exclude("META-INF/services/uk.co.caprica.*")
    exclude("META-INF/versions/**")

    relocate("org.commonmark", "com.kyfstore.ClientChatPlus.libs.commonmark")
    relocate("net.kyori", "com.kyfstore.ClientChatPlus.libs.kyori")
    relocate("uk.co.caprica.vlcj", "com.kyfstore.ClientChatPlus.libs.vlcj")
}

tasks.named<RemapJarTask>("remapJar") {
    dependsOn("shadowJar")
    inputFile.set(tasks.named<ShadowJar>("shadowJar").flatMap { it.archiveFile })
    archiveBaseName.set("ClientChatPlus-fabric")
    archiveClassifier.set(providers.gradleProperty("minecraft_version").get())
}
